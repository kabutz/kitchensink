#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
"""AI-generated educational example. Not production software. Offline unless --apply is given."""
import argparse
import hashlib
import json
import re
import subprocess
import time
from graphlib import TopologicalSorter
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = "kabutz/kitchensink"
MARKER = re.compile(r"^(?:---)?<!-- kitchensink-work-package: ([A-Z0-9-]+) -->$", re.M)
CATEGORIES = ("production", "tests", "docs")
KINDS = ("implementation", "test", "documentation", "decision")
ID = re.compile(r"KS-[A-Z0-9-]+")
ROLE_AGENTS = dict(zip(("01", "02", "03", "04", "05", "06", "07", "08"),
                       ("core", "ui", "qa", "finance", "logistics", "manufacturing", "operations", "integration")))


def validate(p):
    if "review_state" in p and p["review_state"] not in ("proposed", "approved"):
        raise ValueError("Invalid manifest review_state")
    nodes = [p["epic"], *p["features"], *p["leaves"]]
    ids = {x["id"] for x in nodes}
    if len(ids) != len(nodes) or any(not ID.fullmatch(i) for i in ids):
        raise ValueError("Invalid or duplicate permanent work-package ID")
    if p["repository"] != REPO or not re.fullmatch("[0-9a-f]{40}", p["baseline"]):
        raise ValueError("Invalid repository or audit SHA")
    features = {x["id"] for x in p["features"]}
    leaves = {x["id"] for x in p["leaves"]}
    if features != {x["feature"] for x in p["leaves"]}:
        raise ValueError("Missing or empty feature")
    for x in p["leaves"]:
        for field in ("title", "spec_refs", "objective", "assessment", "requirements", "preserve",
                      "exclude", "role", "coordination", "modules", "files", "acceptance", "regressions"):
            if not x[field]:
                raise ValueError(f"{x['id']}: missing {field}")
        if x["role"].split()[0] not in ROLE_AGENTS:
            raise ValueError(f"{x['id']}: specify one numbered primary role (01-08) before any collaborators")
        if (x["priority"] not in ("P0", "P1", "P2", "P3") or
                any(type(x["loc"][k]) is not int or x["loc"][k] < 0 for k in CATEGORIES)
                or x["loc"]["production"] > 1000):
            raise ValueError(f"{x['id']}: invalid priority or estimates")
        if set(x["depends_on"]) - leaves or len(set(x["depends_on"])) != len(x["depends_on"]):
            raise ValueError(f"{x['id']}: unknown or repeated prerequisite")
        external = x.get("external_depends_on", [])
        if (len(set(external)) != len(external) or set(external) & ids
                or any(not ID.fullmatch(d) for d in external)):
            raise ValueError(f"{x['id']}: invalid prerequisite from another module")
        if x.get("kind", "implementation") not in KINDS or (
                x.get("kind") == "decision" and x["loc"]["production"]):
            raise ValueError(f"{x['id']}: invalid kind")
    return list(TopologicalSorter({x["id"]: x["depends_on"] for x in p["leaves"]}).static_order())


def graph(p):
    lines = ["flowchart LR"]
    for x in p["leaves"]:
        lines.append(f'  {x["id"].replace("-", "_")}["{x["id"]}: {x["title"]}"]')
    for x in p["leaves"]:
        for dep in x["depends_on"]:
            lines.append(f'  {dep.replace("-", "_")} --> {x["id"].replace("-", "_")}')
        for dep in x.get("external_depends_on", []):
            lines.append(f'  {dep.replace("-", "_")}(["{dep} (other module)"]) --> {x["id"].replace("-", "_")}')
    return "\n".join(lines)


def section(name, value):
    if isinstance(value, list):
        value = "\n".join("- " + item for item in value) or "None."
    return f"\n\n### {name}\n{value}"


def module_label(module):
    while module.startswith("module:"):
        module = module.removeprefix("module:")
    return "module:" + module.removeprefix("erp-")


