#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Check tracked and non-ignored new files for project licensing metadata."""
import hashlib
import pathlib
import re
import subprocess
import sys
import tomllib
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
IDENTIFIER = "AGPL-3.0-or-later"
REQUIRED = ("LICENSE", "NOTICE.md", "THIRD-PARTY-NOTICES.md", "CONTRIBUTING.md", "REUSE.toml")
HEADERS = {
    ".java": "//", ".sql": "--", ".sh": "#", ".py": "#",
    ".properties": "#", ".yml": "#", ".yaml": "#", ".toml": "#",
    ".css": "/*", ".js": "/*", ".xml": "<!--", ".html": "<!--",
    ".svg": "<!--", ".md": "<!--", ".cmd": "REM",
}
EXCEPTIONS = {
    "LICENSE": "Verbatim FSF license text.",
    "scripts/BOOTSTRAP-LICENSE.txt": "Bootstrap MIT license text.",
    "mvnw": "Apache-licensed Maven Wrapper script.",
    "mvnw.cmd": "Apache-licensed Maven Wrapper script.",
}
HEADER_CANDIDATE = re.compile(
    r"^\s*(?://|--|#|/\*|<!--|(?:@?REM)\s+)\s*SPDX-License-Identifier\b",
    re.IGNORECASE,
)
HEADER_END = {"/*": r"\s*\*/", "<!--": r"\s*-->"}
EXCEPTION_MARKERS = {
    "scripts/BOOTSTRAP-LICENSE.txt": ("The MIT License", "The Bootstrap Authors"),
    "mvnw": ("Apache Maven Wrapper", "Apache License, Version 2.0"),
    "mvnw.cmd": ("Apache Maven Wrapper", "Apache License, Version 2.0"),
}


def annotation_matches(path: str, pattern: str) -> bool:
    """Match REUSE glob stars without letting a single star cross directories."""
    glob = re.escape(pattern).replace(r"\*\*/", r"(?:.*/)?")
    glob = glob.replace(r"\*\*", r".*").replace(r"\*", r"[^/]*")
    return re.fullmatch(glob, path) is not None


def check_header(name: str, text: str, prefix: str, errors: list, label: str = "") -> None:
    lines = text.splitlines()
    candidates = [(index + 1, line)
                  for index, line in enumerate(lines[:25] if name.lower().endswith(".md") else lines)
                  if HEADER_CANDIDATE.match(line)]
    opening = r"(?i:@?REM)\s+" if prefix == "REM" else re.escape(prefix) + r"\s*"
    exact = re.compile(
        r"^\s*" + opening + r"SPDX-License-Identifier:\s*" + re.escape(IDENTIFIER)
        + HEADER_END.get(prefix, "") + r"\s*$",
    )
    location = name + label
    if (len(candidates) != 1 or candidates[0][0] > 25
            or not exact.fullmatch(candidates[0][1])):
        errors.append(f"{location}: expected exactly one correctly formatted {IDENTIFIER} SPDX header in first 25 lines; found {candidates}")
    for index, line in enumerate(lines[:3]):
        if index and line.startswith("#!"):
            errors.append(f"{location}: shebang must remain first")
        if index and line.lstrip().startswith("<?xml"):
            errors.append(f"{location}: XML declaration must remain first")


def main() -> int:
    errors = []
    for path in REQUIRED:
        if not (ROOT / path).is_file():
            errors.append(f"{path}: required licensing document is missing")

    try:
        metadata = tomllib.loads((ROOT / "REUSE.toml").read_text(encoding="utf-8"))
        annotations = metadata.get("annotations", [])
    except (OSError, ValueError) as exc:
        errors.append(f"REUSE.toml: cannot parse metadata: {exc}")
        annotations = []

    result = subprocess.run(
        ["git", "-C", str(ROOT), "ls-files", "-z", "--cached", "--others", "--exclude-standard"],
        check=True, stdout=subprocess.PIPE,
    )
    paths = sorted(set(name.decode("utf-8") for name in result.stdout.split(b"\0") if name))
    for name in paths:
        path = ROOT / name
        if not path.is_file():
            errors.append(f"{name}: tracked file is missing")
            continue
        if name in EXCEPTIONS:
            if name in EXCEPTION_MARKERS:
                try:
                    text = path.read_text(encoding="utf-8-sig")
                    for marker in EXCEPTION_MARKERS[name]:
                        if marker not in text:
                            errors.append(f"{name}: documented third-party exception is missing {marker!r}")
                except UnicodeError as exc:
                    errors.append(f"{name}: cannot read third-party notice: {exc}")
            continue
        suffix = path.suffix.lower()
        prefix = "#" if path.name == ".gitignore" else HEADERS.get(suffix)
        if prefix:
            try:
                text = path.read_text(encoding="utf-8-sig")
            except UnicodeError as exc:
                errors.append(f"{name}: cannot read text: {exc}")
                continue
            check_header(name, text, prefix, errors)
            continue

        matches = []
        for annotation in annotations:
            patterns = annotation.get("path", [])
            patterns = [patterns] if isinstance(patterns, str) else patterns
            if any(annotation_matches(name, pattern) for pattern in patterns):
                matches.append(annotation.get("SPDX-License-Identifier"))
        if matches != [IDENTIFIER]:
            errors.append(f"{name}: expected one {IDENTIFIER} REUSE annotation; found {matches}")

    staged = subprocess.run(
        ["git", "-C", str(ROOT), "diff", "--cached", "--name-only", "--diff-filter=ACMRT", "-z"],
        check=True, stdout=subprocess.PIPE,
    )
    for raw_name in staged.stdout.split(b"\0"):
        if not raw_name:
            continue
        name = raw_name.decode("utf-8")
        path = ROOT / name
        prefix = "#" if path.name == ".gitignore" else HEADERS.get(path.suffix.lower())
        if not prefix or name in EXCEPTIONS:
            continue
        blob = subprocess.run(
            ["git", "-C", str(ROOT), "show", f":{name}"], check=True, stdout=subprocess.PIPE,
        ).stdout
        try:
            text = blob.decode("utf-8-sig")
        except UnicodeError as exc:
            errors.append(f"{name} (staged): cannot read text: {exc}")
            continue
        if not path.is_file() or path.read_bytes() != blob:
            check_header(name, text, prefix, errors, " (staged)")

    readme = ROOT / "README.md"
    if readme.exists() and "owner has not yet selected a license" in readme.read_text(encoding="utf-8").lower():
        errors.append("README.md: obsolete project-wide license declaration")

    license_path = ROOT / "LICENSE"
    if license_path.is_file() and hashlib.sha256(license_path.read_bytes()).hexdigest() != (
            "0d96a4ff68ad6d4b6f1f30f713b18d5184912ba8dd389f86aa7710db079abcb0"):
        errors.append("LICENSE: differs from the verified GNU AGPL v3 text")

    pom = ROOT / "pom.xml"
    if pom.is_file():
        try:
            ns = {"m": "http://maven.apache.org/POM/4.0.0"}
            licenses = ET.parse(pom).findall("./m:licenses/m:license", ns)
            names = [entry.findtext("m:name", namespaces=ns) for entry in licenses]
            if names != ["GNU Affero General Public License v3.0 or later"]:
                errors.append(f"pom.xml: incorrect project license declarations: {names}")
        except ET.ParseError as exc:
            errors.append(f"pom.xml: cannot parse Maven metadata: {exc}")

    for error in errors:
        print(f"ERROR: {error}", file=sys.stderr)
    print(f"License check: {len(paths)} files inspected; {len(errors)} error(s).")
    return bool(errors)


if __name__ == "__main__":
    sys.exit(main())
