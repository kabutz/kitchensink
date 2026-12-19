#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Tests for the nightly change gate with stubbed API output (no network, no git)."""

import os
import tempfile
import unittest

import nightly_gate as gate

HEAD, OLD = "b" * 40, "a" * 40


class NightlyGateTest(unittest.TestCase):
    def test_unchanged_head_skips(self):
        self.assertEqual(gate.decide(HEAD, HEAD, [])[0], False)

    def test_changed_head_with_code_runs(self):
        run, reason = gate.decide(OLD, HEAD, ["docs/x.md", "erp-crm/src/main/java/A.java"])
        self.assertTrue(run)
        self.assertIn("erp-crm/src/main/java/A.java", reason)

    def test_no_previous_success_runs_once(self):
        self.assertTrue(gate.decide(None, HEAD, [])[0])
        self.assertTrue(gate.decide("", HEAD, [])[0])

    def test_documentation_only_change_skips(self):
        paths = ["docs/planning/a.json", "docs/agents/core/status.md", "specs/10-x.md", "README.md.orig",
                 "erp-crm/README.md", "docs/operator-guide.md"]
        self.assertFalse(gate.decide(OLD, HEAD, paths)[0])

    def test_force_always_runs(self):
        self.assertTrue(gate.decide(HEAD, HEAD, [], force=True)[0])

    def test_build_inputs(self):
        for path in ["pom.xml", "erp-app/pom.xml", "erp-crm/src/main/resources/META-INF/x.sql",
                     "erp-app/src/test/resources/a.properties", ".mvn/wrapper/maven-wrapper.properties", "mvnw",
                     "mvnw.cmd", "scripts/check_licenses.py", ".github/workflows/nightly-verify.yml",
                     "docs/module-dependencies.md", "docs/third-party-inventory.md", "THIRD-PARTY-NOTICES.md",
                     "third-party/licenses/MPL-2.0.txt", "LICENSE", "REUSE.toml", "README.md", "AGENTS.md",
                     "specs/agents/08-integration.md", "erp-crm/src/test/java/ATest.java"]:
            self.assertTrue(gate.is_build_input(path), path)

    def test_cli_writes_output_for_the_three_cases(self):
        with tempfile.TemporaryDirectory() as tmp:
            changed = os.path.join(tmp, "changed.txt")
            out = os.path.join(tmp, "out.txt")
            os.environ["GITHUB_OUTPUT"] = out
            try:
                open(changed, "w").write("erp-crm/pom.xml\n")
                gate.main(["--head", HEAD, "--last-success", OLD, "--changed-file", changed])
                gate.main(["--head", HEAD, "--last-success", HEAD, "--changed-file", changed])
                gate.main(["--head", HEAD, "--changed-file", changed])
            finally:
                del os.environ["GITHUB_OUTPUT"]
            lines = [line for line in open(out).read().splitlines() if line.startswith("changed=")]
            self.assertEqual(lines, ["changed=true", "changed=false", "changed=true"])


if __name__ == "__main__":
    unittest.main()
