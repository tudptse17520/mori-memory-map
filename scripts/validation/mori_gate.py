"""Validate an approved, linear Mori task against Git objects and the index."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys


REPOSITORY = 'tudptse17520/mori-memory-map'
OID = re.compile(r'[0-9a-f]{40}')
BRANCH = re.compile(r'(?:feature|fix|test|docs|build|chore|ci)/[a-z0-9]+(?:-[a-z0-9]+)*')
SUBJECT = re.compile(r'(?:feat|fix|test|docs|build|chore|ci|refactor|perf)\([a-z0-9-]+\)!?: [^\r\n]+')
LOGIN = re.compile(r'[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?')
EVIDENCE_WORKFLOWS = {
    'web-verification.yml': frozenset({'admin'}),
    'mori-platform.yml': frozenset({'Android and Wear tests', 'Firebase Functions and Rules tests'}),
}
SECRETS = re.compile(rb'-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----|(?:gh[pousr]_|github_pat_)[A-Za-z0-9_]{30,}|AIza[A-Za-z0-9_-]{35}|ya29\.[A-Za-z0-9_-]{25,}|(?:AKIA|ASIA)[0-9A-Z]{16}')
DENY = {'.git', '.gradle', '.idea', '.kotlin', 'node_modules', 'build', 'dist', 'evidence'}
DENY_FILES = {'local.properties', 'google-services.json', 'keystore.properties', 'settings.local.json', '.firebaserc'}
CONTROL_PATHS = ('.githooks/', '.github/', '.gemini/', '.agents/', 'scripts/validation/', 'docs/engineering/')
CONTROL_FILES = {'AGENTS.md', 'AGENT_RULES.md', 'CLAUDE.md', 'GEMINI.md', '.gitattributes'}


class Rejected(ValueError):
    pass


def git(repo, *args, data=None, allowed=(0,), env=None):
    process = subprocess.run(['git', '--literal-pathspecs', '-c', 'core.longpaths=true', *args],
                             cwd=repo, input=data, capture_output=True, env=env)
    if process.returncode not in allowed:
        # Git patch output can include source text. Keep reject messages metadata-only.
        raise Rejected(f'git {args[0]} exited {process.returncode}')
    return process.stdout


def git_text(repo, *args):
    return git(repo, *args).decode('utf-8').strip()


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def oid(value):
    if not isinstance(value, str) or not OID.fullmatch(value):
        raise Rejected('Invalid commit or blob SHA')
    return value


def path_name(raw):
    path = PurePosixPath(raw)
    lower = raw.lower()
    if (not path.parts or str(path) != raw or path.is_absolute() or '..' in path.parts
            or re.search(r'[<>:"\\|?*\x00-\x1f]', raw)
            or any(p.endswith((' ', '.')) or re.fullmatch(r'(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\..*)?', p) for p in lower.split('/'))
            or DENY.intersection(lower.split('/')) or path.name.lower() in DENY_FILES
            or path.name.lower().startswith('.env')
            or path.suffix.lower() in {'.apk', '.aab', '.jks', '.keystore', '.p12', '.pem', '.key'}):
        raise Rejected('Unsafe, sensitive or generated path in scope')
    return raw


def is_control(path):
    return path.lower() in {p.lower() for p in CONTROL_FILES} or path.lower().startswith(CONTROL_PATHS)


def load_plan(raw, expected_kind):
    plan = json.loads(raw)
    version = 3 if expected_kind == 'member-approved' else 2
    if (plan.get('schema_version') != version or plan.get('kind') != expected_kind
            or plan.get('repository') != REPOSITORY):
        raise Rejected('Wrong or unsupported task origin')
    if not BRANCH.fullmatch(plan['branch']):
        raise Rejected('Invalid task branch')
    oid(plan['base_sha'])
    if expected_kind == 'member-approved':
        oid(plan['import_tip'])
        owner = login(plan['owner'])
        reviewers = [login(person) for person in plan['reviewers']]
        if not reviewers or owner in reviewers or len(set(reviewers)) != len(reviewers):
            raise Rejected('Independent reviewers must be named in the protected approval')
        if not isinstance(plan['acceptance_criteria'], list) or not plan['acceptance_criteria'] or not all(
                isinstance(criterion, str) and criterion.strip() for criterion in plan['acceptance_criteria']):
            raise Rejected('Acceptance criteria are required in an official approval')
        required = plan['required_tests']
        seen_tests = set()
        if not required:
            raise Rejected('Required test evidence is missing')
        for item in required:
            workflow, job = item['workflow'], item['job']
            if job not in EVIDENCE_WORKFLOWS.get(workflow, ()) or (workflow, job) in seen_tests:
                raise Rejected('Unknown or duplicate required workflow job')
            seen_tests.add((workflow, job))
    for tip in plan['dependency_tips']:
        oid(tip)
    if not plan['commits']:
        raise Rejected('No approved commits')
    for commit in plan['commits']:
        if not SUBJECT.fullmatch(commit['subject']) or not commit['changes']:
            raise Rejected('Invalid commit plan or empty approved scope')
        paths = []
        for edit in commit['changes']:
            path = path_name(edit['path'])
            if expected_kind == 'member-approved' and is_control(path):
                raise Rejected('Policy changes require a separate repository-owner bootstrap review')
            paths.append(path.casefold())
            if edit['operation'] not in ('A', 'M', 'D'):
                raise Rejected('Approval requires exact add, modify or delete operations')
            if expected_kind == 'member-approved' and edit['operation'] != 'D' and not edit.get('blob'):
                raise Rejected('Official approvals must pin the resulting blob')
            if edit.get('blob'):
                oid(edit['blob'])
        if len(set(paths)) != len(paths):
            raise Rejected('Duplicate or case-colliding scope')
    return plan


def login(value):
    if not isinstance(value, str) or not LOGIN.fullmatch(value):
        raise Rejected('Invalid GitHub login')
    return value.casefold()


def verify_github_pr(repo, event, plan, protected_sha, expected_head, actor):
    """Bind the protected approval to GitHub's PR event and the checked-out base."""
    pull = event['pull_request']
    for repo_name in (event['repository']['full_name'], pull['base']['repo']['full_name'], pull['head']['repo']['full_name']):
        if repo_name.casefold() != REPOSITORY.casefold():
            raise Rejected('PR is not from and to the official repository')
    if pull['base']['ref'] != 'main' or pull['base']['sha'] != protected_sha or pull['head']['sha'] != expected_head:
        raise Rejected('GitHub event does not match the protected base and exact PR head')
    if pull['head']['ref'] != plan['branch']:
        raise Rejected('GitHub event head branch differs from approval')
    owner = login(plan['owner'])
    if login(pull['user']['login']) != owner:
        raise Rejected('GitHub PR author is not the approved task owner')
    authorized = {owner, *(login(person) for person in plan['reviewers'])}
    if login(actor) not in authorized:
        raise Rejected('GitHub actor is not approved for this task')
    if git_text(repo, 'rev-parse', 'HEAD') != protected_sha:
        raise Rejected('Validator checkout is not the protected event SHA')


