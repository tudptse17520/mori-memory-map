"""Test the V2 approval gate with real disposable Git objects."""

import copy
import json
import os
from pathlib import Path
import tempfile
import unittest

from mori_gate import (REPOSITORY, Rejected, check_changes, git, git_text, load_plan,
                       path_name, protected_plan, verify_chain, verify_github_pr, verify_required_tests)


class GateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory(prefix='mori-v2-gates-')
        cls.repo = Path(cls.temp.name)
        git(cls.repo, 'init', '--quiet', '-b', 'main')
        git(cls.repo, 'config', '--local', 'core.autocrlf', 'false')
        git(cls.repo, 'config', '--local', 'core.hooksPath', str(cls.repo / '.git/no-hooks'))
        cls.identity = dict(os.environ, GIT_AUTHOR_NAME='Mori V2 test', GIT_COMMITTER_NAME='Mori V2 test',
                            GIT_AUTHOR_EMAIL='test@localhost.invalid', GIT_COMMITTER_EMAIL='test@localhost.invalid')
        cls.commit('repo.txt', b'original\n', 'chore(repo): initialize test source')
        cls.import_tip = cls.commit('repo.txt', b'imported\n', 'chore(repo): import tested source')
        cls.dep = cls.commit('dependency.txt', b'approved dependency\n', 'test(repo): establish dependency')
        cls.branch = 'test/mobile-camera-memory-regressions'
        git(cls.repo, 'switch', '-qc', cls.branch)
        cls.first = cls.commit('a.txt', b'one\n', 'test(mori): add the first assertion')
        cls.second = cls.commit('b.txt', b'two\n', 'test(mori): add the second assertion')
        changes = [[{'operation': 'A', 'path': name, 'blob': git_text(cls.repo, 'rev-parse', 'HEAD:' + name)}]
                   for name in ('a.txt', 'b.txt')]
        cls.plan = {'schema_version': 3, 'kind': 'member-approved', 'repository': REPOSITORY,
                    'owner': 'test-owner', 'reviewers': ['test-reviewer'],
                    'acceptance_criteria': ['all selected jobs pass'],
                    'required_tests': [{'workflow': 'web-verification.yml', 'job': 'admin'}],
                    'branch': cls.branch, 'base_sha': cls.dep, 'import_tip': cls.import_tip, 'dependency_tips': [cls.dep],
                    'commits': [{'subject': git_text(cls.repo, 'show', '-s', '--format=%s', head), 'changes': edits}
                                for head, edits in zip((cls.first, cls.second), changes)]}
        git(cls.repo, 'switch', '-q', 'main')
        cls.approval_path = f'.github/mori-approvals/{cls.branch}.json'
        cls.protected = cls.commit(cls.approval_path, json.dumps(cls.plan).encode(), 'chore(repo): record protected approval')

    @classmethod
    def tearDownClass(cls):
        cls.temp.cleanup()

    @classmethod
    def commit(cls, path, contents, subject):
        target = cls.repo / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(contents)
        git(cls.repo, 'add', '--', path)
        git(cls.repo, 'commit', '-qm', subject, env=cls.identity)
        return git_text(cls.repo, 'rev-parse', 'HEAD')

    def test_approved_two_commits_and_dependency(self):
        plan = protected_plan(self.repo, self.protected, self.branch)
        self.assertEqual(2, verify_chain(self.repo, plan, self.second, complete=True))

    def test_valid_resume_with_one_completed_commit(self):
        self.assertEqual(1, verify_chain(self.repo, self.plan, self.first, complete=False))
        with self.assertRaises(Rejected):
            verify_chain(self.repo, self.plan, self.first, complete=True)

    def test_github_event_binds_repo_owner_actor_and_protected_checkout(self):
        protected = git_text(self.repo, 'rev-parse', 'HEAD')
        event = {'repository': {'full_name': REPOSITORY}, 'pull_request': {
            'user': {'login': 'test-owner'},
            'base': {'repo': {'full_name': REPOSITORY}, 'ref': 'main', 'sha': protected},
            'head': {'repo': {'full_name': REPOSITORY}, 'ref': self.branch, 'sha': self.second}}}
        verify_github_pr(self.repo, event, self.plan, protected, self.second, 'test-reviewer')
        with self.assertRaises(Rejected):
            verify_github_pr(self.repo, event, self.plan, protected, self.second, 'other-user')
        for group, fields in [('user', {'login': 'other-user'}), ('base', {'sha': self.dep}),
                              ('head', {'repo': {'full_name': 'outside/mori'}})]:
            with self.subTest(group=group), self.assertRaises(Rejected):
                altered = copy.deepcopy(event)
                altered['pull_request'][group].update(fields)
                verify_github_pr(self.repo, altered, self.plan, protected, self.second, 'test-owner')

    def test_required_evidence_binds_success_to_exact_head_and_attempt(self):
        run = {'id': 123, 'run_attempt': 2, 'head_sha': self.second, 'event': 'pull_request',
               'repository': {'full_name': REPOSITORY}, 'head_repository': {'full_name': REPOSITORY},
               'path': '.github/workflows/web-verification.yml@refs/pull/7/merge',
               'pull_requests': [{'number': 7, 'head': {'sha': self.second}}],
               'status': 'completed', 'conclusion': 'success'}
        job = {'name': 'admin', 'run_id': 123, 'head_sha': self.second,
               'status': 'completed', 'conclusion': 'success'}
        evidence = {'run': run, 'attempt': 2, 'jobs': [job]}
        verify_required_tests(self.plan, 7, self.second, {'web-verification.yml': evidence})
        with self.assertRaises(Rejected):
            verify_required_tests(self.plan, 7, self.second, {'web-verification.yml': {**evidence, 'attempt': 1}})
        for altered in ({'head_sha': self.first}, {'conclusion': 'cancelled'}):
            with self.subTest(altered=altered), self.assertRaises(Rejected):
                verify_required_tests(self.plan, 7, self.second,
                                      {'web-verification.yml': {**evidence, 'jobs': [{**job, **altered}]}})

    def test_moving_main_preserves_explicit_approved_base(self):
        advanced = self.commit('later.txt', b'main moved\n', 'docs(repo): add later notes')
        plan = protected_plan(self.repo, advanced, self.branch)
        self.assertEqual(self.dep, plan['base_sha'])
        self.assertEqual(2, verify_chain(self.repo, plan, self.second, complete=True))

    def test_wrong_base_rejected(self):
        plan = copy.deepcopy(self.plan)
        plan['base_sha'] = self.first
        with self.assertRaises(Rejected):
            verify_chain(self.repo, plan, self.second, complete=True)

    def test_unmerged_dependency_rejected(self):
        path = self.approval_path
        plan = copy.deepcopy(self.plan)
        plan['dependency_tips'] = [self.first]
        bad = self.commit(path, json.dumps(plan).encode(), 'chore(repo): simulate an unavailable dependency')
        with self.assertRaises(Rejected):
            protected_plan(self.repo, bad, self.branch)

    def test_main_and_unknown_branch_are_rejected(self):
        for branch in ('main', 'test/wrong-branch'):
            with self.subTest(branch=branch), self.assertRaises(Rejected):
                protected_plan(self.repo, self.protected, branch)

    def test_malformed_or_untrusted_manifest_fails(self):
        raw = json.dumps({**self.plan, 'kind': 'simulation'}).encode()
        with self.assertRaises(Rejected):
            load_plan(raw, 'member-approved')

    def test_vuln_paths_and_control_overrides_rejected(self):
        for path in ('../escape', 'C:/outside', 'app/google-services.json', 'scripts/validation/mori_gate.py', '.github/workflows/override.yml'):
            with self.subTest(path=path), self.assertRaises(Rejected):
                p = copy.deepcopy(self.plan)
                p['commits'][0]['changes'][0]['path'] = path
                load_plan(json.dumps(p).encode(), 'member-approved')

    def test_message_and_scope_changes_fail(self):
        for key, value in (('subject', 'test(mori): use a different approved subject'), ('changes', [{'path':'wrong.txt','operation':'A'}])):
            with self.subTest(key=key), self.assertRaises(Rejected):
                p = copy.deepcopy(self.plan)
                p['commits'][0][key] = value
                verify_chain(self.repo, p, self.second, complete=True)

    def test_wrong_blob_rejected(self):
        p = copy.deepcopy(self.plan)
        p['commits'][0]['changes'][0]['blob'] = '0' * 40
        with self.assertRaises(Rejected):
            verify_chain(self.repo, p, self.second, complete=True)

    def test_staged_whitespace_is_rejected(self):
        with tempfile.TemporaryDirectory(prefix='mori-test-whitespace-') as temp:
            repo = Path(temp)
            name = 'whitespace.txt'
            git(repo, 'init', '--quiet')
            (repo / name).write_bytes(b'bad\n\n')
            git(repo, 'add', '--', name)
            with self.assertRaises(Rejected):
                check_changes(repo, {'changes': [{'path': name, 'operation': 'A'}]})

    def test_synthetic_secret_rejected(self):
        with tempfile.TemporaryDirectory(prefix='mori-test-secret-') as temp:
            repo = Path(temp)
            git(repo, 'init', '--quiet')
            (repo / 'demo.txt').write_bytes(b'gh' + b'p_' + b's' * 36 + b'\n')
            git(repo, 'add', '--', 'demo.txt')
            with self.assertRaisesRegex(Rejected, 'secret pattern'):
                check_changes(repo, {'changes':[{'path':'demo.txt','operation':'A'}]})


if __name__ == '__main__':
    unittest.main(verbosity=2)
