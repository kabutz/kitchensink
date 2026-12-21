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
        self.temp = tempfile.TemporaryDirectory(prefix="kitchensink-dispatch-", dir=SCRIPTS.parent)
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
        self.git(self.repo, "branch", "master")
        self.git(self.repo, "push", "origin", "master")
        self.git(self.repo, "fetch", "origin")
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

    def set_fixture(self, *, status="status:review", blocked=None, extra_issues=None, prs=None,
                    timeline_prs=None, children_by_issue=None, blocked_by_issue=None):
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
            "children_by_issue": children_by_issue or {},
            "blocked_by_issue": blocked_by_issue or {},
            "prs": prs or [],
            "timeline_prs": (prs or []) if timeline_prs is None else timeline_prs,
            "comments": [],
        }
        self.state_file.write_text(json.dumps(state))
        self.calls_file.write_text("")

    def ready_issue(self, number):
        return {
            "number": number,
            "title": "Independent ready work",
            "state": "open",
            "state_reason": None,
            "locked": False,
            "pull_request": None,
            "html_url": f"https://github.com/kabutz/kitchensink/issues/{number}",
            "assignees": [],
            "labels": [
                {"name": "agent:core"},
                {"name": "status:ready"},
                {"name": "type:implementation"},
                {"name": "priority:p1"},
            ],
        }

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
if path == "repos/kabutz/kitchensink":
    print(json.dumps({"full_name": "kabutz/kitchensink"}))
elif path == prefix:
    print(json.dumps([state["issues"]]))
elif path == prefix + "/123/timeline":
    events = [{"event": "cross-referenced", "source": {"issue": {
        "number": pr["number"],
        "pull_request": {"url": f"https://api.github.com/repos/kabutz/kitchensink/pulls/{pr['number']}"},
    }}} for pr in state["timeline_prs"]]
    print(json.dumps([events]))
elif path == "repos/kabutz/kitchensink/pulls":
    print(json.dumps([[pr for pr in state["prs"] if pr["state"] == "open"]]))
elif path.startswith("repos/kabutz/kitchensink/pulls/"):
    number = int(path.rsplit("/", 1)[1])
    pr = next((item for item in state["prs"] if item["number"] == number), None)
    if pr is None:
        print("unknown pull request", file=sys.stderr)
        raise SystemExit(2)
    print(json.dumps(pr))
