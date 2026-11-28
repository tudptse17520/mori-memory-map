"""Validate Mori handoff payloads and an explicitly approved staged scope."""

from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys


SHA1 = re.compile(r'[0-9a-f]{40}')
SHA256 = re.compile(r'[0-9a-f]{64}')
BRANCH = re.compile(r'(?:feature|fix|test|docs|chore|ci|build)/[a-z0-9]+(?:-[a-z0-9]+)*')
COMMIT = re.compile(r'(?:feat|fix|refactor|perf|test|docs|style|build|ci|chore|revert)\([a-z0-9-]+\)!?: [^\r\n]+')
DENIED_PARTS = {'.git', '.gradle', 'build', 'dist', 'dist-hosted', 'dist-emulator', 'evidence', 'node_modules'}
DENIED_NAMES = {'local.properties', 'google-services.json', 'keystore.properties', 'settings.local.json', '.firebaserc'}
DENIED_SUFFIXES = {'.apk', '.aab', '.jks', '.keystore', '.pem', '.p12', '.key'}
SECRET = re.compile(rb'-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----|(?:gh[pousr]_|github_pat_)[A-Za-z0-9_]{30,}|AIza[A-Za-z0-9_-]{35}|ya29\.[A-Za-z0-9_-]{25,}|xox[baprs]-[A-Za-z0-9-]{20,}|(?:AKIA|ASIA)[0-9A-Z]{16}')
TASK_FIELDS = '''task_id feature_ids title owner reviewer repository branch base_branch base_sha public_main_observed
base_resolution_rule dependencies integration_set allowed_files allowed_directories forbidden_files required_files
expected_file_operations commit_plan required_tests acceptance_criteria expected_outputs merge_order
required_approvals status manifest_version patch story_points_proposed provenance'''.split()


def git(*args, data=None):
    result = subprocess.run(['git', *args], input=data, capture_output=True)
    if result.returncode != 0:
        raise ValueError(f'Git {args[0]} failed with exit code {result.returncode}')
    return result.stdout


def digest(data):
    return hashlib.sha256(data).hexdigest()


def normalize(name):
    path = PurePosixPath(name)
    if (str(path) != name or path.is_absolute() or len(path.parts) == 0 or '..' in path.parts
            or re.search(r'[<>:"\\|?*\x00-\x1f]', name)):
        raise ValueError('Path is not a canonical repository-relative path')
    lower = name.lower()
    if (DENIED_PARTS.intersection(lower.split('/')) or path.name.lower() in DENIED_NAMES
            or path.name.lower().startswith('.env') or path.suffix.lower() in DENIED_SUFFIXES):
        raise ValueError(f'Forbidden path {name}')
    return name


def load_manifest(path):
    raw = path.read_bytes()
    data = json.loads(raw)
    if data.get('manifest_version') != 1 or not data.get('tasks') or not data.get('member'):
        raise ValueError('Manifest version, member, or tasks are missing')
    seen, branches = set(), set()
    for task in data['tasks']:
        if set(TASK_FIELDS).difference(task) or task['manifest_version'] != 1:
            raise ValueError('Required task fields are missing')
        if task['owner'] != data['member'] or task['owner'] == task['reviewer']:
            raise ValueError('Owner and independent reviewer do not match the handoff')
        if task['task_id'] in seen or task['branch'] in branches or not BRANCH.fullmatch(task['branch']):
            raise ValueError('Task or branch is duplicate or invalid')
        if not SHA1.fullmatch(task['base_sha']) or not SHA1.fullmatch(task['public_main_observed']):
            raise ValueError('Invalid base SHA')
        if not task['required_tests'] or not task['acceptance_criteria'] or task['task_id'] in task['dependencies']:
            raise ValueError('Invalid tests, acceptance criteria, or dependencies')
        allowed = set(map(normalize, task['allowed_files']))
        if not allowed or len(allowed) != len(task['allowed_files']) or len({x.casefold() for x in allowed}) != len(allowed):
            raise ValueError('Scope is empty or has duplicate file paths')
        ops = {normalize(row['path']): row for row in task['expected_file_operations']}
        if allowed != set(task['required_files']) or allowed != set(ops) or len(ops) != len(task['expected_file_operations']):
            raise ValueError('Required, allowed, and expected operation paths differ')
        for row in ops.values():
            if (row['operation'] not in {'add', 'modify'} or not SHA256.fullmatch(row['source_sha256'])
                    or not SHA1.fullmatch(row['git_blob'])):
                raise ValueError('Unsupported operation or invalid source fingerprint')
        plan = task['commit_plan']
        if (len(plan) != 1 or plan[0]['sequence'] != 1 or not COMMIT.fullmatch(plan[0]['message'])
                or set(plan[0]['paths']) != allowed or plan[0]['required_tests'] != task['required_tests']):
            raise ValueError('Commit plan differs from manifest')
        if task['patch']['path'] != f'patches/{task["task_id"]}.patch' or not SHA256.fullmatch(task['patch']['sha256']):
            raise ValueError('Patch path or digest is invalid')
        seen.add(task['task_id'])
        branches.add(task['branch'])
    return data, digest(raw)