def issues(p):
    epic, shared = p["epic"]["id"], p["shared"]
    leaves = {x["id"]: x for x in p["leaves"]}
    for x in [p["epic"], *p["features"], *(leaves[i] for i in validate(p))]:
        i = x["id"]
        body = f"<!-- kitchensink-work-package: {i} -->\nAudit: `{p['baseline']}`."
        parent = x.get("feature", None if i == epic else epic)
        loc = x.get("loc")
        if loc:
            deps = x["depends_on"] + x.get("external_depends_on", [])
            status = "blocked" if deps or x["gates"] else "ready"
            if p.get("review_state") == "proposed":
                status = "backlog"
            kind = x.get("kind") or ("implementation" if loc["production"] else
                                     "test" if loc["tests"] else "documentation")
            body += section("Epic / feature", f"{epic} / {parent}")
            body += section("Specification", f"{p['spec']}; {x['spec_refs']}")
            for label, key in [("Business objective", "objective"), ("Existing implementation", "assessment"),
                               ("Requirements", "requirements"), ("Prerequisite work packages", "depends_on"),
                               ("Prerequisites published by other modules", "external_depends_on"),
                               ("Additional approval gates", "gates"), ("Modules", "modules"),
                               ("Likely files", "files"), ("Acceptance criteria", "acceptance"),
                               ("Regression tests", "regressions"), ("Preserve", "preserve"),
                               ("Exclusions", "exclude"), ("Recommended role", "role"),
                               ("Parallel work / ownership", "coordination")]:
                body += section(label, x.get(key, []))
            body += section("Priority", x["priority"])
            if x.get("collaborators"):
                body += section("Collaborators and handoffs", x["collaborators"])
            body += section("Estimated diff LOC (added + deleted)", ", ".join(f"{loc[k]} {k}" for k in CATEGORIES))
            prod = loc["production"]
            size = ("docs-only" if prod == 0 and not loc["tests"] else "test-only" if prod == 0 else
                    "S" if prod < 100 else "M" if prod <= 300 else "L")
            priority = x["priority"]
            modules = x["modules"]
        else:
            children = [c for c in p["leaves"] if i == epic or c["feature"] == i]
            direct = p["features"] if i == epic else children
            body += section("Hierarchy / specification", f"Epic: {epic}. Parent: {parent or 'none (root epic)'}. {p['spec']}")
            body += section("Business objective", x["title"])
            body += section("Existing implementation", [f"{c['id']}: {c['assessment']}" for c in children])
            body += section("Work breakdown / requirements", [c["id"] + ": " + c["title"] for c in direct])
            body += section("Acceptance and regressions", "All child acceptance criteria and behavioral regressions verified on integrated master. Parent closure is not assignment or a separate implementation task.")
            body += section("Prerequisites", sorted({d for c in children
                                                     for d in c["depends_on"] + c.get("external_depends_on", [])}))
            body += section("Likely affected files", sorted({f for c in children for f in c["files"]}))
            body += section("Recommended role", "Planning tracks verified leaf handoffs; no implementation assignee.")
            body += section("Roll-up LOC (not additional effort)", ", ".join(
                f"{sum(c['loc'][k] for c in children)} {k}" for k in CATEGORIES))
            priority = min(c["priority"] for c in children)
            modules = sorted({m for c in children for m in c["modules"]})
            body += section("Modules / priority", ", ".join(modules) + " / " + priority)
            size, status, deps = "rollup", "backlog", []
            kind = "epic" if i == epic else "feature"
        for label, key in [("Integrated baseline requirements at audit (before publication)", "baseline_dependencies"),
                           ("Common preservation rules", "preserve"), ("Verification", "completion"),
                           ("Out of scope", "exclusions")]:
            body += section(label, shared[key])
        body += section("Initial publication status", status + "; not assigned. Only the dispatcher authorizes work.")
        labels = [*sorted({module_label(m) for m in modules}),
                  "priority:" + priority.lower(), "size:" + size, "type:" + kind, "status:" + status]
        if loc:
            labels.append("agent:" + ROLE_AGENTS[x["role"].split()[0]])
        yield dict(id=i, title=f"[{i}] {x['title']}", body=body, parent=parent, deps=deps, labels=labels)


