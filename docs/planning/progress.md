<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink backlog publication progress

AI-generated educational example. Not production software.

Current role 03 is **QA (`qa`)**, with ownership `agent:qa`; the dated tables
below retain their original role spelling. Follow the [QA rename rollout](qa-role-rename-rollout.md)
before applying GitHub or host changes. Exactly eight implementation roles remain.

## Reconciliation closeout — 2026-12-19

Integrated source: `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`.
See the [verified closeout record](reconciliation/2026-12-19-closeout.json)
and the [reconciliation audit](reconciliation-audit.md#closeout--2026-12-19).

- Closed completed review assignments #913 (Logistics ACCEPT, technical proposal
  only), #939 (Finance REVISE) and #940 (Core REVISE). Their decision evidence
  remains linked; none of these closures approves policy or proposal corrections.
- Removed #913 from #209's native blockers after verifying its completed review.
  Also removed the extra #742 edge: it is a separate finished-receipt/WIP slice,
  explicitly outside #209's bounded shipment-COGS scope. #209 remains open and
  `status:blocked`; #896/#897/#914/#923–#925 remain as unresolved gates.
- #899/#923/#924/#927 were already closed. #801 remains open in review with its
  correction PR #954 awaiting fresh exact-blob review. Preserve #896's closed
  state and author-recovery conflict for Logistics/dispatcher coordination.
- PR #943 merged as `3373479436853a31ce399a8419ba8ea29c1656fa` and closes #927.
  It documents Inventory retry identity and adds a restart regression only; it
  does not implement receipt valuation or cost posting. PR-reported checks:
  66 focused tests, package/Javadoc, licensing and diff checks passed.
- Latest integrated queue snapshot (2026-12-19T21:42:51Z): Core 0, UI 0, QA 0,
  Finance 0, Logistics 0, Manufacturing 0, Operations 0, Integration 8 ready.
  No new issue was released by this pass. Agent activity advanced during the
  reconciliation, so the earlier 14-ready / five-active / four-review baseline
  is superseded; current claims were read back and left unchanged.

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

### Targeted reconciliation — 2026-12-17

