#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Measure tracked source, Maven test reports, and JaCoCo reports for a baseline."""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path
from typing import Dict, Iterable, List, Optional, Sequence, Tuple


SOURCE_EXTENSIONS = {
    ".java", ".sql", ".html", ".htm", ".css", ".js", ".properties", ".xml",
    ".yml", ".yaml", ".json", ".sh", ".cmd", ".bat",
}
GENERATED_PARTS = {
    "target", "build", "out", "generated", "generated-sources", "generated-test-sources",
}
BLOCK_COMMENTS = {
    ".java": ("/*", "*/"), ".js": ("/*", "*/"), ".css": ("/*", "*/"),
    ".sql": ("/*", "*/"), ".html": ("<!--", "-->"), ".htm": ("<!--", "-->"),
    ".xml": ("<!--", "-->"),
}
LINE_COMMENTS = {
    ".java": ("//",), ".js": ("//",), ".sql": ("--",),
    ".properties": ("#", "!"), ".yml": ("#",), ".yaml": ("#",),
    ".sh": ("#",),
    ".html": ("<!--",), ".htm": ("<!--",), ".xml": ("<!--",),
}
ROUTE_ANNOTATION = re.compile(r"@(?:Get|Post|Put|Delete|Patch|Request)Mapping\b")
CREATE_TABLE = re.compile(
    r"^\s*CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?[\"`]?([A-Za-z][A-Za-z0-9_]*)",
    re.IGNORECASE | re.MULTILINE,
)
DATABASE_METRICS = (
    "public_base_tables", "application_tables", "catalog_sku", "crm_account",
    "inventory_movement", "projects_project", "projects_task", "workforce_employee",
    "demo_seed_scenario",
)
DATABASE_SQL = (
    "SELECT 'public_base_tables' AS metric, COUNT(*) AS quantity "
    "FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA='PUBLIC' AND TABLE_TYPE='BASE TABLE' "
    "UNION ALL SELECT 'application_tables', COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
    "WHERE TABLE_SCHEMA='PUBLIC' AND TABLE_TYPE='BASE TABLE' "
    "AND UPPER(TABLE_NAME) <> 'FLYWAY_SCHEMA_HISTORY' "
    "UNION ALL SELECT 'catalog_sku', COUNT(*) FROM catalog_sku "
    "UNION ALL SELECT 'crm_account', COUNT(*) FROM crm_account "
    "UNION ALL SELECT 'inventory_movement', COUNT(*) FROM inventory_movement "
    "UNION ALL SELECT 'projects_project', COUNT(*) FROM projects_project "
    "UNION ALL SELECT 'projects_task', COUNT(*) FROM projects_task "
    "UNION ALL SELECT 'workforce_employee', COUNT(*) FROM workforce_employee "
    "UNION ALL SELECT 'demo_seed_scenario', COUNT(*) FROM demo_seed_scenario"
)


@dataclass
class SourceCount:
    files: int = 0
    lines: int = 0


@dataclass
class TestReport:
    path: Path
    suite: str
    tests: int
    failures: int
    errors: int
    skipped: int
    seconds: float

    @property
    def executed(self) -> int:
        return max(0, self.tests - self.skipped)

    @property
    def passed(self) -> int:
        return max(0, self.executed - self.failures - self.errors)


@dataclass
class CoverageReport:
    module: str
    line_missed: int
    line_covered: int
    branch_missed: int
    branch_covered: int


class MeasurementError(ValueError):
    """Raised when baseline evidence is incomplete or cannot be measured safely."""


def repository_root(start: Path) -> Path:
    result = subprocess.run(
        ["git", "-C", str(start), "rev-parse", "--show-toplevel"],
        check=True, capture_output=True, text=True,
    )
    return Path(result.stdout.strip()).resolve()


def tracked_files(root: Path) -> List[Path]:
    result = subprocess.run(
        ["git", "-C", str(root), "ls-files", "-z"],
        check=True, capture_output=True,
    )
    return [root / item.decode("utf-8") for item in result.stdout.split(b"\0") if item]


