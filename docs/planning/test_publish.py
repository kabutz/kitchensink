# SPDX-License-Identifier: AGPL-3.0-or-later
"""AI-generated educational example. Not production software. Uses no GitHub credentials."""
import copy
import io
import json
import tempfile
import unittest
from contextlib import redirect_stdout
from graphlib import CycleError
from pathlib import Path

import publish


class FixtureGitHub:
    def __init__(self, plan):
        self.sha = plan["baseline"]
        self.labels, self.rows, self.links, self.writes = [], [], {}, []
        self.interrupt = False

    def api(self, path, *, payload=None, pages=False):
        path = path.split("?")[0]
        if payload is None:
            if not path:
                return {"full_name": publish.REPO, "default_branch": "master", "has_issues": True}
            if path == "branches/master":
                return {"commit": {"sha": self.sha}}
            if not pages:
                _, num, *tail = path.split("/")
                row = next(r for r in self.rows if r["number"] == int(num))
                if tail == ["parent"]:
                    parent = next(k.split("/")[1] for k, v in self.links.items()
                                  if k.endswith("/sub_issues") and row in v)
                    return self.api("issues/" + parent)
                return {**row, "labels": [{"name": n} for n in row["labels"]], "assignees": []}
            assert pages
            if path == "issues":
                return self.rows
            if path == "labels":
                return self.labels
            return self.links.get(path, [])
        self.writes.append((path, payload))
        if path == "issues":
            n = len(self.rows) + 1
            row = {**payload, "number": n, "id": 1000 + n}
            self.rows.append(row)
            if self.interrupt:
                self.interrupt = False
                raise ConnectionError("response lost after server created issue")
            return row
        if path == "labels":
            self.labels.append(payload)
        else:
            key = "sub_issue_id" if path.endswith("/sub_issues") else "issue_id"
            row = next(r for r in self.rows if r["id"] == payload[key])
            self.links.setdefault(path, []).append(row)
        return {}


