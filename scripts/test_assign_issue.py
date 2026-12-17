# SPDX-License-Identifier: AGPL-3.0-or-later
"""AI-generated educational example: isolated issue-dispatcher tests."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parent
DISPATCHER = SCRIPTS / "assign-issue.sh"


class AssignIssueTest(unittest.TestCase):
    """Exercise review resumption without GitHub or other agent worktrees."""

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="kitchensink-dispatch-")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.env = dict(os.environ, GIT_CONFIG_GLOBAL=os.devnull,
                        GIT_CONFIG_NOSYSTEM="1", GIT_TERMINAL_PROMPT="0",
                        GIT_AUTHOR_NAME="Fixture", GIT_AUTHOR_EMAIL="fixture@example.invalid",
                        GIT_COMMITTER_NAME="Fixture", GIT_COMMITTER_EMAIL="fixture@example.invalid")
        for key in ("GIT_DIR", "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_COMMON_DIR"):
            self.env.pop(key, None)

        self.repo = self.root / "repo"
        self.remote = self.root / "origin.git"
        self.git(self.root, "init", "--bare", "--initial-branch=master", str(self.remote))
        self.git(self.root, "init", "--initial-branch=feature/core", str(self.repo))
        self.commit(self.repo)
        self.git(self.repo, "remote", "add", "origin", str(self.remote))
        self.git(self.repo, "branch", "issue/123-review-fix")
        self.git(self.repo, "push", "origin", "issue/123-review-fix")

        self.bin = self.root / "bin"
        self.bin.mkdir()
        self.state_file = self.root / "fixture.json"
        self.calls_file = self.root / "calls.jsonl"
        self.write_gh_stub()
        self.env.update({
            "PATH": f"{self.bin}{os.pathsep}{os.environ['PATH']}",
            "DISPATCH_FIXTURE": str(self.state_file),
            "DISPATCH_CALLS": str(self.calls_file),
        })
        self.set_fixture()

    def git(self, cwd, *args, check=True):
        result = subprocess.run(["git", "-C", str(cwd), *args], env=self.env,
                                text=True, capture_output=True)
        if check and result.returncode:
            self.fail(f"git {args}: {result.stdout}\n{result.stderr}")
        return result

    def commit(self, repo):
        (repo / "baseline.txt").write_text("baseline\n")
        self.git(repo, "add", "baseline.txt")
        self.git(repo, "commit", "-m", "baseline")

    def set_fixture(self, *, status="status:review", blocked=None, extra_issues=None):
        issue = {
            "number": 123,
            "title": "[KS-TEST] Resume review correction",
            "state": "open",
            "state_reason": None,
            "locked": False,
            "pull_request": None,
            "html_url": "https://github.com/kabutz/kitchensink/issues/123",
            "assignees": [],
            "labels": [
                {"name": "agent:core"},
                {"name": status},
                {"name": "type:implementation"},
                {"name": "priority:p1"},
            ],
        }
        state = {
            "issue": issue,
            "issues": [issue, *(extra_issues or [])],
            "children": [],
            "blocked": blocked or [],
        }
        self.state_file.write_text(json.dumps(state))
        self.calls_file.write_text("")

    def write_gh_stub(self):
        stub = self.bin / "gh"
        stub.write_text("""#!/usr/bin/env python3
import json
import os
import sys
from urllib.parse import urlparse

args = sys.argv[1:]
if args[:2] == ["repo", "view"]:
    print("kabutz/kitchensink")
    raise SystemExit(0)
if not args or args[0] != "api":
    print("unexpected gh command: " + " ".join(args), file=sys.stderr)
    raise SystemExit(2)
method = "GET"
for option in ("-X", "--method"):
    if option in args:
        method = args[args.index(option) + 1]
        break
path = next((arg for arg in args if arg.startswith("repos/")), "")
path = urlparse(path).path
with open(os.environ["DISPATCH_FIXTURE"], encoding="utf-8") as source:
    state = json.load(source)
with open(os.environ["DISPATCH_CALLS"], "a", encoding="utf-8") as calls:
    calls.write(json.dumps({"method": method, "path": path}) + "\\n")
prefix = "repos/kabutz/kitchensink/issues"
if path == prefix:
    print(json.dumps([state["issues"]]))
elif path == prefix + "/123/sub_issues":
    print(json.dumps([state["children"]]))
elif path == prefix + "/123/dependencies/blocked_by":
    print(json.dumps([state["blocked"]]))
elif path == prefix + "/123/comments" and method == "POST":
    print(json.dumps({"id": 456}))
elif path == prefix + "/123" and method == "PATCH":
    payload = json.loads(sys.stdin.read())
    state["issue"]["labels"] = [{"name": label} for label in payload["labels"]]
    with open(os.environ["DISPATCH_FIXTURE"], "w", encoding="utf-8") as target:
        json.dump(state, target)
    print(json.dumps(state["issue"]))
elif path == prefix + "/123":
    print(json.dumps(state["issue"]))
