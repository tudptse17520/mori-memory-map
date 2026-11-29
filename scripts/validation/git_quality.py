"""Check staged and incoming Git changes for repository quality and sensitive data."""

import argparse
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys

OID = re.compile(r'[0-9a-f]{40}')
SUBJECT = re.compile(r'(?:feat|fix|test|docs|build|chore|ci|refactor|perf)\([a-z0-9-]+\)!?: [^\r\n]+')
SECRETS = re.compile(rb'-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----|(?:gh[pousr]_|github_pat_)[A-Za-z0-9_]{30,}|AIza[A-Za-z0-9_-]{35}|ya29\.[A-Za-z0-9_-]{25,}|(?:AKIA|ASIA)[0-9A-Z]{16}')
DENY = {'.git', '.gradle', '.idea', '.kotlin', 'node_modules', 'build', 'dist', 'evidence'}
DENY_FILES = {'local.properties', 'google-services.json', 'keystore.properties', 'settings.local.json', '.firebaserc'}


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
            or (path.name.lower().startswith('.env') and path.name.lower() not in {'.env.example', '.env.sample', '.env.template'})
              or 'service-account' in path.name.lower() or 'firebase-adminsdk' in path.name.lower()
            or path.suffix.lower() in {'.apk', '.aab', '.jks', '.keystore', '.p12', '.pem', '.key', '.bundle', '.zip'}):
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


INTERNAL_FILES = {'ai.md', 'agents.md', 'agent_rules.md', 'claude.md', 'gemini.md',
                  'agent_compatibility.md', 'mori_report.md'}
INTERNAL_DIRECTORIES = {'.agents', '.claude', '.gemini', '.codex', 'output'}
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
