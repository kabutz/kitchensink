<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink backlog publication progress

AI-generated educational example. Not production software.

Current role 03 is **QA (`qa`)**, with ownership `agent:qa`; the dated tables
below retain their original role spelling. Follow the [QA rename rollout](qa-role-rename-rollout.md)
before applying GitHub or host changes. Exactly eight implementation roles remain.

## Further utilization work — 2026-12-16

Procurement #98 and Treasury #492 had explicit requests for named owner
decisions but no dispatchable review assignments. Core #570 and Integration
#571 now review exact Treasury #517; Finance #572 and Integration #573 review
exact Procurement #440. These reviews do not themselves provide producer or
Workflow APIs or release #144/#208.

At integrated `6c3187aa3b839611603511f87685bee7043e9a69`, Payables
expense invoices and payments accept foreign currencies while posting their
nominal amounts to Accounting's functional-currency journal API. Finance can
dispatch independent implementation #569 to fail closed without inventing FX
or changing historical entries. It is disjoint from Receivables #557/#549;
no open PR touched `erp-payables/` at publication.

At integrated `6c3187aa3b839611603511f87685bee7043e9a69`, Finance and
Integration's original checkout reviews #481/#482 were closed after their
recorded REVISE decisions. Separate #558/#559 review the corrected #520
revision; #483 remains in review and the proposed APIs are not available.
Core can dispatch #560 to document the existing Subscriptions preview's
pre-tax and rounding semantics, a real prerequisite of #379. Finance defect
#557 records unconverted foreign-currency invoice/payment amounts entering
Accounting's functional-currency journal API; it waits for overlapping #549.
The erroneous brief #379→#282 edge was removed and corrected to #560.
PR #548 explicitly requires exact-head Core, Finance and Logistics decisions;
#561–#563 route those independent reviews. The COGS producer chain and Workflow
remain blocked until acceptance and actual producer integration.
Operations can dispatch #564 for the distinct, later asset correction #540.
Its gate replaces superseded #510 without reviving that review's retracted
finding; #29 and #395 remain gated on acceptance and real producers.
At the subsequent live snapshot there were **19 ready, 0 active, 57 blocked
and 21 review** across 97 owned issues. Of 223 open issues, all 126 unowned
issues were roll-up parents; no owned leaf had multiple agents or an invalid
status count. Core, Finance, Logistics, Manufacturing, Operations and
Integration had dispatchable work. QA and UI did not. Most newly ready work is
necessary owner review, not application implementation; this is not full
restoration of implementation throughput.

At integrated `4ae0f91f480ca9c62412d8ce610c9fed229f8d7d`, Planning
published and verified **#544** for the missing Service RMA workbench and
**#545** for independent real-app Procurement CSRF regression coverage.
Manufacturing claimed #544; QA can dispatch #545. The original #169 and #97
remain blocked on those respective residual acceptance gates.

At the subsequent queue snapshot there were **0 ready, 2 active, 57 blocked
and 24 review** issues across 83 owned issues; 209 issues were open overall.
PR #546 merged the standalone Reporting query at `6c3187a`, releasing Core
registration #360 (PR #551) and nonduplicate verification #220 (PR #550).
PR #547 merged a proposed Projects/Workforce contract correction, but does not
release #378, which also needs acceptance, producers and Workflow registration.
Open PRs #548–#551 require owner review; #548 explicitly requires exact-head
decisions and must not auto-close its acceptance gate prematurely.

The owner merged WIP proposal #543. Its `Closes #490` auto-closed an issue
whose affected-owner decisions remain outstanding, so Planning reopened #490
in review to preserve #377's native acceptance gate. The original proposal is
not an available implementation. See the [utilization record](reconciliation/2026-12-16-utilization.json).

## Urgent utilization reconciliation — 2026-12-16

The [utilization record](reconciliation/2026-12-16-utilization.json) documents
47 completed issue closures and eight released work packages. At the latest
snapshot the live queue was **2 ready, 3 active, 54 blocked and 31 review**
across 90 owned issues, down from 137; 216 issues remained open overall. Counts
can change with concurrent dispatch.

The owner merged proposals #540, #541 and #542 at integrated
`54eca330270b934c7e0bd2637216352b33f908fc`; each still requires affected-owner
decisions and does not by itself release dependent producers. PR #542
auto-closed #396 despite those outstanding decisions; Planning reopened it in
review to preserve #397's acceptance gate. No PR was open at the snapshot.
This is a partial reconciliation: the remaining review and blocked issues still
require individual evidence-backed reassessment. No merge or implementation
work was performed by Planning.

## Post-merge dependency reconciliation — 2026-12-16

Audited integrated `origin/master` at `79da33b94326902f81ed86ed0e7817e370f85fd3`
and applied the reviewed [six-issue reconciliation](reconciliation/2026-12-16-postmerge.json).
Completed packages #159 (Quality registration/receipt inspection) and #167
(Service registration/installed assets) were closed after verifying their
integrated implementations. #162 now waits only for Manufacturing genealogy
#380 (itself blocked by #377); #375 waits only for Workflow registration #207;
#398 waits for #207/#397; and #401 waits for #207/#400. Removed obsolete edges
#162→#359, #375→#475, #398→#358, and #401→#358. Live GitHub dependencies and
issue states were read back after mutation.

