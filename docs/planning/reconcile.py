#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""Apply an evidence-reviewed reconciliation plan; never infer readiness from labels.

AI-generated educational example. Not production software. Offline by default.
The publisher creates new work packages; this tool reconciles existing issues and
native dependencies under the same local serialization lock as the dispatcher.
That lock is local to this checkout, not distributed; re-read GitHub state before
each mutation and use owner-controlled coordination when another container may
be changing the same issue.
"""
import argparse
from contextlib import contextmanager
import hashlib
import json
from graphlib import TopologicalSorter
from pathlib import Path
import re
import subprocess
import time

HERE = Path(__file__).resolve().parent
REPO = "kabutz/kitchensink"
ROLES = {"core", "ui", "qa", "finance", "logistics", "manufacturing", "operations", "integration"}
PROTECTED = {"status:in-progress", "status:review"}
VALID_STATUS = {"ready", "blocked", "backlog"}
MARKER = re.compile(r"^(?:---)?<!-- kitchensink-work-package: ([A-Z0-9-]+) -->\n?", re.M)


def plan_role(role):
    """Interpret archived audit input using the one current QA ownership queue."""
    return "qa" if role == "junie-qa" else role


def editable(issue):
    """Never touch a closed issue or a concurrently claimed/submitted issue."""
    return issue["state"] == "open" and not PROTECTED.intersection(x["name"] for x in issue["labels"])


def labels_for(issue, row):
    """Replace only classifications owned by this reviewed plan."""
    if not editable(issue):
        raise ValueError("Protected claim")
    role = plan_role(row["role"])
    if role not in ROLES or row["status"] not in VALID_STATUS:
        raise ValueError("Invalid role/status")
    labels = [x["name"] for x in issue["labels"]
              if not x["name"].startswith(("status:", "agent:", "type:"))]
    labels += ["status:" + row["status"], "agent:" + role, "type:" + row["kind"]]
    if row["number"] == 305:
        labels = [x for x in labels if not x.startswith("priority:")] + ["priority:p0"]
    if not any(x.startswith("priority:") for x in labels):
        labels.append("priority:p1")
    return list(dict.fromkeys(labels))


def resolve(value, mapping):
    """Resolve existing issue numbers and newly published permanent IDs."""
    return value if isinstance(value, int) else mapping[value]


def selected_new_rows(plan, manifest, mapping):
    """Apply new-package dependencies only when the reviewed plan names them."""
    selected = set(plan.get("apply_new_packages", []))
    leaves = {x["id"]: x for x in manifest["leaves"]}
    if not selected <= leaves.keys():
        raise ValueError("Unknown package in apply_new_packages")
    return [dict(number=mapping[key], dependencies=leaves[key]["reconciliation_dependencies"], new=True)
            for key in sorted(selected)]


def validate(plan, new_manifest, mapping):
    """Check completeness, evidence and the combined graph before any writes."""
    rows = plan["records"]
    numbers = [r["number"] for r in rows]
    if len(set(numbers)) != len(numbers) or not set(plan["initial_blocked"]) <= set(numbers):
        raise ValueError("Duplicate/incomplete issue audit")
    graph = {}
    for r in rows:
        if plan_role(r["role"]) not in ROLES or r["status"] not in VALID_STATUS or not all(r.get(k) for k in ("reason", "scope", "files", "acceptance")):
            raise ValueError(f"Incomplete evidence for #{r['number']}")
        graph[r["number"]] = [resolve(x, mapping) for x in r["dependencies"]]
    for x in new_manifest["leaves"]:
        graph[mapping[x["id"]]] = [resolve(d, mapping) for d in x["reconciliation_dependencies"]]
    list(TopologicalSorter(graph).static_order())
    return graph


def scope_body(issue, row, plan):
    """Keep the old publication as history, with one authoritative current scope."""
    original = issue.get("body") or ""
    marker = MARKER.search(original)
    # Idempotently replace our current-scope block without nesting history.
    start = original.find("<!-- reconciliation-original -->")
    if start >= 0:
        original = original[start + len("<!-- reconciliation-original -->"):].split("<!-- /reconciliation-original -->", 1)[0].strip()
    prefix = marker.group(0).strip() + "\n" if marker else ""
    original = MARKER.sub("", original)
    deps = ", ".join("#" + str(n) for n in row["resolved_dependencies"]) or "None outstanding."
    files = "\n".join("- `" + f + "`" for f in row["files"])
    criteria = "\n".join("- " + c for c in row["acceptance"])
    return (prefix + f"Audit: `{plan['audit_sha']}`.\n\n"
            "### Current scope — dependency reconciliation\n" + row["scope"] +
            "\n\n### Evidence and remaining capability\n" + row["reason"] +
            "\n\n### Required prerequisites\n" + deps +
            "\n\n### Acceptance / regression evidence\n" + criteria +
            "\n\n### Owned files / review surface\n" + files +
            "\n\n### Execution boundaries\n"
            "Use the dispatcher; recover an existing issue/PR branch before creating any new branch. "
            "No unrelated implementation, foreign-table adapters, duplicate authority or global-status edit is required. "
            "Module README/test or bounded GitHub review evidence is sufficient where scoped. "
            "Record exact tested SHA and actual results; a proposed contract is not an available API. "
            "After a submitted PR/status:review, park on feature/<agent>, fetch/fast-forward safely and dispatch independent work. "
            "The historical boilerplate below is superseded by this bounded scope; split residual work retains its original acceptance.\n\n"
            "<details><summary>Original publication (historical context)</summary>\n\n"
            "<!-- reconciliation-original -->\n" + original +
            "\n<!-- /reconciliation-original -->\n</details>\n")


class GitHub:
    def api(self, path, payload=None, method=None, pages=False):
        cmd = ["gh", "api", f"repos/{REPO}/{path}"]
        if pages:
            cmd += ["--paginate", "--slurp"]
        if payload is not None:
            time.sleep(1)
            cmd += ["--method", method or "POST", "--input", "-"]
        elif method:
            cmd += ["--method", method]
        result = subprocess.run(cmd, input=None if payload is None else json.dumps(payload), text=True, capture_output=True, check=True)
        data = json.loads(result.stdout) if result.stdout.strip() else None
        return [r for p in data for r in p] if pages else data


@contextmanager
def dispatch_lock(lock):
    """Keep one issue mutation atomic without freezing the whole queue audit."""
    lock.mkdir()
    try:
        yield
    finally:
        lock.rmdir()


def apply(plan, manifest, mapping, journal):
    graph = validate(plan, manifest, mapping)
    gh = GitHub()
    if gh.api("branches/master")["commit"]["sha"] != plan["audit_sha"]:
        raise ValueError("Integrated baseline moved; inspect the delta and refresh this reviewed plan")
    # Fetch all IDs once rather than a separate lookup for every edge.
    inventory = {i["number"]: i for i in gh.api("issues?state=all&per_page=100", pages=True) if "pull_request" not in i}
    if any(any(label["name"] == "agent:junie-qa" for label in i["labels"]) for i in inventory.values()):
        raise ValueError("QA ownership cutover required: pause publishers/claimers and rename the existing agent:junie-qa label in place; do not reconcile individual issues")
    common = subprocess.check_output(["git", "rev-parse", "--git-common-dir"], text=True).strip()
    lock = Path(common).resolve() / "kitchensink-issue-dispatch.lock"
    outcomes = []
    new_rows = selected_new_rows(plan, manifest, mapping)
    for row in [*new_rows, *plan["records"]]:
        with dispatch_lock(lock):
            n = row["number"]
            current = gh.api(f"issues/{n}")
            if not editable(current):
                outcomes.append(dict(number=n, result="preserved active/review/closed", labels=[x["name"] for x in current["labels"]]))
                journal.write_text(json.dumps(outcomes, indent=2) + "\n")
                continue
            if not row.get("new") and row.get("body_sha256"):
                actual_hash = hashlib.sha256((current.get("body") or "").encode()).hexdigest()
                if actual_hash != row["body_sha256"]:
                    outcomes.append(dict(number=n, result="preserved concurrently revised scope"))
                    journal.write_text(json.dumps(outcomes, indent=2) + "\n")
                    continue
            desired = set(graph[n])
            actual = {d["number"]: d for d in gh.api(f"issues/{n}/dependencies/blocked_by?per_page=100", pages=True)}
            if not row.get("new") and set(actual) not in (set(row["old_dependencies"]), desired):
                outcomes.append(dict(number=n, result="preserved concurrently revised dependencies"))
                journal.write_text(json.dumps(outcomes, indent=2) + "\n")
                continue
            for dep in sorted(desired - actual.keys()):
                gh.api(f"issues/{n}/dependencies/blocked_by", {"issue_id": inventory[dep]["id"]})
            for dep in sorted(actual.keys() - desired):
                gh.api(f"issues/{n}/dependencies/blocked_by/{actual[dep]['id']}", method="DELETE")
            if not row.get("new"):
                row = dict(row, resolved_dependencies=sorted(desired))
                payload = dict(labels=labels_for(current, row), title=row["title"], body=scope_body(current, row, plan))
                gh.api(f"issues/{n}", payload, method="PATCH")
                marker = f"<!-- kitchensink-reconcile: {plan['source_snapshot']} #{n} -->"
                comments = gh.api(f"issues/{n}/comments?per_page=100", pages=True)
                if not any(marker in c["body"] for c in comments):
                    refs = ", ".join("#" + str(d) for d in sorted(desired)) or "none outstanding"
                    gh.api(f"issues/{n}/comments", {"body": marker + f"\nPlanning reconciled at `{plan['audit_sha']}`: " + row["reason"] + f"\n\nCurrent scope/acceptance is updated in the issue body. Status: `{row['status']}`; required prerequisites: {refs}. Preserve existing branches and pending work; only the dispatcher assigns implementation. Source/code/test inspection is evidence of integration, not a claim that this audit ran the application tests."})
            verified = gh.api(f"issues/{n}")
            native = {d["number"] for d in gh.api(f"issues/{n}/dependencies/blocked_by?per_page=100", pages=True)}
            if native != desired:
                raise ValueError(f"Native dependency mismatch for #{n}")
            if not row.get("new") and set(x["name"] for x in verified["labels"]) != set(payload["labels"]):
                raise ValueError(f"Classification mismatch for #{n}")
            outcomes.append(dict(number=n, result="reconciled", labels=[x["name"] for x in verified["labels"]], dependencies=sorted(desired), removed=sorted(actual.keys()-desired), added=sorted(desired-actual.keys())))
            journal.write_text(json.dumps(outcomes, indent=2) + "\n")
            print(f"Reconciled #{n}", flush=True)
    return outcomes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--plan", type=Path, default=HERE / "reconciliation/2026-12-15.json")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    plan = json.loads(args.plan.read_text())
    manifest = json.loads((HERE / "reconciliation-queue.json").read_text())
    mapping = json.loads((HERE / "issue-mapping.json").read_text())["issues"]
    if args.apply:
        apply(plan, manifest, mapping, args.plan.with_name(args.plan.stem + "-applied.json"))
    else:
        # Validate before publication using temporary identities for the new nodes.
        for k, x in enumerate(manifest["leaves"]):
            mapping.setdefault(x["id"], 100000 + k)
        graph = validate(plan, manifest, mapping)
        print(f"OFFLINE: {len(plan['initial_blocked'])} blocked issues individually audited; {len(graph)} reconciled nodes, acyclic")


if __name__ == "__main__":
    main()