- Integrated source `855dfe3e98f243794d7256a1f988b8f1bd055e26`; 96 open issues, no open PRs. Observed after changes: ready 5 (logistics 1, manufacturing 1, integration 2) / active 3 / blocked 45 / review 3 across owned leaves.
- All 45 blocked leaves re-read against native edges: no obsolete blocker remains. Open native predecessors are real (#372 → #207 Workflow registration gates ten leaves; #144 gates #625; #361 gates #490/#377/#154).
- Published bounded exact-blob reviews #638/#639/#640 (Logistics, Manufacturing, Integration) for merged PR #614 (blob `56597bd6…`), which had none; #596–#598 apply to the earlier revision only. Linked under #343 and noted on #361.
- Remaining gates without open native edges are owner decisions or capability: #355, #371, #369, #506 (policy source), #29 (approval table/proceeds), #218 (no first report specified), #254 (browser-capable fixture; see its 2026-12-17 comment), #531 (PAT lacks `workflow` scope), #396 (correction branch pushed; GitHub `POST /pulls` failed three times).
- Planning changes only; no application code or master change.

### Owner decisions recorded — 2026-12-17

- Owner (Heinz) accepted #355 (period-total weighted metered proration; unpreviewed periods only), #371 (pre-acceptance cancellation incl. REJECTED/EXPIRED, additive `CANCELLED` migration, accepted quotes never cancellable) and #369 (distinct approver from creator and submitter on SUBMITTED→APPROVED). Decisions are commented on each issue and the three decision issues are closed.
- Promoted #14 (Core) and #104 (Core) to ready; their only native prerequisites were these decisions. Published #641 [KS-REC-144] (Logistics, ready) for the #369 rule. #641 could not be attached as a sub-issue because #343 already holds 100 sub-issues; it is tracked by this note.
- Observed queues after changes: core 2 ready, logistics 2, integration 2; others 0 ready. Remaining owner gates: #506 (inspection-required source), #29 (approval table / disposal proceeds), #218, #254, #531.

### Owner decisions #506 and #29 — 2026-12-17

- #506: owner selected Quality-owned, effective-dated inspection policy with an immutable receipt-draft snapshot, an Inventory-defined fail-closed verifier implemented by Quality (no Inventory→Quality edge, no #160/#376 cycle) and Quality-authorised audited overrides. #506 returned to ready for Logistics' append-only correction; #376/#160 stay blocked until accepted and integrated.
- #29: owner selected Receivables-owned evidence for positive disposal proceeds. Receivables currently posts Dr AR / Cr REVENUE / Cr OUTPUT_VAT with only SALES/MANUAL sources, so published #643 [KS-REC-145] (Finance, docs-only) to specify the producer contract; #263 is natively blocked on it. #29 returned to ready for Finance to reconcile the approval table and reference #643.
- Queues observed after changes: core 2 ready, finance 2, logistics 1, integration 1. Remaining non-decision gates: #218, #254, #531, #396.

### First departmental reports for #218 — 2026-12-17

- Surveyed integrated public producers at `855dfe3`. Reporting depends only on foundation/platform/accounting/risk; producers exist for overdue AR/AP aging (`RiskService.overdue`), project margin (`ProjectsService.costSummary`, administrator-only, "not accounting profit"), supplier exposure (`RiskService.concentration`, open AP + unreceived PO, not spend), per-ticket service SLA, and unaggregated subscription/quotation data. No public producer exists for sales by channel, inventory turns, OTIF, manufacturing yield, quality defects or workforce utilisation.
- Owner approved the first two. Published #644 [KS-24-007] overdue AR/AP aging (no new module edge; limitation note for producers' no-FX open balances) and #645 [KS-24-008] project margin (new erp-projects edge, admin-only, per-currency totals), both Integration/ready under #214. They touch the same Reporting registration files additively and must each start from latest master. #218 remains blocked for the other spec-24 reports.

### Release check after #372 merge — 2026-12-17

- Master `245ab3a` (PR #642) integrates the standalone Workflow shipment COGS slice; #372 is closed. Re-read native edges for all blocked leaves: only #207 (Core, Workflow module/app registration) had its last open prerequisite satisfied, and the root `pom.xml`/`erp-app` still do not reference `erp-workflow`, so #207 is promoted to ready.
- Ten-plus dependents (#208–#211, #375, #379, #398, #401, #378, #406, #625, #32) stay blocked until the registration is merged; several also have other open prerequisites (#361/#377 contract and producer, #364, #397, #144, #30/#31).
- No other blocked issue has a satisfied native edge. Remaining non-native gates: #254, #218, #531, #396.

### Release check after Workflow registration — 2026-12-17

- Master `eae592f`: #655 registers `erp-workflow` (root reactor and `erp-app`); #654 (quote cancellation), #649 (proration), #646/#647 (approver segregation, Quality inspection policy), #653 (overdue aging), #650 (executable payment batches) and #652 (fixed-asset decision reconciliation) are integrated.
- Promoted to ready after verifying their last native prerequisite: #375, #211, #379, #401 (Integration, Workflow leaves; start from latest master, choose the next unused V23xxx, never build on another unmerged Workflow branch) and #643 (Finance; file-overlap blocker #652 merged).
- Published #656 [KS-REC-146] (Core): stale `ServiceFlywayRegistrationTest` expectation for V16008 (found by Integration's #310 audit, unowned); linked as a native prerequisite of #310.
- Not released: #30/#31 (#29 is in review; all four owners accepted only the #604 correction as a proposed boundary and the broader map stays PROPOSED), #490/#377/#380/#154/#209 (#361 received three exact-blob REVISE decisions #638–#640 and needs author correction), #356/#376/#160 (#506 review pending), #625 (#144 review), #378 (#364 review), #397/#398/#168 (#396 correction PR), #254, #218, #531.

### Reconciliation after Integration re-blocks — 2026-12-17

- Source `689c09f` (#657 merged); open PRs #658/#659. Promoted #375 and #379 were claimed by Integration and safely re-blocked for real capability gaps (no payroll/reimbursement `AccountRole`; Receivables has only `SALES`/`MANUAL`, and the accepted #366 decision rejects `MANUAL` for subscriptions).
- Published Finance leaves #660 [KS-REC-147] (Receivables `SUBSCRIPTION` source type and source-typed creation) and #661 [KS-REC-148] (five accepted payroll/reimbursement Accounting roles), both ready, linked under #345 and as native prerequisites of #379 and #375 respectively.
- All other blocked leaves re-read: every remaining native edge points at an open blocked/review issue; no obsolete blocker. Queue head: only #211 plus #660/#661 are ready. Gating reviews/PRs by reach: #361 (releases #154/#209/#377/#380/#490), #29 (#30/#31/#32/#33/#210/#263/#264/#265), #506 (#356/#376/#160), #396 correction PR (#397/#398/#168), #144 (#625), #364 (#378), #656 (#310/#311).
- Owner gates unchanged: #254, #218, #531.

### Release check after #659 merge — 2026-12-17

- Master `80fc802`: PR #659 integrates the stale Service V16008 test fix; #656 is closed. Re-read all 37 blocked leaves' native edges (96 open issues; one open PR, #658): only #310 (Integration, binary licensing technical review) had its last open prerequisite satisfied, so it is promoted to ready with the publication hold and legal-escalation limits unchanged. #311 stays blocked on #310.
- Observed queues after change: finance 2 ready, integration 2 ready (#211, #310) plus 1 active; core, logistics, manufacturing, operations, qa, ui 0 ready. Every remaining native edge points at an open blocked/review issue; no obsolete blocker.
- Gates by reach unchanged: #361 (#154/#209/#377/#380/#490), #29 (#30/#31/#32/#33/#210/#263-#265), #506 (#356/#376/#160), #396 correction (#397/#398/#168; branch `issue/396-correction-pr-618` at `1b10a85` is pushed but the PR is still unpublished after failed `POST /pulls`; operations must retry), #144 (#625), #364 (#378), #660/#661 (#379/#375). Owner gates: #254, #218, #531.

### Release check after #664 merge — 2026-12-18

- Master `6636d03`: #662 (Receivables SUBSCRIPTION), #663 (payroll/reimbursement roles), #664 (Service billing via Workflow, closes #401), #658, #665 integrated. #660/#661 closed. The `repair-pr664.sh` tool is obsolete (PR merged); it had a `--theirs` bug, fixed in `c74fb8d` before obsolescence.
- Promoted #375 (roles verified in `AccountRole`) and #379 (`SUBSCRIPTION` source and `createSubscriptionInvoice` verified). Published #666 [KS-REC-149] (stale pending-migration assertion in `ReceivablesSubscriptionMigrationUpgradeTest`, reassigned to Integration at owner request; PR #667 open) and #668 [KS-REC-150] (QA: `ProcurementCsrfFilterChainWebTest` approves with the creator/submitter, stale after #646's distinct-approver rule), linked as a native prerequisite of #310. #310 returned to blocked after Integration's audit; its ServiceFlyway finding is obsolete at `6636d03`.
- Observed after changes: ready integration 2 (#375, #379), qa 1 (#668); others 0. All other native edges point at open blocked/review issues (#361, #29, #506, #396, #144, #364, #209/#208 chain). Owner gates unchanged: #254, #218, #531.

### #361 contract correction — 2026-12-18

- The author correction already exists: Finance's PR #651 (merge `f2b61a5`) appended the Inventory disposition-authority / fail-closed section answering REVISE decisions #638–#640. Those decisions applied to blob `56597bd6…` only. The revised blob is `0dafa174c4a00b8cff38548921fa028119214dc6` at master `6636d03`.
- Planning cannot author or accept the contract. Published exact-blob review leaves #669 (Logistics), #670 (Manufacturing), #671 (Integration), all ready/P0; no reviewer was active on the new blob. #361 stays in review; #154/#209/#377/#380/#490 remain blocked until all owners ACCEPT, producers are implemented and #490's Finance correction follows.

### #144 status reconciliation — 2026-12-18

- Finance reported #144 as `status:review` with local commit `3aaeaea` and no remote branch/PR. That commit was PR #650, merged 2026-12-17 as `3e44f59` (ancestor of master `6636d03`); the remote branch was deleted at merge and the PR used `Refs #144`, so the issue stayed open. Closed #144 as completed with evidence; no split or continuation needed.
- Promoted #625 (Integration, Workflow payment-batch orchestration): #624 (PR #635 Payables reservation APIs), #207 (PR #655) and #144 (PR #650) are all integrated. Observed: integration 2 ready plus 1 active; finance 0 ready, 3 review, 2 blocked (#30, #490).

### Throughput pass — 2026-12-18 (master `d1a072c`)

- #310 promoted (#668 closed via PR #672; #667 merged). #29's PR #674, #506's PR #647 and #364's PR #673 are merged, but their revised text had no exact-blob decisions; published review leaves #675/#676 (#506 blob `423de8d4…`: Manufacturing/Quality, Integration), #677/#678 (#364 blob `2f0d9925…`: Core, Integration) and #679–#682 (#29 consolidated blob `c9e95314…`: Finance, Core, Integration, Operations). All ready/P0 decision leaves; acceptance is a proposed boundary, never API availability.
- Not releasable by Planning: #396 (correction branch `1b10a85` pushed; PR still unpublished after failed `POST /pulls` — Operations should retry), #361 reviews #669–#671, #254, #218, #531.

### Review round 2 — 2026-12-18 (master `f9332ab`)

- Round-one reviews worked: #361 got Logistics ACCEPT, Manufacturing/Integration REVISE; #29 got Finance/Core REVISE (stale V05003 migration plan), Operations ACCEPT. Finance corrected both texts (PRs #683, #684), changing the pinned blobs (`finished-receipt-cost-source-proposal.md` → `5553c688…`; `fixed-asset-posting-decision.md` → `fd1cdd86…`).
- Retargeted unstarted #681 to the new #29 blob; published exact-blob re-reviews #685–#687 (#361: Logistics, Manufacturing, Integration) and #688–#690 (#29: Finance, Core, Operations). No native edge freed; all other blockers re-read unchanged. Earlier decisions are never reused for a new blob.

### Integration handoff reconciliation — 2026-12-18 (master `d9b9d062`)

- Integration merged #691 (#375), #692 (#379) and #694 (#625, non-closing); #693 merged the #396 contract. #361: Manufacturing and Integration ACCEPT blob `5553c688…`; Logistics re-review #685 is the last open decision. #29: Finance/Operations ACCEPT but Core/Integration REVISE `fd1cdd86…` (Workflow migration must be V23002, gate lock-order and direct-path rule, Workflow wiring); #29 had been closed at 12:36Z, so it was reopened to preserve the gate on #30/#31, and Finance resumes the correction.
- #310 re-promoted: the reporting→projects doc edge that broke `ModuleRegistrationConsistencyTest` is fixed on master. Published #695/#696 (Core, Integration) exact-blob reviews of the #396 contract blob `5810f19d…`. Observed ready: logistics #685, integration #310 plus these two reviews.

### Master red + #361 accepted — 2026-12-18 (master `d9b9d062`)

- Integration's #310 audit found master red: `SubscriptionBillingWorkflowTest` (9 errors, missing `WorkforceService`) because #691/#692/#694 each passed alone but jointly need Workforce/Procurement/Payables/Treasury configuration imports in the Workflow test application. Published P0 #699 [KS-REC-170] (Integration, test-only) and linked it as a native prerequisite of #310.
- #361: Logistics, Manufacturing and Integration all ACCEPT blob `5553c688…` as a proposed boundary. Removed the obsolete #361→#490 native edge and promoted #490 as a bounded Finance verification that the accepted text already contains its correction; #361 stays open for the owner to close (it still lists #154/#209/#377 as dependents). #377 stays blocked on #490.
- #29: Finance PR #697 merged blob `e99ce786…`, but the new Workflow migration number is stale again (`V23002` is #692's). #396: Core and Integration REVISE on `5810f19d…`; Operations resumed the correction. #506 correction PR #698 open. Observed ready: finance #490, integration #699.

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

## Release after #699/#700 and re-reviews — 2026-12-18 (master 2b21097a)

- #699 merged via PR #700 (Workflow test-app composition repaired); #310 native prerequisites (#656, #668, #699) all closed, so #310 is promoted to ready (Integration).
- #701 changed the #396 contract to blob `71366b54…`; published exact-blob re-reviews #702 (Core) and #703 (Integration) as KS-REC-171/172.
- #698 changed the #506 contract to blob `0c55fcbb…`; published #704 (Manufacturing) and #705 (Integration) as KS-REC-173/174. Earlier REVISE decisions apply to earlier blobs only.
- Ready: finance #490; integration #310; core #702; manufacturing #704; integration #703, #705.
- Still gated: #29 (Finance must correct the Workflow migration number), #361 close (owner), #254, #218, #531.

## #396 closed, #397 released — 2026-12-18 (master 2b21097a)

- Owner closed #396 after Integration and Core ACCEPT of blob `71366b54…`. #397 had no remaining native blockers; verified Workforce main source has no appointment API and no open PR touches erp-workforce; promoted to ready (Operations).
- #398 and #168 remain blocked behind #397. #506 (ACCEPT by Manufacturing, Integration), #361 and #379 await owner closure.

## #361, #379, #506 closed; #376 released — 2026-12-18 (master 2b21097a)

- Owner closed #361, #379 and #506. Re-read all edges: #376 has no native blockers and #305 is closed, so #376 is promoted to ready (Logistics, Inventory side only; #506 ACCEPT residuals restated).
- #356 has no native blockers but its deliverable (contract) is satisfied by #412/#506; asked owner/Logistics to close it. #376 has no native edge to #356.
- Still blocked: #377 (#490 in progress), #154 (#377, #380), #209 (#377), #160 (#376), #210/#381 (#32 → #29 Finance correction), #398 (#397).

## #397 integrated, #398 re-scoped — 2026-12-18 (master 873e8097)

- #397 merged via PR #706 (Workforce appointment API, V18008). #207 closed. #398 had no native blockers but Service has no required-skill classification or ticket snapshot (contract requires Workflow to pass it); published #707 [KS-REC-175] (Manufacturing, docs-only contract) and linked it as a native prerequisite of #398 instead of promoting it.
- #490: Finance recorded verification of blob 5553c688 (status:review); owner to close, which clears #377 and then #209/#154.
- #29: no native blockers; still awaiting Finance's corrected blob (migration number).

## #376 integrated, #160 released, #707 reviews — 2026-12-18 (master 21e30c2c)

- #376 merged via PR #708 (Inventory quality holds); #362 already integrated, #506 accepted. #160 has no native blockers; promoted to ready (Manufacturing) with bounded Quality-side scope and the #506 ACCEPT residuals.
- PR #709 merged the Service skill-snapshot contract (blob `0074c35f…`); published exact-blob reviews #710 (Operations), #711 (Core), #712 (Integration) as KS-REC-176/177/178.
- Awaiting: #490 closure (owner) for #377; Finance #29 correction.

## #707 contract REVISE x3 — 2026-12-18 (master 21e30c2c)

- Operations (#710), Core (#711), Integration (#712) all REVISE blob `0074c35f…`: Service `skillReference` allows `.` but Workforce `reference()` rejects it; Core adds idempotency, audit-scope, pre-migration and snapshot-order clarifications. Reactivated #707 (status:ready) for Manufacturing's correction; re-reviews to follow on the new blob.
- #160 in progress (Manufacturing). #490 awaiting owner closure; #29 awaiting Finance.

## #160 merged, #707 correction re-reviews — 2026-12-18 (master ec25af6c)

- #160 merged via PR #713 (Quality quarantine/release driving Inventory holds). #162 still blocked by #380 ← #377 ← #490.
- PR #714 corrected the Service skill-snapshot contract to blob `203826d2…`; published exact-blob re-reviews #715 (Operations), #716 (Core), #717 (Integration) as KS-REC-179/180/181.

## #490/#364 closed; #377 released, #378 re-scoped — 2026-12-18 (master ec25af6c)

- Owner closed #490 and #364. #377 had no remaining blockers (#336, #351, #353, #361 closed); promoted to ready (Manufacturing) with an explicit boundary: Manufacturing-owned actual production-run commands only; Workflow linkage and Accounting journal remain future work; stop and report if scope needs more.
- #378 not promoted: the accepted #364 contract shows Projects lacks a source-kind discriminator (V17003 key collision) and time entries have no immutable cost amount. Published #718 [KS-REC-182] (Operations, Projects discriminator), linked as native prerequisite; #378 to be narrowed to expense-claim import afterwards.

## #377 re-blocked; #707 review round — 2026-12-18 (master ec25af6c)

- Manufacturing blocked #377 (no code): Manufacturing→Inventory edge not in integrated map, #336 contract contradicts itself on transaction owner, and no accepted labor/overhead/receipt-cost source exists. My promotion was premature (I had not read the contract's transaction section).
- Owner decision (Heinz): Workflow orchestrates. Published #720 [KS-REC-183] (Manufacturing, docs-only) to correct the contract, define the Workflow edges and Manufacturing API, and split #377 (component-issue first; finished receipt after a cost source). Native edge #720→#377. #380/#209/#154 remain blocked.
- #707 corrected blob `203826d2…`: Operations ACCEPT (#715); Core REVISE (#716, searchTickets snapshot semantics in r2 §7); Integration #717 pending. Will reactivate #707 once #717 lands so one correction covers both.

## #718 merged, #378 narrowed and released; contract re-reviews — 2026-12-18 (master 30a10cb9)

- #718 merged (PR #719): Projects `sourceKind` discriminator integrated. #378 promoted to ready (Integration), narrowed to expense-claim import (time entries lack an immutable cost amount).
- PR #721 (r3) changed the Service skill-snapshot contract to blob `1851a2d7…`; #717 retargeted (Integration) and published #724 (Core), #725 (Operations) as KS-REC-184/185.
- PR #722 merged the Workflow-orchestrated production-run contract, blob `99f229b3…`; published reviews #726 Core, #727 Logistics, #728 Finance, #729 Integration (KS-REC-186..189). #377 remains blocked; slices 1a/1b follow on acceptance. Slice 2 (finished receipt) needs an owner decision on the labor/overhead source.

## #625 closed; #310 re-blocked on acceptance failure — 2026-12-18 (master a5ec756d)

- #625 closed after PR #723 (packaged ExecutablePaymentBatchWorkflowIT). Finance ACCEPT on production-run blob 99f229b3 (#728).
- Integration's #310 audit at 2b21097a: only DistributionIT.procurementReceiptPersistsAcrossRestart fails (amendment-history text). Published #730 [KS-REC-190] (QA, P0, diagnose and fix) and linked it as a native prerequisite of #310. I could not run builds; cause is not established (candidates: #646 flow change vs stale expectation).

## #378 blocked, #377 contract round, #707 round — 2026-12-18 (master a5ec756d)

- #378 (Integration checkpoint f17e3117): approvedBy = decidedBy cannot pass Projects' uppercase-only reference rule (Platform ids are lowercase). Published #731 [KS-REC-191] (Operations, docs-only) recommending a reversible upper-case mapping; native edge to #378.
- #377 contract blob 99f229b3: Finance ACCEPT, Core ACCEPT, Integration REVISE (Inventory caller reference limit is 20 not 40; selections must cover every FIFO-split movement line). #727 Logistics pending; then reactivate #720 once.
- #707 blob 1851a2d7: Core and Integration ACCEPT; Operations #725 pending.
- QA #730 (DistributionIT failure) ready; blocks #310.

## #707 accepted; #377 correction published — 2026-12-18 (master a5ec756d)

- #707 blob 1851a2d7: Core, Operations and Integration ACCEPT; closable by owner. A Service implementation issue (migration V16010, classification/snapshot) follows once #707 is closed.
- #377 blob 99f229b3: Finance and Core ACCEPT; Integration and Logistics REVISE with the same two findings (Inventory caller reference 1-20 chars; complete FIFO line genealogy). Published #732 [KS-REC-192] (Manufacturing) as one combined correction; native edge to #377.
- Epic housekeeping: #622/#623 closed; the remaining all-children-closed features are closable by the owner.

## Service snapshot implementation published — 2026-12-18 (master a5ec756d)

- #707 closed after Core, Operations and Integration ACCEPT of blob 1851a2d7. Published #733 [KS-REC-193] (Manufacturing, size L, ~600–800 production LOC) to implement the Service classification and ticket snapshot; native prerequisite of #398 (then #168).
- Ready: #732 (Manufacturing contract correction for #377) and #733 (Manufacturing); #730 (QA) and #731 (Operations) in progress.

## #731 merged, reviews for #378 — 2026-12-18 (master 95d647ce)

- PR #734 corrected the Projects/Workforce contract (approvedBy mapping), blob `85a21b0e…`; published reviews #736 (Core) and #737 (Integration). #731 closable after review leaves; #378 resumes after acceptance.
- Epics with all children closed (owner may close): #139, #131, #123, #91, #1, #239, #99.

## #732 merged, production-run re-reviews — 2026-12-18 (master 48d4a1b7)

- PR #735 corrected the production-run contract (blob `adb8b338…`: 12-char request key, line bijection). Published #738 (Integration) and #739 (Logistics) as KS-REC-196/197. Finance/Core ACCEPT applies to blob 99f229b3 only. #377 stays blocked pending acceptance; then slices 1a/1b replace it.
- Ready: core #736, integration #737/#738, logistics #739. Active: manufacturing #733, qa #730.

## #377 re-scoped to slice 1a; #378 and #310 released — 2026-12-18 (master 800492d2)

- Production-run contract blob `adb8b338…` accepted by Logistics (#739) and Integration (#738); Finance/Core accepted `99f229b3`. #377 re-scoped to slice 1a (Manufacturing persistence and evidence port) and promoted. Published #741 [KS-REC-194] slice 1b (Workflow coordinator, blocked on #377) and #742 [KS-REC-195] slice 2 (finished receipt; blocked on #741 and the owner's labor/overhead cost-source decision). #209 re-pointed to #742; #154 blocked on #380, #741, #742; #380 stays behind #377.
- #731 closed; Core (#736) and Integration (#737) ACCEPT blob `85a21b0e…`; #378 promoted (expense-claim scope; resume checkpoint f17e3117, apply upper-casing, recheck Workflow migration version).
- #730 merged (PR #740); #310 promoted.

## Red master: module-map and Service Flyway tests — 2026-12-18 (master 800492d2)

- Owner reported two failing tests: `ModuleRegistrationConsistencyTest` (acceptance-tests→workflow edge from PR #723 missing in `docs/module-dependencies.md`) and `ServiceFlywayRegistrationTest` (`serviceMigrations` substring selector matches Workforce `V18008__workforce_service_appointments.sql` from PR #706). Published #743 [KS-REC-200] (Integration, P0, tests/docs only) and linked it as a native prerequisite of #310.
- Renumbered work-package IDs to avoid duplicates: #741 = KS-REC-198, #742 = KS-REC-199, #743 = KS-REC-200 (KS-REC-194/195/196 belong to #736/#737/#738). Last used: KS-REC-200.

## #29 reactivated for Finance correction — 2026-12-18 (master 800492d2)

- No change on master; #743, #378, #377 ready; #310 claimed with #743 as an open prerequisite. Finance had no ready issue while #29 (blocked, no native blockers) awaited its corrected blob, so I reactivated #29 as docs-only correction work with a bounded brief (no fixed migration number, lock order for direct postInvoice, Workflow wiring). Asset chain #30/#31 stays behind it.

## #29 correction merged; exact-blob reviews — 2026-12-18 (master 232909a0)

- PR #744 corrected the fixed-asset posting decision (blob `43f3096e…`, no fixed migration number, lock order, Workflow wiring). Published #745 Core, #746 Integration, #747 Operations (KS-REC-201..203) for #29 and #748 Core, #749 Integration (KS-REC-204/205) for the Receivables disposal-proceeds proposal #643, which lives in the same file.
- #743 in progress (Integration), #310 released to blocked pending it; #378, #377 ready.

## #29 accepted; slice 1a, Service snapshot and test repair integrated — 2026-12-19 (master da65828d)

- Merged: PR #750 (#743 module-map/Service Flyway tests), #751 (#733 Service skill snapshot), #752 (#378), #753 (#377 slice 1a, 5d463dfa).
- #29 accepted as a proposal by Core, Operations and Integration on blob `43f3096e`; owner closed it. Promoted #30 (Finance) and #31 (Operations); #305 was already closed.
- Promoted #310 (re-audit after #743), #398 (after #733), #741 (slice 1b) and #380 (after #377 closed).
- #643: Core (#748) and Integration (#749) both REVISE blob `43f3096e`. Reactivated for Finance with one combined correction brief (buyer obligation owner or admin assertion, Receivables credit-path rejection, disposal lookup key, lock order). New exact-blob reviews follow after the correction merges. #263 stays blocked.
- Still waiting on the owner: finished-receipt cost source (gates #742, #209, #154); #168 waits on #398.

## #380 re-blocked, #757 published — 2026-12-19 (master da65828d)

- #380 (Manufacturing) correctly blocked itself: slice 1a persists issue-side evidence only, with no finished-receipt or output-lot facts. My promotion was wrong; native blocker added on #742.
- #310 fifth audit stopped on stale `ManufacturingFlywayRegistrationTest` (14005, PR #753) and `ServiceFlywayRegistrationTest` (16010, PR #751). Published #757 [KS-REC-206] (Integration, P0, test-only) as a native blocker of #310. Last used: KS-REC-206.
- Open PRs awaiting owner: #754 (#30), #755 (#31), #756 (#643 correction).
- Process note: module PRs that add a migration should run the erp-app registration tests; they are not part of module builds.

## #30/#31/#398/#643-correction/#757 merged — 2026-12-19 (master 186f0d89)

- Merged: #754 (#30 asset account roles, V05005), #755 (#31 posting-source facts), #756 (#643 correction), #758 (#398), #759 (#757 registration tests).
- Promoted #310 (re-audit) and #168 (after #398). No accounting/workflow registration test exists in `erp-app`, so V05005 and V23003 cannot stale it.
- #32 stays blocked despite no open native blockers: master has no Workflow-to-Assets edge and no Payables expense-line source read, and the owned-file list omits Workflow. Needs a scoping/split pass before promotion.
- #643: published #760 (Core, KS-REC-207) and #761 (Integration, KS-REC-208) for blob `3b2ea79a`. Last used: KS-REC-208.

## #741/#168 merged; #32 scoped — 2026-12-19 (master f7a72122)

- Merged: #762 (#741 Workflow component issues), #763 (#168). #310 is in progress (Integration re-audit).
- Remaining blocked issues with no open native blockers are all owner/standing gates: #742 (cost source), #531, #254, #218; #380 follows #742.
- #32: no Assets ledger-posting evidence contract exists. Published #764 [KS-REC-209] (Operations, docs-only) and made it a native blocker. Re-scope/split #32 after acceptance. Last used: KS-REC-209.
- #643: #760 (Core) in review, #761 (Integration) ready.

## #310 fifth audit — 2026-12-19 (master f7a72122)

- Full reactor with failures ignored: only `ServiceAppointmentWorkflowTest` fails (missing `ManufacturingConfiguration` import after #762/#758 merge order). erp-app 97/97, acceptance 27/27, licenses 0 errors.
- Published #$n [KS-REC-210] (Integration, P0) as native blocker of #310. Last used: KS-REC-210.

## #643 second round — 2026-12-19 (master f7a72122)

- Core #760 and Integration #761 REVISE blob `3b2ea79a`; prior four findings resolved. Remaining: Workflow positive-proceeds inputs, stale "no disposal-id read" vs `postingSource`, explicit `legal_entity` lock boundary. Published #$n [KS-REC-211] (Finance, docs-only). Last used: KS-REC-211.
- #765 (KS-REC-210) awaiting Integration; #310/#311 blocked on it.

## #310 technical audit passed; #311 to QA — 2026-12-19 (master 1a4c0a0d)

- Integration's sixth audit at `1a4c0a0d` was the first clean run: 1,093 tests, 0 failures; 64/64 third-party JARs match inventory, hashes and licenses; check-licenses 0 errors; manifest hash `45b6f7b4…`. Owner closed #310. Publication hold remains; legal items stay with the owner.
- Owner directed #311 (final independent release verification) to QA. Relabelled `agent:qa`, pinned to the exact candidate, promoted.
- #766 (Finance) and #764 (Operations) are ready; #32 waits on #764.

## Owner decision: H2 accepted — 2026-12-19

- Heinz accepted the H2 contributor-licensing-history risk (educational project); H2 remains the file-based database, no migration to HSQLDB/Derby. Recorded on #311 for QA.
- Still open for the owner: source-offer URL; acceptance of Logback, Jakarta Annotations, Tomcat schemas, Normalize.css.
- Heinz also accepted Logback, Jakarta Annotations, Tomcat schemas and Normalize.css (recorded on #311). Only the source-offer URL remains open.
- Source-offer URL decided: https://github.com/kabutz/kitchensink (public). All six owner items resolved; recorded on #311. Publication hold remains until the owner lifts it.

## Owner decision: publication hold lifted — 2026-12-19

- Heinz lifted the publication hold (basis: #310 audit pass at `1a4c0a0d`, six items accepted, source URL decided). Recorded on #311. Agents still do not publish, tag or announce releases; #311 verification continues as non-gating evidence.

## Blocker sweep — 2026-12-19 (master e7af4324)

- Merged: #768 (#766, #643 round-two correction, decision blob `5bf9a4dc`) and #769 (#764, Assets ledger-posting contract, blob `eaa7b670`). Published exact-blob reviews: #770/#771 (#643 Core/Integration), #772/#773 (#764 Core/Integration), KS-REC-212..215. Last used: KS-REC-215.
- 20 blocked issues re-read. Native-blocker-free but still blocked: #742 (owner cost-source decision), #531/#254/#218 (standing gates), #32 (awaits #764 acceptance, then re-scope/split).
- Everything else hangs on #742 → #209/#380 → {#208, #229, #235, #367, #381, #406, #154, #162} or on #32 → {#33, #210, #263, #264, #265}. The owner cost-source decision is the largest single unlock.

## Owner decision: production cost sources — 2026-12-19

- Heinz chose: per-work-center effective-dated hourly labor rate; overhead as a percentage of labor cost per work center; one `actualMinutes` per operation per run entered at confirmation; acceptance by authorized operation confirmation, locked afterwards.
- Published #$n [KS-REC-216] (Manufacturing, docs-only) as native blocker of #742; recorded on #742. Next: exact-blob reviews (Finance, Integration, Core), then split #742. #209, #380, #154 and the QA/Integration leaves behind them follow. Last used: KS-REC-216.

## Contracts accepted; cost-source reviews published — 2026-12-19 (master e2b6347c)

- #643 (blob `5bf9a4dc`) and #764 (blob `eaa7b670`): Core and Integration ACCEPT both as proposed boundaries (#770–#773). #32 can now be re-scoped; the #643 producer leaves (Receivables ASSET_DISPOSAL source, credit guards, Workflow wiring) still need publishing.
- #774 production cost-source contract merged (PR #775, blob `eb1a5c50`); published #776/#777/#778 (Finance/Integration/Core), KS-REC-217..219.
- QA's #311 evidence: AGPL source-offer property unset by default (`/about` says not configured); no retained binary available for byte verification. Published #779 [KS-REC-220] (Integration, S) to set the default URL. Last used: KS-REC-220.
- #32 re-scoped: Assets side split out as #$n [KS-REC-221] (Operations, M, native blocker); #32 keeps the Workflow side. Last used: KS-REC-221.
- Published #$n [KS-REC-222] (Finance, M): Receivables ASSET_DISPOSAL source per accepted #643 blob `5bf9a4dc`; native blocker of #263. Last used: KS-REC-222.

## Producers merged; cost-source contract REVISE — 2026-12-19 (master 007bfb06)

- Merged: #782 (#779 source-URL default), #783 (#781 Receivables asset-disposal source, V11011), #784 (#780 Assets ledger evidence, V19002).
- #774 production cost-source contract (blob `eb1a5c50`): Finance/Integration/Core all REVISE. One combined correction routed to Manufacturing (reactivated #774): run/work-order attachment and multi-run completion, Manufacturing-owned consumption mark for the reversal guard, uniqueness with retained reversals, operation-freeze migration in leaf B. New exact-blob reviews follow its merge; #742 stays blocked.
- #32 promoted to ready (Workflow side; Assets evidence on master). #263 now needs #32 plus Assets disposal evidence.

## #32 and #774 correction merged — 2026-12-19 (master 4c63a222)

- Merged: #786 (#32 Workflow capitalization, V23005) and #785 (#774 corrected cost-source contract, blob `216ecb45`). Owner closed #21, #164, #748.
- Published re-reviews #787 (Finance, KS-REC-223), #788 (Integration, KS-REC-224), #789 (Core, KS-REC-225) for #774. Last used: KS-REC-227.
- #33/#210 re-checked: Assets rejects DEPRECIATION/IMPAIRMENT evidence, so published #790 [KS-REC-226] (Operations, M) as native blocker of #33 and #210. #264/#265 follow #33.
- #263: Assets disposal evidence is unspecified; published #791 [KS-REC-227] (Operations, docs-only) as native blocker.

## REQ-0001 decomposition wave 1 — 2026-12-19 (master a1e76cc7)

- Architect handed off REQ-0001 (#794, visual design; merged #793, new Architect role #792). Published sub-issues KS-REQ0001-01..09: #795 foundations (UI, ready), #796 icons, #797 components I, #798 components II, #799 charts (chain on #795), #800 shell-information contract (Core, docs, ready), #801 dashboard metric inventory/contracts (Integration, docs, ready), #802 dashboard layout (UI, blocked on #797/#799/#800/#801), #803 Sales worked example (Core, blocked on #797/#798/#800).
- #254 blocked on #802; #247/#249 unchanged. Next waves after prerequisites: shell-information implementation, metric read contracts and cards, other modules' pages (138 templates / 20 modules), QA per group. Work-package series KS-REQ0001-NN. Last used KS-REC: 227.

## #774 third round; REQ-0001 first PRs — 2026-12-19 (master a1e76cc7)

- #774 blob `216ecb45`: Finance #787, Integration #788, Core #789 all REVISE on one blocker (zero-total completion branch permits no-routing completion). #774 reactivated for Manufacturing with the narrow correction plus two non-blocking notes. #742 stays blocked.
- Open PRs awaiting owner: #804 (#790 Assets depreciation/impairment evidence), #805 (#801 dashboard metric inventory), #806 (#795 REQ-0001 foundations). #791 self-blocked on #804.

## Merges and reviews — 2026-12-19 (master ea0c05cc)

- Merged: #804 (#790 Assets depreciation/impairment evidence), #805 (#801 metric inventory, blob `bf45ecba`), #806 (#795 foundations), #807 (#774 zero-total fix, blob `ca38beb4`), #808 (#800 shell contract, blob `ca3ecbc8`).
- Published reviews: #774 re-reviews #809/#810/#811 (Finance/Integration/Core, KS-REC-228..230); #800 shell contract #812 (UI), #813 (Integration), KS-REQ0001-10/11; #801 owner reviews #814 (Core), #815 (Logistics), #816 (Finance), #817 (Manufacturing), KS-REQ0001-12..15, including decisions D1 to D5. Last used KS-REC: 230.
- Promoted #33 (Workflow depreciation/impairment) and #791 (Assets disposal evidence contract). #210 now also waits on #33. #796 waits on the owner closing #795.

## Reviews routed; REQ-0002 wave 1 — 2026-12-19 (master 8da8e2ab)

- #801 metric inventory: Finance ACCEPT; Core, Logistics, Manufacturing REVISE (Service counts need a new aggregate, online-store price context, valueShare not quantityShare). #801 reactivated for Integration with one combined brief and decisions D2 to D5 recorded as proposed positions; D1 split to #821 [KS-REQ0001-16] (Core, fiscal-year rule). #774: Core and Finance ACCEPT, Integration #810 pending. #800: UI REVISE (#812), Integration #813 pending. Promoted #796 (after #795 closed).
- REQ-0002 (#819, realistic demo data, merged #818, handoff to Planning): published sub-issues KS-REQ0002-01..09 = #822 engine, #823 page, #825 master data, #826 periods and balances, #828 B2B sales, #829 online store, #830 purchasing and stock, #831 risks and approvals (all Integration, chained), #832 Core quotation as-of contract. Questions to the Architect on #819 (Service ownership, current tickets, #221/#224/#229).
- Last used: KS-REC 230, KS-REQ0001 16, KS-REQ0002 09.

## Verification-speed issue — 2026-12-19 (master 8da8e2ab)

- Owner reported tasks run too long because of testing. Read-only evidence: no CI runs tests (only agent-sync.yml); agents use `-pl X -am` (rebuilds upstream), `verify javadoc:javadoc` and JaCoCo on every run; 148 SpringBootTest classes with file-H2 and Flyway per context, 23 DirtiesContext, no slow tags. Published #836 [KS-INFRA-004] (Integration, M): measure first, then focused-module script, fast profile, context sharing only where proven, documentation; GitHub Actions left as an owner decision. Last used KS-INFRA: 004.
- Owner decided on nightly CI that runs only when the repository changed. Published #838 [KS-INFRA-005] (Integration, S): scheduled workflow with a change gate against the last successful run's head SHA, full verify plus licenses, one triage issue on failure (status:backlog only), least privilege, official actions pinned by SHA. Owner merges the workflow and enables Actions. Last used KS-INFRA: 005.
- #838 amended per owner: only code changes (build inputs, plus the non-code files tests read) trigger the nightly run; docs/planning/specs-only nights skip.

## #742 split; shell contract second round — 2026-12-19 (master 8da8e2ab)

- #774 cost-source contract (blob `ca38beb4`) ACCEPTED by Finance, Integration, Core. Published Manufacturing leaves #839 (A rates, ready), #840 (B1 operation freeze, ready), #841 (B2 confirmation, blocked on A and B1), #842 (C reversal, mark, completion gate input, blocked on B2); #742 blocked on #842. KS-REC 231..234; last used 234.
- #800 shell contract (blob `ca3ecbc8`): UI #812 and Integration #813 REVISE; reactivated #800 for Core with one combined correction (interceptor mechanism, error view, one assembler, visibility, inventory test, sidebar cut-over, print marker).
- Open PRs awaiting owner: #820 (#33), #824 (#801 correction), #827 (#791), #833 (#821), #834 (#796), #835 (#832), #837 (#822).

## Verification speed and nightly CI delivered — 2026-12-19 (master 7b4f967e)

- Merged: #843 (#836 measurements and scripts/test-module.sh), #844 (#838 nightly workflow delivered as docs/ci/nightly-verify.yml because the agent token lacks the workflow scope; the owner copies it to .github/workflows/ and enables Actions), plus #820 (#33), #824, #827, #833, #834, #835, #837.
- Measured: full verify 16:06 min (surefire 555 s, failsafe 382 s of which DistributionIT 338 s, demo-data 195 s); Flyway and context cost about 3 percent (Planning's earlier guess was wrong). Leaf-module focused run 55.9 s to 10.0 s. Full verify unchanged.
- One pre-existing failure on master: DistributionIT disposal-review wording after #784. Published #845 [KS-REC-235] (Integration, p0). Last used KS-REC: 235.

## Re-reviews and shell correction republished — 2026-12-19 (master 9122748e)

- #800 had been closed before its REVISE correction was dispatchable; republished as #856 [KS-REQ0001-23] (Core, sub-issue of #794).
- Exact-blob reviews published: #847 (Finance) and #848 (Integration) for the fiscal-year contract (#821, blob `1227673e`); #849 (Integration) for the quotation loader contract (#832, blob `182e14e4`); #850 (Integration) and #851 (Core) for the Assets disposal contract (#791, blob `14fc0575`); #852 to #855 (Core, Logistics, Finance, Manufacturing) for the corrected dashboard metric sources (#801, blob `14d96787`). Last used: KS-REC 237 (236 and 237 used), KS-REQ0001 23, KS-REQ0002 10.

## Slow tests: DistributionIT and demo data — 2026-12-19 (master 9122748e)

- DistributionIT: 22 methods, 43 packaged-application launches at about 8 s each (separate JVM, JaCoCo child agent, one fork, sequential). Published #860 [KS-INFRA-006] (Integration, blocked on #845): measure launch cost, parallel methods, fewer launches where assertions allow, JaCoCo off in a fast profile; target 338 s to 170 s or less.
- Demo data: owner direction that it loads only on demand. Published #859 [KS-REQ0002-11] (Integration, p0): test-only TINY size, SMALL and larger tests tagged slow and run on demand and nightly; #825 natively blocked on it. Resolves REQ-0002 criterion 10 (recorded on #819). Last used: KS-REQ0002 11, KS-INFRA 006.

## First nightly run failed — 2026-12-19 (master 9122748e)

- UiWebTest.localThemeAndBrandAssetsAreServed:183 got 404: #806 deleted kitchensink-mark.svg but the test still requests it; incremental target/classes masked it. Published #862 [KS-REQ0001-24] (UI, p0). After it, DistributionIT's stale disposal assertion (#845) will surface.
- Deprecation warnings: Node.js 20 actions and setup-java v4. Published #863 [KS-INFRA-007] (Integration, S); the owner copies updated docs/ci workflow files because the agent token has no workflow scope. Last used: KS-REQ0001 24, KS-INFRA 007.

## Assignment pass — 2026-12-19 (master b3a7198c)

- Merged: #858 (#839 rates), #861 (#845), #864 (shell correction), #865 (#859 TINY), #866 (#862), #867 (#863). Promoted #860 (DistributionIT speed), #825 (master data), #840 (operation freeze; was self-blocked on #858).
- Reviews: shell contract re-reviews #868 (UI), #869 (Integration) on blob `1831280f`. Fiscal-year contract (#821, blob `1227673e`) ACCEPTED by Finance and Integration. Quotation loader (#832, blob `182e14e4`): Integration REVISE, correction #870 (Core, KS-REQ0002-12). Assets disposal contract (#791, blob `14fc0575`): Integration ACCEPT, Core REVISE (stale edge sentence), correction #871 (Operations, KS-REC-238). Dashboard metrics (#801, blob `14d96787`): Logistics ACCEPT, Core and Finance REVISE (D2 ownership, D6 price); #801 reactivated; Manufacturing #855 pending. Last used: KS-REC 238, KS-REQ0001 26, KS-REQ0002 12.
- Owner decision D2: ON_HOLD orders count as open (recorded on #801).
- Published #874 [KS-REQ0001-27] (Core, S): implement Platform fiscal years per accepted blob `1227673e`. Unblocks the Revenue YTD card chain after the dashboard contracts are accepted.
- Promoted #797 (UI components I): #795 and #796 merged, no native blockers, no overlapping open PR. #798/#799 follow it.

## Reconciliation pass — 2026-12-20 (master ef52eb6b)

- Open PRs: none. Ready before the pass: 0 for every role. Promoted #828 (KS-REQ0002-05, Integration): #822 (#837), #825 (#889), #826 (#958) and #859 (#865) are merged and no native blocker is open; the implementer adds the Fulfillment and Receivables module edges. #829 to #831 stay serialized behind it.
- Merged PROPOSED documents #928 to #931 had no exact-blob reviews. Published #960 to #970 (KS-REC-268..278, ready, docs-only): posting roles blob `53489a8c` (Manufacturing, Integration); WIP disposition blob `43aff8a4` (Manufacturing, Integration, Finance); output report blob `9e7ee57d` (Logistics, Finance, Integration); serial receipt lines blob `0a647380` (Manufacturing, Finance, Integration). #742 stays blocked until these are accepted and corrections integrated.
- Remaining blockers, all genuine: #916 (Operations) is gated on verified acceptance of the Assets contract (#881 closed, but #916 states the verified-acceptance gate; Integration to confirm); #803 and #802 (Core, UI) wait on #869 and #801 re-reviews (Integration, status:review); #898/#210 wait on #886 (in progress); #209 waits on #914/#925 (reviews); #531 needs an owner path because the agent token lacks the workflow scope; #218 reports lack accepted semantics. Last used: KS-REC 278.
- Follow-up (same day): owner closed #914, #925, #860. #209's native blockers were all closed but its REVISE corrections were unowned. Published docs-only correction tasks #973 (Logistics, receipt valuation blob `fbf8f96c`), #974 (Finance, receipt accrual blob `bcb2c3b3`), #975 (Operations, Assets disposal contract blob `805410ca`, zero-NBV finding from #881). Native edges: #209 blocked by #973 and #974; #916 and #263 blocked by #975. Re-reviews to be published after corrected blobs merge. Last used: KS-REC 281.
- Reconciliation (same day, master d90d57bb): no open implementation PRs except #972 (#886, review). Integration REVISE on the shell contract (#869, blob `1831280f`, section 2 API example inconsistent with section 11) had no correction owner (#856 closed). Published #976 [KS-REQ0001-28] (Core, docs-only, ready, sub-issue of #794); #803 natively blocked by it. Re-reviews follow after the corrected blob merges. Ready counts: Core 1 (#976); docs-only review/correction tasks ready for Manufacturing (#961-963, #966, #967, #969, #970), Logistics/Procurement #973, Finance #974, Operations #975. Last used: KS-REQ0001 28.
- Second pass (master fa1baa4a): #886 (PR #972), #973 to #976 (PRs #979, #980, #978, #981) merged. Promoted #898 (Storefront checkout consumption; gate on #886 cleared, no overlapping PR); #210 stays blocked (operator work to be split). Exact-blob re-reviews published: receipt valuation `8f7372aa` for Finance, Core, Integration (#982 to #984, KS-REC-282..284); receipt accrual `2377e5fd` for Integration (#985); Assets disposal contract `f02123f0` for Integration (#986); shell contract `0a6bf855` for Integration (#987, KS-REQ0001-29). Native edges: #209 blocked by #982 to #985; #916 and #263 by #986; #803 by #987. #869 superseded by #987. No parent epic/feature is closable (each has open children). Last used: KS-REC 286, KS-REQ0001 29.
- Third pass (master bc46388e): owner directed Integration to run re-reviews #984 to #987 before #898; #898 returned to blocked with native edges (supersedes the earlier "promoted" note). Receipt valuation `8f7372aa`: Core (#983) and Finance (#982) ACCEPT. REVISE decisions with blocking findings published correction tasks: #989 [KS-REC-287] output report contract (Manufacturing, blob `9e7ee57d`, Logistics and Finance REVISE); #990 [KS-REC-288] production posting roles (Finance, blob `53489a8c`, Manufacturing REVISE); #991 [KS-REC-289] serial receipt lines (Logistics, blob `0a647380`, Manufacturing REVISE, Finance ACCEPT). #742 natively blocked by all three. Integration reviews of the stale blobs (#967, #961, #970) held as blocked on their corrections to save Integration time; fresh re-reviews follow after merge. #929 (WIP disposition `43aff8a4`) has Finance ACCEPT, with Manufacturing (#962) and Integration (#963) pending. Last used: KS-REC 289.
- Fourth pass (master 32153a28): corrections #993, #994, #995 merged (blobs: posting roles `07f7c11d`, serial lines `52d45fd6`, output report `5aeeda73`). Retargeted Integration reviews #961, #967, #970 to the corrected blobs and returned them to ready. Published re-reviews of the corrected blobs: #996 [KS-REC-290] (Logistics) and #997 [KS-REC-291] (Finance) for the output report; #998 [KS-REC-292] (Manufacturing) for posting roles; #999 [KS-REC-293] (Manufacturing) for serial lines. Finance's earlier ACCEPT of the serial proposal is not repeated; the clarification addresses Manufacturing's finding. #742 natively blocked by #996 to #999 (plus Integration's #961, #967, #970 via the proposal chain). Integration queue order per owner: #984 to #987 first, then #963, #961, #967, #970, then #898. Last used: KS-REC 293.
- Fifth pass (master 3cb9930f): merged and closed #1037/#1038/#1042 (S3 navigation contributors: Core, Finance, Integration/Reporting), #1039 (#916 Assets disposal evidence), #1040 (#829 Retail history), #1041 (#898 checkout consumption), #1044 (Workflow operator contract correction, blob `15857754`), #1057 (#1047 serial identity), #1059 (#1048 WIP and scrap roles), #1058 (#802 dashboard). The WIP disposition reviews #962 to #964 had been credited to the wrong role's comment; own-role reviews #1032 and #1033 replaced them. The Core review of the Workflow contract (#1031) recorded a REVISE on #1008 and was closed.
- Shell chain: #1013 (S2, interceptor) was blocked three times by Core for real scope gaps and re-scoped each time: missing S3-core dependency (#1014), the `about` navigation entry covering `/about` and `/ui-gallery`, and the missing `@StandalonePrintView` marker on six print handlers (reporting x4, receivables invoice, quotation proposal). Now `status:ready`; S4 (#1020 to #1025) and S5 (#1026) stay blocked on it.
- Owner decisions on #742 (comments 7892578714, 7892727587): INVENTORY retained plus WORK_IN_PROGRESS and PRODUCTION_SCRAP_EXPENSE; labor/overhead reclassify from the previously debited expense; REWORK counts once as pending WIP; lock order entity, Inventory source lines, then work-order row (the existing `issueComponents` order); reject reports before a frozen operation; post-receipt compensation unsupported; costs split by explicit allocation. Split published as #1047 to #1056 (KS-REC-303..312): serial identity, account roles, Inventory WIP link and disposition, output reports, Workflow verifier, accepted-output receipt, orchestration, journal postings, Core wiring. Migration baselines in the contracts are stale (Workflow is at V23009); each slice takes the next free number at dispatch.
- Re-reviews of the corrected Workflow contract published as #1045 (UI) and #1046 (Core); #1009 and #210 wait on them. #1043 (correction) merged as #1044.
- Promoted #830 (demo purchase orders and stock; blocker #829 merged), #263 (Workflow `postDisposal`; blockers #916 merged and #986 closed) and published #1060 (KS-REC-313, Operations): disposal-aware ledger reconciliation; #265 now waits on #263 and #1060. #209 not promoted: the receipt valuation and accrual producer slices are still unscoped. Genuinely blocked: #218 (report semantics), #531 and #532 (workflow-scope token), #380 and #154 (on #742), #208, #229, #406 (on #209). Open owner decision: the demo-data navigation entry. Last used: KS-REC 313, KS-REQ0001 49, KS-23-004 A to C.
- Sixth pass (2026-12-21, master 02f3a224): Integration was stalled because `--next` selected #263, rejected it as a parent (closed sub-issue #916) and aborted; moved #916 under #22 and published #1110 (KS-INFRA-008, skip ineligible candidates). Published #1111 (KS-REC-327, Procurement base quantity; blocks #1070) and #1112 (KS-REC-328, accepted-output evidence contract; blocks #1053). Promoted #1072, #1080, #1083. #1106 nightly failure appears fixed by #831 (not rerun; close after a green nightly). Owner decided (2026-12-21): `/demo-data` navigation entry is shown to administrators only; #1025 rescoped and promoted (#1026 follows it). Before promoting #154, #209, #218, #235, #367, #381 or #742, move their closed sub-issues or the dispatcher will reject them. Last used: KS-REC 328, KS-INFRA 008.
- 2026-12-21 (master 38f66b05): erp-app tests fail on master; published #1122 (KS-REC-329, Core, p0): #1119 merge damaged DashboardMetricsWebTest, plus stale Flyway (V14010) and entity-fallback (#1065) expectations. Last used KS-REC: 329.
- Seventh pass (2026-12-21, master 38f66b05): ran the full suite. Published #1126 (KS-REC-333, assets review 500, reproduced), #1127 (KS-REC-334, treasury preview, by inspection), #1128 (KS-REC-335, stale DistributionIT), #1123-#1125 (KS-REC-330..332 reviews of accepted-output blob 3bd9f5de; block #1053). Promoted #1009, #265; chained #1085>#1087>#1086 and #1026, #1111 behind #1122. Owner decided downloads/print must 403 (already true when requested directly; noted on #1122). Owner choice open: unavailable output valuation terminal or superseded (#1116 section 9). Last used KS-REC 335.
- Eighth pass (2026-12-21, master a91dc1ac): closed reviews #1092/#1094/#1096/#1098 and nightly #1106 (verified). Published #1130-#1132 (report proposal corrections, block #218), #1133 (Sales commitment contract), #1134 (Fulfillment delivery evidence contract), #1135 (accepted-output correction, blocks #1053), #1136 (QA company-switch verification, blocked on #1122). #265 and #1128 wait on #1122. Last used KS-REC 342.
- Ninth pass (2026-12-21, master d8b631fc): full verify has only the 3 stale DistributionIT assertions (#1128). Promoted #265, #1026, #1085, #1111, #1128, #1136. Published #1145-#1148 (KS-REC-343..346 re-reviews), #1149/#1150 (KS-REQ0002-13/14, demo receipts and invoices). No tracker is closable (#819 has stages 2-5 left). All eight feature/<role> remotes are 0 ahead of master; owner to decide whether #530-#532 and #521 close as not planned. Last used KS-REC 346, KS-REQ0002 14.

Tenth pass (2026-12-21, master 1f787446): full verify has no test failures or errors. Closed #210. Released #1070 (#1111 merged). Published #1156-#1158 (KS-REC-347..349, delivery-evidence and commitment contract reviews), #1159 (KS-REQ0002-16, quotation loader correction, unpublished since #882's REVISE) and #1160 (KS-REQ0002-17, past-dated service tickets). Owner to decide: #521/#530-#532 not planned; whether UI has a browser for #254. Last used KS-REC 349, KS-REQ0002 17.

Eleventh pass (2026-12-21, master 782b57fb): #1161-#1166 merged. Released QA-0005 (#1165, company fallback on POST) to Core. Published #1171/#1172 (KS-REC-350/351, output contract re-reviews, blocking #1053), #1173 (KS-REQ0002-18, service ticket loader, Manufacturing) and #1174 (KS-REQ0002-19, quotation loader re-review). Sales needs a stable order-line population API (#1156), pending acceptance of the delivery-evidence contract (#1157). No full verify this pass. Last used KS-REC 351, KS-REQ0002 19.
After #1168/#1169 merged (ed4eec45): released #1087. All native blockers of #209 are closed; next pass should decide which of #208/#406/#367 still need it, now that receipt posting and accrual clearing are integrated.
Twelfth pass (2026-12-21, master ed4eec45): published #1177/#1178 (KS-REC-352/353, QA purchase-to-pay and quote-to-bank journeys), #1179 (KS-REQ0002-20, demo shipment COGS, blocked on #1149), #1180/#1181 (KS-REC-354/355, vendor and customer return reversal proposals, Finance and Logistics; block #209). #229 now waits on #1149, #1150, #1179 instead of #209. #208 and #406 keep their #209 edge; next candidate is splitting #406's approved-purchase half. Core's loader work waits on review #1174 and Operations' on #1173. #1175, #1170 and #1176 merged during the pass (master f8e127b2); re-released #1087 after #1170. A new planning PR may conflict in this file only; keep the planning copy. No full verify this pass. Last used KS-REC 355, KS-REQ0002 20.
Closure check (2026-12-21, master 70a74455): at the owner's request closed #521, #530, #532 as not planned, plus #531 (#530's implementation; no home is ahead of master, utility never integrated, local commit 8389067 untouched) and draft PR #1167 (its test landed with #1176). No other open issue or tracker met its closure criteria. #22 and then #18 can close once #265 is verified; #208 is worth re-checking after #1177/#1178 pass.
#254 then released: #802/#803 and #1170 merged and the owner confirmed the UI agent has a browser; rescoped to the restyled pages and marked ready.