The post-application `scripts/look-for-issues.sh` snapshot reports **0 ready,
0 active, 59 blocked and 78 review** across 137 open owned leaves. No role has
ready work at this observation; the dispatcher remains the only claim path.
Planning tests: 28 passed; combined graph: 32 manifests / 245 leaves, acyclic;
the six-issue overlay: 103 nodes, acyclic. The license check reports only two
errors in pre-existing `.idea/compiler.xml` and `.idea/encodings.xml` edits
that removed their SPDX headers; those unrelated user changes were preserved.
See the [post-merge audit](reconciliation-audit.md)
and [application journal](reconciliation/2026-12-16-postmerge-applied.json).

## Canonical QA cutover — 2026-12-16

PR #524 is merged; Planning applied the in-place `agent:qa` label rename after
owner-confirmed pause. All 17 QA issue IDs and statuses/assignments/dependencies
are preserved. The clean Mac `kitchensink-qa` / `feature/qa` home tracks merged
`origin/master`; archives retain the #392 history. Canonical Planning tools
prevent old label recreation. See [the verified rollout](qa-role-rename-rollout.md)
and [after snapshot](reconciliation/2026-12-16-qa-role-after.json). Separately
supplied Docker v7 host migration/Projects v2 role-option verification remain
owner checks where not already completed.

## Current refresh — 2026-12-16

The current queues and review gates supersede the historical publication tables
below. See [the integrated dependency/draft refresh](reconciliation-refresh-2026-12-16.md)
and its saved native-graph snapshot. Source cutoff:
`3a77b5b2c754cdfad08219c9b207a9f0065ed41f`.

- Reconciled integrated Manufacturing/graph work and promoted the genuinely
  unblocked Service registration, CRM packaged evidence and release-candidate
  verification; agents have already completed/submitted these bounded tasks.
- Completed user-approved forward-only repairs on existing PRs #289/#291/#488.
  Projected integration verification passed: 39 Payables tests, 24 Treasury tests
  and both corrected packaged acceptance cases. Issues #135/#143/#11 are review.
- Distinguished authored proposals from remaining author work across the six
  original draft PRs. Exact affected-owner acceptance remains required; removing
  a draft flag never publishes an API.
- Published #490/#491/#492 for actual WIP/payroll corrections and the missing
  executable Treasury lifecycle; #498/#500 already submit the first two.
- Published #501–#515 for actual appointment/approval-source reviews, concrete
  Service/Quality/subscription author corrections and exact corrected-revision
  asset/WIP/payroll reviews. These preserve all original implementation gates.
- Core's explicit #477 acceptance releases only the bounded QA graph handoff
  #479. Completed checkout REVISE reviews release the existing author correction
  #483, while paid/refund producers and scenarios stay blocked.
- Planning dependency reconciliation and draft triage are continuous standing
  responsibilities. No master changes, PR merges, force pushes or application
  business implementation were performed by Planning.

## Home-branch reconciliation — 2026-12-16

- Audited all eight fetched `origin/feature/<role>` refs at master
  `83ac13aaacf2e51f21faa8e39323d0318fa9afa8`. Core and QA are aligned; Finance
  is behind only (78/0); Integration, Logistics, Manufacturing, Operations and
  UI share the four-commit planning-only tip (82/4). Local agent worktrees are
  not present in this Planning checkout, so their clean/dirty state remains
  unverified. No live branch was changed.
- The Core four-commit history is preserved in `archive/core-*` and
  `feature/planning`; its only content changes are superseded planning manifests
  and the canonical issue-search helper. The archived QA AP change is already
  integrated; the QA role-renaming rollout remains the source for its historical
  archive reconciliation.
- Published the P0, ready Integration work package #531 under feature #530.
  Core had no ready leaf, but the only prerequisite of #359 was completed by
  merged PR #499; the former #443 root-file conflict is also merged. Under the
  dispatcher lock, Planning removed #358's obsolete dependency and restored
  #359 to `status:ready`, preserving its existing issue-branch recovery
  instruction. Core can resume independently without waiting for #531.
- Manufacturing #505 remains active on its recorded issue branch. Do not
  rewrite its home until the role is idle/stopped and its local dependency is
  verified. Other local agent status is unavailable here; remote home realignment
  remains an explicitly owner-authorized operation after archive verification.
- Full evidence, exact refs, open-PR/assignment checks and owner actions are in
  [the branch audit](home-branch-reconciliation-2026-12-16.md); permanent IDs
  #530/#531/#532 are recorded in [issue-mapping.json](issue-mapping.json).
- Independent QA package #532 is blocked until #531 submits a reviewable PR;
  Planning will pin the exact candidate SHA and release QA before merge.

## Historical publication baseline

Live GitHub verification: master `8dada80c9d0b5e0014827f9fc43a6dc02abe8700`; 261 permanent issue mappings through issue #265.

## Published modules

| Specs | Work packages | State |
|---|---:|---|
| 19 Fixed Assets | 14 leaves, 1 epic, 4 features | Published #18–#33 and #263–#265 |
| 20 Subscriptions | 10 leaves, 1 epic, 3 features | Published #1–#14 |
Remaining functional specifications 00–18, 21–27 and 30 were audited and published in the issue range #35–#255, plus the independent QA backlog #256–#262.

## Live implementation queues

