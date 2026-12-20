# SPDX-License-Identifier: AGPL-3.0-or-later
"""AI-generated tests for reconciliation safety at the GitHub/dispatcher boundary."""
import copy
from graphlib import CycleError
import tempfile
from pathlib import Path
import unittest
from unittest.mock import patch

import reconcile


def issue(status="blocked", state="open"):
    return dict(number=1, state=state, body="<!-- kitchensink-work-package: KS-X-001 -->\nOriginal scope.",
                labels=[dict(name=x) for x in ["status:" + status, "agent:core", "module:platform", "priority:p2"]])


def row():
    return dict(number=1, role="ui", status="ready", kind="test", title="Bounded scope",
                scope="Inspect actual rendering", reason="An integrated prerequisite is present",
                files=["template.html"], acceptance=["Observe actual behavior"],
                dependencies=[], resolved_dependencies=[])


class ReconcileSafetyTest(unittest.TestCase):
    def test_active_review_and_closed_are_never_reclassified(self):
        for status, state in [("in-progress", "open"), ("review", "open"), ("blocked", "closed")]:
            with self.subTest(status=status, state=state):
                original = issue(status, state)
                snapshot = copy.deepcopy(original)
                self.assertFalse(reconcile.editable(original))
                with self.assertRaises(ValueError):
                    reconcile.labels_for(original, row())
                self.assertEqual(snapshot, original)

    def test_reclassification_preserves_module_and_priority_with_one_owner_status(self):
        result = reconcile.labels_for(issue(), row())
        self.assertIn("module:platform", result)
        self.assertIn("priority:p2", result)
        self.assertEqual(["agent:ui"], [x for x in result if x.startswith("agent:")])
        self.assertEqual(["status:ready"], [x for x in result if x.startswith("status:")])

    def test_historical_qa_input_uses_only_canonical_ownership_without_rewriting_source(self):
        historical = dict(row(), role="junie-qa")
        snapshot = copy.deepcopy(historical)
        labels = reconcile.labels_for(issue(), historical)
        self.assertIn("agent:qa", labels)
        self.assertNotIn("agent:junie-qa", labels)
        self.assertEqual(snapshot, historical)
        graph = reconcile.validate(dict(initial_blocked=[1], records=[historical]), dict(leaves=[]), {})
        self.assertEqual({1: []}, graph)
        self.assertEqual(8, len(reconcile.ROLES))
        self.assertNotIn("junie-qa", reconcile.ROLES)

    def test_old_live_ownership_label_stops_reconciliation_before_any_write(self):
        calls = []
        class FakeGitHub:
            def api(self, path, payload=None, method=None, pages=False):
                calls.append((path, payload, method))
                if path == "branches/master":
                    return {"commit": {"sha": "a" * 40}}
                old = issue(); old["labels"].append(dict(name="agent:junie-qa"))
                return [old]
        with tempfile.TemporaryDirectory() as d, patch.object(reconcile, "GitHub", FakeGitHub):
            with self.assertRaisesRegex(ValueError, "cutover required"):
                reconcile.apply(dict(audit_sha="a" * 40, initial_blocked=[1], records=[row()]),
                                dict(leaves=[]), {}, Path(d)/"journal.json")
        self.assertTrue(all(payload is None and method is None for _, payload, method in calls))

    def test_invalid_classification_rejected(self):
        for key, value in [("role", "missing"), ("status", "review")]:
            bad = dict(row(), **{key: value})
            with self.assertRaises(ValueError):
                reconcile.labels_for(issue(), bad)

    def test_full_blocked_audit_is_required(self):
        plan = dict(initial_blocked=[1, 2], records=[row()])
        with self.assertRaises(ValueError):
            reconcile.validate(plan, dict(leaves=[]), {})

    def test_cross_issue_and_new_package_cycles_are_rejected(self):
        r = row(); r["dependencies"] = ["KS-REC-001"]
        plan = dict(initial_blocked=[1], records=[r])
        manifest = dict(leaves=[dict(id="KS-REC-001", reconciliation_dependencies=[1])])
        with self.assertRaises(CycleError):
            reconcile.validate(plan, manifest, {"KS-REC-001": 2})

    def test_new_and_numeric_dependencies_form_one_graph(self):
        r = row(); r["dependencies"] = ["KS-REC-001"]
        result = reconcile.validate(dict(initial_blocked=[1], records=[r]),
                                    dict(leaves=[dict(id="KS-REC-001", reconciliation_dependencies=[3])]),
                                    {"KS-REC-001": 2})
        self.assertEqual({1: [2], 2: [3]}, result)

    def test_new_package_dependencies_require_explicit_plan_selection(self):
        manifest = dict(leaves=[
            dict(id="KS-REC-001", reconciliation_dependencies=[3]),
            dict(id="KS-REC-002", reconciliation_dependencies=[]),
        ])
        mapping = {"KS-REC-001": 2, "KS-REC-002": 4}
        self.assertEqual([], reconcile.selected_new_rows({}, manifest, mapping))
        self.assertEqual([dict(number=2, dependencies=[3], new=True)],
                         reconcile.selected_new_rows({"apply_new_packages": ["KS-REC-001"]}, manifest, mapping))
        with self.assertRaisesRegex(ValueError, "Unknown package"):
            reconcile.selected_new_rows({"apply_new_packages": ["KS-REC-003"]}, manifest, mapping)

    def test_scope_body_is_idempotent_and_preserves_one_permanent_marker(self):
        plan = dict(audit_sha="a" * 40)
        for prefix in ("", "---"):
            with self.subTest(prefix=prefix):
                current = issue()
                current["body"] = current["body"].replace(
                    "<!-- kitchensink-work-package: KS-X-001 -->",
                    prefix + "<!-- kitchensink-work-package: KS-X-001 -->", 1)
                body = reconcile.scope_body(current, row(), plan)
                current["body"] = body
                self.assertEqual(body, reconcile.scope_body(current, row(), plan))
                self.assertEqual(["KS-X-001"], reconcile.MARKER.findall(body))
                self.assertIn("Original scope.", body)

    def test_existing_dispatch_lock_is_not_removed(self):
        with tempfile.TemporaryDirectory() as d:
            lock = Path(d) / "dispatch.lock"
            lock.mkdir()
            with self.assertRaises(FileExistsError):
                with reconcile.dispatch_lock(lock):
                    self.fail("Must not enter another dispatcher's lock")
            self.assertTrue(lock.is_dir())

    def test_own_dispatch_lock_released_after_api_failure(self):
        with tempfile.TemporaryDirectory() as d:
            lock = Path(d) / "dispatch.lock"
            with self.assertRaises(RuntimeError):
                with reconcile.dispatch_lock(lock):
                    raise RuntimeError("network failure")
            self.assertFalse(lock.exists())

    def test_concurrent_claim_is_preserved_before_any_github_mutation(self):
        calls = []
        class FakeGitHub:
            def api(self, path, payload=None, method=None, pages=False):
                calls.append((path, payload, method))
                if path == "branches/master":
                    return {"commit": {"sha": "a" * 40}}
                return [issue()] if path.startswith("issues?") else issue("in-progress")
        with tempfile.TemporaryDirectory() as d, patch.object(reconcile, "GitHub", FakeGitHub), \
             patch.object(reconcile.subprocess, "check_output", return_value=d):
            result = reconcile.apply(dict(audit_sha="a" * 40, initial_blocked=[1], records=[row()]), dict(leaves=[]), {}, Path(d)/"journal.json")
        self.assertIn("preserved", result[0]["result"])
        self.assertTrue(all(payload is None and method is None for _, payload, method in calls))

    def test_concurrent_dependency_change_is_preserved(self):
        calls = []
        class FakeGitHub:
            def api(self, path, payload=None, method=None, pages=False):
                calls.append((path, payload, method))
                if path == "branches/master":
                    return {"commit": {"sha": "a" * 40}}
                if path.startswith("issues?"):
                    return [issue()]
                if "dependencies/blocked_by" in path:
                    return [dict(number=99, id=999)]
                return issue()
        r = row(); r["old_dependencies"] = []
        with tempfile.TemporaryDirectory() as d, patch.object(reconcile, "GitHub", FakeGitHub), \
             patch.object(reconcile.subprocess, "check_output", return_value=d):
            result = reconcile.apply(dict(audit_sha="a" * 40, initial_blocked=[1], records=[r]),
                                     dict(leaves=[]), {}, Path(d)/"journal.json")
        self.assertIn("revised dependencies", result[0]["result"])
        self.assertTrue(all(payload is None and method is None for _, payload, method in calls))

    def test_concurrent_scope_change_is_preserved_after_prior_reconciliation(self):
        calls = []
        original = issue()
        changed = dict(original, body=original["body"] + "\nConcurrent scope change.")
        class FakeGitHub:
            def api(self, path, payload=None, method=None, pages=False):
                calls.append((path, payload, method))
                if path == "branches/master":
                    return {"commit": {"sha": "a" * 40}}
                if path.startswith("issues?"):
                    return [original]
                if path == "issues/1":
                    return changed
                return []
        r = row()
        r["old_dependencies"] = []
        r["body_sha256"] = reconcile.hashlib.sha256(original["body"].encode()).hexdigest()
        with tempfile.TemporaryDirectory() as d, patch.object(reconcile, "GitHub", FakeGitHub), \
             patch.object(reconcile.subprocess, "check_output", return_value=d):
            result = reconcile.apply(dict(audit_sha="a" * 40, initial_blocked=[1], records=[r]),
                                     dict(leaves=[]), {}, Path(d)/"journal.json")
        self.assertIn("concurrently revised scope", result[0]["result"])
        self.assertTrue(all(payload is None and method is None for _, payload, method in calls))

    def test_stale_integrated_baseline_aborts_before_mutations(self):
        calls = []
        class FakeGitHub:
            def api(self, path, payload=None, method=None, pages=False):
                calls.append((path, payload, method))
                return {"commit": {"sha": "b" * 40}}
        with tempfile.TemporaryDirectory() as d, patch.object(reconcile, "GitHub", FakeGitHub):
            with self.assertRaisesRegex(ValueError, "baseline moved"):
                reconcile.apply(dict(audit_sha="a" * 40, initial_blocked=[1], records=[row()]),
                                dict(leaves=[]), {}, Path(d)/"journal.json")
        self.assertEqual([("branches/master", None, None)], calls)


if __name__ == "__main__":
    unittest.main()