def source_kind(path: Path, root: Path) -> Optional[str]:
    relative = path.relative_to(root)
    if path.suffix.lower() not in SOURCE_EXTENSIONS:
        return None
    if any(part in GENERATED_PARTS for part in relative.parts):
        return None
    parts = relative.parts
    for index, part in enumerate(parts[:-1]):
        if part != "src" or index + 1 >= len(parts):
            continue
        source_set = parts[index + 1]
        if source_set == "main":
            return "production"
        if source_set in {"test", "integrationTest", "testFixtures"}:
            return "test"
    return None


def _is_command_comment(line: str, suffix: str) -> bool:
    stripped = line.lstrip()
    if suffix not in {".cmd", ".bat"}:
        return False
    return stripped.startswith("::") or stripped.lower().startswith("rem ") or stripped.lower() == "rem"


def _line_has_code(
    line: str, suffix: str, block_end: Optional[str], quote: Optional[str]
) -> Tuple[bool, Optional[str], Optional[str]]:
    if _is_command_comment(line, suffix):
        return False, block_end, quote

    block_pair = BLOCK_COMMENTS.get(suffix)
    block_start = block_pair[0] if block_pair else None
    block_close = block_pair[1] if block_pair else None
    line_markers = LINE_COMMENTS.get(suffix, ())
    code = False
    index = 0

    while index < len(line):
        if block_end:
            close_at = line.find(block_end, index)
            if close_at < 0:
                return code, block_end, quote
            index = close_at + len(block_end)
            block_end = None
            continue

        if quote:
            delimiter = quote
            if line.startswith(delimiter, index):
                code = True
                if delimiter in {"'", '"'} and line.startswith(delimiter + delimiter, index):
                    index += 2
                    continue
                index += len(delimiter)
                quote = None
                continue
            if not line[index].isspace():
                code = True
            if line[index] == "\\":
                index += 2
            else:
                index += 1
            continue

        if block_start and line.startswith(block_start, index):
            block_end = block_close
            index += len(block_start)
            continue

        if suffix == ".java" and line.startswith('"""', index):
            quote = '"""'
            code = True
            index += 3
            continue

        if line_markers and any(line.startswith(marker, index) for marker in line_markers):
            if suffix in {".properties", ".yml", ".yaml"} and line[:index].strip():
                pass
            elif suffix in {".sh", ".cmd", ".bat"} and line[:index].strip():
                if not line[index - 1].isspace():
                    code = True
                    index += 1
                    continue
            else:
                return code, block_end, quote

        character = line[index]
        if character in {"'", '"'}:
            quote = character
            code = True
            index += 1
            continue
        if not character.isspace():
            code = True
        index += 1

    return code, block_end, quote


def count_source_lines(path: Path) -> int:
    suffix = path.suffix.lower()
    block_end = None
    quote = None
    count = 0
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        has_code, block_end, quote = _line_has_code(line, suffix, block_end, quote)
        if has_code:
            count += 1
    return count


def measure_sources(
    root: Path, files: Iterable[Path]
) -> Tuple[Dict[str, Dict[str, SourceCount]], int, List[str]]:
    by_module: Dict[str, Dict[str, SourceCount]] = {}
    descriptors = set()
    route_count = 0
    for path in files:
        kind = source_kind(path, root)
        if kind is None or not path.is_file():
            continue
        module = path.relative_to(root).parts[0]
        counts = by_module.setdefault(module, {"production": SourceCount(), "test": SourceCount()})
        counts[kind].files += 1
        counts[kind].lines += count_source_lines(path)
        relative = path.relative_to(root)
        if relative.parts[-4:] == ("src", "main", "java", "module-info.java"):
            descriptors.add(module)
        if kind == "production" and path.suffix.lower() == ".java":
            route_count += len(ROUTE_ANNOTATION.findall(path.read_text(encoding="utf-8", errors="replace")))
    return by_module, route_count, sorted(descriptors)


def maven_modules(root: Path) -> List[str]:
    pom = ET.parse(str(root / "pom.xml")).getroot()
    namespace = "{http://maven.apache.org/POM/4.0.0}"
    modules = pom.find(namespace + "modules")
    if modules is None:
        return []
    return [item.text.strip() for item in modules.findall(namespace + "module") if item.text]


