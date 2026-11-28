"""Restrict pushes to the one branch and source change of the approved manifest."""

import argparse
import os
from pathlib import Path
import sys

from validate_handoff import SECRET, SHA1, git, load_manifest, normalize


def verify(manifest_path, task_id, remote, refs):
    manifest, digest = load_manifest(manifest_path)
    if os.environ.get('MORI_APPROVED_MANIFEST_SHA256') != digest:
        raise ValueError('Manifest has not been matched to the independent approval')
    task = next((row for row in manifest['tasks'] if row['task_id'] == task_id), None)
    if task is None or remote != task['repository']:
        raise ValueError('Remote or task mismatch')
    expected_ref = 'refs/heads/' + task['branch']
    for entry in refs:
        local_ref, source, remote_ref, old = entry.split()
        if local_ref != expected_ref or remote_ref != expected_ref or not SHA1.fullmatch(source) or source == '0' * 40:
            raise ValueError('Push destination or source differs from the task branch')
        if old != '0' * 40:
            git('merge-base', '--is-ancestor', old, source)
        parents = git('show', '-s', '--format=%P', source).decode().strip().split()
        if parents != [task['base_sha']]:
            raise ValueError('Outgoing commit has the wrong base')
        if git('show', '-s', '--format=%s', source).decode().strip() != task['commit_plan'][0]['message']:
            raise ValueError('Outgoing commit message differs from the approved plan')
        paths = {}
        values = git('diff', '--name-status', '-z', '--no-renames', task['base_sha'], source).split(b'\0')
        for status, raw_path in zip(values[::2], values[1::2]):
            path = normalize(raw_path.decode())
            if status not in {b'A', b'M'}:
                raise ValueError(f'Outgoing path operation is out of scope at {path}')
            entry = git('ls-tree', source, '--', path).decode().split()
            if not entry or entry[0] not in {'100644', '100755'} or SECRET.search(git('show', f'{source}:{path}')):
                raise ValueError(f'Outgoing path failed mode or secret validation at {path}')
            paths[path] = ('add' if status == b'A' else 'modify', entry[2])
        allowed = {row['path']: (row['operation'], row['git_blob']) for row in task['expected_file_operations']}
        if paths != allowed:
            raise ValueError('Outgoing file operations or blobs differ from the approved manifest')
        git('diff', '--check', task['base_sha'], source)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('manifest', type=Path)
    parser.add_argument('task_id')
    parser.add_argument('remote')
    opts = parser.parse_args()
    try:
        verify(opts.manifest, opts.task_id, opts.remote, [line for line in sys.stdin if line.strip()])
    except (ValueError, OSError, KeyError) as error:
        print(f'Mori pre-push rejected: {error}', file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