def verify_required_tests(plan, pull_number, expected_head, evidence):
    """Consume the trusted collector's REST responses, never an artifact from the PR."""
    for item in plan['required_tests']:
        workflow, job_name = item['workflow'], item['job']
        selected = evidence.get(workflow)
        if not selected:
            raise Rejected('Required workflow evidence is missing')
        run = selected['run']
        if (run['head_sha'] != expected_head or run['event'] != 'pull_request'
                or run['repository']['full_name'].casefold() != REPOSITORY.casefold()
                or run['head_repository']['full_name'].casefold() != REPOSITORY.casefold()
                or run['path'].split('@', 1)[0] != f'.github/workflows/{workflow}'
                or not any(pr['number'] == pull_number and pr['head']['sha'] == expected_head
                           for pr in run['pull_requests'])
                or run['status'] != 'completed' or run['conclusion'] != 'success'):
            raise Rejected('Required workflow is stale, untrusted, incomplete or failed')
        jobs = [job for job in selected['jobs'] if job['name'] == job_name]
        if selected['attempt'] != run['run_attempt'] or len(jobs) != 1 or (jobs[0]['run_id'], jobs[0]['head_sha'],
                              jobs[0]['status'], jobs[0]['conclusion']) != (
                run['id'], expected_head, 'completed', 'success'):
            raise Rejected('Required job lacks matching passing evidence for the run attempt')


def require_ancestor(repo, earlier, later):
    git(repo, 'merge-base', '--is-ancestor', oid(earlier), oid(later))


def protected_plan(repo, protected_sha, branch):
    oid(protected_sha)
    if not BRANCH.fullmatch(branch):
        raise Rejected('Branch name is outside the approved namespace')
    raw = git(repo, 'show', f'{protected_sha}:.github/mori-approvals/{branch}.json')
    plan = load_plan(raw, 'member-approved')
    if plan['branch'] != branch:
        raise Rejected('Protected approval is for a different branch')
    require_ancestor(repo, plan['base_sha'], protected_sha)
    for tip in [plan['import_tip'], *plan['dependency_tips']]:
        require_ancestor(repo, tip, plan['base_sha'])
    return plan