def _local_name(tag: str) -> str:
    return tag.rsplit("}", 1)[-1]


def parse_test_report(path: Path) -> TestReport:
    root = ET.parse(str(path)).getroot()
    cases = [element for element in root.iter() if _local_name(element.tag) == "testcase"]

    def case_count(child_name: str) -> int:
        return sum(
            1 for case in cases
            if any(_local_name(child.tag) == child_name for child in case)
        )

    def number(attribute: str, fallback: int) -> int:
        value = root.attrib.get(attribute)
        return int(value) if value is not None else fallback

    suite_name = path.stem[5:] if path.stem.startswith("TEST-") else path.stem
    suite = root.attrib.get("name", suite_name)
    return TestReport(
        path=path,
        suite=suite,
        tests=number("tests", len(cases)),
        failures=number("failures", case_count("failure")),
        errors=number("errors", case_count("error")),
        skipped=number("skipped", case_count("skipped")),
        seconds=float(root.attrib.get("time", "0")),
    )


def test_reports(root: Path, modules: Iterable[str]) -> Dict[str, List[TestReport]]:
    reports = {"Surefire": [], "Failsafe": []}
    for module in modules:
        target = root / module / "target"
        for label, directory in (("Surefire", "surefire-reports"), ("Failsafe", "failsafe-reports")):
            for path in sorted((target / directory).glob("TEST-*.xml")):
                reports[label].append(parse_test_report(path))
    return reports


def coverage_reports(root: Path, modules: Iterable[str]) -> List[CoverageReport]:
    reports = []
    for module in modules:
        path = root / module / "target" / "site" / "jacoco" / "jacoco.xml"
        if not path.is_file():
            continue
        xml = ET.parse(str(path)).getroot()
        counters = {
            child.attrib.get("type"): child
            for child in xml
            if _local_name(child.tag) == "counter"
        }
        line = counters.get("LINE")
        branch = counters.get("BRANCH")
        if line is None or branch is None:
            continue
        reports.append(CoverageReport(
            module=module,
            line_missed=int(line.attrib["missed"]),
            line_covered=int(line.attrib["covered"]),
            branch_missed=int(branch.attrib["missed"]),
            branch_covered=int(branch.attrib["covered"]),
        ))
    return reports


def migration_tables(root: Path, files: Iterable[Path]) -> List[str]:
    tables = set()
    for path in files:
        relative = path.relative_to(root).as_posix().lower()
        if path.suffix.lower() != ".sql" or "/db/migration/" not in relative:
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        tables.update(match.group(1).upper() for match in CREATE_TABLE.finditer(text))
    return sorted(tables)


def demo_profile_table(root: Path) -> List[str]:
    readme = root / "erp-demo-data" / "README.md"
    if not readme.is_file():
        return []
    lines = readme.read_text(encoding="utf-8").splitlines()
    for index, line in enumerate(lines):
        if line.startswith("| Created records |"):
            table = []
            for row in lines[index:]:
                if not row.startswith("|"):
                    break
                table.append(row)
            return table
    return []


def parse_h2_shell_output(output: str) -> Dict[str, int]:
    values = {}
    for line in output.splitlines():
        if "|" not in line:
            continue
        name, value = line.split("|", 1)
        metric = name.strip().strip("'").lower()
        value = value.strip()
        if metric in DATABASE_METRICS and value.isdecimal():
            values[metric] = int(value)
    missing = sorted(set(DATABASE_METRICS) - values.keys())
    if missing:
        raise MeasurementError("H2 query did not return expected counts: {}".format(", ".join(missing)))
    return values


