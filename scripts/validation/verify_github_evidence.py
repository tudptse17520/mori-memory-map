"""Read native Actions evidence and post a protected status for the exact PR head."""

import json
import os
from pathlib import Path
import sys
from urllib.parse import urlencode
from urllib.request import Request, urlopen

from mori_gate import EVIDENCE_WORKFLOWS, REPOSITORY, Rejected, oid, protected_plan, verify_required_tests


def api(path, body=None):
    request = Request(f'https://api.github.com/repos/{REPOSITORY}/{path}',
                      data=json.dumps(body).encode() if body is not None else None,
                      headers={'Authorization': f'Bearer {os.environ["GH_TOKEN"]}',
                               'Accept': 'application/vnd.github+json',
                               'Content-Type': 'application/json'})
    with urlopen(request, timeout=20) as response:
        return json.load(response)


def matching_pull(run, pull_number, head):
    return any(pr['number'] == pull_number and pr['head']['sha'] == head for pr in run['pull_requests'])


def collect(plan, number, head):
    evidence = {}
    for workflow in sorted({item['workflow'] for item in plan['required_tests']}):
        filters = urlencode({'event': 'pull_request', 'head_sha': head, 'per_page': 100})
        listing = api(f'actions/workflows/{workflow}/runs?{filters}')
        candidates = [run for run in listing['workflow_runs'] if matching_pull(run, number, head)]
        if not candidates or listing['total_count'] > 100:
            raise Rejected('Missing or ambiguous current workflow evidence')
        newest = max(candidates, key=lambda run: (run['created_at'], run['id']))
        run = api(f'actions/runs/{int(newest["id"])}')
        attempt = api(f'actions/runs/{int(run["id"])}/attempts/{int(run["run_attempt"])}/jobs?per_page=100')
        if attempt['total_count'] > 100:
            raise Rejected('Workflow attempt has more jobs than the evidence query can verify')
        evidence[workflow] = {'run': run, 'attempt': run['run_attempt'], 'jobs': attempt['jobs']}
    return evidence


def main():
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_bytes())
    run = event['workflow_run']
    if (event['repository']['full_name'] != REPOSITORY or run['event'] != 'pull_request'
            or run['head_repository']['full_name'] != REPOSITORY
            or run['path'].split('@', 1)[0] not in {f'.github/workflows/{p}' for p in EVIDENCE_WORKFLOWS}):
        return 0
    head = oid(run['head_sha'])
    pulls = [pr for pr in run['pull_requests'] if pr['base']['ref'] == 'main' and pr['head']['sha'] == head]
    if len(pulls) != 1:
        raise Rejected('Run is not associated with exactly one official main PR')
    number = int(pulls[0]['number'])
    pull = api(f'pulls/{number}')
    if (pull['state'] != 'open' or pull['head']['sha'] != head or pull['base']['ref'] != 'main'
            or pull['head']['repo']['full_name'] != REPOSITORY or pull['base']['repo']['full_name'] != REPOSITORY):
        return 0
    state = 'failure'
    try:
        protected = oid(os.environ['GITHUB_SHA'])
        if pull['base']['sha'] != protected:
            raise Rejected('Default branch advanced since this evidence run was queued')
        plan = protected_plan(Path.cwd(), protected, pull['head']['ref'])
        verify_required_tests(plan, number, head, collect(plan, number, head))
        state = 'success'
    except (ValueError, OSError, KeyError, TypeError) as exc:
        print(f'Mori evidence rejected: {exc}', file=sys.stderr)
    api(f'statuses/{head}', {'state': state, 'context': 'mori/required-test-evidence',
                             'description': 'Native required workflow jobs verified for the exact PR head'})
    return 0 if state == 'success' else 1


if __name__ == '__main__':
    sys.exit(main())
