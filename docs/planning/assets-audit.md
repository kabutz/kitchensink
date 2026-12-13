# Fixed Assets (prompt 19): audit and proposed backlog

AI-generated educational example. Not production software.

**Decision for review:** keep the existing asset register. Correct its calculations and lifecycle boundaries, and add an explicit financial workflow; do not turn preview approval into journal posting. The proposal is **1 epic, 4 features, 14 leaf packages**, estimated at **3,460 production + 3,070 test + 522 documentation LOC**. The first independent pair after approval would be a Finance posting contract and an Operations acquisition-replay fix. Nothing in this proposal is a live assignment.

## What was audited

Baseline: [`8dada80`](https://github.com/kabutz/kitchensink/commit/8dada80c9d0b5e0014827f9fc43a6dc02abe8700), `master` at inspection. [Prompt 19](../../specs/19-assets.md) defines the use cases. [Architecture](../../specs/00-architecture.md), [UI](../../specs/30-ui-design.md), [Workflow](../../specs/23-workflow.md), [E2E-07](../../specs/26-end-to-end.md), the [shared contract](../../specs/agents/00-shared-contract.md) and [Operations assignment](../../specs/agents/07-operations.md) define boundaries. This audit covers the **asset** half of E2E-07, not payroll or the entire ERP.

* **Source and ownership:** the root reactor and `erp-app` require Assets; `KitchenSinkApplication` imports its configuration. The [module descriptor](../../erp-assets/src/main/java/module-info.java) exports `api` **and** `config`, opens internals to Spring and has business edges only to Foundation, Platform, Catalog and Accounting. The Operations [handoff](../agents/operations/handoff.md) understates those exports. `erp-workflow` is not in the reactor; there is a proposed *shipment* workflow, not an available asset host. The dashboard already links to `/assets`.
* **Persistence:** `V19001__assets_register_and_previews.sql` owns nine tables: register, estimate revisions, impairment, depreciation, transfer, maintenance, disposal, register close and history. Entity keys, unique asset/period and replay keys constrain duplicate writes; a constraint does not guarantee a correct retry *result*. `V25001` is present on master, later than the `V22001` head mentioned in the Assets README. Reserve any new migration with Core; verify a populated file upgrades without rewriting applied SQL, repairing checksums, resetting data or silently skipping a lower-numbered migration.
* **History and live duplication check:** `eb4cf9a` introduced the operational register; `0700af0` added the current-center report; `a50e458` added the concurrent depreciation retry test. Authenticated `gh` identified `kabutz/kitchensink`, Issues enabled, default `master`. All 14 existing open/closed issues at inventory were `KS-20` Subscriptions packages; no Fixed Assets duplicate. PR #17 touched only Subscriptions. The surviving #10 QA branch had no Assets/Accounting delta. Permanent role branches contained no outstanding committed Assets implementation at inspection. This does not certify other worktrees idle. Recheck before publication; do not take a Subscriptions claim or renumber it.

### Capability and evidence matrix

“Working” means the stated behavior was traced or tested, not that adjacent behavior is complete. Primary evidence: [Assets service](../../erp-assets/src/main/java/org/kitchensink/erp/assets/internal/JdbcAssetService.java), [service and MVC tests](../../erp-assets/src/test/java/org/kitchensink/erp/assets/internal/AssetsServiceTest.java), [controller](../../erp-assets/src/main/java/org/kitchensink/erp/assets/web/AssetsController.java), [actual template](../../erp-assets/src/main/resources/META-INF/kitchensink/templates/assets/index.html) and [AST rules and examples](../../erp-assets/README.md).

| Prompt 19 capability | Working behavior to preserve | Defect, gap or disposition |
|---|---|---|
| Register, acquisition, permissions (AST-001/002) | Admin/entity-scoped draft from active Catalog SKU; snapshot, serial validation, two-decimal cost and replay before changes. Activation records an operational in-service date. | The source is text, not AP approval. Original request fails replay after a transfer (004). Selecting off-page records is incomplete (006). Activation alone must **never** capitalize (007–010). |
| Straight-line and declining schedules (003–005) | Monthly, chronological previews; prior approval required; duplicate prevention; inclusive days, residual floor and final true-up. EUR 1,200/120/12 months starting Jan 15 gives 49.35 for 17/31 days. EUR 2,000 at 24% gives 40 in a full first month. | Later declining-balance month subtracts an earlier impairment twice (001). No financial run/rollback/recovery exists (011). Keep the existing independent same-period generation concurrency test, not a duplicate QA ticket. |
| Useful-life and estimate changes (006) | Effective-dated residual, life, method and rate; generated previews cannot be rewritten. | Static: a revision may satisfy acquisition-cost and 1–600-month limits yet leave insufficient carrying value or no valid next period. Check against effective terms and pending impairments (002). |
| Same-entity transfers and cost centers (008/012) | Validates destination via Accounting and records origin, target, reason and date. Current report groups non-disposed equipment at its **current** center, counts drafts and includes unassigned; it is not historical GL allocation. | Current center is used to validate historical acquisition replay. Earlier-dated transfer entered later can overwrite today's center (004, source finding for chronology). Add review/cancel controls (006); snapshot posting dimension (009). No intercompany transfer implied. |
| Impairment (007) | Separate pending/accepted register events, residual guarding, same-month effect; cannot generate depreciation with a pending effective impairment. | History and accept POST are not reachable together from rendered detail. Approval updates can append history even if another transaction already accepted the event; concurrency risk, not a measured duplicate (005). Actual ledger charge absent (011). |
| Maintenance (008) | Persists service date/category/description and external source reference. It does not create a Payables expense twice. | Controller reads maintenance history but the template does not display it (005). Maintenance tracking does **not** justify implementing supplier settlement or a second maintenance system. |
| Disposal (009) | Month-end estimate equals proceeds less carrying, persisted `DISPOSED` is terminal; current report excludes it. Existing case: 1,000 proceeds on 1,822.80 carrying yields estimated loss 822.80. | Later disposal after useful life is impossible. No visible guard against disposal preceding a later generated preview (003). UI “Preview disposal” actually disposes (006); no derecognition journal or authorized correction (012). |
| Register close (010) | Accepts a period only after eligible previews are approved; register lock `CLOSED_PREVIEW` is not a fiscal close. | A fully depreciated asset still in service blocks a later close (003). Preserve rejection when a legitimately due preview is missing. |
| Search, status/history and operator actions (011; prompt 30) | Entity register search, service-level filtering/paging, admin-only accordion detail, working depreciation approval and current-center report. Non-admin response does not expose financial data. | Controller passes `null` status, page size 100 and only the first 100 active SKUs. Template has no next/back links or status selector and omits fetched history lists. Add to module-owned views, not a new shell (005/006). |
| Capitalization, charges, reconciliation | [Accounting](../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/AccountingService.java) already posts balanced source-keyed journals, reverses and reads trial balances. [Payables](../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayablesService.java) distinguishes **expense invoices** from PO receipt clearing. | No fixed-asset role set in `AccountRole`; free-text AP reference, `NOT_POSTED`, `APPROVED_PREVIEW`, register summary and cost-center report are **not** ledger evidence. Agree semantics, expose immutable sources, then post and reconcile using public contracts (007–013). |
| Fixtures, test matrix and release | Module README contains AST-001–012, numerical examples, operator guidance and rule-to-test links. Fresh H2 service tests and a named distribution exist. | No packaged acquisition-to-disposal asset financial journey, failure/recovery, or meaningful asset fixture in the SMALL profile. 014 supplies a reusable fictional scenario/guide and asset-half E2E-07 evidence. Full demo profiles remain prompt 25, not new Assets tickets. |

### Measured counterexamples on the audited revision

Test composition: `AssetsTestApplication`, actual Platform/Catalog/Accounting/Assets services, Flyway, private in-memory H2, fixed UTC clock `2029-01-31`. Used exported service commands with an admin, a fresh EUR entity, active bulk SKU and no application edits.

| Input and command sequence | Observed | Required |
|---|---|---|
| Activate EUR 2,000 on 2028-01-01, zero residual, 12 months, 24% declining rate. Accept Jan depreciation, accept Feb 1 impairment of 100, accept Feb depreciation, preview March. | March opened at **1,822.80**, charged **34.46** and closed at **1,788.34**. `previewDepreciation` subtracts prior impairment a second time in its rate basis. | Charge **36.46** (`1,822.80 × .02`, rounded once), close **1,786.34**. No rewrite of already accepted rows as a side effect of the fix. |
| Move the asset from unassigned to an active center. Repeat `registerAcquisition` with the original null center, same original fields and key. | “Asset acquisition key was reused with a different payload.” | Return original ID; no new asset/event and no undo of transfer. |
| Activate a second asset Jan 1, cost 120, residual 20, life one month; approve final January charge 100. Other eligible asset has an approved February preview. Try February register close, then disposal February 29 for 25. | Close: “Approve every eligible asset depreciation preview before close.” Disposal: “Approve the disposal-month depreciation preview before disposal.” Creating the required new preview is forbidden after useful life. | In separate open-period cases, close succeeds without a fabricated row; disposal carries forward 20 and reports a 5 gain. |

The unusable revision, out-of-order transfer/disposal and duplicate approval-history risks above are **source findings**, not runtime observations. The package addressing each must add a regression before claiming a fix. Deliberately no tickets for extracting patterns, splitting the large service, erasing duplication, or turning a proposed API into a parallel ledger.

## Work breakdown, effort and dependencies

[`assets.json`](assets.json) is authoritative: each leaf has evidence, requirements, original spec/rules, acceptance examples, regressions, boundaries, dependencies, owner and coordination notes. All IDs below carry `KS-19-`; the `KS-19` epic and four feature parents are trackers with no additional effort. LOC are estimated **additions plus deletions**; production includes Java, SQL, templates and configuration.

| Feature | Leaf and observable result | Primary | Priority | Prod | Test | Docs | Prerequisite IDs |
|---|---|---|---|---:|---:|---:|---|
| F1 Register | 001 Correct later-month declining charge | Operations | P1 | 35 | 110 | 15 | — |
| F1 | 002 Reject an unusable prospective estimate | Operations | P1 | 150 | 185 | 25 | — |
| F1 | 003 Close/dispose after useful life | Operations | P1 | 160 | 200 | 22 | — |
| F1 | 004 Replay acquisition and preserve transfer chronology | Operations | P1 | 150 | 170 | 20 | — |
| F2 Workbench | 005 Review history and accept impairment once | Operations | P1 | 245 | 220 | 25 | — |
| F2 | 006 Browse the whole register; review/cancel transfer or disposal | Operations | P2 | 355 | 235 | 32 | — |
| F3 Financial prerequisites | 007 Agree asset posting map and AP source ownership | Finance | P1 | 0 | 0 | 105 | — |
| F3 | 008 Resolve chart mappings in the selected entity | Finance | P1 | 220 | 180 | 30 | 007 |
| F3 | 009 Read immutable dated asset source facts | Operations | P1 | 320 | 230 | 40 | 004, 007 |
| F4 Financial execution | 010 Capitalize a posted non-PO expense without duplicating AP | Integration | P1 | 540 | 330 | 45 | 008, 009; shared Workflow gate |
| F4 | 011 Execute accepted charges for one asset-period | Integration | P1 | 475 | 305 | 40 | 001, 002, 010 |
| F4 | 012 Derecognize a disposed asset and post its gain/loss | Integration | P2 | 415 | 285 | 35 | 003, 011 |
| F4 | 013 Explain register-to-GL variance at cutoff | Integration | P2 | 395 | 260 | 38 | 012 |
| F4 | 014 Packaged asset journey, failure and restart fixture | Integration | P2 | 0 | 360 | 50 | 005, 006, 013 |
| **Total** | **14 leaves: 12 production, one contract, one acceptance** | | | **3,460** | **3,070** | **522** | |

Eleven production slices are 150–540 LOC; 001 is intentionally smaller. No package exceeds 750, let alone the 1,000-line planning ceiling. The docs-only contract is a decision with concrete financial examples, not mock production code. Estimate **26–42 contributor-days**, including implementation, regression tests, guide updates and review: **6–9** register, **4–6** workbench, **4–7** contracts/source reads, **12–20** financial execution and acceptance. These are allowances, not measured productivity or elapsed time. They exclude owner wait and the **shared** Workflow registration/host and any upstream migration-policy work. Re-estimate before dispatch if the owners select a different source or settlement policy; do not bury a subsystem bootstrap inside 010. Do not extrapolate this estimate to the remainder of the ERP.

```mermaid
flowchart LR
  I007["007 posting contract"] --> I008["008 account mappings"]
  I007 --> I009["009 event facts"]
  I004["004 immutable acquisition"] --> I009
  I008 --> I010["010 capitalize"]
  I009 --> I010
  I001["001 valuation"] --> I011["011 charges"]
  I002["002 revisions"] --> I011
  I010 --> I011
  I003["003 end of life"] --> I012["012 derecognize"]
  I011 --> I012
  I012 --> I013["013 reconcile"]
  I013 --> I014["014 packaged evidence"]
  I005["005 detail/approval"] --> I014
  I006["006 navigate/confirm"] --> I014
```

Arrows are **must be integrated into master before**, not list order or file reservations. The validator topologically sorts **14 nodes and 14 prerequisite edges**, with seven roots. No root is currently approved or labeled Ready. External gates are named in the manifest, not represented by invented issue numbers.

**Candidates after approval:** Finance **007** unlocks seven downstream packages; Operations **004** unlocks six. They can start independently. Next Operations candidates, in order, are **001**, **002** (four downstream each; address the reproduced monetary error first), **003** (three), then **005** and **006** (one each). Do not have two people patch `JdbcAssetService` or `templates/assets/index.html` simultaneously. Once 007 is accepted, Finance can do 008 while Operations supplies 009, provided 004 is integrated and the service files are free. The financial chain cannot start simply because those branches exist.

**Dispatch and approval boundaries:**

* Operations owns seven leaves (1,415 production / 1,350 test / 179 docs); Finance owns two (220 / 180 / 135); Integration owns five (1,825 / 1,540 / 208). Core reviews wiring/upgrade policy, UI reviews controls and QA reviews independent evidence; no overlapping assignments or artificial work for the other roles.
* 007 must decide eligibility by entity, source line and journal, mapping and amount ownership, dimension at event date, transaction and reversal semantics. A EUR 1,200 posted **expense** can be reclassified without increasing AP. A PO bill that debited receipt accrual is not interchangeable. No cash receipt can be inferred from disposal proceeds.
* Core and Integration must supply an approved, integrated Workflow host and a safe migration/registration path for the full database. Payables already exposes invoice kind, state, linked journal, line number and amounts; verify the accepted source contract against those reads. If another provider change is necessary, link its actual issue when known. Do not import internals or add an Assets→Workflow/Payables dependency.
* Reserve Accounting mapping/migration files, Assets API/service/templates and the Integration acceptance harness before each claim. No automatic readiness on prerequisite closure. Recheck master, live `gh` issues/PRs, file overlap and external approvals with the dispatcher. Do not edit the existing Subscriptions mapping or readiness as part of this proposal.

## Verification and publication boundary

Focused Java 25 verification passed: **8 `AssetsServiceTest` + 1 independent concurrent-depreciation test**, zero failures, errors or skips.

On the same revision, Java 25 `./mvnw -B clean verify` passed **429 Surefire tests and 13 Failsafe `DistributionIT` tests**, with zero failures, errors or skips. JaCoCo measured 775/840 lines (92.26%) and 336/390 branches (86.15%) for Assets; `JdbcAssetService` alone had 668/688 lines (97.09%) and 327/376 branches (86.97%). The uncovered later-month behavior above illustrates why these percentages do not certify the calculation. Neither a packaged asset financial journey nor a previous-revision database upgrade was proven by that build. Standalone Javadoc/doclint was not run for this planning change.

```sh
./mvnw -B -pl erp-assets -am -Dtest=AssetsServiceTest,AssetsQaConcurrentDepreciationIdempotencyTest \
  -Dsurefire.failIfNoSpecifiedTests=false verify
python3 docs/planning/publish.py --manifest docs/planning/assets.json
python3 docs/planning/publish.py --manifest docs/planning/assets.json --graph
python3 -B -m unittest discover -s docs/planning -p 'test_*.py'
```

Offline only. The publisher rejects a manifest marked `proposed` before contacting GitHub. No issue number is reserved, and no new issue, label, dependency or assignment is created by this audit. Preserve the [Subscriptions publication record](issue-mapping.json). Owner review of this granularity, scope and estimates precedes further module decomposition.