def database_metrics(root: Path, database_name: str) -> Dict[str, int]:
    if not re.fullmatch(r"[A-Za-z0-9_-]+", database_name):
        raise MeasurementError("database name must use only letters, digits, underscores, and hyphens")
    target_directory = (root / "erp-app" / "target").resolve()
    try:
        target_directory.relative_to(root.resolve())
    except ValueError as error:
        raise MeasurementError("erp-app/target resolves outside this worktree") from error
    database_path = target_directory / database_name
    database_file = Path(str(database_path) + ".mv.db")
    if not database_file.is_file():
        raise MeasurementError("H2 database does not exist under erp-app/target: {}".format(database_name))
    try:
        database_file.resolve().relative_to(target_directory)
    except ValueError as error:
        raise MeasurementError("H2 database file resolves outside erp-app/target") from error
    jars = sorted((root / "erp-app" / "target" / "distribution" / "lib").glob("h2-*.jar"))
    if len(jars) != 1:
        raise MeasurementError("expected one packaged H2 jar; run the distribution build first")
    java = Path(os.environ["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java") \
        if os.environ.get("JAVA_HOME") else "java"
    url = "jdbc:h2:file:{};IFEXISTS=TRUE;ACCESS_MODE_DATA=r;DB_CLOSE_ON_EXIT=FALSE".format(database_path)
    result = subprocess.run(
        [str(java), "-cp", str(jars[0]), "org.h2.tools.Shell", "-url", url,
         "-user", "sa", "-sql", DATABASE_SQL],
        capture_output=True, text=True,
    )
    if result.returncode != 0:
        raise MeasurementError("cannot query H2; stop the app and check the database: {}".format(result.stderr.strip()))
    return parse_h2_shell_output(result.stdout)


def git_value(root: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", "-C", str(root), *args], check=True, capture_output=True, text=True,
    )
    return result.stdout.strip()


def summarize(reports: Sequence[TestReport]) -> Dict[str, int]:
    return {
        "reports": len(reports),
        "tests": sum(report.tests for report in reports),
        "executed": sum(report.executed for report in reports),
        "passed": sum(report.passed for report in reports),
        "failures": sum(report.failures for report in reports),
        "errors": sum(report.errors for report in reports),
        "skipped": sum(report.skipped for report in reports),
    }


def percentage(covered: int, missed: int) -> str:
    total = covered + missed
    return "n/a" if total == 0 else "{:.1f}%".format(100.0 * covered / total)


def render_manifest(
    root: Path, source_revision: Optional[str] = None, database_name: Optional[str] = None
) -> str:
    files = tracked_files(root)
    modules = maven_modules(root)
    by_module, route_count, jpms_modules = measure_sources(root, files)
    reactor_descriptors = sorted(set(jpms_modules).intersection(modules))
    standalone_descriptors = sorted(set(jpms_modules).difference(modules))
    reports = test_reports(root, modules)
    coverage = coverage_reports(root, modules)
    tables = migration_tables(root, files)
    profile_table = demo_profile_table(root)
    database = database_metrics(root, database_name) if database_name else None
    revision_spec = (source_revision or "HEAD") + "^{commit}"
    revision = git_value(root, "rev-parse", "--short=12", "--verify", revision_spec)
    branch = git_value(root, "branch", "--show-current") or "detached"
    dirty = bool(git_value(root, "status", "--porcelain", "--untracked-files=all"))

    production = SourceCount(
        sum(item["production"].files for item in by_module.values()),
        sum(item["production"].lines for item in by_module.values()),
    )
    test_source = SourceCount(
        sum(item["test"].files for item in by_module.values()),
        sum(item["test"].lines for item in by_module.values()),
    )
    line_covered = sum(report.line_covered for report in coverage)
    line_missed = sum(report.line_missed for report in coverage)
    branch_covered = sum(report.branch_covered for report in coverage)
    branch_missed = sum(report.branch_missed for report in coverage)

    lines = [
        "# Baseline manifest",
        "",
        "Generated by `scripts/measure_baseline.py`; repeat after `./mvnw clean verify`.",
        "",
        "| Measurement | Result |",
        "| --- | --- |",
        "| Source revision / branch | `{}` / `{}` |".format(revision, branch),
        "| Working tree before output | {} |".format("dirty" if dirty else "clean"),
        "| Maven reactor modules | {} |".format(len(modules)),
        "| JPMS descriptors | {} |".format(len(jpms_modules)),
        "| JPMS descriptors registered in reactor | {} |".format(len(reactor_descriptors)),
        "| JPMS descriptors outside reactor | {}{} |".format(
            len(standalone_descriptors),
            " (`{}`)".format("`, `".join(standalone_descriptors)) if standalone_descriptors else "",
        ),
        "| Production source | {} nonblank, non-comment lines in {} tracked files |".format(production.lines, production.files),
        "| Test source | {} nonblank, non-comment lines in {} tracked files |".format(test_source.lines, test_source.files),
        "| Declared HTTP mapping annotations | {} (inventory only; not proof each route works) |".format(route_count),
        "",
        "Production/test line counts include tracked source under `src/main` and `src/test`, "
        "exclude generated directories, blank lines, and comment-only lines, and count lines "
        "containing both code and comments as source. Python measurement tooling is excluded.",
        "",
        "## Source by Maven module",
        "",
        "| Module | Production files / LOC | Test files / LOC |",
        "| --- | ---: | ---: |",
    ]
    for module in sorted(by_module):
        values = by_module[module]
        lines.append("| `{}` | {} / {} | {} / {} |".format(
            module, values["production"].files, values["production"].lines,
            values["test"].files, values["test"].lines,
        ))

    lines.extend(["", "## Test results", "", "| Test type | Reports | Discovered | Executed | Passed | Failures | Errors | Skipped |", "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |"])
    for label in ("Surefire", "Failsafe"):
        if not reports[label]:
            lines.append("| {} | Not measured: no XML reports found | — | — | — | — | — | — |".format(label))
            continue
        result = summarize(reports[label])
        lines.append("| {} | {} | {} | {} | {} | {} | {} | {} |".format(
            label, result["reports"], result["tests"], result["executed"], result["passed"],
            result["failures"], result["errors"], result["skipped"],
        ))
    all_reports = reports["Surefire"] + reports["Failsafe"]
    if all_reports:
        total = summarize(all_reports)
        lines.append("| **Total** | **{}** | **{}** | **{}** | **{}** | **{}** | **{}** | **{}** |".format(
            total["reports"], total["tests"], total["executed"], total["passed"],
            total["failures"], total["errors"], total["skipped"],
        ))
    else:
        lines.append("| **Total** | **Not measured** | **—** | **—** | **—** | **—** | **—** | **—** |")
    lines.extend(["", "Skipped tests are discovered but not counted as executed. These values come from "
                  "XML reports in the registered Maven reactor only; missing reports are not inferred.",
                  "", "## Coverage", ""])
    if coverage:
        lines.extend([
            "Combined line coverage: **{}** ({} covered / {} total); branch coverage: **{}** "
            "({} covered / {} total) across {} modules with per-module JaCoCo XML.".format(
                percentage(line_covered, line_missed), line_covered, line_covered + line_missed,
                percentage(branch_covered, branch_missed), branch_covered,
                branch_covered + branch_missed, len(coverage),
            ),
            "",
            "| Module | Lines | Branches |",
            "| --- | ---: | ---: |",
        ])
        for report in coverage:
            lines.append("| `{}` | {} | {} |".format(
                report.module,
                percentage(report.line_covered, report.line_missed),
                percentage(report.branch_covered, report.branch_missed),
            ))
        missing_coverage = sorted(set(modules) - {report.module for report in coverage})
        if missing_coverage:
            lines.append("Modules without per-module JaCoCo XML: {}.".format(
                ", ".join("`{}`".format(module) for module in missing_coverage)
            ))
    else:
        lines.append("Not measured: no per-module JaCoCo XML reports were found. Run `./mvnw clean verify`.")

    distribution = [
        report for report in reports["Failsafe"]
        if "DistributionIT" in report.suite or "DistributionIT" in report.path.name
    ]
    lines.extend(["", "## Runtime and data evidence", ""])
    if distribution:
        result = summarize(distribution)
        lines.append("Named-module distribution test (`DistributionIT`): {} discovered, {} passed, "
                     "{} failures, {} errors, {} skipped.".format(
                         result["tests"], result["passed"], result["failures"],
                         result["errors"], result["skipped"],
                     ))
    else:
        lines.append("Named-module runtime: not evidenced by a `DistributionIT` Failsafe report.")
    lines.append("HTTP handler mappings declared in tracked Java source: {}; mapping counts do not "
                 "establish working behavior. Passing MVC/`DistributionIT` tests are the route evidence.".format(route_count))
    lines.append("Unique `CREATE TABLE` names in tracked Flyway SQL: {}.".format(len(tables)))
    if database:
        lines.extend([
            "",
            "Read-only metadata/count query on the closed H2 file `erp-app/target/{}.mv.db`:".format(database_name),
            "",
            "| Metric | Count |",
            "| --- | ---: |",
            "| Public base tables (including Flyway history) | {} |".format(database["public_base_tables"]),
            "| Application base tables (excluding Flyway history) | {} |".format(database["application_tables"]),
            "| Catalog SKUs | {} |".format(database["catalog_sku"]),
            "| CRM accounts (customers + suppliers) | {} |".format(database["crm_account"]),
            "| Inventory movements | {} |".format(database["inventory_movement"]),
            "| Projects / planned tasks | {} / {} |".format(
                database["projects_project"], database["projects_task"]
            ),
            "| Workforce employees | {} |".format(database["workforce_employee"]),
            "| Guided demo scenarios | {} |".format(database["demo_seed_scenario"]),
            "",
            "The reader uses H2 `IFEXISTS` and read-only mode; the database must be under `erp-app/target` "
            "and the application must be stopped. It does not create, mutate, or reset the database.",
        ])
    else:
        lines.append("Live H2 tables and dataset counts: not measured; pass `--database-name` for a closed "
                     "disposable database under `erp-app/target`.")
    if profile_table:
        lines.extend(["", "Documented demo profile counts (the relevant profile integration tests "
                      "must also pass):", "", *profile_table])
    else:
        lines.append("Demo dataset counts: not available in `erp-demo-data/README.md`.")
    lines.extend([
        "",
        "## Limitations",
        "",
        "This script does not infer release readiness, financial reconciliation, or unresolved "
        "business limitations. Review [`docs/agents/integration/status.md`](agents/integration/status.md) "
        "and the Integration handoff for those claims. A measurement is only as current as the "
        "Maven reports and source revision recorded above.",
        "",
        "## Reproduce",
        "",
        "Select JDK 25, then run the clean Maven verification before measuring. Python 3 uses only "
        "its standard library. Run the unfiltered reactor command: filtered test reruns replace "
        "report XML and produce partial test counts. To include H2 counts, seed a disposable "
        "file-backed database under `erp-app/target`, stop the app, and pass its basename; never "
        "use the normal demo database. To reproduce an existing source revision, pass its recorded SHA.",
        "",
        "```sh",
        "./mvnw -B clean verify",
        "PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts -p 'test_measure_baseline.py' -v",
        "python3 scripts/measure_baseline.py --database-name baseline-example --output docs/baseline-manifest.md",
        "```",
        "",
        "On Windows, use `mvnw.cmd -B clean verify`, `py -3 -m unittest discover -s scripts -p "
        "\"test_measure_baseline.py\" -v`, and `py -3 scripts\\measure_baseline.py "
        "--database-name baseline-example --output docs\\baseline-manifest.md`.",
        "",
    ])
    return "\n".join(lines)


def main(argv: Optional[Sequence[str]] = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1],
                        help="repository worktree (defaults to this script's parent repository)")
    parser.add_argument("--source-revision", help="record this tested source SHA instead of current HEAD")
    parser.add_argument("--database-name", help="query a closed H2 file named under erp-app/target")
    parser.add_argument("--output", type=Path, help="write Markdown to this path instead of stdout")
    args = parser.parse_args(argv)
    try:
        root = repository_root(args.root.resolve())
        manifest = render_manifest(root, args.source_revision, args.database_name)
        if args.output:
            output = args.output if args.output.is_absolute() else root / args.output
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_text(manifest, encoding="utf-8")
        else:
            sys.stdout.write(manifest)
    except (OSError, subprocess.CalledProcessError, ET.ParseError, ValueError) as error:
        print("Baseline measurement failed: {}".format(error), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())