else:
    print("unexpected GitHub API path: " + path, file=sys.stderr)
    raise SystemExit(2)
""")
        stub.chmod(0o755)

    def dispatch(self, *args, code=0):
        result = subprocess.run([str(DISPATCHER), "core", "123", *args], cwd=self.repo,
                                env=self.env, text=True, capture_output=True)
        self.assertEqual(code, result.returncode, result.stdout + result.stderr)
        return result.stdout + result.stderr

    def state(self):
        return json.loads(self.state_file.read_text())

    def calls(self):
        return [json.loads(line) for line in self.calls_file.read_text().splitlines()]

    def test_resume_dry_run_preserves_review_and_existing_branch(self):
        before = self.git(self.repo, "for-each-ref", "--format=%(refname:short)", "refs/heads/issue/123-*").stdout
        output = self.dispatch("--resume", "--dry-run")

        self.assertIn("Resuming review correction on existing branch: issue/123-review-fix", output)
        self.assertIn("Do not create another issue or branch", output)
        self.assertIn("DRY RUN: no GitHub changes made", output)
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))
        self.assertEqual(before, self.git(self.repo, "for-each-ref", "--format=%(refname:short)", "refs/heads/issue/123-*").stdout)

    def test_resume_claims_same_issue_without_creating_branch(self):
        before = self.git(self.repo, "for-each-ref", "--format=%(refname:short)", "refs/heads/issue/123-*").stdout
        output = self.dispatch("--resume")

        self.assertIn("Resuming review correction on existing branch: issue/123-review-fix", output)
        self.assertEqual("status:in-progress", next(label["name"] for label in self.state()["issue"]["labels"] if label["name"].startswith("status:")))
        methods = [call["method"] for call in self.calls()]
        self.assertEqual(1, methods.count("PATCH"))
        self.assertEqual(1, methods.count("POST"))
        self.assertEqual(before, self.git(self.repo, "for-each-ref", "--format=%(refname:short)", "refs/heads/issue/123-*").stdout)

    def test_next_dry_run_still_offers_ready_work(self):
        self.set_fixture(status="status:ready")
        result = subprocess.run([str(DISPATCHER), "core", "--next", "--dry-run"],
                                cwd=self.repo, env=self.env, text=True, capture_output=True)

        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("Issue #123", result.stdout + result.stderr)
        self.assertIn("New-issue branch suggestion", result.stdout + result.stderr)
        self.assertEqual("status:ready", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_unresolved_dependency_does_not_claim_slot(self):
        self.set_fixture(blocked=[{"number": 456, "title": "Prerequisite", "state": "open", "state_reason": None}])

        self.assertIn("unresolved native dependencies", self.dispatch("--resume", code=1))
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_dirty_worktree_does_not_resume(self):
        (self.repo / "uncommitted.txt").write_text("preserve\n")

        self.assertIn("worktree is dirty", self.dispatch("--resume", code=1))
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_existing_role_assignment_prevents_resume(self):
        active = {
            "number": 124,
            "title": "Active work",
            "pull_request": None,
            "labels": [{"name": "agent:core"}, {"name": "status:in-progress"}],
        }
        self.set_fixture(extra_issues=[active])

        self.dispatch("--resume", code=4)
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_decision_correction_can_be_resumed_when_branch_is_safe(self):
        state = self.state()
        state["issue"]["labels"][-2] = {"name": "type:decision"}
        state["issues"] = [state["issue"]]
        self.state_file.write_text(json.dumps(state))

        output = self.dispatch("--resume", "--dry-run")
        self.assertIn("Resuming review correction on existing branch", output)
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_missing_or_ambiguous_branch_does_not_claim(self):
        self.git(self.repo, "branch", "-D", "issue/123-review-fix")
        self.git(self.remote, "update-ref", "-d", "refs/heads/issue/123-review-fix")
        output = self.dispatch("--resume", code=1)
        self.assertIn("0 recoverable issue branches", output)

        self.git(self.repo, "branch", "issue/123-first")
        self.git(self.repo, "branch", "issue/123-second")
        output = self.dispatch("--resume", code=1)
        self.assertIn("2 recoverable issue branches", output)
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])

    def test_branch_checked_out_in_another_worktree_is_not_resumed(self):
        other = self.root / "other-worktree"
        self.git(self.repo, "worktree", "add", str(other), "issue/123-review-fix")

        output = self.dispatch("--resume", code=1)
        self.assertIn("checked out in another worktree", output)
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_divergent_local_and_remote_tips_are_not_resumed(self):
        self.git(self.repo, "switch", "issue/123-review-fix")
        (self.repo / "branch-only.txt").write_text("local-only\n")
        self.git(self.repo, "add", "branch-only.txt")
        self.git(self.repo, "commit", "-m", "local branch update")
        self.git(self.repo, "switch", "feature/core")

        output = self.dispatch("--resume", code=1)
        self.assertIn("divergent local and remote tips", output)
        self.assertEqual("status:review", self.state()["issue"]["labels"][1]["name"])
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))


if __name__ == "__main__":
    unittest.main()