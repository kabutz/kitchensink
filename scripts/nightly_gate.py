#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Change gate of the nightly verification: run only when a build input changed since the last success."""

from __future__ import annotations

import argparse
import os
import subprocess
import sys
from typing import Iterable, Optional, Tuple

# Non-code files that tests or the license gate read: DistributionIT (LICENSE, THIRD-PARTY-NOTICES.md, the four
# docs/third-party-*inventory/notices files, third-party/licenses), the erp-app distribution assembly (NOTICE.md,
# CONTRIBUTING.md, docs/third-party-compatibility.md), ModuleRegistrationConsistencyTest (docs/module-dependencies.md),
# scripts/check_licenses.py (REQUIRED files, REUSE.toml, README.md) and scripts/test_agent_roles.py (AGENTS.md, specs/agents).
EXACT = {
    "mvnw", "mvnw.cmd", "LICENSE", "NOTICE.md", "THIRD-PARTY-NOTICES.md", "CONTRIBUTING.md", "REUSE.toml",
    "README.md", "AGENTS.md", "docs/module-dependencies.md",
}
PREFIXES = (".mvn/", "scripts/", ".github/workflows/", "third-party/", "specs/agents/", "specs/qa/")


def is_build_input(path: str) -> bool:
    """Return True when a changed repository path can change the outcome of the nightly verification."""
    if path in EXACT or path.startswith(PREFIXES):
        return True
    if path.endswith(".java") or path == "pom.xml" or path.endswith("/pom.xml"):
        return True
    padded = "/" + path
    if "/src/main/resources/" in padded or "/src/test/resources/" in padded:
        return True
    name = path.rsplit("/", 1)[-1]
    return path.startswith("docs/") and "/" not in path[5:] and name.startswith("third-party-") and name.endswith(".md")


def decide(last_success: Optional[str], head: str, changed: Iterable[str], force: bool = False) -> Tuple[bool, str]:
    """Return (run, reason). With no earlier success, or when forced, the heavy job always runs."""
    if force:
        return True, "forced by workflow_dispatch input"
    if not last_success:
        return True, "no earlier successful run"
    if last_success == head:
        return False, "head is the last successfully verified commit"
    relevant = sorted(path for path in changed if is_build_input(path))
    if relevant:
        shown = ", ".join(relevant[:10]) + (" ..." if len(relevant) > 10 else "")
        return True, f"{len(relevant)} build input(s) changed since {last_success[:10]}: {shown}"
    return False, f"no build input changed since {last_success[:10]}"


def changed_paths(last_success: str, head: str) -> Optional[list]:
    """Paths changed between two commits, or None when the earlier commit is not in the fetched history."""
    result = subprocess.run(["git", "diff", "--name-only", f"{last_success}..{head}"], capture_output=True, text=True)
    return None if result.returncode != 0 else [line for line in result.stdout.splitlines() if line]


def main(argv: Optional[list] = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--head", required=True)
    parser.add_argument("--last-success", default="")
    parser.add_argument("--force", action="store_true")
    parser.add_argument("--changed-file", help="read changed paths from this file instead of git (tests)")
    args = parser.parse_args(argv)
    paths: list = []
    if args.changed_file:
        with open(args.changed_file, encoding="utf-8") as handle:
            paths = [line.strip() for line in handle if line.strip()]
    elif args.last_success and not args.force and args.last_success != args.head:
        found = changed_paths(args.last_success, args.head)
        if found is None:  # history rewritten or too shallow: verify rather than skip
            run, reason = True, "earlier successful commit not found in history"
            return emit(run, reason)
        paths = found
    run, reason = decide(args.last_success or None, args.head, paths, args.force)
    return emit(run, reason)


def emit(run: bool, reason: str) -> int:
    print(f"changed={'true' if run else 'false'}: {reason}")
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as handle:
            handle.write(f"changed={'true' if run else 'false'}\nreason={reason}\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
