# SPDX-License-Identifier: AGPL-3.0-or-later
"""AI-generated educational example: isolated, offline Git synchronization tests."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parent


class SyncWorktreesTest(unittest.TestCase):
    """Exercise real Git refs, files and remotes without touching agent checkouts."""

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="kitchensink-sync-")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.env = dict(os.environ, GIT_CONFIG_GLOBAL=os.devnull,
                        GIT_CONFIG_NOSYSTEM="1", GIT_TERMINAL_PROMPT="0",
                        GIT_AUTHOR_NAME="Fixture", GIT_AUTHOR_EMAIL="fixture@example.invalid",
                        GIT_COMMITTER_NAME="Fixture", GIT_COMMITTER_EMAIL="fixture@example.invalid")
        # Do not inherit a caller's index, worktree or repository redirection.
        for key in ("GIT_DIR", "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_COMMON_DIR"):
            self.env.pop(key, None)
        self.remote = self.root / "origin.git"
        self.seed = self.root / "seed"
        self.git(self.root, "init", "--bare", "--initial-branch=master", str(self.remote))
        self.git(self.root, "init", "--initial-branch=master", str(self.seed))
        self.initial = self.commit(self.seed, "baseline.txt", "baseline\n")
        self.git(self.seed, "remote", "add", "origin", str(self.remote))
        self.git(self.seed, "push", "origin", "master")

    def git(self, cwd, *args):
        """Run Git with isolated configuration and report actionable failures."""
        result = subprocess.run(["git", "-C", str(cwd), *args], env=self.env,
                                text=True, capture_output=True)
        if result.returncode:
            self.fail(f"git {args}: {result.stdout}\n{result.stderr}")
        return result.stdout.strip()

    def commit(self, repo, name, content):
        """Create a fixture commit and return its identity."""
        (repo / name).write_text(content)
        self.git(repo, "add", name)
        self.git(repo, "commit", "-m", name)
        return self.git(repo, "rev-parse", "HEAD")

    def clone(self, name="clone", branch="feature/core"):
        """Create an independent Docker-style checkout with a parking branch."""
        repo = self.root / name
        self.git(self.root, "clone", str(self.remote), str(repo))
        self.git(repo, "switch", "-c", branch)
        return repo

    def advance(self):
        """Publish an integrated revision to the fixture remote only."""
        tip = self.commit(self.seed, "integrated.txt", "integrated\n")
        self.git(self.seed, "push", "origin", "master")
        return tip

    def sync(self, repo, *args, script="sync-worktrees.sh", code=0):
        """Invoke the real script and check its public exit status."""
        result = subprocess.run([str(SCRIPTS / script), *map(str, args)], cwd=repo,
                                env=self.env, text=True, capture_output=True)
        self.assertEqual(code, result.returncode, result.stdout + result.stderr)
        return result.stdout + result.stderr

    def assert_head(self, repo, expected):
        """Check no unintended commit or branch change was hidden by output."""
        self.assertEqual(expected, self.git(repo, "rev-parse", "HEAD"))

    def test_linked_discovery_uses_origin_not_unique_local_master(self):
        repo = self.clone()
        self.git(repo, "switch", "master")
        local_master = self.commit(repo, "local-only.txt", "not integrated\n")
        linked = self.root / 'QA space'
        self.git(repo, "worktree", "add", "-b", "feature/qa", str(linked), self.initial)
        integrated = self.advance()
        out = self.sync(repo)
        self.assertIn("UPDATED", out)
        self.assert_head(linked, integrated)
        self.assert_head(repo, local_master)
        self.assertEqual("feature/qa", self.git(linked, "branch", "--show-current"))
        self.assertEqual("", self.git(linked, "status", "--porcelain"))
        self.assertEqual("", self.git(repo, "rev-list", "--min-parents=2", "--all"))
        self.assertEqual(integrated, self.git(self.remote, "rev-parse", "master"))
        self.assertEqual("refs/heads/master", self.git(self.remote, "for-each-ref", "--format=%(refname)"))

    def test_exceptional_path_is_handled_safely_on_old_and_new_git(self):
        repo = self.clone()
        linked = self.root / 'QA "quote"\nline'
        self.git(repo, "worktree", "add", "-b", "feature/qa", str(linked), self.initial)
        integrated = self.advance()
        out = self.sync(repo)
        if "path requires explicit" in out:
            self.assert_head(linked, self.initial)
            self.sync(repo, linked)
        self.assert_head(linked, integrated)

    def test_independent_clones_with_explicit_paths(self):
        first = self.clone("docker-one", "feature/finance")
        second = self.clone("docker-two", "feature/integration")
        integrated = self.advance()
        self.sync(self.seed, first, second)
        for repo in (first, second):
            self.assert_head(repo, integrated)
            self.assertEqual(self.initial, self.git(repo, "rev-parse", "master"))

    def test_current_does_not_visit_other_registered_worktrees(self):
        repo = self.clone()
        other = self.root / "other"
        self.git(repo, "worktree", "add", "-b", "feature/ui", str(other), self.initial)
        integrated = self.advance()
        self.sync(repo, "--current")
        self.assert_head(repo, integrated)
        self.assert_head(other, self.initial)

    def test_integrated_script_bootstraps_a_home_with_legacy_script(self):
        scripts = self.seed / "scripts"
        scripts.mkdir()
        self.commit(self.seed, "scripts/sync-worktrees.sh", "echo unsafe > unsafe-marker\n")
        self.git(self.seed, "push", "origin", "master")
        repo = self.clone(branch="feature/ui")
        local_master = self.git(repo, "rev-parse", "master")
        integrated = self.commit(self.seed, "scripts/sync-worktrees.sh",
                                 (SCRIPTS / "sync-worktrees.sh").read_text())
        self.git(self.seed, "push", "origin", "master")
        self.git(repo, "fetch", "origin", "refs/heads/master:refs/remotes/origin/master")
        exported = self.root / "verified-sync.sh"
        exported.write_text(self.git(repo, "show", "origin/master:scripts/sync-worktrees.sh"))
        result = subprocess.run(["bash", str(exported), "--current"], cwd=repo,
                                env=self.env, text=True, capture_output=True)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assert_head(repo, integrated)
        self.assertEqual(local_master, self.git(repo, "rev-parse", "master"))
        self.assertFalse((repo / "unsafe-marker").exists())
        self.assertEqual("", self.git(repo, "status", "--porcelain"))
        self.assertEqual("", self.git(repo, "rev-list", "--min-parents=2", "--all"))

    def test_dirty_tracked_staged_and_untracked_are_preserved(self):
        repos = [self.clone(kind, f"feature/{role}") for kind, role in
                 [("unstaged", "core"), ("staged", "ui"), ("untracked", "qa")]]
        self.advance()
        for kind, repo in zip(("unstaged", "staged", "untracked"), repos):
            with self.subTest(kind=kind):
                file = "new.txt" if kind == "untracked" else "baseline.txt"
                (repo / file).write_text("unpublished work\n")
                if kind == "staged":
                    self.git(repo, "add", file)
                status = self.git(repo, "status", "--porcelain")
                out = self.sync(repo, "--current")
                self.assertIn("dirty worktree", out)
                self.assert_head(repo, self.initial)
                self.assertEqual(status, self.git(repo, "status", "--porcelain"))
                self.assertEqual("unpublished work\n", (repo / file).read_text())
                self.assertEqual(self.initial, self.git(repo, "rev-parse", "origin/master"))

    def test_divergent_home_preserves_unique_commit(self):
        repo = self.clone()
        unique = self.commit(repo, "agent.txt", "unique\n")
        self.advance()
        self.assertIn("divergent", self.sync(repo, "--current"))
        self.assert_head(repo, unique)
        self.assertEqual("", self.git(repo, "status", "--porcelain"))
        self.assertEqual("", self.git(repo, "rev-list", "--min-parents=2", "--all"))

    def test_ahead_home_preserves_unpublished_commit(self):
        repo = self.clone()
        unique = self.commit(repo, "agent.txt", "unique\n")
        self.assertIn("ahead", self.sync(repo, "--current"))
        self.assert_head(repo, unique)
        self.assertEqual(self.initial, self.git(self.remote, "rev-parse", "master"))

    def test_retired_qa_home_is_preserved_instead_of_synchronized(self):
        repo = self.clone(branch="feature/junie-qa")
        self.advance()
        self.assertIn("not an implementation home", self.sync(repo, "--current"))
        self.assert_head(repo, self.initial)
        self.assertEqual(self.initial, self.git(repo, "rev-parse", "origin/master"))

    def test_all_issue_branches_skipped_even_if_clean_and_fast_forwardable(self):
        repo = self.clone(branch="issue/123-incomplete")
        self.advance()
        self.assertIn("active issue branch", self.sync(repo, "--current"))
        self.assert_head(repo, self.initial)
        self.assertEqual(self.initial, self.git(repo, "rev-parse", "origin/master"))
        self.assertEqual("issue/123-incomplete", self.git(repo, "branch", "--show-current"))

    def test_planning_clean_divergent_and_dirty_work_are_untouched(self):
        repo = self.clone(branch="feature/planning")
        self.advance()
        self.assertIn("independent planning", self.sync(repo, "--current"))
        self.assert_head(repo, self.initial)
        unique = self.commit(repo, "plan.md", "unpublished planning\n")
        (repo / "draft.md").write_text("unfinished\n")
        self.assertIn("independent planning", self.sync(repo, "--current"))
        self.assert_head(repo, unique)
        self.assertEqual("unfinished\n", (repo / "draft.md").read_text())
        self.assertEqual(self.initial, self.git(repo, "rev-parse", "origin/master"))

    def test_architect_home_advances_but_working_branch_is_untouched(self):
        home = self.clone("home", "feature/architect")
        working = self.clone("working", "architecture/new-requirement")
        integrated = self.advance()
        self.assertIn("UPDATED", self.sync(home, "--current"))
        self.assert_head(home, integrated)
        self.assertIn("SKIP", self.sync(working, "--current"))
        self.assert_head(working, self.initial)

    def test_detached_and_unknown_branches_are_skipped(self):
        for branch in ("feature/custom", "master", "detached"):
            with self.subTest(branch=branch):
                repo = self.clone(branch.replace("/", "-"))
                if branch == "detached":
                    self.git(repo, "switch", "--detach")
                elif branch == "master":
                    self.git(repo, "switch", "master")
                else:
                    self.git(repo, "switch", "-c", branch)
                self.assertIn("not an implementation home", self.sync(repo, "--current"))
                self.assert_head(repo, self.initial)

    def test_git_operation_skipped_even_with_clean_status(self):
        repo = self.clone()
        git_dir = Path(self.git(repo, "rev-parse", "--absolute-git-dir"))
        (git_dir / "rebase-merge").mkdir()
        self.advance()
        self.assertIn("operation in progress", self.sync(repo, "--current"))
        self.assert_head(repo, self.initial)
        self.assertTrue((git_dir / "rebase-merge").is_dir())

    def test_failed_fetch_reports_error_and_continues_other_paths(self):
        bad = self.clone("bad")
        good = self.clone("good", "feature/logistics")
        self.git(bad, "remote", "set-url", "origin", str(self.root / "missing.git"))
        integrated = self.advance()
        out = self.sync(self.seed, bad, good, code=1)
        self.assertIn("could not fetch", out)
        self.assert_head(bad, self.initial)
        self.assert_head(good, integrated)

    def test_invalid_path_reports_error_and_continues(self):
        good = self.clone()
        integrated = self.advance()
        out = self.sync(self.seed, self.root / "missing", good, code=1)
        self.assertIn("Not a working checkout", out)
        self.assert_head(good, integrated)

    def test_compatibility_entry_point_delegates_current_and_is_idempotent(self):
        repo = self.clone()
        integrated = self.advance()
        self.assertIn("UPDATED", self.sync(repo, "--current", script="fast-forward.sh"))
        self.assertIn("UNCHANGED", self.sync(repo, "--current", script="fast-forward.sh"))
        self.assert_head(repo, integrated)
        self.assertEqual("", self.git(repo, "rev-list", "--min-parents=2", "--all"))

    def test_help_and_invalid_options_do_not_change_refs(self):
        repo = self.clone()
        refs = self.git(repo, "show-ref")
        self.assertIn("Usage:", self.sync(repo, "--help"))
        self.sync(repo, "--unknown", code=1)
        self.sync(repo, "--current", repo, code=1)
        self.assertEqual(refs, self.git(repo, "show-ref"))


if __name__ == "__main__":
    unittest.main()