elif path.startswith(prefix + "/"):
    tail = path[len(prefix) + 1:]
    number = int(tail.split("/", 1)[0])
    issue = next((item for item in state["issues"] if item["number"] == number), None)
    if issue is None:
        print("unknown issue", file=sys.stderr)
        raise SystemExit(2)
    if tail.endswith("/sub_issues"):
        print(json.dumps([state.get("children_by_issue", {}).get(str(number), [])]))
    elif tail.endswith("/dependencies/blocked_by"):
        print(json.dumps([state.get("blocked_by_issue", {}).get(str(number), state["blocked"] if number == 123 else [])]))
    elif tail.endswith("/comments") and method == "POST":
        body = next((arg.removeprefix("body=") for arg in args if arg.startswith("body=")), "")
        state["comments"].append(body)
        with open(os.environ["DISPATCH_FIXTURE"], "w", encoding="utf-8") as target:
            json.dump(state, target)
        print(json.dumps({"id": 456}))
    elif "/" not in tail and method == "PATCH":
        payload = json.loads(sys.stdin.read())
        if "labels" in payload:
            issue["labels"] = [{"name": label} for label in payload["labels"]]
        issue.update({key: value for key, value in payload.items() if key != "labels"})
        if number == 123:
            state["issue"] = issue
        with open(os.environ["DISPATCH_FIXTURE"], "w", encoding="utf-8") as target:
            json.dump(state, target)
        print(json.dumps(issue))
    elif "/" not in tail:
        print(json.dumps(issue))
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

    def dispatch_next(self, *args, code=0):
        result = subprocess.run([str(DISPATCHER), "core", "--next", *args], cwd=self.repo,
                                env=self.env, text=True, capture_output=True)
        self.assertEqual(code, result.returncode, result.stdout + result.stderr)
        return result.stdout + result.stderr

    def state(self):
        return json.loads(self.state_file.read_text())

    def calls(self):
        return [json.loads(line) for line in self.calls_file.read_text().splitlines()]

    def pr(self, number, *, state, head_ref, head_sha=None, merged_at=None, repo="kabutz/kitchensink"):
        return {
            "number": number,
            "state": state,
            "merged_at": merged_at,
            "head": {
                "ref": head_ref,
                "sha": head_sha or self.git(self.repo, "rev-parse", "HEAD").stdout.strip(),
                "repo": {"full_name": repo} if repo else None,
            },
            "base": {"ref": "master"},
        }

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

    def test_next_skips_parent_and_tries_next_ready_leaf(self):
        self.set_fixture(status="status:ready", extra_issues=[self.ready_issue(124)],
                         children_by_issue={"123": [{"number": 125, "title": "Child issue"}]})

        output = self.dispatch_next("--dry-run")

        self.assertIn("Skipping #123: parent/tracking issue.", output)
        self.assertIn("Issue #124", output)
        self.assertEqual("status:ready", next(label["name"] for label in self.state()["issue"]["labels"]
                                               if label["name"].startswith("status:")))
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_next_skips_unresolved_dependency_and_tries_next_ready_leaf(self):
        self.set_fixture(status="status:ready", extra_issues=[self.ready_issue(124)],
                         blocked_by_issue={"123": [{
                             "number": 456, "title": "Prerequisite", "state": "open", "state_reason": None,
                         }]})

        output = self.dispatch_next("--dry-run")

        self.assertIn("Skipping #123: unresolved native GitHub dependencies.", output)
        self.assertIn("#456 Prerequisite", output)
        self.assertIn("Issue #124", output)
        self.assertEqual("status:ready", next(label["name"] for label in self.state()["issue"]["labels"]
                                               if label["name"].startswith("status:")))
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_next_returns_no_ready_issue_when_all_candidates_are_ineligible(self):
        self.set_fixture(status="status:ready", extra_issues=[self.ready_issue(124)],
                         children_by_issue={"123": [{"number": 125, "title": "Child issue"}]},
                         blocked_by_issue={"124": [{
                             "number": 456, "title": "Prerequisite", "state": "open", "state_reason": None,
                         }]})

        output = self.dispatch_next("--dry-run", code=3)

        self.assertIn("Skipping #123: parent/tracking issue.", output)
        self.assertIn("Skipping #124: unresolved native GitHub dependencies.", output)
        self.assertIn("No eligible ready issue for core", output)
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))

    def test_explicit_parent_assignment_still_fails_without_claiming(self):
        self.set_fixture(status="status:ready",
                         children_by_issue={"123": [{"number": 125, "title": "Child issue"}]})

        output = self.dispatch(code=1)

        self.assertIn("#123 is a parent/tracking issue.", output)
        self.assertEqual("status:ready", next(label["name"] for label in self.state()["issue"]["labels"]
                                               if label["name"].startswith("status:")))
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

    def test_open_pr_resumes_its_branch_without_creating_a_duplicate(self):
        self.set_fixture(prs=[self.pr(456, state="open", head_ref="issue/123-review-fix")],
                         timeline_prs=[])

        output = self.dispatch("--resume")

        self.assertIn("existing PR #456", output)
        self.assertIn("issue/123-review-fix", output)
        self.assertEqual("status:in-progress", next(label["name"] for label in self.state()["issue"]["labels"] if label["name"].startswith("status:")))
        self.assertIn("existing PR #456", "\n".join(self.state()["comments"]))
        self.assertFalse(any("/pulls" in call["path"] and call["method"] != "GET" for call in self.calls()))

    def test_merged_pr_gets_a_new_correction_branch_from_origin_master(self):
        old_branch = "issue/123-review-fix"
        self.git(self.repo, "switch", old_branch)
        (self.repo / "original-work.txt").write_text("preserve prior work\n")
        self.git(self.repo, "add", "original-work.txt")
        self.git(self.repo, "commit", "-m", "original implementation")
        original_sha = self.git(self.repo, "rev-parse", "HEAD").stdout.strip()
        self.git(self.repo, "push", "origin", old_branch)
        self.git(self.repo, "switch", "feature/core")
        master_sha = self.git(self.repo, "rev-parse", "origin/master").stdout.strip()
        self.set_fixture(prs=[self.pr(456, state="closed", head_ref=old_branch,
                                      head_sha=original_sha, merged_at="2026-12-01T00:00:00Z")])

        output = self.dispatch("--resume")

        branch = "issue/123-correction-pr-456"
        self.assertIn("merged PR #456", output)
        self.assertEqual(branch, self.git(self.repo, "branch", "--show-current").stdout.strip())
        self.assertEqual(master_sha, self.git(self.repo, "rev-parse", branch).stdout.strip())
        self.assertEqual(original_sha, self.git(self.repo, "rev-parse", old_branch).stdout.strip())
        self.assertEqual("status:in-progress", next(label["name"] for label in self.state()["issue"]["labels"] if label["name"].startswith("status:")))
        self.assertIn("#456", "\n".join(self.state()["comments"]))

    def test_closed_unmerged_pr_recovers_its_original_head(self):
        old_branch = "issue/123-review-fix"
        self.git(self.repo, "switch", old_branch)
        (self.repo / "original-work.txt").write_text("preserve prior work\n")
        self.git(self.repo, "add", "original-work.txt")
        self.git(self.repo, "commit", "-m", "original implementation")
        original_sha = self.git(self.repo, "rev-parse", "HEAD").stdout.strip()
        self.git(self.repo, "push", "origin", old_branch)
        self.git(self.remote, "update-ref", "refs/pull/457/head", original_sha)
        self.git(self.repo, "switch", "feature/core")
        self.git(self.repo, "branch", "-D", old_branch)
        self.git(self.remote, "update-ref", "-d", f"refs/heads/{old_branch}")
        self.git(self.repo, "reflog", "expire", "--expire=now", "--all")
        self.git(self.repo, "gc", "--prune=now")
        self.set_fixture(prs=[self.pr(457, state="closed", head_ref=old_branch,
                                      head_sha=original_sha)])

        output = self.dispatch("--resume")

        branch = "issue/123-recovery-pr-457"
        self.assertIn("closed PR #457", output)
        self.assertEqual(branch, self.git(self.repo, "branch", "--show-current").stdout.strip())
        self.assertEqual(original_sha, self.git(self.repo, "rev-parse", "HEAD").stdout.strip())

    def test_unrecoverable_closed_pr_requires_evidence_then_documents_fresh_work(self):
        old_branch = "issue/123-review-fix"
        self.git(self.repo, "branch", "-D", old_branch)
        self.git(self.remote, "update-ref", "-d", f"refs/heads/{old_branch}")
        missing_sha = "a" * 40
        self.set_fixture(prs=[self.pr(457, state="closed", head_ref=old_branch,
                                      head_sha=missing_sha)])

        output = self.dispatch("--resume", code=1)

        self.assertIn("--fresh", output)
        self.assertEqual("status:review", next(label["name"] for label in self.state()["issue"]["labels"] if label["name"].startswith("status:")))
        self.assertFalse(any(name.startswith("issue/123-") for name in self.git(
            self.repo, "for-each-ref", "--format=%(refname:short)", "refs/heads/"
        ).stdout.splitlines()))

        output = self.dispatch("--resume", "--fresh", "--evidence", "Reviewer requested the documented correction.")

        branch = "issue/123-fresh-pr-457"
        self.assertIn("missing commits are documented", output)
        self.assertEqual(branch, self.git(self.repo, "branch", "--show-current").stdout.strip())
        self.assertEqual(self.git(self.repo, "rev-parse", "origin/master").stdout.strip(),
                         self.git(self.repo, "rev-parse", "HEAD").stdout.strip())
        comment = "\n".join(self.state()["comments"])
        self.assertIn(missing_sha, comment)
        self.assertIn("Reviewer requested the documented correction.", comment)

    def test_satisfied_acceptance_closes_issue_without_creating_branch(self):
        old_branch = "issue/123-review-fix"
        self.git(self.repo, "branch", "-D", old_branch)
        self.git(self.remote, "update-ref", "-d", f"refs/heads/{old_branch}")
        self.set_fixture()

        output = self.dispatch("--complete", "--evidence", "Acceptance verified in origin/master.")

        self.assertIn("Completed #123 against origin/master", output)
        self.assertEqual("closed", self.state()["issue"]["state"])
        self.assertEqual("completed", self.state()["issue"]["state_reason"])
        self.assertFalse(any(name.startswith("issue/123-") for name in self.git(
            self.repo, "for-each-ref", "--format=%(refname:short)", "refs/heads/"
        ).stdout.splitlines()))
        self.assertIn("Acceptance verified in origin/master.", "\n".join(self.state()["comments"]))

    def test_blocked_unrecoverable_correction_does_not_block_next_ready_issue(self):
        old_branch = "issue/123-review-fix"
        self.git(self.repo, "branch", "-D", old_branch)
        self.git(self.remote, "update-ref", "-d", f"refs/heads/{old_branch}")
        ready = {
            "number": 124,
            "title": "Independent ready work",
            "state": "open",
            "state_reason": None,
            "locked": False,
            "pull_request": None,
            "html_url": "https://github.com/kabutz/kitchensink/issues/124",
            "assignees": [],
            "labels": [{"name": "agent:core"}, {"name": "status:ready"}, {"name": "type:implementation"}, {"name": "priority:p1"}],
        }
        self.set_fixture(extra_issues=[ready], prs=[self.pr(457, state="closed", head_ref=old_branch,
                                                            head_sha="a" * 40)])

        self.dispatch("--resume", code=1)
        result = subprocess.run([str(DISPATCHER), "core", "--next", "--dry-run"], cwd=self.repo,
                                env=self.env, text=True, capture_output=True)

        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("Issue #124", result.stdout + result.stderr)
        self.assertEqual("status:review", next(label["name"] for label in self.state()["issue"]["labels"] if label["name"].startswith("status:")))

    def test_multiple_open_issue_prs_are_ambiguous_and_not_claimed(self):
        self.set_fixture(prs=[
            self.pr(456, state="open", head_ref="issue/123-review-fix"),
            self.pr(458, state="open", head_ref="issue/123-another-fix"),
        ])

        output = self.dispatch("--resume", code=1)

        self.assertIn("multiple open PRs", output)
        self.assertEqual("status:review", next(label["name"] for label in self.state()["issue"]["labels"] if label["name"].startswith("status:")))
        self.assertFalse(any(call["method"] in ("PATCH", "POST") for call in self.calls()))


if __name__ == "__main__":
    unittest.main()