| Agent | Open leaves | Ready | Blocked | In progress | Estimated open production LOC | Estimated open test LOC |
|---|---:|---:|---:|---:|---:|---:|
| Core | 39 | 34 | 3 | 1 | 8945 | 13430 |
| UI | 5 | 5 | 0 | 0 | 1300 | 2000 |
| Junie QA | 10 | 5 | 5 | 0 | 1300 | 2900 |
| Finance | 22 | 21 | 1 | 0 | 5020 | 7780 |
| Logistics | 12 | 12 | 0 | 0 | 2880 | 4560 |
| Manufacturing | 12 | 12 | 0 | 0 | 2880 | 4560 |
| Operations | 15 | 14 | 1 | 0 | 3335 | 4390 |
| Integration | 22 | 9 | 13 | 0 | 6050 | 8290 |

The first five ready issues per role are live in GitHub and can be selected with `agent:*` plus `status:ready`. Parent epics and feature trackers are not implementation assignments.

## Graph and publication status

- Combined graph: 30 manifests, 142 leaves, acyclic in the planning publisher check.
- Publisher unit suite: 10 tests passing.
- 261 permanent ID mappings in `issue-mapping.json`.
- Fixed Assets native dependencies and Subscriptions mappings remain preserved.
- Next work is dispatcher-driven; the planning agent no longer assigns or implements issues.

## Re-planning log

### Registration ownership and Flyway ordering (master `2d01f01`)

- **#305 [KS-00-005]** (new, Core, blocked by #304 plus an owner veto window) adopts `spring.flyway.out-of-order=true` with guardrails. Adding a lower-range migration to a database that already has V25001 fails validation by default; this was verified with Flyway 12.11.0 and H2 2.5.252.
- **#151 [KS-14-001]** is re-owned from Manufacturing to Core: every registration file is Core-owned under shared contract §6. It is blocked by #305.
- **#167 [KS-16-001]** (blocked by #305) and **#159 [KS-15-001]** are blocked pending a split into a Core registration leaf and a Manufacturing domain leaf.
- **Reactivation:** #304 merges → Planning marks #305 ready under the dispatcher lock → #305 merges → Planning marks #151 ready. Native `blocked_by` links enforce the order.
- **Manufacturing worktree:** its 148 staged paths equal `8dada80` and are a stale-worktree reversal of merged master work. None of them is Manufacturing work. The attribution and recovery steps are on #151.

### Migration and transaction ownership clarification (master `0d5ceca`)

- **#41 [KS-00-003]** is a Core documentation task limited to `docs/architecture.md` and `docs/data-ownership.md` (0 production, 0 test, about 55 documentation LOC). Acceptance is a source-backed migration ownership guide and a worked transaction/retry/rollback example, not new runtime behavior.
- **#305** retains the separate Flyway ordering decision, configuration, upgrade tests and operator documentation. #41 neither depends on that decision nor authorizes it.

### Packaged UI resources and notification contrast (master `0d5ceca`)