def check_changes(repo, plan_entry, *, parent=None, child=None):
    args = ['--cached'] if child is None else [oid(parent), oid(child)]
    values = git(repo, 'diff', '--name-status', '--no-renames', '-z', *args, '--').split(b'\0')
    seen = {path_name(path.decode('utf-8')): flag.decode('ascii') for flag, path in zip(values[::2], values[1::2])}
    expected = {e['path']: e for e in plan_entry['changes']}
    if seen != {path: value['operation'] for path, value in expected.items()}:
        raise Rejected('Actual path or operation differs from the approved commit')
    git(repo, '-c', 'core.whitespace=blank-at-eol,blank-at-eof,space-before-tab', 'diff', '--check', *args, '--')
    for path, edit in expected.items():
        if edit['operation'] == 'D':
            continue
        if child is None:
            row = git_text(repo, 'ls-files', '--stage', '--', path).split('\t', 1)[0].split()
            if len(row) != 3 or row[2] != '0':
                raise Rejected('Unmerged index entry')
        else:
            row = git_text(repo, 'ls-tree', child, '--', path).split('\t', 1)[0].split()
            if len(row) != 3 or row[1] != 'blob':
                raise Rejected('Invalid tree entry')
            row = [row[0], row[2]]
        if row[0] not in {'100644', '100755'} or (edit.get('blob') and row[1] != edit['blob']):
            raise Rejected('Mode or Git blob differs from approval')
        contents = git(repo, 'cat-file', 'blob', oid(row[1]))
        if SECRETS.search(contents):
            raise Rejected('A secret pattern matched an approved path')


def verify_chain(repo, plan, head, *, complete):
    base = plan['base_sha']
    require_ancestor(repo, base, head)
    history = git_text(repo, 'rev-list', '--first-parent', '--reverse', f'{base}..{head}').splitlines()
    if len(history) > len(plan['commits']) or (complete and len(history) != len(plan['commits'])):
        raise Rejected('Commit count does not match the approved sequence')
    parent = base
    for current, step in zip(history, plan['commits']):
        if git_text(repo, 'show', '-s', '--format=%P', current) != parent:
            raise Rejected('Task history includes a merge or a different base')
        if git_text(repo, 'show', '-s', '--format=%s', current) != step['subject']:
            raise Rejected('Commit subject differs from the approved sequence')
        check_changes(repo, step, parent=parent, child=current)
        parent = current
    if parent != head:
        raise Rejected('Nonlinear or unrelated task history')
    return len(history)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('mode', choices=['pr', 'staged', 'message', 'push'])
    parser.add_argument('--repo', type=Path, default=Path.cwd())
    parser.add_argument('--protected-sha', required=True)
    parser.add_argument('--branch', required=True)
    parser.add_argument('--head')
    parser.add_argument('--message-file', type=Path)
    parser.add_argument('--remote')
    parser.add_argument('--github-event', type=Path)
    parser.add_argument('--github-actor')
    args = parser.parse_args()
    try:
        plan = protected_plan(args.repo, args.protected_sha, args.branch)
        if args.mode == 'pr':
            if not args.github_event:
                raise Rejected('Trusted GitHub event is required for PR validation')
            head = oid(args.head)
            verify_github_pr(args.repo, json.loads(args.github_event.read_bytes()), plan,
                             args.protected_sha, head, args.github_actor)
            verify_chain(args.repo, plan, head, complete=True)
        elif args.mode == 'push':
            if args.remote not in {f'https://github.com/{REPOSITORY}.git', f'git@github.com:{REPOSITORY}.git'}:
                raise Rejected('Unexpected push destination')
            expected_ref = f'refs/heads/{args.branch}'
            for line in sys.stdin:
                local, head, remote, prior = line.split()
                if local != expected_ref or remote != expected_ref or head == '0' * 40:
                    raise Rejected('Push ref differs from the approved task')
                if prior != '0' * 40:
                    require_ancestor(args.repo, prior, head)
                verify_chain(args.repo, plan, head, complete=True)
        else:
            if git_text(args.repo, 'symbolic-ref', '--short', 'HEAD') != args.branch:
                raise Rejected('Checkout is on a different branch')
            seq = verify_chain(args.repo, plan, git_text(args.repo, 'rev-parse', 'HEAD'), complete=False)
            if seq == len(plan['commits']):
                raise Rejected('The approved commit plan is already complete')
            step = plan['commits'][seq]
            check_changes(args.repo, step)
            if args.mode == 'message':
                if not args.message_file or args.message_file.read_text(encoding='utf-8-sig').splitlines()[0] != step['subject']:
                    raise Rejected('Commit message differs from the approved plan')
    except (ValueError, OSError, KeyError, TypeError, IndexError) as exc:
        print(f'Mori gate rejected: {exc}', file=sys.stderr)
        return 1
    print('Mori gate PASS')
    return 0


if __name__ == '__main__':
    sys.exit(main())