class GitHub:
    def api(self, path, *, payload=None, pages=False):
        endpoint = f"repos/{REPO}" + ("/" + path if path else "")
        cmd = ["gh", "api", "--hostname", "github.com", endpoint]
        if pages:
            cmd += ["--paginate", "--slurp"]
        if payload is not None:
            time.sleep(1)  # Space content-generating requests; stop rather than blindly retry a POST.
            cmd += ["-X", "POST", "--input", "-"]
        text = subprocess.run(cmd, input=json.dumps(payload) if payload is not None else None,
                              text=True, stdout=subprocess.PIPE, check=True).stdout
        data = json.loads(text)
        return [row for page in data for row in page] if pages else data


def publish(p, gh, map_path):
    validate(p)
    if p.get("review_state") == "proposed":
        raise ValueError("Proposal only: set review_state to approved before publishing")
    repo = gh.api("")
    if repo["full_name"] != REPO or repo["default_branch"] != "master" or not repo["has_issues"]:
        raise ValueError("Wrong target repository/default branch or issues disabled")
    if gh.api("branches/master")["commit"]["sha"] != p["baseline"]:
        raise ValueError("master moved: refresh the audit and baseline before publishing")
    saved = json.loads(map_path.read_text()) if map_path.exists() else {"repository": REPO, "issues": {}}
    if saved["repository"] != REPO:
        raise ValueError("Mapping belongs to a different repository")
    records = list(issues(p))
    remote = [r for r in gh.api("issues?state=all&per_page=100", pages=True) if "pull_request" not in r]
    indexed = {}
    for r in remote:
        markers = MARKER.findall(r.get("body") or "")
        if markers:
            if len(markers) != 1 or markers[0] in indexed:
                raise ValueError(f"Ambiguous issue identity on #{r['number']}; reconcile manually")
            indexed[markers[0]] = r
    for i, number in saved["issues"].items():
        if i not in indexed or indexed[i]["number"] != number:
            raise ValueError(f"Stored mapping for {i} disagrees with GitHub")
    own = {x["id"] for x in records}
    missing = sorted({d for x in records for d in x["deps"] if d not in own and d not in indexed})
    if missing:
        raise ValueError("Publish prerequisite modules first: " + ", ".join(missing))
    for x in records:
        for r in remote:
            if r["title"].startswith(f"[{x['id']}]") and r != indexed.get(x["id"]):
                raise ValueError(f"Unmarked or conflicting {x['id']} title on #{r['number']}")

    counts = dict(created=0, reused=0, parent_links_added=0, dependencies_added=0, labels_created=0)
    labels = {r["name"] for r in gh.api("labels?per_page=100", pages=True)}
    if "agent:junie-qa" in labels:
        raise ValueError("QA ownership cutover required: pause publishers/claimers and rename the existing agent:junie-qa label in place; do not create a second QA label")
    colors = {"priority": "B60205", "type": "5319E7", "status": "0E8A16", "module": "0052CC",
              "size": "536B80", "agent": "1D76DB"}
    for name in sorted({name for x in records for name in x["labels"]} - labels):
        gh.api("labels", payload={"name": name, "color": colors[name.split(":")[0]]})
        counts["labels_created"] += 1

    def related(path):
        return {r["id"] for r in gh.api(path + "?per_page=100", pages=True)}

    for start in range(0, len(records), 4):
        if gh.api("branches/master")["commit"]["sha"] != p["baseline"]:
            raise ValueError("master moved during publication; stop and recheck readiness")
        batch = records[start:start + 4]
        created = set()
        for x in batch:
            i = x["id"]
            if i not in indexed:
                indexed[i] = gh.api("issues", payload={k: x[k] for k in ("title", "body", "labels")})
                created.add(i)
                counts["created"] += 1
            else:
                counts["reused"] += 1
            target = indexed[i]
            number = target["number"]
            if saved["issues"].get(i) != number:
                saved["issues"][i] = number
                tmp = map_path.with_suffix(".tmp")
                tmp.write_text(json.dumps(saved, indent=2, sort_keys=True) + "\n")
                tmp.replace(map_path)
            print(f"{i} -> #{number} ({'created' if i in created else 'reused'})", flush=True)

            if x["parent"]:
                path = f"issues/{indexed[x['parent']]['number']}/sub_issues"
                if target["id"] not in related(path):
                    gh.api(path, payload={"sub_issue_id": target["id"]})
                    counts["parent_links_added"] += 1
            if x["deps"]:
                path = f"issues/{number}/dependencies/blocked_by"
                present = related(path)
                for dep in x["deps"]:
                    if indexed[dep]["id"] not in present:
                        gh.api(path, payload={"issue_id": indexed[dep]["id"]})
                        counts["dependencies_added"] += 1

        for x in batch:
            i = x["id"]
            row = gh.api(f"issues/{indexed[i]['number']}")
            if MARKER.findall(row["body"] or "") != [i] or row["id"] != indexed[i]["id"]:
                raise ValueError(f"{i}: identity verification failed")
            if i in created and (row["title"] != x["title"] or row["body"].splitlines() != x["body"].splitlines()
                                 or {v["name"] for v in row["labels"]} != set(x["labels"]) or row["assignees"]):
                raise ValueError(f"{i}: newly created issue content, labels or assignees differ")
            if x["parent"] and gh.api(f"issues/{row['number']}/parent")["id"] != indexed[x["parent"]]["id"]:
                raise ValueError(f"{i}: incorrect parent")
            blockers = related(f"issues/{row['number']}/dependencies/blocked_by")
            expected = {indexed[d]["id"] for d in x["deps"]}
            if not expected <= blockers or (i in created and blockers != expected):
                raise ValueError(f"{i}: incorrect dependencies")
        print("Verified batch:", ", ".join(x["id"] for x in batch), flush=True)
    print(json.dumps(counts, sort_keys=True))
    return counts


