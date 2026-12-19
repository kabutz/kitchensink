#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""AI-generated role/dispatch tests: isolated Git and fake GitHub, no credentials."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parent
ROLES = ('core', 'ui', 'qa', 'finance', 'logistics', 'manufacturing', 'operations', 'integration')
FAKE_GH = r'''#!/usr/bin/env python3
import json, os, sys
from pathlib import Path
from urllib.parse import urlparse
args = sys.argv[1:]
p = Path(os.environ['KS_TEST_STATE'])
s = json.loads(p.read_text())
with open(os.environ['KS_TEST_CALLS'], 'a') as f: f.write(json.dumps(args)+'\n')
if args[:2] == ['repo','view']:
 print('kabutz/kitchensink'); sys.exit()
if args[:2] == ['issue','list']:
 print(json.dumps(s['issues'])); sys.exit()
if args[:2] == ['issue','comment']:
 s['comments'] += 1; p.write_text(json.dumps(s)); print('comment recorded'); sys.exit()
if not args or args[0] != 'api': raise SystemExit('unexpected command '+str(args))
path = next((x for x in args if x.startswith('repos/')), '')
path = urlparse(path).path
method = args[args.index('--method')+1] if '--method' in args else 'GET'
if method == 'POST' and path.endswith('/issues/701/comments'):
 s['comments'] += 1; p.write_text(json.dumps(s)); print(json.dumps({'id': 1})); sys.exit()
if method == 'PATCH' and path.endswith('/issues/701'):
 payload = json.load(sys.stdin)
 s['issues'][0]['labels'] = [{'name':x} for x in payload['labels']]
 s['writes'] += 1; p.write_text(json.dumps(s)); print(json.dumps(s['issues'][0])); sys.exit()
if method != 'GET': raise SystemExit('unexpected write '+str(args))
if path == 'repos/kabutz/kitchensink': result = {'full_name':'kabutz/kitchensink'}
elif path.endswith('/labels'): result = [[{'name':x} for x in s['ownership_labels']]]
elif path.endswith('/issues'):
 roles = [x.split('agent:',1)[1] for x in args if x.startswith('labels=agent:')]
 if roles:
  role = roles[0]
  result = [[i for i in s['issues'] if {'name':'agent:'+role} in i['labels']]]
 else: result = [s['issues']]
elif path.endswith('/sub_issues') or path.endswith('/dependencies/blocked_by'): result = [[]]
elif path.endswith('/issues/701'): result = s['issues'][0]
else: raise SystemExit('unexpected read '+str(args))
print(json.dumps(result))
'''


class AgentRoleTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.repo = self.root / 'kitchensink'
        self.repo.mkdir()
        self.bin = self.root / 'bin'
        self.bin.mkdir()
        self.state = self.root / 'state.json'
        self.calls = self.root / 'calls.jsonl'
        self.env = dict(os.environ, PATH=str(self.bin)+os.pathsep+os.environ['PATH'],
                        KS_TEST_STATE=str(self.state), KS_TEST_CALLS=str(self.calls))
        (self.bin / 'gh').write_text(FAKE_GH)
        (self.bin / 'gh').chmod(0o755)
        (self.bin / 'column').write_text('#!/bin/sh\ncat\n')
        (self.bin / 'column').chmod(0o755)
        self.save(dict(ownership_labels=['agent:qa'], writes=0, comments=0, issues=[dict(
            number=701, title='QA independent regression', html_url='https://example.invalid/701',
            state='open', locked=False, assignees=[], labels=[{'name':x} for x in
                ('agent:qa', 'status:ready', 'type:test', 'priority:p0')])]))
        self.git('init', '-b', 'master')
        for p in ['AGENTS.md', *('specs/agents/'+f.name for f in (SCRIPTS.parent/'specs/agents').glob('*.md'))]:
            target = self.repo / p
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(SCRIPTS.parent / p, target)
        (self.repo / 'scripts').mkdir()
        for script in ('assign-issue.sh', 'launch-junie-agents.sh', 'look-for-issues.sh'):
            shutil.copy2(SCRIPTS / script, self.repo / 'scripts' / script)
        self.git('add', '.')
        self.git('-c', 'user.name=Role Test', '-c', 'user.email=test@example.invalid',
                 '-c', 'commit.gpgsign=false', 'commit', '-m', 'fixture')

    def git(self, *args):
        result = subprocess.run(['git', *args], cwd=self.repo, env=self.env,
                                text=True, capture_output=True)
        self.assertEqual(0, result.returncode, result.stderr)
        return result.stdout.strip()

    def save(self, data):
        self.state.write_text(json.dumps(data))

    def load(self):
        return json.loads(self.state.read_text())

    def run_script(self, script, *args, code=0):
        result = subprocess.run(['bash', str(self.repo / 'scripts' / script), *args],
                                cwd=self.repo, env=self.env, text=True, capture_output=True)
        self.assertEqual(code, result.returncode, result.stdout+result.stderr)
        return result.stdout+result.stderr

    def test_qa_dry_run_uses_one_queue_and_correct_spec_without_writes(self):
        refs = self.git('show-ref')
        out = self.run_script('assign-issue.sh', 'qa', '--next', '--dry-run')
        self.assertIn('specs/agents/03-qa.md', out)
        self.assertIn('home feature/qa', out)
        self.assertIn('DRY RUN', out)
        calls = [json.loads(x) for x in self.calls.read_text().splitlines()]
        self.assertTrue(any('labels=agent:qa' in c for c in calls))
        self.assertFalse(any('labels=agent:junie-qa' in c for c in calls))
        self.assertEqual((0, 0), (self.load()['writes'], self.load()['comments']))
        self.assertEqual(refs, self.git('show-ref'))
        self.assertFalse((self.repo / '.git/kitchensink-issue-dispatch.lock').exists())

    def test_old_and_invalid_role_rejected_before_github_or_lock(self):
        for role, message in [('junie-qa', 'renamed to qa'), ('unknown', 'Unknown role'),
                              ('architect', 'Unknown role')]:
            with self.subTest(role=role):
                out = self.run_script('assign-issue.sh', role, '--next', '--dry-run', code=1)
                self.assertIn(message, out)
                self.assertFalse(self.calls.exists())
                self.assertFalse((self.repo / '.git/kitchensink-issue-dispatch.lock').exists())

    def test_old_label_blocks_new_qa_queue_without_mutation(self):
        data = self.load(); data['ownership_labels'].append('agent:junie-qa'); self.save(data)
        out = self.run_script('assign-issue.sh', 'qa', '--next', '--dry-run', code=1)
        self.assertIn('cutover required', out)
        self.assertEqual(0, self.load()['writes'])
        self.assertFalse(any('labels=agent:qa' in json.loads(x) for x in self.calls.read_text().splitlines()))

    def test_second_claim_recovers_active_issue_instead_of_duplicate(self):
        self.run_script('assign-issue.sh', 'qa', '701')
        out = self.run_script('assign-issue.sh', 'qa', '--next', code=4)
        self.assertIn('Recover the existing', out)
        self.assertEqual((1, 1), (self.load()['writes'], self.load()['comments']))

    def test_existing_shared_dispatch_lock_is_preserved(self):
        lock = self.repo / '.git/kitchensink-issue-dispatch.lock'
        lock.mkdir()
        self.assertIn('lock unavailable', self.run_script('assign-issue.sh', 'qa', '--next', code=1))
        self.assertTrue(lock.is_dir())
        self.assertEqual(0, self.load()['writes'])

    def test_queue_report_has_exactly_eight_roles_and_one_qa_row(self):
        out = self.run_script('look-for-issues.sh')
        rows = [line.split() for line in out.splitlines()]
        self.assertEqual(list(ROLES), [r[0] for r in sorted(rows[1:], key=lambda x: ROLES.index(x[0]))])
        self.assertEqual(['qa', '1', '0', '0', '0', '1'], next(r for r in rows if r[0]=='qa'))
        self.assertNotIn('junie-qa', out)

    def test_launcher_qa_dry_run_targets_canonical_linked_worktree(self):
        target = self.root / 'kitchensink-qa'
        self.git('worktree', 'add', '-b', 'feature/qa', str(target), 'HEAD')
        refs = self.git('show-ref')
        out = self.run_script('launch-junie-agents.sh', '--dry-run', 'qa')
        self.assertIn(str(target), out)
        self.assertIn('no windows opened', out)
        self.assertFalse(self.calls.exists())
        self.assertEqual(refs, self.git('show-ref'))
        self.assertFalse((self.repo / '.git/kitchensink-junie-qa.lock').exists())

    def test_launcher_dry_run_from_migrated_qa_checkout_does_not_update_master(self):
        target = self.root / 'kitchensink-qa'
        self.git('worktree', 'add', '-b', 'feature/qa', str(target), 'HEAD')
        refs = self.git('show-ref')
        result = subprocess.run(['bash', str(target/'scripts/launch-junie-agents.sh'), '--dry-run', 'qa'],
                                cwd=target, env=self.env, text=True, capture_output=True)
        self.assertEqual(0, result.returncode, result.stdout+result.stderr)
        self.assertIn(str(target), result.stdout)
        self.assertIn('no windows opened', result.stdout)
        self.assertEqual(refs, self.git('show-ref'))
        self.assertFalse(self.calls.exists())

    def test_launcher_default_targets_exactly_eight_existing_roles_without_mutation(self):
        for role in ROLES:
            self.git('worktree', 'add', '-b', 'feature/'+role,
                     str(self.root / ('kitchensink-'+role)), 'HEAD')
        refs = self.git('show-ref')
        out = self.run_script('launch-junie-agents.sh', '--dry-run')
        observed = [line.split()[0] for line in out.splitlines() if 'kitchensink-' in line]
        self.assertEqual(list(ROLES), observed)
        self.assertNotIn('kitchensink-junie-qa', out)
        self.assertEqual(refs, self.git('show-ref'))
        self.assertFalse(self.calls.exists())

    def test_launcher_rejects_old_invalid_and_duplicate_roles_before_launch(self):
        for args, message in [(('junie-qa',), 'renamed to qa'), (('unknown',), 'Unknown'),
                              (('qa', 'qa'), 'Duplicate role')]:
            with self.subTest(args=args):
                self.assertIn(message, self.run_script('launch-junie-agents.sh', '--dry-run', *args, code=1))
                self.assertFalse(self.calls.exists())


if __name__ == '__main__':
    unittest.main()
