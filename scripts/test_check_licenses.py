#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Regression tests for the license checker in isolated Git repositories."""
import pathlib
import shutil
import subprocess
import tempfile
import unittest

SCRIPTS = pathlib.Path(__file__).resolve().parent


class LicenseCheckerTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = pathlib.Path(self.temp.name)
        (self.root / "scripts").mkdir()
        for name in ("check_licenses.py", "check-licenses.sh"):
            shutil.copyfile(SCRIPTS / name, self.root / "scripts" / name)
        subprocess.run(["git", "init", "-q", str(self.root)], check=True)
        shutil.copyfile(SCRIPTS.parent / "LICENSE", self.root / "LICENSE")
        for name in ("NOTICE.md", "THIRD-PARTY-NOTICES.md", "CONTRIBUTING.md"):
            (self.root / name).write_text(
                "<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->\n", encoding="utf-8")
        (self.root / "REUSE.toml").write_text(
            '# SPDX-License-Identifier: AGPL-3.0-or-later\nversion = 1\n'
            '[[annotations]]\npath = ["data.json"]\nprecedence = "aggregate"\n'
            'SPDX-License-Identifier = "AGPL-3.0-or-later"\n', encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def run_check(self):
        return subprocess.run(
            [sys_executable(), str(self.root / "scripts/check_licenses.py")],
            cwd=self.root, text=True, capture_output=True, check=False,
        )

    def test_correct_source_xml_shebang_and_external_metadata(self):
        (self.root / "Test.java").write_text("// SPDX-License-Identifier: AGPL-3.0-or-later\nclass Test {}\n")
        (self.root / "a.xml").write_text(
            '<?xml version="1.0"?>\n<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->\n<a/>\n')
        (self.root / "a.sh").write_text(
            "#!/bin/sh\n# SPDX-License-Identifier: AGPL-3.0-or-later\ntrue\n")
        (self.root / "data.json").write_text("{}\n")
        self.assertEqual(0, self.run_check().returncode)

    def test_missing_and_wrong_and_duplicate_identifiers_fail(self):
        for contents in ("class Test {}\n", "// SPDX-License-Identifier: MIT\n",
                         "// SPDX-License-Identifier: AGPL-3.0-or-later\n" * 2,
                         "// SPDX-License-Identifier: AGPL-3.0-or-later\n"
                         "// SPDX-License-Identifier AGPL-3.0-or-later\n",
                         "// SPDX-License-Identifier: agpl-3.0-or-later\n"):
            with self.subTest(contents=contents):
                (self.root / "Test.java").write_text(contents)
                result = self.run_check()
                self.assertNotEqual(0, result.returncode)
                self.assertIn("Test.java", result.stderr)

    def test_sql_requires_direct_header_even_with_external_annotation(self):
        (self.root / "V1__test.sql").write_text("CREATE TABLE a (id INT);\n")
        self.assertNotEqual(0, self.run_check().returncode)
        (self.root / "V1__test.sql").write_text(
            "-- SPDX-License-Identifier: AGPL-3.0-or-later\nCREATE TABLE a (id INT);\n")
        self.assertEqual(0, self.run_check().returncode)

    def test_unlicensed_structured_data_fails(self):
        (self.root / "unlicensed.json").write_text("{}\n")
        result = self.run_check()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("unlicensed.json", result.stderr)

    def test_external_metadata_single_star_does_not_cover_nested_files(self):
        with (self.root / "REUSE.toml").open("a") as metadata:
            metadata.write('[[annotations]]\npath = "assets/*.json"\n'
                           'SPDX-License-Identifier = "AGPL-3.0-or-later"\n')
        (self.root / "assets" / "nested").mkdir(parents=True)
        (self.root / "assets" / "nested" / "data.json").write_text("{}\n")
        self.assertIn("assets/nested/data.json", self.run_check().stderr)

    def test_shebang_and_xml_declaration_order(self):
        for filename, contents in (
            ("bad.sh", "# SPDX-License-Identifier: AGPL-3.0-or-later\n#!/bin/sh\n"),
            ("bad.xml", '<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->\n<?xml version="1.0"?>\n<a/>\n'),
        ):
            with self.subTest(filename=filename):
                path = self.root / filename
                path.write_text(contents)
                self.assertNotEqual(0, self.run_check().returncode)
                path.unlink()

    def test_documented_upstream_exceptions(self):
        for name in ("mvnw", "mvnw.cmd", "scripts/BOOTSTRAP-LICENSE.txt"):
            shutil.copyfile(SCRIPTS.parent / name, self.root / name)
        self.assertEqual(0, self.run_check().returncode)
        (self.root / "mvnw").write_text("Apache Maven Wrapper\n")
        self.assertIn("mvnw", self.run_check().stderr)

    def test_unclosed_xml_and_block_comments_fail(self):
        for name, contents in (
            ("bad.xml", "<!-- SPDX-License-Identifier: AGPL-3.0-or-later\n<a/>\n"),
            ("bad.css", "/* SPDX-License-Identifier: AGPL-3.0-or-later\n"),
        ):
            with self.subTest(name=name):
                path = self.root / name
                path.write_text(contents)
                self.assertIn(name, self.run_check().stderr)
                path.unlink()

    def test_staged_file_is_checked(self):
        (self.root / "staged.java").write_text("class Staged {}\n")
        subprocess.run(["git", "-C", str(self.root), "add", "staged.java"], check=True)
        self.assertNotEqual(0, self.run_check().returncode)

    def test_staged_header_is_checked_when_worktree_differs(self):
        path = self.root / "staged.java"
        path.write_text("class Staged {}\n")
        subprocess.run(["git", "-C", str(self.root), "add", "staged.java"], check=True)
        path.write_text("// SPDX-License-Identifier: AGPL-3.0-or-later\nclass Staged {}\n")
        result = self.run_check()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("staged.java (staged)", result.stderr)

    def test_worktree_header_is_checked_when_staged_version_is_valid(self):
        path = self.root / "staged.java"
        path.write_text("// SPDX-License-Identifier: AGPL-3.0-or-later\nclass Staged {}\n")
        subprocess.run(["git", "-C", str(self.root), "add", "staged.java"], check=True)
        path.write_text("class Staged {}\n")
        self.assertIn("staged.java", self.run_check().stderr)


def sys_executable():
    import sys
    return sys.executable


if __name__ == "__main__":
    unittest.main()