- **[#255](https://github.com/kabutz/kitchensink/issues/255) [KS-30-005]** is limited to a named-module HTTP resource check for `/dashboard` and `/crm/accounts`, and a contrast fix for the unread-count badge (4.5:1 text, 3:1 edge). The previous 3.763:1 text measurement is baseline evidence, not a verified fix.
- UI owns the badge CSS, focused UI tests and verification notes in `docs/ui-testing.md`; `docs/ui-design-system.md` records any token change. No domain regression, shared harness, restart scenario or global status edit is required. The launcher, routes and assets are already integrated; other UI leaves are not prerequisites.

### Recall evidence and migration sequencing — 2026-12-15

- Audited `WorkOrderService`, `InventoryService.traceBatch`, `FulfillmentService.shipmentStockEffects` and the explicitly non-authoritative Quality calculator proposal. Draft BOM material snapshots are not executed component-to-output genealogy, and physical shipment issue evidence alone does not establish delivery.
- **[#162](https://github.com/kabutz/kitchensink/issues/162) [KS-15-004]** retains evidence-backed persisted recall/delivered-lot acceptance and remains blocked. Its corrected dependencies include #161, #154 and the new contract decision. No snapshot-only substitute or foreign-table adapter is authorized.
- **[#336](https://github.com/kabutz/kitchensink/issues/336) [KS-14-005]** is a bounded, documentation-only Manufacturing/Quality contract decision, ready for dispatcher assignment. It must specify producer-owned public signatures, source identities/units, partial production, reversals, completeness and delivery/customer evidence, with affected-owner review. A proposal is not an available API; Planning must attach any resulting implementation leaves before #162 becomes ready.
- **#154 [KS-14-004]** remains blocked for that decision and a scope/ownership audit; split execution/cost/genealogy work if the agreed implementation exceeds 1,000 production LOC. Its native prerequisites also record #153's MRP/migration predecessor.
- PR **#335 merged during re-planning** at `3f46f9e`; `feature/planning` now includes that master revision. Quality V15001–V15002 and JDBC/JPMS configuration are integrated. Recheck the next unused migration at implementation time (V15003 is only a candidate). Core's #305 ordering policy and the Quality registration split tracked by #159 still gate canonical discovery and populated-database upgrade; do not enable outOfOrder in #162.
- Verification: 30 manifests / 144 leaves form an acyclic combined graph; all 10 publisher tests pass; license check inspected 1,425 files with zero errors. No application implementation or Maven test run was needed for these planning changes.

### Full blocked-backlog reconciliation — 2026-12-15

- Audited all 82 blocked issues against integrated `a2e13184e51acdba656fe682c559585e868d0d1e`, actual producer APIs/migrations/tests and GitHub comments/native prerequisites/merged PRs, including squash merges.
- Applied 51 blocked-to-ready promotions and removed 18 obsolete native edges. Published 36 bounded affected-owner/producer/residual leaves under #342; corrected Integration's five licensing backlog leaves and the unowned UI defect #312. Original acceptance remains in linked residual work; active/review assignments were preserved.
- Executed `scripts/look-for-issues.sh`: 76 ready / 4 active / 48 blocked / 7 review across 135 owned actionable leaves; no owner/status cardinality errors. Manufacturing submitted #382 and claimed #357; Core claimed #305 and UI claimed #251 during reconciliation.
- [Complete per-issue audit, queue counts and bottlenecks](reconciliation-audit.md); [reviewed plan](reconciliation/2026-12-15.json); [verified mutation journal](reconciliation/2026-12-15-applied.json); [observed final snapshot](reconciliation/2026-12-15-after.json). Reporting/Workflow bootstrap dependencies and true Inventory/production/financial ownership gates are explicit.
- Continuous reconciliation is now part of `specs/agents/09-planning.md`. Validation: 22 planning safety tests pass; 31 manifests / 180 leaves and the full native graph are acyclic; license check passes for 1,435 files after adding the mandatory reporting-helper SPDX header. No application behavior or master changed.
- Planning's independent history is preserved. The audit is also delivered from a clean review branch based on `origin/master` to avoid prior squash-integration conflicts without synchronization merge commits or rewriting published history.

### Merge/review follow-up and final snapshot — 2026-12-15

- Integrated evidence 772bd1a4362bd20c0939d1e8b13c287d708f0564; issue snapshot 2026-12-15T19:58:59Z. All 82 original blocked cases audited; 52 promoted; 38 native edges removed/replaced; 50 bounded work packages published.
- Current counts: 65 ready / 6 active / 51 blocked / 24 review. All actionable leaves have exactly one valid owner/status; full native graph acyclic. Concurrent agents own the active/review transitions.
- Recent owner merges released #151/#358/#359/#373/#374. Completed REVISE reviews now gate real corrected contracts, and actual booking/Service billing/Storefront financial residuals are explicit. #395 exact-SHA review follow-ups are coordinated without resetting claims.
- [Final per-role counts, all promotions/removals, retained acceptance, top ten bottlenecks and PR priorities](reconciliation-audit.md); [machine-readable snapshot](reconciliation/2026-12-15-final.json). Historical sections above are superseded where marked.
- Planning changes only; 22 tests pass; 31 manifests / 194 leaves and 140 reconciled nodes validate. License check: 1,455 files, zero errors; diff check passes. Final work is published on independent feature/planning without merge/reset/force-push.

### Resumed reconciliation and workflow-safety follow-up — 2026-12-16

- Integrated source 8139ca830872ba5d970bae2b1d1bd727b0f8cf10; snapshot 2026-12-16T05:05:53Z. All 82 original blockers audited; 52 original issues promoted across the audit; 57 native edges removed/replaced. Published 82 bounded owner-review/producer/residual leaves (32 in the resumed pass).
- Final live queues: 35 ready / 2 active / 67 blocked / 47 review. Every role has ready work; every actionable leaf has exactly one valid owner/status. No native cycles. #417 was the sole new unowned leaf and is now bounded Core verification of the already integrated canonical sync implementation.
- #443 already contains the build-graph correction; no duplicate fix was authorized. Actual shipment-date, WIP, payroll source-state, Service, holds, checkout/Sales/AR and test-harness capabilities retain explicit ownership/gates. Finance resumes original draft #289/#291 through append-only documentation repair.
- Legacy preserved-home tooling is now verified/exported from origin/master before execution; all agents/prompts/docs inherit the guard, with 16 real-Git sync tests. Planning has 22 passing safety/publisher tests; combined 31-manifest / 226-leaf and 172-node overlay graphs are acyclic.
- [Complete latest results and bottlenecks](reconciliation-audit.md); [current machine snapshot](reconciliation/2026-12-16-final.json). Earlier count snapshots remain historical. No application implementation or master merge by Planning.

- Final delivery validation: 38 tests (22 planning + 16 synchronization), Bash syntax, graph and diff checks pass. License check: 1,470 files, zero errors.

## Incremental lifecycle reconciliation — 2026-12-17

- Integrated baseline: `2f767636994a709d1ceee66742eedf11662bdeea`. This is a delta from the 2026-12-16 audit, not a replay of the feature-tracker/epic audit. Two PRs are open: #611 (dated Inventory reservation consumption, implementation review) and #574 (draft planning checkpoint).
- Live GitHub snapshot: **113 open issues**, **26 feature trackers**, **18 epics**; 8 ready / 1 active / 52 blocked / 8 review across labeled open issues. By type, **36 implementation issues are blocked, 0 are ready or active, and #463 is the sole implementation issue in review**. `scripts/look-for-issues.sh` reports:

  | Agent | Ready | Active | Blocked | Review | Total |
  |---|---:|---:|---:|---:|---:|
  | Core | 1 | 0 | 8 | 0 | 9 |
  | Finance | 1 | 0 | 5 | 1 | 7 |
  | Logistics | 0 | 0 | 5 | 3 | 8 |
  | Manufacturing | 1 | 0 | 5 | 1 | 7 |
  | Operations | 2 | 0 | 2 | 1 | 5 |
  | Integration | 3 | 1 | 22 | 2 | 28 |
  | QA | 0 | 0 | 4 | 0 | 4 |
  | UI | 0 | 0 | 1 | 0 | 1 |

- Verified #548 already uses non-closing `Refs #394`; #394 is closed, so no PR edit/retry was needed. Core #588 accepted #463's exact contract; its stale blocked/no-code issue paragraph now records open PR #611 and `status:review`. The implementation is not integrated, so the dated shipment chain remains gated on that merge and downstream Sales/Fulfillment/Workflow work.
- Closed #395 and completed exact-review assignments #589–#590 and #596–#599. Owner/reviewer tasks #591, #594, #601, #606 and #609 also closed with their recorded ACCEPT/REVISE evidence. #483 was reopened as Core-ready for one stale status-line correction: the merged contract still says Finance/Integration acceptance is pending despite #589/#590; #404/#484/#485 remain blocked until the correction is merged. No APIs are claimed available.
- #361 is ready for Finance to revise the WIP contract after Logistics/Manufacturing/Integration REVISE decisions; #490 is blocked on #361. #356 is blocked on #506’s unresolved trusted inspection-marker authority, and #376 retains #506 after its stale closed #467 edge was removed. #29 remains blocked on #607/#608. #396 is ready after Core REVISE; Integration #610 and Service/Manufacturing #612 remain review tasks. #98/#492 remain in review with #600/#602 pending; prior completed owner reviews are closed.
- No implementation issues were created. Eighteen bounded exact-revision review tasks were published under existing features; nine are closed with recorded owner decisions and nine remain open/active. No complete feature tracker or epic was closed in this delta.
- The 37 open implementation estimates total 14,735 production / 13,450 test / 1,918 documentation LOC. Excluding the 300/250/45 estimated package LOC already implemented in open PR #611 leaves about **14,435 production / 13,200 test / 1,873 documentation LOC** still to integrate or write. Of that, repository recovery tooling #531 accounts for 400/600/350 LOC; the application-feature-only remainder is about **14,035 production / 12,600 test / 1,523 documentation LOC**. A rough **70–110 contributor-day** equivalent assumes 250–400 aggregate changed LOC/day; this is not measured throughput and excludes review, integration and decision wait time. The portfolio is not yet a coherent runnable baseline: there are no ready implementation leaves and substantial real producer, finance, inventory, Workflow and acceptance work remains.
- No percentage-of-completion claim is made. The 31-spec completion matrix remains a follow-up: this incremental pass did not re-audit unchanged original specifications, and the 2026-12-16 audit remains the broad evidence baseline. Genuine owner/architecture gates include #355/#369/#371, #218/#531, the WIP authorization/source-line rule (#361/#506), the fixed-asset source map (#29), and outstanding settlement/refund and Workflow contracts.
- Validation: publisher check-all passes with 32 manifests / 269 leaves and an acyclic combined graph; offline reconciliation validates all 82 audited blockers and 207 reconciled nodes acyclic; 28 planning tests pass; `scripts/check-licenses.sh` inspects 1,577 files with zero errors; `git diff --check` passes.

## Review-correction resumption and queue audit — 2026-12-17

- Updated `AGENTS.md`, the shared contract, all eight implementation-role specifications, the Planning specification, dispatcher, startup prompts and dispatcher README. An author may now resume actionable exact-head feedback on their own `status:review` issue through `--resume` without Planning/owner permission; the dispatcher checks role/status, active slot, dependencies, clean checkout, unique branch ownership and refuses divergent local/remote tips. It creates no issue or branch; blocked corrections remain pending while unrelated ready issues remain dispatchable.
- #610's bounded Integration REVISE on PR #603 was already closed as completed by `kabutz-juppies2`; after verifying Manufacturing's exact-head REVISE was recorded on #396, Planning closed completed review-only #612. PRs #615/#616 are merged and issues #473/#336 are closed. PRs #614/#617 have since merged, but #361/#364 remain open in review pending exact-revision owner acceptance; their corrections remain proposals, not APIs. PR #618 is open against #396. #492 is now closed after bounded exact-revision decisions. #98 remains open in review: Finance and Integration accepted PR #586's metadata-only scope, but Integration recorded a documentation-status/provenance correction. Its issue branch has been deleted, so the dispatcher correctly cannot safely resume it; no replacement branch or issue was created. #532's missing native edge to its required blocked Integration prerequisite #531 was added and verified. #531 remains blocked by missing workflow publication scope; #254 by absent browser capability and safe populated fixtures; #218 by unresolved report/metric selection. These are real evidence/environment/decision gates, not Planning-permission blockers.
- `scripts/look-for-issues.sh` after the latest concurrent changes reports the following live snapshot; claims were preserved:

  | Agent | Ready | Active | Blocked | Review |
  |---|---:|---:|---:|---:|
  | Core | 1 | 1 | 5 | 0 |
  | Finance | 1 | 1 | 3 | 1 |
  | Logistics | 1 | 0 | 4 | 1 |
  | Manufacturing | 0 | 0 | 5 | 0 |
  | Operations | 0 | 1 | 2 | 2 |
  | Integration | 0 | 0 | 22 | 0 |
  | QA | 0 | 0 | 4 | 0 |
  | UI | 0 | 0 | 1 | 0 |

  Live repository total: 100 open issues (44 backlog, 46 blocked, 3 in progress, 3 ready, 4 review) and two open PRs (#618 and draft #574). No new work packages or ready promotions were justified. Empty queues remain gated by actual producer, decision, or cross-module dependencies. The only open-issue body matching explicit Planning/permission language was Integration #531: its committed branch cannot be published because the existing token lacks required `workflow` scope. This is a genuine publication-permission blocker, not a review-resumption gate; no credentials were inspected or changed, and it does not prevent unrelated dispatch.
- Verification: 10 isolated dispatcher tests and 28 Planning tests pass; `publish.py --check-all` validates 32 manifests/269 leaves; offline reconciliation validates 82 audited blockers/207 nodes acyclic; license check covers 1,578 files with zero errors; shell syntax and `git diff --check` pass. The first dependency POST for #532 returned HTTP 422 because it used `issue_number`; the retry used the required internal `issue_id`, and a fresh GET verifies exactly one blocker, #531. GitHub mutations were closing completed review-only #612, adding the justified #532 dependency and updating PR #574's description; no active implementation assignment or implementation branch was changed by Planning. No credentials were inspected or changed.

## Final queue refresh after concurrent submissions — 2026-12-17

- This later live read supersedes the earlier queue table above. Repository snapshot: **100 open issues** (44 backlog, 46 blocked, 3 in progress, 1 ready, 6 review); **4 open PRs**: #619, #620, #618 and draft #574. Open implementation issues: 30 blocked, 2 in progress, 1 ready, 2 in review.

  | Agent | Ready | Active | Blocked | Review |
  |---|---:|---:|---:|---:|
  | Core | 0 | 1 | 5 | 1 |
  | Finance | 0 | 1 | 3 | 2 |
  | Logistics | 1 | 0 | 4 | 1 |
  | Manufacturing | 0 | 0 | 5 | 0 |
  | Operations | 0 | 1 | 2 | 2 |
  | Integration | 0 | 0 | 22 | 0 |
  | QA | 0 | 0 | 4 | 0 |
  | UI | 0 | 0 | 1 | 0 |

- Concurrent submissions: PR #619 implements Core #404; PR #620 implements Finance #485; both are open. #406 remains behind six native prerequisites (#404, #207, #208, #209, #484 and #485), so these two merges would release two direct edges but not the whole Workflow gate. #619 records a full-reactor `RiskServiceTest.missingFxMarkedExplicitly` failure alongside passing targeted checks; #620 records 49 passing focused Receivables tests. PR #618 is the corrected appointment contract for #396, with 17 focused Service tests passing, but still requires exact owner acceptance. No PR was merged or altered by Planning.
- The only ready implementation issue is Logistics #474. Seven roles have no ready issue because remaining leaves are genuinely blocked, active, or in review; no new work was invented. The stale Documentation correction on #98 is legitimate, but its original issue branches have been deleted, so `--resume` correctly refuses rather than fabricating a continuation branch; Logistics can take #474 meanwhile. #361/#364 have merged correction proposals but remain in review pending exact-revision decisions. No module-completion claim or percentage is made.

## PR-history-aware review-correction recovery — 2026-12-17

- This checkpoint supersedes the dispatcher limitation recorded immediately above, without repeating the backlog audit or changing any implementation-issue status. `--resume` now reuses a linked open-PR branch, creates a correction branch from freshly fetched `origin/master` for merged work, and attempts closed-unmerged PR-head recovery before any explicitly evidenced fresh fallback. If all issue branches/open PRs are absent and acceptance is already satisfied in master, `--complete --evidence TEXT` records the integrated SHA and closes the stale review issue. An unrecoverable correction remains unclaimed and `--next` stays available for independent ready work.
- #98 remains a Logistics review item; Planning did not claim it, create a branch, or change its status. Its previous merged PR/history and outstanding documentation-status/provenance feedback are preserved, so the assigned Logistics agent can now apply the dispatcher recovery after confirming the exact correction remains outstanding; the dispatcher requires explicit missing-head/scope evidence before any fresh branch.
- Updated root/shared/role instructions, Planning guidance, generated launcher prompts and assignment documentation consistently. Local verification: 17 dispatcher tests, 10 canonical role tests, 17 synchronization tests, Bash syntax and `git diff --check` pass; license scan inspected 1,578 files with zero errors. The pre-existing GitHub run's role-test failure was traced to its fixture not supporting REST repository calls; that fixture now passes locally and will be rechecked by the new PR run. No application behavior, master, or assigned implementation work changed.
## Implementation-capacity checkpoint — 2026-12-17

Integrated source: `origin/master` `ff76aafb5ca59f09a4180293e74ee2343c046ced`. Live REST snapshot: 97 open issues, 26 open feature trackers, 19 open epics; 47 blocked leaves, 3 review leaves, no active claims, and one open PR (#635). `scripts/look-for-issues.sh` reports:

| Role | Ready | Active | Blocked | Review |
|---|---:|---:|---:|---:|
| Core | 0 | 0 | 5 | 0 |
| Finance | 0 | 0 | 4 | 2 |
| Logistics | 0 | 0 | 4 | 0 |
| Manufacturing | 0 | 0 | 5 | 0 |
| Operations | 0 | 0 | 3 | 1 |
| Integration | 2 | 0 | 21 | 0 |
| QA | 0 | 0 | 4 | 0 |
| UI | 0 | 0 | 1 | 0 |

- The only ready leaves are Integration #310 (binary-distribution licensing verification) and #372 (atomic shipment confirmation/COGS). #372 has 22 unique transitive dependents; it is the shortest path to Core registration #207 (21 dependents) and downstream Workflow work. No new issue or status promotion was justified in this checkpoint.
- Other high-impact blockers by unique transitive dependents: #361 (12; finished-receipt/WIP source decision in review), #490 (11; correction to the WIP proposal), #377 (10; actual manufacturing source), #29 (9; fixed-asset source/account policy), #31 (7), #30 (7), #209 (6), and #506 (4). #355, #369, #371, and #396 remain explicit owner-policy decisions; #377/#380/#154 wait on accepted costing/genealogy sources.
- Removed stale edges after verifying merged/integrated prerequisites: #208→#98 (PR #630 closed the bounded handoff), #219→#216/#360, and #220→#216. #218 no longer depends on #216; it remains blocked only by unspecified remaining report producers/denominators. #144’s only native prerequisite is Payables #624; #625 still requires #144, #207, and #624. #208 remains blocked by #207/#209 and no longer owns Procurement producer files; #209 is explicitly limited to Workflow integration and no longer owns Fulfillment producer files.
- Reconciled Reporting completion: dashboard #213 and export/reconciliation #215 are closed; PR #550 verifies cross-entity isolation, #583 adds safe CSV/print, and #633 completes Risk-backed Inventory Aging. The residual #218 still covers other report categories. QA #626/#627/#628 are closed after PR #631 fixed only the legacy Risk test fixture; no production currency policy changed. No complete ERP module is asserted.
- The sole open PR is #635 for #624, with 41 focused Payables tests reported passed, licensing/diff checks passed, and no GitHub check runs. Its merge would satisfy the producer prerequisite for Treasury #144 and one of #625’s prerequisites; owner review is the remaining action. PR #574’s dispatcher recovery changes are already merged at `d92763d`.
- Empty queues are genuine: Core waits on #372/#371/#355; Finance has review work #361/#624 and asset policy #29; Logistics is gated by quality-hold #506 and segregation decision #369; Manufacturing waits on #361/#490/#377; Operations waits on Workforce contract #396 and has review #364; QA’s #235/#367/#381 need their producers and #532 waits on #531; UI #254 has a checkpointed report/seed fixture but still lacks a browser-capable environment for keyboard, focus and no-JavaScript checks.
- The publisher now normalizes bare or prefixed module names to one canonical label; regression coverage includes legacy `module:` values. Planning only: no application code, master changes, PR merges, or changes to active assignments.
- Validation on rebased master: 30 Planning unit tests pass; publisher reports 34 manifests / 273 leaves with an acyclic combined graph; `scripts/check-licenses.sh` inspected 1,624 files with zero errors; `git diff --check` passes. No Maven tests were run because this checkpoint changes planning artifacts only.

## Reconciliation on 2026-12-19 at 258673c8

- Released #264 to Operations. AssetService.ledgerPostings and AccountingService.journal/trialBalance support the as-of reconciliation for posted events. FixedAssetChargeWorkflowTest covers depreciation. Disposal remains unsupported in JdbcAssetService pending #880 and #881 and subsequent implementation.
- Published #879 for Logistics after confirming ProcurementController filters only the first 100 CRM accounts (#825). Split #886 from #210 using the registered billPreview operation and SubscriptionBillingWorkflowTest. Asset jobs and operator screens remain on #210 pending Workflow configuration and migration sequencing.
- Merged proposals #875, #873 and #872 require fresh decisions on #880–#885. Core claimed #880. Owner D2 includes ON_HOLD. Pricing and Storefront still need to decide D6 on #883.
- Ten ready at observation. Core, Finance, Logistics, Manufacturing and Operations had one each, Integration five, QA and UI zero. #876 would release #841 toward #842 and #742, upstream of QA. #878 would release #798 and #799. #877 supplies fiscal years only after integration.
- Keep #823 separate from active #825 until the shared JdbcDemoDataService change settles. Existing demo controls and progress are present but DemoRun lacks elapsed time. #531 still needs coordinated home recovery. No review or active claim changed by Planning.

## Follow-up at 8fc646fc on 2026-12-19

- Released #826 after #889. PlatformService.createFiscalPeriod and AccountingService.postOpeningBalances are integrated. Spec 00 allows the demo Accounting dependency. #828 still needs opening balances and the applicable historical quotation boundary. #823 owns demo progress and page gaps separately.
- Released #798 and #799 after #878 with separate gallery sections and tests. Released #841 after #876 verified frozen operations. UI claimed #798 and Manufacturing claimed #841.
- Core identified a second V19003 constraint that rejects disposal. #891 corrects the proposal before implementation. #892 covers Risk severity 100 and closure through the existing API. #801 remains in review with three REVISE decisions. #877 supplied fiscal years and #890 delivered asset reconciliation.
- Nine ready at observation, six Integration and one each UI, QA and Operations. #860, #798 and #841 active. No open PRs at the initial check. Open blocker counts agree with the updated acyclic graph.

## Purchase receipts and checkout at 93d7d3d4 on 2026-12-19

- #896 Logistics and #897 Finance can proceed independently of production #742. PurchaseReceiptLine lacks the price snapshot, JdbcProcurementService allows repricing after partial delivery and JdbcPayablesService clears the PO price captured at invoice creation. Resolve the 4 × 10 versus 4 × 12 case before implementing receipt posting for #209. Stage 2 demo supplier invoices still wait.
- Split #898 from #406. StorefrontService.checkoutSource and SalesService.createOrderFromCheckout support reservation alone under the accepted checkout handoff. Sequence after #886 for WorkflowConfiguration and migration ordering. Preserve shipment, payment and refund acceptance on #406.
- #894 merged the proposed second constraint correction. #899 Core and unclaimed #881 Integration review blob 805410ca. #263 stays blocked. #895 integrated Risk severity 100 recovery coverage.
- Ten ready at observation, six Integration and one each Core, UI, Finance and Logistics. #798, #841 and #860 active. Native blocker counts match the updated acyclic graph.

## Acceptance and reporting reconciliation at d0661931 on 2026-12-19

- All 16 earlier closure candidates closed. Core delivered the exact 805410ca disposal review on #791, so #899 can close. Keep #801 open for D2, D6 and severity test corrections. No active or review assignment was changed.
- #901 is Core's test-only fix for the JAR resource failure reported on #860. PlatformFlywayRegistrationTest still assumed an exploded directory. The long build remains outside this local pass.
- #902 supplied confirmOperation and costAllocations. Released #842 after checking contract ca38beb4 and the confirmation tests. #742 still needs consumption and reversal. Manufacturing claimed #842.
- Five QA slices use distinct test files. #903 and #904 exercise invoice and asset postings beyond the preview journeys. #905 checks partial shipment costs, failure recovery and receivables. #906 joins Service parts and appointments to billing. #907 verifies combined Workforce postings across close and restart. Corrected #367 and #381 to acceptance tests and removed production ownership from #235. Full scenario acceptance remains open.
- #909 covers immutable approved-time costs and reversal after #752 delivered expenses only. Under #218, #910–#912 and #915 address utilization, quote conversion, delivery performance and the cash conversion cycle. These proposals leave report implementation gated on verified sources and definitions.
- #908 integrated the Finance proposal. #913 and #914 review bcb2c3b3. The owner decision on #209 covers the €112 receipt accrual versus a €120 net invoice, variance allocation and posting rules. #916 separates disposal evidence from #263 and awaits Integration #881 and verified contract acceptance.
- Observed 17 ready and seven active. Integration had seven ready, QA four, Logistics two, Core, Finance, Operations and UI one each. Manufacturing was active with none ready. #531 still needs owner-controlled publication of Integration's existing workflow change. No automatic home recovery.

## Production and receipt reconciliation at afd7fbad on 2026-12-19

- Published ten packages. GitHub and the queue script agree on 21 ready, six active and eight in review. Integration has nine ready, Logistics and QA four each, Core, Finance, Manufacturing and Operations one each. UI is active on #799. Dashboard #802 still needs #799 and #801 corrections. Core can take #924 and Operations #934. PR #921 would supply the shared components for Sales #803 once integrated and verified.
- #918 supplied Logistics proposal fbf8f96c. Finance has claimed #923. Core #924 and Integration #925 review that exact proposal. Logistics recorded technical acceptance of the separate Finance proposal in comment 7874238362 on #209. #913 still has an active claim. Only #899 is currently recommended for closure (Core acceptance on #791, comment 7874092451). No claims changed.
- Corrected #742 to Manufacturing and replaced the superseded labor decision. #842 and each of #928–#931 have 11 transitive dependents. Finance covers WIP and scrap accounts, Logistics shared material disposition and exact serialized output value, Manufacturing output and genealogy evidence. These are proposed boundaries only. #927 independently tests Inventory retry with distinct material memos. Updated #154 to retain output, genealogy and variance.
- #922 addresses unchanged v10 recipe identity across #889, including interrupted loads. #828 needs stock before its first sale. Updated #229 to distinguish stage 1 checks from full receipt reconciliation. #934 verifies the #819 overrun story when an approved budget cut moves a project from zero variance to positive variance.
- #209 still needs the owner’s decision on the €8 invoice variance, functional currency and open-period scope. #819 awaits clarification of historical Service ownership. #531 needs owner publication of the preserved workflow change. Open PRs #919, #920, #921, #926, #932 and #933 were excluded from the integration baseline. Only planning checks ran.

## Review follow-up at aff3a54c on 2026-12-19

- Completed bounded reviews #913, #923 and #924 can close. The REVISE decisions require author corrections to #896 after active #927. No assignment was changed.
- Published #939 Finance and #940 Core reviews of the integrated approved-time proposal. Observed 17 ready issues. Operations claimed #934 and QA moved to another journey.
- #921 supplies fragments but does not release #803 alone. Its cross-module shell still needs #869 acceptance and implementation. Added the missing native review dependency. Earlier merge guidance was incomplete.
- #904 remains in review with open PR #938. Production proposals remain proposals. No application tests run during this pass.