def check_all(paths):
    """Validate every manifest and the combined cross-module prerequisite graph."""
    leaves, owners = {}, {}
    for path in paths:
        p = json.loads(path.read_text())
        validate(p)
        for x in [p["epic"], *p["features"], *p["leaves"]]:
            if x["id"] in owners:
                raise ValueError(f"{x['id']} appears in {owners[x['id']]} and {path.name}")
            owners[x["id"]] = path.name
        for x in p["leaves"]:
            leaves[x["id"]] = x["depends_on"] + x.get("external_depends_on", [])
    unknown = sorted({d for deps in leaves.values() for d in deps} - set(leaves))
    if unknown:
        raise ValueError("Prerequisites not planned in any manifest: " + ", ".join(unknown))
    return list(TopologicalSorter(leaves).static_order())


def manifests():
    return sorted(p for p in HERE.glob("*.json") if p.name != "issue-mapping.json")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, default=HERE / "pilot.json", help="one reviewed module manifest")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--graph", action="store_true", help="print Mermaid prerequisite graph")
    mode.add_argument("--check-all", action="store_true",
                      help="validate all manifests and the combined cross-module graph offline")
    mode.add_argument("--apply", metavar="APPROVED_SHA256", help="publish this exact approved manifest")
    args = parser.parse_args()
    if args.check_all:
        order = check_all(manifests())
        print(f"OFFLINE: {len(manifests())} manifests, {len(order)} leaves, acyclic combined graph")
        return
    raw = args.manifest.read_bytes()
    p = json.loads(raw)
    order = validate(p)
    digest = hashlib.sha256(raw).hexdigest()
    if args.graph:
        print(graph(p))
    elif args.apply is not None:
        if args.apply != digest:
            parser.error("approval digest does not match manifest")
        publish(p, GitHub(), HERE / "issue-mapping.json")
    else:
        records = list(issues(p))
        print(f"OFFLINE: {len(records)} proposed issues; no GitHub changes. SHA256 {digest}")
        print("Topological order:", ", ".join(order))
        for r in records:
            print(r["title"], "|", ", ".join(r["labels"]))


if __name__ == "__main__":
    main()