def verify_package(path, manifest):
    for task in manifest['tasks']:
        associate = task['patch']
        patch_path = path.parent / normalize(associate['path'])
        if patch_path.is_symlink() or any(p.is_symlink() for p in patch_path.parents if p != path.parent.parent):
            raise ValueError('Patch resolves through a symlink')
        payload = patch_path.read_bytes()
        if associate['size'] != len(payload) or digest(payload) != associate['sha256']:
            raise ValueError(f'Patch hash or size mismatch for {task["task_id"]}')
        if SECRET.search(payload):
            raise ValueError(f'Patch triggered a secret rule for {task["task_id"]}')
        observed = []
        for row in git('apply', '--numstat', '-z', '-', data=payload).split(b'\0'):
            if row:
                observed.append(normalize(row.decode().split('\t', 2)[2]))
        if len(observed) != len(set(observed)) or set(observed) != set(task['required_files']):
            raise ValueError(f'Actual patch file scope differs for {task["task_id"]}')


def verify_staged(task, manifest_sha):
    if os.environ.get('MORI_APPROVED_MANIFEST_SHA256') != manifest_sha:
        raise ValueError('Set MORI_APPROVED_MANIFEST_SHA256 to the independently approved manifest digest')
    root = Path(git('rev-parse', '--show-toplevel').decode().strip()).resolve()
    if root != Path.cwd().resolve():
        raise ValueError('Run staged validation from the repository root')
    if git('symbolic-ref', '--short', 'HEAD').decode().strip() != task['branch']:
        raise ValueError('Working branch does not match task')
    if git('rev-parse', 'HEAD').decode().strip() != task['base_sha']:
        raise ValueError('Current HEAD does not match the approved task base')
    seen = {}
    items = git('diff', '--cached', '--name-status', '-z', '--no-renames', '--').split(b'\0')
    for status, value in zip(items[::2], items[1::2]):
        if status not in {b'A', b'M'}:
            raise ValueError('Unexpected staged file operation')
        name = normalize(value.decode())
        parts = git('ls-files', '--stage', '--', name).decode().split()
        if not parts or parts[0] not in {'100644', '100755'}:
            raise ValueError(f'Unsupported Git mode at {name}')
        if SECRET.search(git('show', f':{name}')):
            raise ValueError(f'Secret rule matched staged path {name}')
        seen[name] = ('add' if status == b'A' else 'modify', parts[1])
    required = {row['path']: (row['operation'], row['git_blob']) for row in task['expected_file_operations']}
    if seen != required:
        raise ValueError('Staged operations do not match the approved manifest')
    git('diff', '--cached', '--check')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('mode', choices=['package', 'staged', 'message'])
    parser.add_argument('manifest', type=Path)
    parser.add_argument('task_id', nargs='?')
    parser.add_argument('message_file', nargs='?', type=Path)
    args = parser.parse_args()
    try:
        manifest, manifest_sha = load_manifest(args.manifest.resolve())
        if args.mode == 'package':
            verify_package(args.manifest.resolve(), manifest)
        else:
            task = next((task for task in manifest['tasks'] if task['task_id'] == args.task_id), None)
            if task is None:
                raise ValueError('Task is not in this manifest')
            verify_staged(task, manifest_sha)
            if args.mode == 'message':
                if args.message_file is None or not args.message_file.is_file():
                    raise ValueError('Provide the commit message file')
                message = args.message_file.read_text(encoding='utf-8-sig').splitlines()
                if not message or message[0] != task['commit_plan'][0]['message']:
                    raise ValueError('Commit message differs from the approved plan')
    except (OSError, ValueError, KeyError, TypeError, IndexError) as error:
        print(f'Mori validation failed: {error}', file=sys.stderr)
        return 1
    print(f'Mori {args.mode} validation passed')
    return 0


if __name__ == '__main__':
    sys.exit(main())
