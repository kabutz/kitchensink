<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink issue-driven planning

AI-generated educational example. Not production software.

| Functional specification | Review material | State |
|---|---|---|
| 19 — Fixed Assets | [Audit, estimates, dispatch order and dependency graph](assets-audit.md) · [machine-readable backlog](assets.json) | Published: epic #18, features #19–#22, leaves #23–#33. |
| 20 — Subscriptions | [Implementation audit](subscriptions-audit.md) · [reviewed backlog](pilot.json) · [issue mapping](issue-mapping.json) | Published. The record below describes the original review; GitHub is authoritative for current status. |
| 00–18, 21–30 | [Live backlog progress](progress.md) · [permanent issue mapping](issue-mapping.json) | Published in GitHub issues #35–#262, subject to live `status:*` reconciliation. |

The permanent planning authorization allows reviewed manifests to be published directly. Manifests start with `review_state: "approved"` only after the audit and combined graph are complete. Historical Subscriptions publication expectations are preserved as test fixtures; current manifests and the reconciliation overlay reflect the live backlog.

## Subscriptions pilot: published backlog

**Published:** [Subscriptions epic #1](https://github.com/kabutz/kitchensink/issues/1) contains three feature issues and ten leaf work packages for prompt 20. The estimate is **1,500 production + 1,775 test + 254 documentation lines**. The first recommended assignment is the cancellation-boundary correction, not a rewrite of the billing service. Readiness is not assignment.

The [implementation audit](subscriptions-audit.md) distinguishes working behavior, observed defects, missing capabilities and external dependencies. [pilot.json](pilot.json) contains the hierarchy, scope, estimates, acceptance examples, regressions, exclusions and coordination gates for every leaf. The pilot covers Subscriptions **through its preview handoff**, not implementation of Workflow, Receivables, or the remaining ERP modules.

## Work breakdown and estimates

IDs below omit the permanent `KS-20-` prefix. `KS-20` is the epic. F1, F2 and F3 are feature parents, not implementation assignments. Estimates are additions **plus** deletions, not final file sizes; production includes Java, SQL, templates and configuration. Do not count parent totals again.

| Feature | Leaf | Observable result | Priority | Prod | Test | Docs | Prerequisite / decision |
|---|---|---|---|---:|---:|---:|---|
| F1 Contracts and terms | 001 | Only an eligible CRM customer can start a new contract | P1 | 45 | 110 | 12 | None |
| F1 | 002 | A mid-cycle upgrade or downgrade changes the correct days' charges | P1 | 430 | 310 | 45 | 003, 007; allocation policy |
| F1 | 003 | Cancellation on a boundary includes the last service day exactly once | P1 | 60 | 155 | 18 | None |
| F2 Metering and renewals | 004 | A retry works after cancellation; new usage cannot predate service | P1 | 60 | 140 | 16 | None |
| F2 | 007 | An excessive meter total is rejected before it breaks the renewal batch | P1 | 120 | 155 | 22 | None |
| F2 | 009 | Independent tests establish the minimum charge, rollback and concurrent replay | P1 | 0 | 215 | 18 | None |
| F3 Workbench and handoff | 005 | Viewers can page through all contracts; operators can meter the selected period | P1 | 175 | 190 | 20 | None |
| F3 | 006 | Read which periods are due without running billing | P2 | 300 | 230 | 28 | 003 |
| F3 | 008 | Resolve one immutable preview by ID for an authorized billing consumer | P1 | 135 | 135 | 45 | 001, 003; consumer agreement |
| F3 | 010 | Load one repeatable, isolated, opt-in teaching scenario | P3 | 175 | 135 | 30 | Demo ownership/isolation agreement |
| **Total** | | | | **1,500** | **1,775** | **254** | |

Six implementation slices are in the usual 100–750 production LOC range; three smaller fixes do not justify padding; one issue is deliberately test-only. The largest is 430 production LOC. For staffing, allow roughly **12–20 contributor-days**: 3–5 for the mid-cycle calculation and its packaged test, 3–5 for the three smaller fixes and independent QA together, and 6–10 for the remaining five slices. This includes tests, documentation and review, not time waiting for approvals. It is a planning allowance, not measured throughput. The allocation policy, legacy-data treatment and consumer agreements are the largest uncertainties. Do not extrapolate ERP-wide effort from this relatively mature module.

## Dependencies and dispatch

Arrows mean **must be integrated into master before**, not "touches the same file." Isolated nodes also belong to the graph. The JSON is authoritative; `python3 docs/planning/publish.py --graph` renders all ten nodes and their edges. The validator rejects cycles, unknown prerequisites and duplicate IDs.

```mermaid
flowchart LR
  I001["001 customer eligibility"] --> I008["008 billing source"]
  I003["003 final service day"] --> I008
  I003 --> I002["002 mid-cycle rates"]
  I007["007 representable totals"] --> I002
  I003 --> I006["006 due-period queue"]
  I004["004 valid meter entry/replay"]
  I005["005 usable contract list/entry"]
  I009["009 independent billing QA"]
  I010["010 opt-in fixture"]
```

**Immediately implementable candidates at the audited SHA, subject to current dependency and overlap checks:**

| Dispatch order | Candidate | Reason / concurrency |
|---|---|---|
| First | **003 Core**, **009 independent QA** | 003 unlocks three leaves. QA can use separate test files, worktree and DB against existing rules; no shared source edit. |
| Next | **007 Core**, then **001 Core** | 007 prevents one bad period from blocking all renewals; 001 prevents unusable customer contracts. Together with 003 these unblock the pricing and handoff work, subject to owner decisions. |
| Then | **004 Core**, **005 Core with UI review** | Both can start independently on this baseline, but share the service or related API with higher-priority fixes. Do not give them to concurrent editors of those files. |

**Do not mark ready yet:** 002 needs inclusive final-day and range behavior on master plus a reviewed rule for splitting allowance/minimum/usage across rates. 006 must match 003 for final-day eligibility. 008 needs 001 and 003 plus accepted source/tax semantics across Core, Finance and Integration. 010 is a graph root but needs an isolated demo profile and wiring handoff. Record any consequential decision as a blocker rather than treating approval as an implementation assignment.

Core owns the subscription service, API, templates and module README. Serialize edits there; UI reviews module templates, it does not take concurrent ownership. Reserve `DistributionIT.java` with Integration before extending the packaged journey. The demo loader and its dependency proof need Integration/Core coordination. There were no active GitHub issues/PRs at intake, which does **not** prove someone else's worktree is idle. The dispatcher must recheck the SHA, open work, approvals and integrated acceptance behavior before assigning **one** leaf. No dependency closes merely because a PR exists or an issue is closed.

## Publication record — 2026-12-13

Only prompt 20 had a reviewed manifest. Using the authenticated `gh` CLI, the publisher verified that Issues was enabled on `kabutz/kitchensink` and `master` still matched the audited revision. The initial open/closed inventory was empty and there were no open PRs.

| Result | Verified on GitHub |
|---|---|
| Issues | 14 created, 0 reused initially: epic #1, features #2–#4, leaves #5–#14 |
| Native hierarchy | 13 parent-child links, checked by reading back each child's parent |
| Native prerequisites | 5: #12 blocked by #6; #13 by #5 and #6; #14 by #6 and #7 |
| Labels and readiness | 18 labels created across module, priority, size, type and status. Five implementation leaves (#5–#9) and one test-only leaf (#10) ready; four leaves blocked. #11 has an owner gate rather than a prerequisite issue. All 14 unassigned. |
| Verification | Batches of 4, 4, 4 and 2 verified against the manifest; no failures. A second live run reused all 14, creating zero issues, labels or relationships. |

The permanent ID-to-number record is [issue-mapping.json](issue-mapping.json). Statuses above describe publication time; GitHub is authoritative after dispatch.

## Keeping the agent queues current

The [epic dispatch note](https://github.com/kabutz/kitchensink/issues/1) records the reviewed order and why. Filter **open** GitHub issues by `agent:<role>` and `status:ready` for a role's live queue. Count only leaves, including independent test work; never add a parent roll-up or charge a reviewer the primary owner's LOC.

For new manifests, start `role` with the primary owner's two-digit spec number (01–08); list cross-module reviewers and their handoffs in `collaborators`. The publisher gives a new leaf exactly one `agent:*` label, not a GitHub assignee. Re-publication does not reset ongoing assignments, statuses or human edits.

On scope changes, assignments, PR submissions or merges, check the relevant live issue, PR and native dependencies. Retain one status: `backlog` for unspecified work or tracking parents, `blocked` for prerequisites or consequential decisions, `ready` only for fully specified work whose dependencies are integrated on master, `in-progress` for explicitly assigned work underway, or `review` for a submitted implementation. A closed prerequisite alone is not proof of integration. Rank ready work by downstream dependencies, then operational impact and file overlap. Make status transitions in GitHub after review; no scheduled process promotes issues automatically.

## Running the publisher

From the repository root, Python 3.9+ with standard library only:

```sh
python3 docs/planning/publish.py                     # offline: validate, list issues/labels, print review digest
python3 docs/planning/publish.py --graph             # offline: full Mermaid graph
python3 -B -m unittest discover -s docs/planning -p 'test_*.py'
```

The planning agent's standing authorization permits publishing a reviewed manifest once its audit, issue dependencies, ownership, readiness and combined graph checks are complete. One designated publisher with `gh` authenticated to `github.com` and issue/label permissions may run:

```sh
python3 docs/planning/publish.py --apply REVIEWED_SHA256
```

Recheck existing issues, PRs and outstanding branches first, including conceptually equivalent issues without a work-package marker. If master moved, revalidate dependencies and update the audited baseline before publishing. The filesystem lock coordinates only processes in one shared checkout; it is not distributed across containers/worktrees. Re-read live state before each mutation and use owner-controlled coordination for potentially conflicting changes. GitHub does not provide an atomic uniqueness constraint on a body marker.

The script targets only `kabutz/kitchensink`. It reads paginated open **and closed** issues; every new issue gets a permanent body marker and module/priority/size/type/status labels. Manifest module values may be bare identifiers or already-prefixed module labels; the publisher normalizes them to one canonical prefix and deduplicates parent roll-ups. It creates parents before children and prerequisites before dependents, using database IDs (not issue numbers) for native relationships. New leaves with any outstanding prerequisite or unresolved decision start `status:blocked`; only leaves verified unblocked on the audited baseline start `status:ready`. Parents stay in backlog. For another authorized module, pass `--manifest PATH` to validate and publish that exact manifest.

The publisher checkpoints the mapping immediately after each creation and paces writes sequentially. On interruption, rerun with the same approved manifest: confirmed markers are adopted, missing relations are added, and closed or human-edited issues are not reopened, relabeled or overwritten. A conflicting marker or mapping, unsupported relation endpoint, moved master, rate limit or permission failure stops the run. For a rate limit, wait until GitHub's retry/reset time; for conflicting records, reconcile them before restarting rather than making replacement issues.

## Continuous reconciliation

Follow the [planning agent reconciliation contract](../../specs/agents/09-planning.md#continuous-dependency-reconciliation--mandatory-normal-planning-work) at session start and after prerequisite closure/merge. Prefer GitHub REST through `gh api` when a higher-level command unnecessarily requires broader GraphQL OAuth scopes; do not request broader credentials for REST-supported metadata. Compare actual integrated APIs/tests and merged PRs, including squash merges; labels and ancestry alone do not establish readiness. A merged PROPOSED contract is not an implemented API.

The [2026-12-15 full audit](reconciliation/2026-12-15.json) records every initially blocked issue, its specific evidence, bounded scope and minimal native prerequisites. The [follow-up queue](reconciliation-queue.json) retains split acceptance and missing owner reviews/producer implementations. The reviewed overlay supersedes historical generic manifest assessments; it is not permission for automatic promotion from a closed dependency alone.

The [2026-12-17 owner-review manifest](reconciliation/2026-12-17-owner-reviews.json)
tracks bounded exact-revision decisions and current producer/contract gates.
The [2026-12-16 home-branch audit](home-branch-reconciliation-2026-12-16.md)
records the eight remote parking refs, exact archive/history evidence, inaccessible
local worktrees, active conflicts, Core's restored ready issue, and remaining
owner-only recovery actions. Implementation is tracked by KS-INFRA-F2 (#530)
and KS-INFRA-002 (#531); independent QA is KS-INFRA-003 (#532), held until
the implementation PR provides a verifiable SHA.

```sh
python3 docs/planning/publish.py --check-all
python3 docs/planning/reconcile.py            # offline completeness and combined graph
python3 -B -m unittest discover -s docs/planning -p 'test_*.py'
# After human/agent source inspection and idempotent publication of new packages:
python3 docs/planning/reconcile.py --plan /path/to/reviewed-plan.json --apply
scripts/look-for-issues.sh
```

Historical audit plans are evidence, not replay instructions. An apply operation
requires the reviewed integrated SHA to remain current and writes its mutation
journal beside that plan. The [full audit and merge/review follow-up](reconciliation-audit.md)
and [final queue snapshot](reconciliation/2026-12-15-final.json) preserve the
2026-12-15 reconciliation; later dispatched work can change these observed counts.

Application re-reads each issue under the local dispatcher lock, preserves active/review/closed issues and concurrently revised bodies, applies native edges before readiness, retains original publication text as historical context, and writes a read-back journal. The lock is not distributed; re-read GitHub state before each mutation and coordinate potentially conflicting changes across containers/worktrees. New-manifest packages are graph context only unless the reviewed plan explicitly lists their permanent IDs in `apply_new_packages`. It does not merge code, claim work or infer readiness. Each issue mutation releases the local lock before the next, allowing dispatch in this checkout between changes. If a lock or API update fails, reconcile the recorded outcome before resuming; never delete another session's lock.

Publisher regression tests use the frozen historical Subscriptions/Assets inputs in `fixtures/` so updating live queues does not change the publisher safety tests or their expected outcomes. The combined-graph test still validates all current manifests.

## Progress notes

Write each new pass to its own file, `progress/<date>-<short-name>.md`, and do not edit it after it merges. [progress.md](progress.md) is frozen history; read it, then the files in `progress/`. Planning PRs are squash-merged while `feature/planning` keeps its history, so appending to one shared file conflicts on every PR. Other files edited repeatedly on the branch can still conflict.
