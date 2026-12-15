# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Tests for the repeatable baseline source/report measurements."""

import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

from measure_baseline import (
    coverage_reports,
    count_source_lines,
    database_metrics,
    demo_profile_table,
    migration_tables,
    maven_modules,
    measure_sources,
    parse_test_report,
    parse_h2_shell_output,
    percentage,
    render_manifest,
    source_kind,
)


def temporary_directory():
    parent = Path(__file__).resolve().parents[1] / "target" / "baseline-measure-tests"
    parent.mkdir(parents=True, exist_ok=True)
    return tempfile.TemporaryDirectory(dir=parent)


class MeasureBaselineTest(unittest.TestCase):
    def test_source_count_excludes_blank_and_comment_only_lines(self):
        with temporary_directory() as directory:
            source = Path(directory) / "Example.java"
            source.write_text(
                "// line comment\n"
                "class Example { // inline comment remains a code line\n"
                "  /* block comment starts\n"
                "   * block comment continues\n"
                "   */ int value;\n"
                "  String url = \"https://example.invalid\";\n"
                "\n"
                "  String text = \"\"\"\n"
                "    // text block content is not a comment\n"
                "  \"\"\";\n"
                "}\n",
                encoding="utf-8",
            )

            self.assertEqual(7, count_source_lines(source))

    def test_source_kind_separates_main_tests_and_generated_files(self):
        root = Path("/repo")
        self.assertEqual("production", source_kind(root / "erp-app/src/main/java/App.java", root))
        self.assertEqual("test", source_kind(root / "erp-app/src/test/java/AppTest.java", root))
        self.assertIsNone(source_kind(root / "erp-app/target/generated/App.java", root))
        self.assertIsNone(source_kind(root / "scripts/measure_baseline.py", root))

    def test_maven_module_count_comes_from_reactor_pom(self):
        with temporary_directory() as directory:
            root = Path(directory)
            (root / "pom.xml").write_text(
                '<project xmlns="http://maven.apache.org/POM/4.0.0">'
                "<modules><module>erp-app</module><module>erp-data</module></modules></project>",
                encoding="utf-8",
            )

            self.assertEqual(["erp-app", "erp-data"], maven_modules(root))

    def test_test_report_distinguishes_discovered_executed_and_skipped(self):
        with temporary_directory() as directory:
            report = Path(directory) / "TEST-Sample.xml"
            report.write_text(
                '<testsuite name="Sample" tests="4" failures="1" errors="0" skipped="1" time="1.25">'
                '<testcase name="pass"/><testcase name="fail"><failure/></testcase>'
                '<testcase name="skip"><skipped/></testcase><testcase name="another-pass"/>'
                "</testsuite>",
                encoding="utf-8",
            )

            result = parse_test_report(report)

            self.assertEqual(4, result.tests)
            self.assertEqual(3, result.executed)
            self.assertEqual(2, result.passed)
            self.assertEqual(1, result.failures)
            self.assertEqual(1, result.skipped)
            self.assertEqual(1.25, result.seconds)

    def test_test_report_parse_error_is_not_silently_counted_as_zero(self):
        with temporary_directory() as directory:
            report = Path(directory) / "TEST-Broken.xml"
            report.write_text("<testsuite>", encoding="utf-8")

            with self.assertRaises(ET.ParseError):
                parse_test_report(report)

    def test_module_descriptor_route_mapping_and_source_counts(self):
        with temporary_directory() as directory:
            root = Path(directory)
            module = root / "erp-app"
            main = module / "src/main/java"
            tests = module / "src/test/java"
            main.mkdir(parents=True)
            tests.mkdir(parents=True)
            descriptor = main / "module-info.java"
            controller = main / "SampleController.java"
            test_source = tests / "SampleTest.java"
            descriptor.write_text("module sample { }\n", encoding="utf-8")
            controller.write_text("@GetMapping(\"/sample\")\nclass SampleController {}\n", encoding="utf-8")
            test_source.write_text("// comment\nclass SampleTest {}\n", encoding="utf-8")

            by_module, routes, descriptors = measure_sources(
                root, [descriptor, controller, test_source]
            )

            self.assertEqual(1, routes)
            self.assertEqual(["erp-app"], descriptors)
            self.assertEqual(2, by_module["erp-app"]["production"].files)
            self.assertEqual(3, by_module["erp-app"]["production"].lines)
            self.assertEqual(1, by_module["erp-app"]["test"].lines)

    def test_coverage_report_reads_line_and_branch_counters(self):
        with temporary_directory() as directory:
            root = Path(directory)
            report = root / "erp-app/target/site/jacoco/jacoco.xml"
            report.parent.mkdir(parents=True)
            report.write_text(
                '<report name="app"><counter type="LINE" missed="2" covered="8"/>'
                '<counter type="BRANCH" missed="3" covered="7"/></report>',
                encoding="utf-8",
            )

            result = coverage_reports(root, ["erp-app"])

            self.assertEqual(1, len(result))
            self.assertEqual("erp-app", result[0].module)
            self.assertEqual((2, 8, 3, 7), (
                result[0].line_missed, result[0].line_covered,
                result[0].branch_missed, result[0].branch_covered,
            ))

    def test_h2_shell_output_returns_exact_runtime_counts(self):
        output = (
            "METRIC | QUANTITY\n"
            "public_base_tables | 254\n"
            "application_tables | 253\n"
            "catalog_sku | 12000\n"
            "crm_account | 8600\n"
            "inventory_movement | 66\n"
            "projects_project | 300\n"
            "projects_task | 600\n"
            "workforce_employee | 300\n"
            "demo_seed_scenario | 26\n"
        )

        result = parse_h2_shell_output(output)

        self.assertEqual(9, len(result))
        self.assertEqual(254, result["public_base_tables"])
        self.assertEqual(253, result["application_tables"])
        self.assertEqual(12_000, result["catalog_sku"])

    def test_h2_database_measurement_rejects_paths_outside_target(self):
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(ValueError):
                database_metrics(Path(directory), "../data/kitchensink")

    def test_percentage_uses_covered_and_missed_counts(self):
        self.assertEqual("80.0%", percentage(8, 2))
        self.assertEqual("n/a", percentage(0, 0))

    def test_migration_table_inventory_deduplicates_names(self):
        with temporary_directory() as directory:
            root = Path(directory)
            first = root / "module/src/main/resources/META-INF/a/db/migration/V1.sql"
            second = root / "module/src/main/resources/META-INF/a/db/migration/V2.sql"
            first.parent.mkdir(parents=True)
            first.write_text("CREATE TABLE demo_a (id BIGINT);\n", encoding="utf-8")
            second.write_text("create table if not exists demo_a (id BIGINT);\n"
                              "CREATE TABLE demo_b (id BIGINT);\n", encoding="utf-8")

            self.assertEqual(["DEMO_A", "DEMO_B"], migration_tables(root, [first, second]))

    def test_documented_demo_profile_table_is_copied_verbatim(self):
        with temporary_directory() as directory:
            root = Path(directory)
            readme = root / "erp-demo-data" / "README.md"
            readme.parent.mkdir(parents=True)
            expected = [
                "| Created records | Small | Standard |",
                "| --- | ---: | ---: |",
                "| SKUs | 1,200 | 12,000 |",
            ]
            readme.write_text("\n".join(expected + ["", "More details."]), encoding="utf-8")

            self.assertEqual(expected, demo_profile_table(root))

    def test_manifest_marks_missing_reports_as_unmeasured(self):
        with temporary_directory() as directory:
            root = Path(directory)
            (root / "erp-app/src/main/java").mkdir(parents=True)
            (root / "erp-app/src/main/java/module-info.java").write_text(
                "module sample { }\n", encoding="utf-8"
            )
            (root / "pom.xml").write_text(
                '<project xmlns="http://maven.apache.org/POM/4.0.0">'
                "<modules><module>erp-app</module></modules></project>",
                encoding="utf-8",
            )
            subprocess.run(["git", "-C", str(root), "init", "-q"], check=True)
            subprocess.run(["git", "-C", str(root), "add", "pom.xml", "erp-app"], check=True)
            subprocess.run([
                "git", "-C", str(root), "-c", "user.name=Test", "-c",
                "user.email=test@example.invalid", "commit", "-qm", "fixture",
            ], check=True)

            manifest = render_manifest(root)

            self.assertIn("Not measured: no XML reports found", manifest)
            self.assertIn("Not measured: no per-module JaCoCo XML reports", manifest)
            self.assertIn("Named-module runtime: not evidenced", manifest)


if __name__ == "__main__":
    unittest.main()