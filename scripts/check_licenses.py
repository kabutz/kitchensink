#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Check tracked and non-ignored new files for project licensing metadata."""
import hashlib
import io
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
    "erp-platform/src/main/resources/static/kitchensink/fonts/inter-latin-variable.woff2":
        "Inter font subset under OFL-1.1; see REUSE.toml and THIRD-PARTY-NOTICES.md.",
    "erp-platform/src/main/resources/static/kitchensink/fonts/inter-latin-ext-variable.woff2":
        "Inter font subset under OFL-1.1; see REUSE.toml and THIRD-PARTY-NOTICES.md.",
}
THIRD_PARTY_TEXTS = {
    "third-party/licenses/Apache-2.0.txt": "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30",
    "third-party/licenses/Classpath-exception-2.0.txt": "f36ecd7d28dc3c49854d3908a3824696972aed34f5ffe426174f35fb03c5f194",
    "third-party/licenses/EPL-1.0.txt": "f3d8dc494be2e7ea9cd31ac2fb902e35dce7ff8181b9b30d05861b47c339cb25",
    "third-party/licenses/EPL-2.0.txt": "61616a4066701bc7888ad910de1633dbc55eb4d4d30d930feef55afb9492e33c",
    "third-party/licenses/GPL-2.0-only.txt": "edaef632cbb643e4e7a221717a6c441a4c1a7c918e6e4d56debc3d8739b233f6",
    "third-party/licenses/H2-2.5.252-CompressLZF-NOTICE.txt": "a3b99f87a3547ad6fe9ec0b8e3d88904687e99aabfd5ffed8958fbef5c03dbe0",
    "third-party/licenses/H2-2.5.252-LICENSE.html": "c8924a26500183c3015079c93e1f40f48d05f0b09da40257c558f25c40894e13",
    "third-party/licenses/LGPL-2.1-only.txt": "20e50fe7aae3e56378ebf0417d9de904f55a0e61e4df315333e632a4d3555d95",
    "third-party/licenses/Inter-4.1-OFL-1.1.txt": "262481e844521b326f5ecd053e59b98c8b2da78c8ee1bdbb6e8174305e54935a",
    "third-party/licenses/Logback-1.6.6-LICENSE.txt": "9224b901579a551596e2a6f0b3488ce833f557bd1c83179858081a0f16a19209",
    "third-party/licenses/Micrometer-1.18.0-InternalLogger-NOTICE.txt": "5186261bd2c0f66d7587bba52041e6e27cfaa60d130abae8687048e8f5551177",
    "third-party/licenses/MPL-2.0.txt": "fab3dd6bdab226f1c08630b1dd917e11fcb4ec5e1e020e2c16f83a0a13863e85",
    "third-party/licenses/Normalize-css-MIT.txt": "89a9a9ace8be9e79bdc962823479bf980e4a14777ebe51b37e669f658e6f25ef",
    "third-party/licenses/Popper-2.11.8-MIT.txt": "bf67e2c9b7974543bb18ced3a0b37f53729aaff953b442dd89a3adaf90fd93e8",
    "third-party/licenses/RFS-10.0.0-MIT.txt": "2454fbcb6b3c56f8487847d0959b3e97da89b213704f5fefdbfc4294e788d667",
    "third-party/licenses/Spring-Framework-7.1.0-Cglib-ASM-NOTICE.txt": "c6ecaa489a6af350373193b767f7d7a16a70eb57a1047914225c528279c98e9d",
    "third-party/licenses/Spring-Framework-7.1.0-LICENSE.txt": "222dd5e84501f80ca9e334f843659471001c40762073efc29f351e2d53e57e38",
    "third-party/licenses/Spring-Framework-7.1.0-NOTICE.txt": "c714832cdf3e34fedf69c4b04653b1fffa36852b3c031458ff95ef2d7c0d34a8",
    "third-party/licenses/Spring-Security-7.2.0-BCrypt-NOTICE.txt": "e10fc8bf13ef3a5924c92300398ad795f17159984f76344523aaa4908c6ca684",
    "third-party/licenses/Thymeleaf-NOTICE.txt": "c940b6d5fba859e2773fb9568f6b3c328a396684b65dae023fb3f38ee5b0f3b3",
    "third-party/licenses/Tomcat-11.0.27-LICENSE.txt": "8c39166d578175fb936229613e48de47d9e494b8c7c2fda6da717a1be29c8724",
    "third-party/licenses/Tomcat-11.0.27-NOTICE.txt": "234d3234bb332895157270092fa2a11e80aa0b3d70d59e13de0eed4c2adb1790",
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


def inspect_files(paths: list[str], read_file, errors: list[str], label: str = "") -> None:
    def read(name: str) -> bytes | None:
        try:
            return read_file(name)
        except OSError as exc:
            errors.append(f"{name}{label}: cannot read file: {exc}")
            return None

    for path in (*REQUIRED, *THIRD_PARTY_TEXTS):
        if path not in paths:
            errors.append(f"{path}{label}: required licensing document is missing")

    try:
        raw_metadata = read("REUSE.toml")
        if raw_metadata is None:
            raise ValueError("metadata is missing")
        metadata = tomllib.loads(raw_metadata.decode("utf-8-sig"))
        annotations = metadata.get("annotations", [])
        if metadata.get("version") != 1 or not isinstance(annotations, list):
            raise ValueError("expected version 1 and an annotations array")
        for annotation in annotations:
            patterns = annotation.get("path") if isinstance(annotation, dict) else None
            if not (isinstance(patterns, str) or
                    isinstance(patterns, list) and all(isinstance(p, str) for p in patterns)):
                raise ValueError("annotation path must be a string or list of strings")
    except (UnicodeError, ValueError) as exc:
        errors.append(f"REUSE.toml{label}: cannot parse metadata: {exc}")
        annotations = []

    for name in paths:
        path = pathlib.PurePosixPath(name)
        data = read(name)
        if data is None:
            continue
        if name in THIRD_PARTY_TEXTS:
            if hashlib.sha256(data).hexdigest() != THIRD_PARTY_TEXTS[name]:
                errors.append(f"{name}{label}: third-party text differs from the verified original")
            continue
        if name in EXCEPTIONS:
            if name in EXCEPTION_MARKERS:
                try:
                    text = data.decode("utf-8-sig")
                    for marker in EXCEPTION_MARKERS[name]:
                        if marker not in text:
                            errors.append(f"{name}{label}: documented third-party exception is missing {marker!r}")
                except UnicodeError as exc:
                    errors.append(f"{name}{label}: cannot read third-party notice: {exc}")
            continue
        suffix = path.suffix.lower()
        prefix = "#" if path.name == ".gitignore" else HEADERS.get(suffix)
        if prefix:
            try:
                text = data.decode("utf-8-sig")
            except UnicodeError as exc:
                errors.append(f"{name}{label}: cannot read text: {exc}")
                continue
            check_header(name, text, prefix, errors, label)
            continue

        matches = []
        for annotation in annotations:
            patterns = annotation.get("path", [])
            patterns = [patterns] if isinstance(patterns, str) else patterns
            if any(annotation_matches(name, pattern) for pattern in patterns):
                matches.append(annotation.get("SPDX-License-Identifier"))
        if matches != [IDENTIFIER]:
            errors.append(f"{name}{label}: expected one {IDENTIFIER} REUSE annotation; found {matches}")

    if "README.md" in paths:
        data = read("README.md")
        try:
            if data is not None and "owner has not yet selected a license" in data.decode("utf-8").lower():
                errors.append(f"README.md{label}: obsolete project-wide license declaration")
        except UnicodeError as exc:
            errors.append(f"README.md{label}: cannot read text: {exc}")

    if "LICENSE" in paths:
        data = read("LICENSE")
        if data is not None and hashlib.sha256(data).hexdigest() != (
                "0d96a4ff68ad6d4b6f1f30f713b18d5184912ba8dd389f86aa7710db079abcb0"):
            errors.append(f"LICENSE{label}: differs from the verified GNU AGPL v3 text")

    if "pom.xml" in paths:
        try:
            data = read("pom.xml")
            if data is None:
                return
            ns = {"m": "http://maven.apache.org/POM/4.0.0"}
            licenses = ET.fromstring(data).findall("./m:licenses/m:license", ns)
            declarations = [(entry.findtext("m:name", namespaces=ns),
                             entry.findtext("m:url", namespaces=ns),
                             entry.findtext("m:distribution", namespaces=ns))
                            for entry in licenses]
            expected = [("GNU Affero General Public License v3.0 or later",
                         "https://www.gnu.org/licenses/agpl-3.0.html", "repo")]
            if declarations != expected:
                errors.append(f"pom.xml{label}: incorrect project license declarations: {declarations}")
        except ET.ParseError as exc:
            errors.append(f"pom.xml{label}: cannot parse Maven metadata: {exc}")


def staged_files() -> dict[str, bytes]:
    result = subprocess.run(
        ["git", "-C", str(ROOT), "ls-files", "--stage", "-z"],
        check=True, stdout=subprocess.PIPE,
    )
    entries = []
    for entry in result.stdout.split(b"\0"):
        if entry:
            info, name = entry.split(b"\t", 1)
            mode, oid, stage = info.split()
            if stage != b"0" or mode not in (b"100644", b"100755"):
                raise ValueError(f"{name.decode('utf-8')}: unsupported index entry {info.decode()}")
            entries.append((name.decode("utf-8"), oid))
    result = subprocess.run(
        ["git", "-C", str(ROOT), "cat-file", "--batch"], check=True,
        input=b"".join(oid + b"\n" for _, oid in entries), stdout=subprocess.PIPE,
    )
    stream = io.BytesIO(result.stdout)
    files = {}
    for name, oid in entries:
        header = stream.readline().split()
        if len(header) != 3 or header[0] != oid or header[1] != b"blob":
            raise ValueError(f"{name}: cannot read staged blob")
        size = int(header[2])
        content = stream.read(size)
        if len(content) != size or stream.read(1) != b"\n":
            raise ValueError(f"{name}: truncated staged blob")
        files[name] = content
    return files


def main() -> int:
    errors = []
    result = subprocess.run(
        ["git", "-C", str(ROOT), "ls-files", "-z", "--cached", "--others", "--exclude-standard"],
        check=True, stdout=subprocess.PIPE,
    )
    paths = sorted(set(name.decode("utf-8") for name in result.stdout.split(b"\0") if name))
    inspect_files(paths, lambda name: (ROOT / name).read_bytes(), errors)

    staged = subprocess.run(
        ["git", "-C", str(ROOT), "diff", "--cached", "--name-only", "-z"],
        check=True, stdout=subprocess.PIPE,
    )
    if staged.stdout:
        try:
            files = staged_files()
            inspect_files(sorted(files), files.get, errors, " (staged)")
        except ValueError as exc:
            errors.append(f"Git index: {exc}")

    for error in errors:
        print(f"ERROR: {error}", file=sys.stderr)
    print(f"License check: {len(paths)} files inspected; {len(errors)} error(s).")
    return bool(errors)


if __name__ == "__main__":
    sys.exit(main())