class PublicationTest(unittest.TestCase):
    def setUp(self):
        self.plan = json.loads((publish.HERE / "fixtures/pilot.json").read_text())
        self.gh = FixtureGitHub(self.plan)
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.mapping = Path(tmp.name) / "mapping.json"
        self.mapping.write_text(json.dumps({"repository": publish.REPO, "issues": {}}))

    def apply(self):
        with redirect_stdout(io.StringIO()):
            return publish.publish(self.plan, self.gh, self.mapping)

    def test_exactly_eight_canonical_roles_and_no_legacy_qa_label(self):
        self.assertEqual(8, len(publish.ROLE_AGENTS))
        self.assertEqual("qa", publish.ROLE_AGENTS["03"])
        self.assertNotIn("junie-qa", publish.ROLE_AGENTS.values())
        for record in publish.issues(self.plan):
            self.assertNotIn("agent:junie-qa", record["labels"])

    def test_old_ownership_label_requires_in_place_cutover_before_any_writes(self):
        self.gh.labels.append(dict(name="agent:junie-qa"))
        with self.assertRaisesRegex(ValueError, "cutover required"):
            self.apply()
        self.assertEqual([], self.gh.writes)

    def test_graph_rejects_cycles_unknown_ids_and_oversize(self):
        for field, value, error in [
                ("depends_on", ["KS-20-001"], CycleError),
                ("depends_on", ["other"], ValueError),
                ("loc", {"production": 1001, "tests": 0, "docs": 0}, ValueError)]:
            with self.subTest(field=field, value=value):
                plan = copy.deepcopy(self.plan)
                plan["leaves"][0][field] = value
                with self.assertRaises(error):
                    publish.validate(plan)

    def test_restart_and_rerun_preserve_hierarchy_dependencies_labels_and_closed_work(self):
        self.gh.interrupt = True
        with self.assertRaises(ConnectionError):
            counts = self.apply()
            self.assertEqual((13, 1, 13, 5), tuple(counts[k] for k in (
                "created", "reused", "parent_links_added", "dependencies_added")))
        self.assertEqual({}, json.loads(self.mapping.read_text())["issues"])
        self.apply()
        mapping = json.loads(self.mapping.read_text())["issues"]
        records = list(publish.issues(self.plan))
        self.assertEqual(len(records), len(self.gh.rows))
        for r in records:
            number = mapping[r["id"]]
            row = self.gh.rows[number - 1]
            self.assertEqual(r["labels"], row["labels"])
            if r["parent"]:
                self.assertIn(row, self.gh.links[f"issues/{mapping[r['parent']]}/sub_issues"])
            blockers = self.gh.links.get(f"issues/{number}/dependencies/blocked_by", [])
            self.assertCountEqual([mapping[d] for d in r["deps"]], [i["number"] for i in blockers])
        self.gh.rows[-1].update(state="closed", labels=["status:done"], title="Human-edited title")
        self.gh.writes.clear()
        self.apply()
        self.assertEqual([], self.gh.writes)

    def test_only_ungated_leaves_start_ready(self):
        labels = {r["id"]: set(r["labels"]) for r in publish.issues(self.plan)}
        ready = {i for i, tags in labels.items() if "status:ready" in tags}
        self.assertEqual({"KS-20-" + n for n in ("001", "003", "004", "005", "007", "009")}, ready)
        for i, tags in labels.items():
            for prefix in ("status:", "type:", "priority:", "size:"):
                self.assertEqual(1, sum(label.startswith(prefix) for label in tags), i)

    def test_primary_role_not_reviewer_labels_leaves_only(self):
        labels = {r["id"]: [s for s in r["labels"] if s.startswith("agent:")]
                  for r in publish.issues(self.plan)}
        for i in ("KS-20", "KS-20-F1", "KS-20-F2", "KS-20-F3"):
            self.assertEqual([], labels.pop(i))
        for i, owners in labels.items():
            self.assertEqual([{"KS-20-009": "agent:qa", "KS-20-010": "agent:integration"}
                              .get(i, "agent:core")], owners)
        self.plan["leaves"][0]["role"] = "Undecided"
        with self.assertRaisesRegex(ValueError, "primary role"):
            list(publish.issues(self.plan))

    def test_module_labels_normalize_legacy_and_prefixed_values(self):
        for value in ("reporting", "module:reporting", "module:module:reporting",
                      "erp-reporting", "module:erp-reporting"):
            with self.subTest(value=value):
                self.assertEqual("module:reporting", publish.module_label(value))

        plan = copy.deepcopy(self.plan)
        plan["leaves"][0]["modules"] = ["module:reporting", "reporting", "erp-reporting"]
        leaf = next(record for record in publish.issues(plan) if record["id"] == "KS-20-001")
        self.assertEqual(1, leaf["labels"].count("module:reporting"))
        self.assertFalse(any(label.startswith("module:module:") for label in leaf["labels"]))

    def test_ambiguous_marker_missing_marker_or_stale_mapping_aborts_before_writes(self):
        self.apply()
        original = copy.deepcopy(self.gh.rows)
        for change in ("duplicate", "missing", "remapped"):
            with self.subTest(change=change):
                self.gh.rows = copy.deepcopy(original)
                if change == "duplicate":
                    self.gh.rows.append({**original[0], "number": 1234})
                elif change == "missing":
                    self.gh.rows[0]["body"] = ""
                else:
                    self.gh.rows[0]["number"] += 500
                self.gh.writes.clear()
                with self.assertRaises(ValueError):
                    self.apply()
                self.assertEqual([], self.gh.writes)

    def test_reconciliation_separator_does_not_hide_existing_marker(self):
        self.apply()
        marker = "<!-- kitchensink-work-package: KS-20 -->"
        self.gh.rows[0]["body"] = self.gh.rows[0]["body"].replace(marker, "---" + marker, 1)
        self.gh.writes.clear()
        self.apply()
        self.assertEqual([], self.gh.writes)
        self.assertEqual(["KS-20"], publish.MARKER.findall(self.gh.rows[0]["body"]))

    def test_moved_master_fails_closed(self):
        self.gh.sha = "b" * 40
        with self.assertRaisesRegex(ValueError, "master moved"):
            self.apply()
        self.assertEqual([], self.gh.writes)

    def test_assets_proposal_is_not_a_ready_queue_or_a_publishable_manifest(self):
        self.plan = json.loads((publish.HERE / "fixtures/assets.json").read_text())
        self.plan["review_state"] = "proposed"
        records = {r["id"]: r for r in publish.issues(self.plan)}
        self.assertTrue(all("status:backlog" in r["labels"] for r in records.values()))
        self.assertIn("type:decision", records["KS-19-007"]["labels"])
        self.assertIn("size:docs-only", records["KS-19-007"]["labels"])
        self.assertIn("type:test", records["KS-19-014"]["labels"])
        with self.assertRaisesRegex(ValueError, "Proposal only"):
            self.apply()
        self.assertEqual([], self.gh.writes)
        self.plan["review_state"] = "typo"
        with self.assertRaisesRegex(ValueError, "review_state"):
            publish.validate(self.plan)

    def test_approved_assets_ready_queue_leaves_decision_dependents_blocked(self):
        self.plan = json.loads((publish.HERE / "fixtures/assets.json").read_text())
        records = {r["id"]: set(r["labels"]) for r in publish.issues(self.plan)}
        ready = {i for i, tags in records.items() if "status:ready" in tags}
        self.assertEqual({f"KS-19-{n:03d}" for n in range(1, 8)}, ready)
        self.assertIn("agent:finance", records["KS-19-007"])
        self.assertTrue(all("priority:" + p in tags for p in ("p1", "p2") for tags in [records["KS-19"]]
                            if p == "p1"))
        self.assertFalse(any(label.startswith("priority:P") for tags in records.values() for label in tags))

    def test_external_prerequisite_must_already_exist_and_is_linked(self):
        plan = copy.deepcopy(self.plan)
        plan["leaves"][0]["external_depends_on"] = ["KS-19-001"]
        self.plan = plan
        labels = {r["id"]: r["labels"] for r in publish.issues(plan)}
        self.assertIn("status:blocked", labels[plan["leaves"][0]["id"]])
        with self.assertRaisesRegex(ValueError, "prerequisite modules first"):
            self.apply()
        self.assertEqual([], self.gh.writes)
        self.gh.rows.append({"number": 1, "id": 1001, "title": "[KS-19-001] Other module",
                             "body": "<!-- kitchensink-work-package: KS-19-001 -->", "labels": []})
        self.apply()
        mapping = json.loads(self.mapping.read_text())["issues"]
        blockers = self.gh.links[f"issues/{mapping[plan['leaves'][0]['id']]}/dependencies/blocked_by"]
        self.assertIn(1001, [b["id"] for b in blockers])
        for bad in (["KS-20-001"], ["KS-19-001", "KS-19-001"], ["nope"]):
            plan["leaves"][1]["external_depends_on"] = bad
            with self.assertRaises(ValueError):
                publish.validate(plan)

    def test_combined_manifests_are_unique_and_acyclic(self):
        order = publish.check_all(publish.manifests())
        self.assertIn("KS-19-014", order)
        self.assertIn("KS-20-010", order)
