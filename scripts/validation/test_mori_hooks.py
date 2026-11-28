"""Run the actual shell hooks in a throwaway repo, with no network operations."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile

from mori_gate import REPOSITORY, git, git_text


def main():
    root = Path(__file__).resolve().parents[2]
    source_hooks = root / '.githooks'
    shell = shutil.which('bash') if os.name != 'nt' else str(Path(shutil.which('git')).resolve().parents[1] / 'bin/bash.exe')
    if not shell or not Path(shell).is_file():
        raise RuntimeError('Git shell is not available')
    env = dict(os.environ, GIT_AUTHOR_NAME='Mori V2 hook test', GIT_COMMITTER_NAME='Mori V2 hook test',
               GIT_AUTHOR_EMAIL='hook-test@localhost.invalid', GIT_COMMITTER_EMAIL='hook-test@localhost.invalid')
    branch = 'test/mori-hook-integration'
    subject = 'test(mori): verify staged hook enforcement'
    with tempfile.TemporaryDirectory(prefix='mori-hook-v2-') as name:
        repo = Path(name)
        git(repo, 'init', '-qb', 'main')
        git(repo, 'config', '--local', 'commit.gpgsign', 'false')
        disabled = repo / '.git/empty-hooks'
        disabled.mkdir()
        git(repo, 'config', '--local', 'core.hooksPath', str(disabled))
        validators = repo / 'scripts/validation'
        validators.mkdir(parents=True)
        for filename in ('mori_gate.py', 'git_quality.py'):
            shutil.copyfile(root / 'scripts/validation' / filename, validators / filename)
        git(repo, 'add', '--', 'scripts/validation')
        git(repo, 'commit', '-qm', 'build(mori): add repository quality checks', env=env)
        base = git_text(repo, 'rev-parse', 'HEAD')
        git(repo, 'update-ref', 'refs/remotes/origin/main', base)
        git(repo, 'switch', '-qc', branch, base)
        hooks = repo / '.git/v2-hooks'
        hooks.mkdir()
        for f in source_hooks.iterdir():
            target = hooks / f.name
            target.write_bytes(f.read_bytes().replace(b'\r\n', b'\n'))
            target.chmod(0o755)
        git(repo, 'config', '--local', 'core.hooksPath', str(hooks))
        (repo / 'test.txt').write_bytes(b'ghp_' + b'x' * 40 + b'\n')
        git(repo, 'add', '--', 'test.txt')
        blocked = subprocess.run(['git', 'commit', '-qm', subject], cwd=repo, env=env, capture_output=True)
        if blocked.returncode != 1 or b'Potential secret' not in blocked.stderr:
            raise RuntimeError('Expected pre-commit secret rejection')
        (repo / 'test.txt').write_bytes(b'fixture data\n')
        git(repo, 'add', '--', 'test.txt')
        wrong = subprocess.run(['git', 'commit', '-qm', 'Wrong commit subject'], cwd=repo, env=env, capture_output=True)
        if wrong.returncode != 1 or b'Conventional Commit' not in wrong.stderr:
            raise RuntimeError(f'Expected commit-msg rejection, got exit {wrong.returncode}: {wrong.stderr.decode(errors="replace")}')
        git(repo, 'commit', '-qm', subject, env=env)
        head = git_text(repo, 'rev-parse', 'HEAD')
        for destination, accepts in ((branch, True), ('main', False)):
            data = f'refs/heads/{branch} {head} refs/heads/{destination} ' + '0'*40 + '\n'
            result = subprocess.run([shell, hooks.joinpath('pre-push').as_posix(), 'origin',
                                     f'https://github.com/{REPOSITORY}.git'], cwd=repo, input=data.encode(), capture_output=True)
            if (result.returncode == 0) != accepts:
                raise RuntimeError('Unexpected pre-push hook result in the network-free simulation')
    print('Actual hooks PASS: secret rejected, invalid subject rejected, topic commit and push accepted, main push rejected')


if __name__ == '__main__':
    main()
