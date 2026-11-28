"""Check staged and incoming Git changes for repository quality and sensitive data."""

import argparse
from pathlib import Path, PurePosixPath
import re
import sys

from mori_gate import Rejected, SECRETS, SUBJECT, git, git_text, oid, path_name, require_ancestor


INTERNAL_FILES = {'ai.md', 'agents.md', 'agent_rules.md', 'claude.md', 'gemini.md',
                  'agent_compatibility.md', 'mori_report.md'}
INTERNAL_DIRECTORIES = {'.agents', '.claude', '.gemini', '.codex'}
SECRET_ASSIGNMENT = re.compile(
    rb'''(?ix)["']?(?:client_secret|private_key|service_role_key|access_token|refresh_token|'''
    rb'''storePassword|keyPassword)["']?\s*[:=]\s*["'][a-z0-9_+/.-]{16,}["']'''
)


def check_raw_diff(repo, records, scanned):
    entries = records.rstrip(b'\0').split(b'\0') if records else []
    for header, raw_path in zip(entries[::2], entries[1::2], strict=True):
        _, mode, _, blob, operation = header.decode('ascii').split()
        if operation == 'D':
            continue
        path = path_name(raw_path.decode('utf-8'))
        location = PurePosixPath(path.lower())
        if location.name in INTERNAL_FILES or INTERNAL_DIRECTORIES.intersection(location.parts):
            raise Rejected(f'Internal workflow file in source: {path}')
        if mode not in {'100644', '100755'}:
            raise Rejected(f'Unsupported file mode: {path}')
        if blob in scanned:
            continue
        data = git(repo, 'cat-file', 'blob', oid(blob))
        if SECRETS.search(data) or SECRET_ASSIGNMENT.search(data):
            raise Rejected(f'Potential secret in {path}')
        scanned.add(blob)


def check_commits(repo, revisions):
    scanned = set()
    for line in git_text(repo, 'rev-list', '--parents', *revisions).splitlines():
        commit, *parents = line.split()
        if parents:
            args = ('diff', parents[0], commit)
        else:
            args = ('diff-tree', '--root', '--no-commit-id', '-r', commit)
        raw = git(repo, *args, '--raw', '-z', '--no-abbrev', '--no-renames', '--')
        check_raw_diff(repo, raw, scanned)


def check_range(repo, base, head):
    base, head = oid(base), oid(head)
    git(repo, 'merge-tree', '--write-tree', '--quiet', base, head)
    common = git_text(repo, 'merge-base', base, head)
    git(repo, 'diff', '--check', common, head, '--')
    check_commits(repo, [f'{base}..{head}'])


def check_push(repo, refs):
    for row in refs:
        _, head, destination, previous = row.split()
        if destination.casefold() == 'refs/heads/main':
            raise Rejected('Push a topic branch and open a pull request for main')
        if head == '0' * 40 or not destination.startswith('refs/heads/'):
            continue
        if previous != '0' * 40:
            require_ancestor(repo, previous, head)
            check_range(repo, previous, head)
        else:
            check_commits(repo, [oid(head), '--not', '--remotes'])


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest='mode', required=True)
    commands.add_parser('staged')
    commands.add_parser('push')
    message = commands.add_parser('message')
    message.add_argument('--message-file', type=Path, required=True)
    commits = commands.add_parser('range')
    commits.add_argument('--base', required=True)
    commits.add_argument('--head', required=True)
    options = parser.parse_args()
    repo = Path.cwd()
    try:
        if options.mode == 'staged':
            git(repo, 'diff', '--cached', '--check', '--')
            raw = git(repo, 'diff', '--cached', '--raw', '-z', '--no-abbrev', '--no-renames', '--')
            check_raw_diff(repo, raw, set())
        elif options.mode == 'message':
            lines = options.message_file.read_text(encoding='utf-8').splitlines()
            subject = next((line.strip() for line in lines if line.strip() and not line.startswith('#')), '')
            if not (SUBJECT.fullmatch(subject) or subject.startswith(('Merge ', 'Revert "'))):
                raise Rejected('Use a Conventional Commit subject such as fix(mobile): preserve capture state')
        elif options.mode == 'push':
            check_push(repo, (row for row in sys.stdin if row.strip()))
        else:
            check_range(repo, options.base, options.head)
    except (OSError, ValueError) as error:
        print(f'Mori repository quality: {error}', file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
