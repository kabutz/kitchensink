<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Logistics status

AI-generated educational example. Not production software.

## Issue-driven checkpoint — KS-07-002 / #96

Issue #96 is `status:blocked` on branch
`issue/96-ks-07-002-add-supplier-receipt-return-reversal-and-retry-safegua`; PR
[#290](https://github.com/kabutz/kitchensink/pull/290) remains open. The slice
adds an immutable, entity-scoped supplier-return reversal with an independent
reference, exact retry handling, original-return history, and one-time restoration
of purchase-order returned quantity. Exact unit-price snapshots remain unchanged;
the operation writes no Inventory movement or accounting journal. Procurement
remains PARTIAL and physical/journal effects remain with Workflow.

The review's line-level quantity concern is addressed: the purchase-order table
marks each line and its Returned cell, and the packaged test now asserts line 1's
Returned value as zero before/after restart and three after the replacement
return. Migration ordering remains blocked: `V07002` sorts before integrated
`V25001`, while the Procurement spec reserves `V07001–V07999` and
`docs/module-dependencies.md` requires Core/Integration agreement and fresh plus
previous-revision upgrade verification before registering later-arriving lower
migrations. No renumbering or Flyway ordering workaround is introduced; Planning,
Core and Integration must coordinate a supported upgrade path.

`JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B -pl erp-procurement -am clean verify javadoc:javadoc`
passed: Procurement 30/30 module tests (26 service, 3 controller, 1
entity-isolation) and focused Javadocs generated with record-component
documentation warnings. The targeted packaged test
`JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -B -pl erp-acceptance-tests -am -Dit.test=DistributionIT#procurementReceiptPersistsAcrossRestart verify`
passed 1/1, including HTTP reversal, persisted `REVERSED` status and restored
replacement-return allowance after restart. The line-specific assertions are
included in that run. The separate Platform
`platformEntityIsolationPersistsAcrossRetryAndRestart` acceptance test still
fails its notification/entity assertion when run alone; Procurement and
Inventory restart scenarios pass. Root-wide Javadoc stops at an unrelated
unterminated inline tag in `erp-risk/.../RiskService.java:116`.

## Issue-driven checkpoint — KS-06-002 / #88

GitHub issue #88 is the live assignment/status; historical subsystem checkpoints
below are preserved. Branch issue/88-ks-06-002-fix-off-page-search-reservation-and-return-edge-cases,
base 570aa58594d96fae84fe41213b2bc33c3bcbe3ed. Additive SKU choice paging/search,
reservation list and scoped issued-line return prefill; no service signature,
lifecycle, migration or journal changes. Module README traces INV-UI-01/02/03.
Java 25 focused verify/Javadoc passed 85/0/0/0 (Inventory 67), 2026-12-13 19:08:36
Europe/Athens, /tmp/issue-88-verify.log. Baseline new regressions failed 3/3/0/0,
/tmp/issue-88-before.log. Packaged/restart verification and final SHA are reported
on the issue/PR after this checkpoint. #87 remains blocked with no code changes.
Full Java 25 `./mvnw clean verify` passed at 2026-12-13 19:25:00 Europe/Athens
on source 15b1572de42a28870c8ecfc0314f0eb06a0c1fbd (implementation eb94bb6,
owner-master sync 5494c87): 454/0/0/0, including 13 packaged JPMS/HTTP/restart
acceptance cases. Log /tmp/issue-88-full-verify.log; all XMLs identify JVM 25.0.4.1.
Inventory module line/branch 92.47%/86.63%; service 95.43%/86.62%. Final evidence
changes after that pin are documentation only. No tests/checks disabled or artifacts
installed to the shared Maven repository; no standalone application left running.

## Current verified checkpoint — 2026-12-13 00:36 Europe/Athens

Assigned worktree kitchensink-logistics / branch feature/logistics; continuation
base f2382269aadcb5656a9a85ef3f14d1228908b425. Verified source
347bfde769a0e015809d40cd817005127c21c3a7. Inventory, Procurement and Fulfillment
remain PARTIAL for whole-scope acceptance; implemented validation/operation/read
slices READY_FOR_REVIEW. All three measured module/business coverage floors met.
Coupled physical/journal E2E remains BLOCKED on Core/Finance/Integration contracts.

Owned implementation/review order since base:

1. 053806c Inventory scalar/converted quantity, base-unit cost and captured-value bounds.
2. 52c4434 parcel measurement persistence bounds; 9d756c4 records combined evidence.
3. 42ea2f1 supplier catalog update code collisions return friendly errors atomically.
4. 6e0786c Procurement supplier/document/input/search/permission/immutable read matrix.
5. 1dae9e7 dated approval FX selection across supported public Pricing pages.
6. ee83b24 null return payload business validation and disposable context lifetime.
7. 4b340ef reservation-safe picking, split parcel correction, exceptions and return genealogy matrix.
8. 347bfde exact long page arithmetic and all four Fulfillment public read families.

Public signatures, DTO identities, quantity precision, existing rounding, stock
ownership and journal boundaries unchanged. New proposals remain PROPOSED until
external owner acceptance. Failed physical/receiving inputs preserve transactional
effects; corrected references/retries and original issue genealogy are verified.
Supplier-catalog replacement retains its ID. FX capture preserves existing submission/
order dates and approval snapshots. Fulfillment packing/tracking never reissues stock.

Exact source archived via git archive to
/var/folders/lh/tf5dfyms2nzb48m0n_qm2lwm0000gn/T/kitchensink-logistics-347bfde-m62usda7.
Explicit Java 25 `./mvnw clean verify` PASS 2026-12-13 00:36:31 Europe/Athens:
426 tests, zero failures/errors/skips. Inventory 64, Procurement 28, Fulfillment 25,
DistributionIT 13. All XML reports identify JVM 25.0.4.1. Packaged named-module,
real HTTP and restart persistence acceptance passed. Log
/tmp/logistics-pinned-347bfde-verify.log. This is a local immutable feature-source
verification; owner integration/release validation on its final merged source remains.

Clean full-pin coverage:

| Module | Module lines | Module branches | Business service lines | Business service branches |
| --- | --- | --- | --- | --- |
| Inventory | 1368/1489 (91.87%) | 537/627 (85.65%) | 1212/1270 (95.43%) | 527/613 (85.97%) |
| Procurement | 1063/1196 (88.88%) | 354/423 (83.69%) | 962/989 (97.27%) | 349/397 (87.91%) |
| Fulfillment | 967/1063 (90.97%) | 309/380 (81.32%) | 813/837 (97.13%) | 304/350 (86.86%) |

Final same-source `./mvnw -pl erp-inventory,erp-procurement,erp-fulfillment -am
verify javadoc:javadoc` PASS at 2026-12-13 00:38:23 Europe/Athens: 181/0/0/0.
Log /tmp/logistics-pinned-347bfde-owned-verify-javadoc.log. The preceding standalone
javadoc:javadoc invocation failed dependency resolution because reactor artifacts
were not packaged in that invocation (log /tmp/logistics-pinned-347bfde-javadoc.log).
Corrected by running the lifecycle and Javadoc together, without shared artifact
installation, skipped tests or dependency changes. Earlier focused verification/
Javadoc and baseline defect evidence are recorded in the continuation sections below. Existing missing-tag warnings remain; no tests, doclint,
module checks or coverage thresholds disabled. Owner baseline Boot 4.2.0 / JaCoCo
0.8.16 untouched; tests explicitly use Java 25, not a 26/27 compatibility claim.

Changed files are confined to the three owned modules and docs/agents/logistics.
No POM/module descriptor, migration, shared presentation, Accounting, Sales,
Workflow, Integration or demo-data file changed. No standalone server, developer DB
reset, shared snapshot install, branch sync/merge/switch or push issued. Test databases
are disposable; full acceptance subprocesses completed. UI evidence is real MVC/HTTP,
not manual browser/responsive inspection. The older committed Fulfillment rollback
test now closes its context too, preventing fixtures leaking into later read tests.

Next owner actions: review proposals/commits and integrate through the owner process;
resolve dated partial reserve/release/consume and immutable Sales reservation ownership;
agree receipt-time price/FX/landed-cost snapshots and Finance matching/source references;
complete atomic receipt/COGS/return workflow and real-API numerical journal E2E.
Core/Integration still own migration ordering/upgrade from the previous integration
revision. No upgrade proof is claimed here. The requisition rounding discrepancy
(README vs PC-005/current calculation) is recorded in handoff without changing policy.
Pricing's public page ceiling remains; a targeted as-of contract for larger histories
requires its owner. Preserve existing physical-only/pending-accounting labels.

## Previous verified checkpoint — 2026-12-12 23:59 Europe/Athens

Assigned worktree/branch reverified at clean continuation base
f2382269aadcb5656a9a85ef3f14d1228908b425. Implementation commits 053806c
(Inventory scalar/captured-value bounds) and 52c4434 (parcel measurement bounds).
Inventory PARTIAL, numeric validation slice READY_FOR_REVIEW and measured coverage
floors met. Procurement/Fulfillment PARTIAL; parcel slice READY_FOR_REVIEW, broader
branch coverage below targets. Coupled journal E2E BLOCKED on owner contracts.

INV-RANGE-01/02 now reject quantities/base-unit costs outside existing DECIMAL(19,6)
and rounded captured values outside DECIMAL(19,2) with business validation errors.
Tests cover exact maxima, converted overflow, multiple-line transaction rollback,
full FIFO depletion, cancelled-draft correction/retry, counts/reorder/reservations
and actual form errors. Existing cumulative-capacity constraint rollback remains
unchanged and tested. FF-RANGE-01 independently validates each parcel field against
existing DECIMAL(12,3) kg / DECIMAL(12,2) cm bounds; exact maxima, minimum measurements,
precision/positivity, duplicate references and real form correction are tested.
No quantity precision, rounding, migration, consumer signature or journal changes.

Exact source 52c44340a5621ab53ca4995e2f303e117b31f650, archived via git archive to
/tmp/kitchensink-logistics-52c4434-c_v5lwp9. Explicit Java 25 `./mvnw clean verify`
PASS at 2026-12-12 23:59:52 Europe/Athens: 406 tests, zero failures/errors/skips.
Inventory 64, Procurement 18, Fulfillment 15, DistributionIT 13. All report XMLs
identify JVM 25.0.4.1. Packaged named-module/real HTTP/restart persistence acceptance
passed. Log /tmp/logistics-pinned-52c4434-verify.log. Owner baseline Boot 4.2.0 /
JaCoCo 0.8.16 untouched; no Java 26/27 verification claim.

Focused Inventory `./mvnw -pl erp-inventory -am clean verify javadoc:javadoc`
PASS 82/0/0/0 at 23:47:44, log /tmp/logistics-inventory-range-clean-verify.log.
Focused Fulfillment `./mvnw -pl erp-fulfillment -am verify javadoc:javadoc`
PASS 143/0/0/0 at 23:53:12, log /tmp/logistics-parcel-range-verify.log. Both use
JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home. Existing
missing-tag Javadoc warnings remain; no checks disabled or thresholds weakened.
Baseline expected red regressions: Inventory 3/3/0/0 and parcel fields 4/4/0/0,
logs /tmp/logistics-inventory-range-before.log and /tmp/logistics-parcel-range-before.log.
Both leaked SQL overflow where tests expected IllegalArgumentException.

Clean-pin coverage (module line/branch; business service line/branch):

| Module | Module lines | Module branches | Service lines | Service branches |
| --- | --- | --- | --- | --- |
| Inventory | 1368/1489 (91.87%) | 537/627 (85.65%) | 1212/1270 (95.43%) | 527/613 (85.97%) |
| Procurement | 999/1189 (84.02%) | 253/413 (61.26%) | 905/982 (92.16%) | 250/387 (64.60%) |
| Fulfillment | 906/1061 (85.39%) | 246/378 (65.08%) | 752/835 (90.06%) | 241/348 (69.25%) |

No POM/module descriptor, shared presentation, migration, Accounting, Sales, Workflow,
Integration or demo-data file changed. No standalone server, persistent DB reset,
shared snapshot install, branch sync/merge/switch or push issued. Test databases
are disposable; packaged subprocesses completed. UI evidence is real MVC/HTTP,
not manual browser/responsive inspection. Proposals remain PROPOSED externally;
local implementation and verification do not imply owner acceptance.

Next ready work: Procurement/Fulfillment public-command/state/read matrices and
business branch targets. Core agreement still needed on dated partial consume/release
and immutable Sales reservation ownership. Finance/Core/Integration receipt-time
price/FX/landed-cost snapshot and migration upgrade policy remain dependencies.
Integration owns coupled physical/journal orchestration and real-API numerical E2E.
Preserve physical-only pending-accounting labels and do not infer historical prices
from subsequently amended purchase orders.

## Previous verified checkpoint — 2026-12-12 21:50 Europe/Athens

Assigned worktree/branch reverified clean at continuation base
cdfbef63b319c4534b5c09179186686308833931. Implementation commit bbb83d6 fixes
serialized quantity validation and expands the public Inventory boundary matrix.
Inventory PARTIAL, with this slice READY_FOR_REVIEW and business coverage floors
met. Procurement/Fulfillment PARTIAL, preserved and covered by the combined reactor.
Financial E2E remains BLOCKED on Workflow/Core/Finance owner contracts.

INV-VALID-01: receipt, issue, transfer, reservation and positive/negative adjustment
compare exact converted base quantity to serial count rather than narrowing it to
int. Fractional base units and integer-overflow-sized requests now reject with a
business validation error instead of ArithmeticException/HTTP 500. Valid fractional
package conversion, captured costs and retry IDs remain unchanged. Baseline 2-test
run had 1 assertion failure on unexpected ArithmeticException; valid package control
passed. Log /tmp/logistics-serial-quantity-before.log. No schema/API signature,
quantity precision, rounding, journal path, wiring or module edge changed.

INV-VALID-02/03/04, INV-READ-04/05, INV-STATE-01 verify malformed receipt payloads
with no document/layer/audit residue, valid 100-line recovery, exact unit/tracking
rules, warehouse location/entity constraints, scoped code uniqueness, activation
no-ops, adjustment/count/reorder boundaries, closed-state refusal, eight search
families' filter bounds and membership, and entity-scoped immutable document reads.
Actual receipt POST rejects invalid serial quantities and accepts correction under
the same reference. StockItemRequest lot-field Javadoc now matches existing rules.

Exact source bbb83d6e3e15ec2a164bcd146517d14520f30d06, archived via git archive to
/tmp/kitchensink-logistics-bbb83d6-22i48mue. Java 25 `./mvnw clean verify` PASS
at 2026-12-12 21:50:23 Europe/Athens: 386/0/0/0. Inventory 60 (51 service,
8 MVC, 1 separate QA), Procurement 18, Fulfillment 10, DistributionIT 13. All report
XMLs identify JVM 25.0.4.1. Packaged named-module, actual HTTP and restart persistence
checks passed. Log /tmp/logistics-pinned-bbb83d6-verify.log. Final focused Inventory
verify/Javadoc PASS 77/0/0/0 at 21:43:45; prior clean verify/Javadoc PASS 74/0/0/0
at 21:39:45. Existing Javadoc missing-tag warnings remain. One earlier matrix run
assumed unsupported surrounding whitespace on reservation status; corrected the test
to the supported case-insensitive value without changing filtering semantics.

Clean full-pin coverage: Inventory module 1361/1483 lines (91.77%), 528/619
branches (85.30%); JdbcInventoryService 1206/1264 lines (95.41%), 519/605 branches
(85.79%). Inventory now meets module and business floors in this measured pin.
Coverage is evidence, not proof of whole-scope acceptance or financial integration.
No test, module, coverage or doclint check was disabled or threshold weakened.

No POM/module descriptor, migration, shared presentation, Accounting, Sales,
Workflow, Integration or demo-data file changed. No standalone server, persistent
DB reset/upgrade experiment, Maven snapshot install, branch sync/merge/switch or
push issued. Tests use disposable databases; packaged subprocesses completed.
UI evidence is real MVC/HTTP, not manual browser/responsive inspection.

Next ready work: review schema-range input validation for bulk quantities and
parcel dimensions (reproduce before changing policy), then Procurement/Fulfillment
public-command/state/read matrices and their remaining business coverage targets.
Await Core agreement on dated partial consume/release and immutable Sales reservation
ownership; await Finance/Core/Integration receipt-time price/FX/landed-cost snapshot
and migration upgrade policy. Integration owns atomic physical/journal orchestration
and real-API numerical E2E. Preserve physical-only pending-accounting labels.

## Previous verified checkpoint — 2026-12-12 20:15 Europe/Athens

Assigned worktree/branch reverified clean at continuation base
1f73bc2fcc90573011e73e54708218ec50d102b2. Owned implementation commits:
1aa65aa (receipt/transfer posting eligibility) then a8f96ac (derived movement
reference bounds). Demo data and all cross-owner production source were untouched.

Inventory PARTIAL, with INV-ELIG-01/02/03 and INV-REF-01 READY_FOR_REVIEW:
new physical effects revalidate current storage/SKU eligibility; rejected commands
preserve draft/transit/serial/cost evidence and recover after reactivation; successful
historical retries remain unchanged. Accepted 20-character caller refs now remain
usable with RSV-/-OUT/-IN/-REV/-VAR derived event keys, using existing 40-character
movement columns. External caller limits, generated text and event identities stay
unchanged. No migration, wiring, module edge or journal path changed.
Procurement/Fulfillment PARTIAL, preserved and covered by the combined reactor.
Coupled financial E2E remains BLOCKED on Workflow/Core/Finance owner contracts.

Exact source a8f96ac7b3edc790e04eb30edf91f632195f5684, archived via git archive to
/tmp/kitchensink-logistics-a8f96ac-191b37lw. Java 25 `./mvnw clean verify` PASS
at 2026-12-12 20:15:18 Europe/Athens: 370 tests, zero failures/errors/skips.
Inventory 51 (43 service, 7 MVC, 1 separate QA), Procurement 17, Fulfillment 10,
DistributionIT 13. All report XMLs identify JVM 25.0.4.1. Packaged named-module,
real HTTP and restart persistence checks passed. Log
/tmp/logistics-pinned-a8f96ac-verify.log. Both preceding focused Inventory
verify/Javadoc checkpoints passed 64/0/0/0 and 68/0/0/0; existing missing-tag
Javadoc warnings remain, no doclint suppression or disabled checks.

Full-pin module line/branch coverage: Inventory 88.47%/74.80%, Procurement
84.02%/61.26%, Fulfillment 84.23%/64.36%. Business service line/branch:
Inventory 92.48%/75.54%, Procurement 92.16%/64.60%, Fulfillment 89.44%/68.50%.
Whole-scope coverage acceptance remains unmet; a passing reactor is not proof
of the business coverage targets or coupled journal E2E.

Regression evidence: baseline eligibility tests failed 3 expected-exception
assertions; baseline maximum-reference tests errored in all 4 operations. A
corrected eligibility test first exposed the separately fixed reference defect,
then assumed a scale-six SQL zero; that assertion was corrected to numeric equality,
without changing production quantities. Final runs include all corrected tests.

No new standalone server was started; tests used disposable databases and packaged
subprocesses. No persistent database reset, migration-order override, shared Maven
snapshot install, fetch/merge/switch or push was issued. The older demo tool session
73192 was unavailable when checked; no process was stopped. No manual browser/
responsive inspection was performed; UI evidence is real MVC and packaged HTTP.

Next ready work: remaining Inventory rule/negative-path branch coverage and public
operation matrix, then Procurement/Fulfillment coverage. Await Core agreement on
dated partial consume/release and immutable Sales reservation ownership; await
Finance/Core/Integration receipt-time price/FX/landed-cost snapshot and migration
upgrade policy. Integration owns Workflow atomic receipt/COGS/return posting and
real public-API numerical E2E. Keep existing physical-only/pending-accounting labels.
Contract proposals and actual local implementation SHAs are in contracts.md,
posting-eligibility-proposal.md and generated-movement-reference-proposal.md.

## Previous owned checkpoint — 2026-12-12 18:42 Europe/Athens

Branch feature/logistics; resumption base 4f726b470bef8b8e3cd97695249e8efcf67a44b2.
Owned implementation commits: f6b4b27 Inventory cross-line serial uniqueness,
11b17cc Procurement full sourcing notes, 2416b33 Fulfillment inspection notes.
All are locally committed and individually verified; no merge or push issued.
Demo data remains owned by Integration and was not edited in this continuation.

- Inventory PARTIAL; this defect slice READY_FOR_REVIEW. New/existing receipt
  drafts cannot introduce duplicate entity/SKU/serial identities across lines.
- Procurement PARTIAL; sourcing-note boundary slice READY_FOR_REVIEW. Valid
  240-character closure/award notes fit all immutable decision/history evidence.
- Fulfillment PARTIAL; inspection-note boundary slice READY_FOR_REVIEW. Valid
  maximum notes preserve quarantine/classification/partial return retry semantics.
- Coupled financial orchestration BLOCKED on accepted Workflow/Core/Finance
  contracts; no full public-API receipt/COGS/return journal E2E performed here.

Immutable f6b4b27 Java 25 `./mvnw clean verify` PASS at 18:42:49: 354 tests,
zero failures/errors/skips, including 13 packaged DistributionIT tests. All report
XMLs identify JVM 25.0.4.1. Archive /tmp/kitchensink-logistics-f6b4b27-gv8n09v8;
log /tmp/logistics-pinned-f6b4b27-verify.log. This full pin includes Inventory 42,
Procurement 15 and Fulfillment 9; it precedes the two later note-boundary slices.
Those later slices passed their focused verify/Javadoc builds (103 and 114 total
respectively). A combined final-root clean verify is for the Integration checkpoint;
do not call the f6b4b27 full result proof of later source revisions.

Latest focused unit/database/MVC coverage (module line / branch; business service
line / branch): Inventory 88.33% / 74.63%; 92.35% / 75.37%. Procurement
84.02% / 61.26%; 92.16% / 64.60%. Fulfillment 84.23% / 64.36%; 89.44% / 68.50%.
Whole-scope coverage targets remain unmet. Existing Javadoc missing-tag warnings
remain; no doclint, test, module or coverage check was disabled.

No POM, module descriptor, migration, shared presentation, Accounting, Sales,
Workflow, Integration or demo-data file changed. No new standalone application
server was started; tests used disposable databases and the packaged tests stopped
their subprocesses. No persistent database reset or upgrade experiment performed.
No browser visual/responsive QA was performed; UI evidence is real MVC rendering.

Continuation: start with remaining Inventory negative-path/rule coverage, then
Procurement/fulfillment coverage matrices. Review shipment-workflow-review.md with
Integration: newly confirmed shipments can join an atomic transaction, but earlier
committed physical confirmations need an explicit recovery policy. Dated partial
consume/release and immutable Sales reservation ownership remain for Core agreement.
Receipt-time matching/FX/landed-cost snapshots still need Finance policy and Core/
Integration migration-order/upgrade agreement (see procurement-matching-snapshot-gap.md).
Preserve physical-only pending-accounting labels until actual orchestration exists.

## Earlier verification — 2026-12-12 12:35:40 Europe/Athens

Pinned source: efd7ca0b06e51ab18617c27dfb6f352ca056f5b6, copied with git archive
into /tmp/kitchensink-logistics-verify.NTxcLd to prevent external syncs changing
inputs during the build. In that copy, Java 25 `./mvnw clean verify` PASS:
321 tests, zero failures/errors/skips; Inventory 31, Procurement 13, Fulfillment 7,
packaged named-module DistributionIT 13. Surefire XML confirms JVM 25.0.4.1.
Log: /tmp/logistics-pinned-efd7ca0-verify.log. All generated artifacts/DBs stay
outside Git. Later Accounting QA merge b67fc5a was not part of this pinned run;
logistics source matches the pin exactly. No manually started server remains.

Actual implementation commits: 4ed8e29 terminal retry code (25748de proposal),
598909e adjustment/lot corrections, d4e240a BOTH vendor-return retry and Fulfillment
stock-effect source/page code. e5bb396 only contains notes despite its subject.
The shared index caused the two last implementation slices to land together;
no history was rewritten. New proposals remain pending external owner acceptance.

Scope remains PARTIAL. Inventory coverage is 87.04% lines / 69.87% branches,
Procurement 83.57% / 59.37%, Fulfillment 83.16% / 62.09%; all below business targets.
Accounting/Workflow coupling, dated partial work-order consumption and full journal
E2E remain open. No schema, module edge, gate or root-wiring changes in these slices.


## Earlier in-place checkpoint — 2026-12-12 09:39:40 Europe/Athens

Scope remains PARTIAL; coupled accounting/posting and partial work-order consumption
are still pending owner-mediated contracts. Current full validation base is 598909e
plus the owned Procurement/Fulfillment changes recorded below. Java 25 clean verify
PASS: 319 tests, zero failures/errors/skips; Inventory 31, Procurement 13,
Fulfillment 7, packaged named-module DistributionIT 13. Focused service verify and
Javadoc passed for both new slices; existing missing documentation warnings remain.

New results: terminal retry semantics (code 4ed8e29, proposal 25748de), consistent
lot/adjustment validation (598909e), exact vendor-return retries/date/reason
boundaries, and shipment/return stock-effect APIs and real detail-page tables.
Physical quantities/cost/currency/lineage are exposed; no journals were posted.

Final per-module unit/database/MVC line / branch coverage: Inventory 87.04% / 69.87%,
Procurement 83.57% / 59.37%, Fulfillment 83.16% / 62.09%. Targets remain unmet;
passing current reactor coverage gates is not full scope acceptance. New external
contracts remain PROPOSED pending owner review/merge. No migration, wiring, module
edge or shared presentation resource changed in these slices.


Branch: feature/logistics. Continuation base: cedf54ec8eae023bfdac00e5e700e64524dfa15e.
Initial assignment base: 16edff5a74faaed8de5af7254879f4acc808d6e3.
Worktree verified: /Users/heinz/git/kitchensink-logistics. Reserved HTTP port: 8084.
No manually started application server or persistent runtime database.

## Module state

- Inventory PARTIAL: existing warehouse/bin, movement, receipt, reservation,
  transfer, count, adjustment, return, reorder, valuation and trace pages/APIs
  preserved. This session adds concurrent receipt retry safety, complete issue
  selection retry checks, active-storage allocation eligibility, return cent
  conservation and an authorized exact movement-ID read. Continuation fixes
  reorder-only pagination and adds dispatched transfer reversal with exact
  source cost/quantity and serial/lot restoration.
- Procurement PARTIAL: existing supplier sourcing, PO, approval/amendment,
  acknowledgment, partial receipt and vendor return workflows preserved. Added
  concurrent partial receipt retry/return reconciliation test. Purchasing receipts
  still do not create physical stock or journals.
- Fulfillment PARTIAL: existing picking, packing, carrier simulation, partial
  shipment, tracking, delivery and return/quarantine logic preserved. Added explicit
  physical-only/pending-accounting notices to index/shipment/return pages.
- Coupled posting BLOCKED: no Workflow orchestration or owner-accepted posting
  contract in this baseline. Integration must verify the spec 00 numerical case.
  This is not READY_FOR_REVIEW for the full assigned scope.

## Commits and files

- 0e1f3fd: receipt post retry returns original event; concurrent database regression;
  initial status, handoff and real public contract proposal.
- ab14033: issue selection retry checks, inactive allocation eligibility,
  concurrent reserve and procurement receipt tests, fulfillment labels and docs.
- Return/read checkpoint (this commit): InventoryService API/JdbcInventoryService/InventoryServiceTest,
  inventory README and logistics docs for return-cost conservation and movement read.

No POM, module edge, root wiring, shared presentation resource or migration changed.
Existing reserved migrations: V06001–V06999 / V07001–V07999 / V10001–V10999.

## Rules and evidence

| Rule | Regression evidence |
|---|---|
| INV-IDEM-01 | simultaneous and sequential receipt retries return one event; 10 units, one layer, value 400.00; viewer denied |
| INV-IDEM-02 | same SKU selections may regroup; changed lot/serial/bin/date rejected without a new event |
| INV-ALLOC-01 | inactive bin/warehouse cannot supply new reservations; failed request leaves no allocation; reactivation recovers |
| INV-ALLOC-02 | two synchronized requests for 6 of 10 yield one reservation, 6 reserved and 4 available |
| INV-COST-01 | original issue 3 units / 0.02; single-unit returns restore 0.01 / 0.00 / 0.01; mixed scrap/restock preserves allocated cost |
| INV-READ-01 | exact movement snapshot, original cost, missing ID, cross-entity ID and viewer denial |
| PROC-IDEM-01 | concurrent 4-unit receipt retry against PO 10 creates one receipt; one return yields 4 received / 1 returned; no physical movement invented |

## Earlier verification commands

All final checks select Java 25 with
`JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home`.

- `./mvnw -pl erp-inventory -am clean verify`: PASS for initial receipt slice.
- `./mvnw -pl erp-inventory -am verify`: PASS after retry/allocation changes
  (12 inventory tests, zero failures/errors/skips), and after return correction.
- `./mvnw clean verify` outside sandbox: PASS at ab14033; inventory 12,
  procurement 11, fulfillment 5, DistributionIT 11; zero failures/errors/skips.
  Tests include packaged named-module launch, HTTP and restart persistence.
- `./mvnw -pl erp-inventory -am verify javadoc:javadoc`: PASS after return/read
  additions, inventory 14 and catalog 12 tests, zero failures/errors/skips.
  Javadoc emitted existing missing documentation warnings (inventory output capped
  at 100 warnings); no doclint suppression was added.
- Final `./mvnw clean verify` after return/read additions: PASS outside sandbox,
  2026-12-11 23:04:52 Europe/Athens. All suites: 154 tests, zero failures/errors/
  skips. Inventory 14, procurement 11, fulfillment 5, DistributionIT 11.
  Packaged module-path and existing HTTP/restart workflows passed.

Earlier failures: shell default Java 27 caused unsupported JaCoCo instrumentation;
that run was stopped. Mixed execution data then broke a report; focused clean
verify resolved it. Sandbox root verification reached procurement, whose eight
DB tests passed but three HTTP tests errored with SocketException: Operation not
permitted. Authorized unrestricted verification passed. Standalone
`javadoc:javadoc` without packaging could not resolve unpublished reactor jars;
`verify javadoc:javadoc` resolved this without installing shared snapshots.

Final per-module JaCoCo unit/database/MVC reports (line / branch): inventory
83.43% / 60.94%; procurement 83.12% / 57.18%; fulfillment 81.12% / 59.26%.
Targets are not met. The existing acceptance coverage gate omits these modules
(Core/QA request in handoff); its pass is not proof of their compliance.
No tests, thresholds, doclint or module checks disabled.

## Outstanding and next action

See contracts.md and handoff.md for owner requests. Preserve physical/accounting
ownership; do not describe stock POSTED as journal posted. Agree typed immutable
sales-line reservation ownership, partial consume/release and exact receipt/AP/
COGS/return event/currency snapshots before dependent production implementation.
Owner acceptance/merge is pending; no E2E journal posting was performed.

Zero-stock reorder pagination is corrected in 1a7bcaa. Dispatched transfer
reversal is implemented in the current checkpoint. Next inventory work: review
terminal reservation/transfer retry contracts, then expand remaining negative,
rollback and traceability coverage. Complete per-module UI
shell after UI handoff; inspect the full remaining procurement/fulfillment rule
matrix rather than relying on stale global completion claims. No upgrade from a
prior integration database was tested; this session adds no migration.

## Continuation from synchronized baseline cedf54e

Worktree/branch reverified clean at cedf54ec8eae023bfdac00e5e700e64524dfa15e.
Previous logistics commits and QA's independently named rollback regression are
present; no branch sync or merge was performed by this continuation.
INV-READ-02/03 reproduced two failures on the existing implementation (2 tests,
2 assertion failures, no errors): omitted never-stocked reorder SKU and false
hasNext for reorder-only pages. Correction combines stock/transit and zero reorder
rows before SQL filtering/order/paging, and captures SKU snapshot when setting a
threshold. Focused `./mvnw -pl erp-inventory -am verify` with Java 25 PASS after
correction. Additional real dashboard pagination regression added; verification
pending. No migration, dependency or shared file changed.

Pagination UI checkpoint: `JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home
./mvnw -pl erp-inventory -am verify` PASS including the 21-bin real dashboard
second-page regression. No disabled tests or schema changes. Full reactor validation
will run after the next owned transfer-reversal slice; per-slice full clean cadence
is superseded by the parallel-development assignment.

Pagination checkpoint committed as 1a7bcaa. Focused reactor counts: Foundation 4,
Catalog 12, Inventory 19; zero failures/errors/skips (Inventory includes independent
QA rollback test). Transfer reversal proposal published before implementation in
transfer-reversal-proposal.md. New API/controller/form restore dispatched goods to
source with exact captured values, CANCELLED terminal state and stable compensating
event; no migration or journal. Initial reversal focused verify PASS (22 inventory
tests), then lot/expiry and real-form coverage added; focused verify + Javadoc PASS
with existing missing documentation warnings. Extra deterministic received-state,
real foreign-entity and reference-collision cases are included in the pending final
root verification. Full Java 25 clean verify is running outside sandbox for HTTP
and named-module tests; do not treat this slice as verified until it finishes.

## Final continuation checkpoint — 2026-12-11 23:57:46 Europe/Athens

`JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home ./mvnw clean verify`
PASS outside sandbox: 19-module reactor, 225 tests, zero failures/errors/skips.
Inventory 24 (including separate QA regression), Procurement 11, Fulfillment 6,
packaged DistributionIT 12. Existing named-module HTTP/restart workflows passed;
new reversal is covered by database/concurrency and real-controller/form MVC tests,
not a newly added packaged HTTP scenario or end-to-end journal test.

Inventory module JaCoCo unit/database/MVC report: 1135/1334 lines (85.08%),
312/491 branches (63.54%). Targets remain unmet. Existing missing Javadoc warnings
remain; no doclint suppression or build/test/coverage gate change was introduced.

Owned changes: Inventory API, JDBC service, controller, transfer template, service
and MVC tests, inventory README and logistics status/contracts/proposal/handoff.
No migration, dependency, module descriptor, app wiring, shared presentation or
other-owner source/test file changed. No branch sync, merge or push was performed.
All tests used disposable databases; no manually started runtime remains.

Pagination is committed as 1a7bcaa. The transfer-reversal checkpoint is included
in this commit. Its proposal remains PROPOSED until accepted/merged by owners.
Next: terminal reservation/transfer retry contracts and remaining inventory
negative/traceability coverage, followed by ready procurement/fulfillment slices.
Workflow/Finance coupling and spec 00 end-to-end posting verification remain blocked
on the owner-mediated integration work described in handoff.md.

## Night continuation — base 6486e79

Branch/worktree reverified clean at 6486e797bb496d7620b7eaa20ec83357b1d1b450
(owner's master merge includes QA documentation and a Treasury regression).
No merge, fetch, push or edit outside owned paths by this continuation.
Published terminal-retry-proposal.md before implementing unchanged-signature
reservation release/fulfillment and transfer dispatch/receipt retry semantics.
INV-IDEM-03/04/05 verify concurrent duplicate effects and a release/consume race.
The old repeated transfer-receipt failure assertion is intentionally updated to
expect the original event, as specified by the proposal. Invalid/cancelled states
remain rejected. Focused Java 25 verify/Javadoc running; no schema or wiring change.

During verification, HEAD advanced externally to 7e53123b4c355a9ae2f7448bb90e5ad5e55042a1
(`Merge remote-tracking branch origin/master into feature/logistics`); this agent
did not issue that merge. Owned uncommitted changes remain present and are being
reverified against that actual HEAD. Initial terminal test run had one fixture
assertion failure: receipt reference overlapped the transfer search prefix (3
matches versus intended 2). Renamed the fixture receipt reference; production
behavior was not changed to satisfy that assertion. Final focused run includes
that correction and the release/fulfillment race.

Terminal retry focused result: Java 25 `./mvnw -pl erp-inventory -am verify
javadoc:javadoc` PASS at 7e53123; Inventory 27, Catalog 12, Foundation 4 tests,
zero failures/errors/skips. Existing Javadoc missing-tag warnings remain. Source,
API documentation and tests form a passing owned checkpoint; full reactor will
follow the next stock-adjustment validation slice. No disabled gates or schema
change; this does not certify full scope or coupled journal effects.

Adjustment/lot validation proposal published before implementation. Two regressions
failed against the old implementation (one expected-exception failure for changed
cost; one valid-lot error). Corrections use common 60-character dotted lot grammar,
reject lot fields on non-lot reservations, and compare adjustment effective payload
against immutable line/batch snapshots. New description stores reason directly so
240 characters fit the existing column. INV-LOT-02/03, INV-IDEM-06 and INV-ADJ-01
cover these boundaries; no migration/dependency/wiring change. Verification pending.

## Verified inventory night checkpoint — 2026-12-12 09:20:28 Europe/Athens

Actual code commit for terminal retries is 4ed8e29 (captured externally before this
agent's interrupted commit); 25748de adds its contract proposal. HEAD/baseline for
this validation: 25748de with owned adjustment changes. No merge issued here.
Java 25 `./mvnw clean verify` PASS outside sandbox: 316 tests total, zero failures,
errors or skips, including current packaged named-module acceptance. Inventory 31.
Focused `verify javadoc:javadoc` also passed before the final tracking-field case,
with existing documentation warnings. The full run includes that case.
Inventory unit/database/MVC coverage: 1195/1373 lines, 378/541 branches; targets
remain unmet. No migration, wiring, dependency or gate change. New files are owned
proposals; the vendor-return proposal is the next pending slice, not implemented
or verified by this inventory checkpoint. No journal/E2E posting claim.

Vendor return slice: published vendor-return-retry-proposal.md before code. Two
regressions reproduced one concurrent retry error (cumulative cap) and one missing
date validation failure. Implementation checks exact prior payload before new
quantity/date eligibility, reuses ID, and stores maximum reason in history without
an overflowing suffix. PROC-IDEM-02 and PROC-RETURN-01 test concurrent whole-line
retries, changed payload, actor/entity/missing-line checks and reason/date/over-return
boundaries. Focused Procurement service verification/Javadoc is running; final
root verification will include the final foreign-entity/missing-line additions.
No migration, wiring, dependency, stock or journal effect is added.

Fulfillment source-read slice: proposal published before adding shipmentStockEffects
and returnStockEffects, FulfillmentStockEffect/StockEffectType, exact-ID confirmation
lookup and strict posted-disposition retry matching. Scalar read DTOs carry signed
quantity/value, explicit immutable entity functional currency and original issue
lineage; Inventory's public reads remain authoritative. New detail-page tables use
actual read results. FF-STOCK-01/02 covers EUR 20 issue, EUR 5 partial restock, scrap
zero stock effects, empty/immutable/entity-isolated reads, changed retry payload,
11 unrelated higher-dated text matches and real MVC rendering. Focused service
verify/Javadoc PASS (5 Fulfillment service tests). Final full root verify is running
and includes the final Procurement foreign-entity/missing-line additions.

Final vendor-return and stock-effect verification command:
`JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home ./mvnw clean verify`
PASS outside sandbox, 2026-12-12 09:39:40 Europe/Athens; 319/0/0/0 tests/failures/
errors/skips. Includes final Procurement entity/missing-line cases and the new
Fulfillment source-read MVC rendering. Existing packaged JVM/HTTP/restart suite
passed unchanged; no new journal-orchestrated scenario is claimed. No runtime was
manually started or left running. No branch sync/push was issued by this agent.

Both vendor-return and Fulfillment implementation landed in d4e240a because the
shared index already contained both owned slices. e5bb396 contains verification
notes only; its subject is broader than its actual diff. No history was rewritten.

## Moving-checkout verification recovery

During final commit approval, external merge fff3b70 introduced shared UI wrappers;
combined owned code landed in d4e240a and e5bb396 held notes. The subsequent in-place
Java 25 clean verify passed at 12:26:22, but HEAD advanced again from e5bb396 to
efd7ca0 while that build ran (Catalog/Storefront changes; logistics source unchanged).
Later b67fc5a adds independent Accounting QA tests/reports, not logistics source.
To avoid certifying moving inputs, an immutable git archive of
`efd7ca0b06e51ab18617c27dfb6f352ca056f5b6` was extracted into
`/tmp/kitchensink-logistics-verify.NTxcLd`. Its clean verify is running independently
of checkout syncs. No branch was switched or another worktree touched; no code
edits, install into shared Maven repo, or persistent demo database reset occurred.
Use the pinned result below as the reproducible full-reactor proof when complete.

Pinned clean verify completed at 12:35:40 with 321/0/0/0 tests/failures/errors/skips.
This supersedes the moving-checkout result as reproducible build evidence. Temporary
verification copy remains available for review; no persistent demo database was used
or reset. No sync/merge/push was initiated here. Next: coverage/negative/traceability
work, accepted partial-consumption ownership/date contract and Core-coordinated
migration upgrade ordering; then Workflow's journal orchestration/reconciliation.

## Count / physical return completion — base e2e61e2

Current branch/worktree reverified; no logistics source difference from pinned
prior code before this slice. Published count-and-physical-return-proposal.md.
Three initial tests reproduced two assertion failures (stale count and pre-issue
return accepted) and a duplicate-count retry error. Separate serial regression
reproduced duplicate serial stock from a positive adjustment. Implementation adds
exact count/return retries, count snapshot staleness checks, new-return date/reason
boundaries, serial counted 0/1 validation and duplicate-add protection with explicit
MISSING/zero-stock recovery. INV-IDEM-07/08, INV-COUNT-02 and INV-SERIAL-02 cover
these rules. Focused Java 25 verification/Javadoc is running; final missing/found
recovery addition will be included in the next complete verification. No migration,
wiring, module edge or journal changes. Proposal external acceptance remains pending.

Count/return/serial focused result: Java 25 `./mvnw -pl erp-inventory -am verify
javadoc:javadoc` PASS at e2e61e2: Inventory 35, Catalog 13 and Foundation 4 tests,
zero failures/errors/skips; existing Javadoc warnings remain. After adding explicit
MISSING/found serial recovery assertions, a focused public-API regression run
also passed (1 test, zero failures/errors/skips). Production source is unchanged
between those checks. This passing slice is being committed before immutable
full-reactor validation. Full-scope coverage and journal orchestration remain open.

Exact batch trace proposal published before implementation. New traceBatch query
and InventoryTraceEntry report selected immutable lines for entity/SKU/batch,
including original expiry, explicit currency and return disposition. Physical
history remains for depleted/retired lots and scrapped serials; mixed-SKU documents
are filtered at line level. Real lot/serial/movement links lead to the new read-only
trace page. Focused Java 25 verify/Javadoc PASS (Inventory 37, Catalog 13,
Foundation 4); final scrap/bulk/canonical-code boundary additions are being tested
before commit. No schema, wiring, edge or journal changes.

## Pinned count/return verification

Immutable commit `a3eb15ad2ed63ad361f653a9995821c26d958bf7` passed Java 25
`./mvnw clean verify` at 2026-12-12 13:40:00 Europe/Athens: 329 tests,
zero failures/errors/skips. Archive `/tmp/kitchensink-logistics-a3eb15a.gsd6E6`,
log `/tmp/logistics-pinned-a3eb15a-verify.log`. Module line/branch coverage:
Inventory 87.77%/73.11%, Procurement 83.57%/59.37%, Fulfillment 83.16%/62.09%.
Coverage remains below business targets; no gate or test was disabled. Existing
packaged module-path/restart checks pass; coupled journal E2E is still blocked on
Workflow/Accounting orchestration. No persistent database reset or service remains.

## Exact physical batch trace checkpoint

INV-TRACE-01 implements `InventoryService.traceBatch` and `InventoryTraceEntry`:
exact entity/SKU/canonical batch, immutable event/line identity and quantities/cost,
expiry/currency, return disposition and original issue/line genealogy. No fuzzy
matching or mixed-document leakage. Real lot, serial and movement links open
`/inventory/trace`; role/entity checks and bounded stable paging apply. Depleted/
retired lots, scrapped serials and @BULK retain history. Contract is PROPOSED for
external acceptance; no schema, module edge, journal or shared UI resource change.

Java 25 `./mvnw -pl erp-inventory -am verify javadoc:javadoc` PASS at 15:11:48:
Inventory 37, Catalog 13, Foundation 4, zero failures/errors/skips; existing Javadoc
warnings remain. Added return-genealogy rendering assertion then corrected a test
compile error (issue returns InventoryMovement, not long); its focused MVC rerun
PASS, 1/0/0/0 at 15:13:05. Full immutable-reactor validation follows commit.
Scope remains PARTIAL: coverage targets and accepted partial-consumption/date
contracts, migration upgrade coordination, Workflow journal E2E remain open.

## Exact trace full-reactor proof

Immutable `76b7c00a8e5e78d7882547ae25f3d31340d4cc1e` passed Java 25
`./mvnw clean verify` at 2026-12-12 15:19:24 Europe/Athens: 331 tests,
zero failures/errors/skips; all report XMLs identify JVM 25.0.4.1. Archive
`/tmp/kitchensink-logistics-76b7c00.lpnwr3a8`, log
`/tmp/logistics-pinned-76b7c00-verify.log`. Module line/branch coverage:
Inventory 88.03%/74.38%, Procurement 83.57%/59.37%, Fulfillment 83.16%/62.09%.
Existing module-path/HTTP/restart checks pass. This pin precedes the subsequent
Procurement historical-replay fix and external 8b2eb85 Core-docs merge.
No journal E2E, full coverage compliance or whole-scope READY claim.

New Procurement review identified a receipt-time monetary snapshot gap: receipt
lines retain quantities/identities but not original price/FX/landed cost. Current
PO price changes with amendment. See procurement-matching-snapshot-gap.md for the
concrete EUR 160 versus EUR 180 case and proposed owner/Finance decision. Do not
use amended PO prices as historical receipt value. Append-only migration ordering
and prior-integration upgrade verification must be coordinated before that slice.

## Procurement historical replay / amendment reason checkpoint

Base 8b2eb85 (external Core docs merge, no Logistics source change). Published
procurement-receipt-replay-proposal.md before implementation. Two regressions
failed against original code: discontinued SKU prevented exact receipt replay;
240-character amendment reason failed prefixed history validation. Existing
signatures now compare stored receipt snapshots for known source keys, retaining
current Catalog eligibility for new keys. Amendment history stores accepted reason
verbatim; structured prior/new line values remain immutable. No migration/journal.

Focused regression command using `-Dtest=ProcurementServiceTest#receiptReplaySurvivesSkuRetirementAndClosedOrderWithoutNewEffects+maximumAmendmentReasonFitsHistoryAndPreservesOriginalSnapshot`
PASS 2/0/0/0. Added explicit new-key/open-order/discontinued-SKU rejection and ran
Java 25 `./mvnw -pl erp-procurement -am verify javadoc:javadoc`: service/database
12/0/0/0 PASS, but existing random-port HTTP test context failed 3 tests with
SocketException: Operation not permitted in sandbox. Required outside-sandbox
rerun is running; no test disabled or binding restriction bypassed.

Outside-sandbox Java 25 Procurement verify/Javadoc PASS at 15:25:47: Procurement
15, Inventory 37, Pricing 10, Catalog 13, CRM 16, Foundation 4 tests, all zero
failures/errors/skips (85 total). Log
`/tmp/logistics-procurement-replay-verify-unrestricted.log`. Existing Javadoc
warnings remain; no suppression. This includes final active-SKU enforcement case.
Fulfillment field-boundary proposal is published for the next independent slice;
no Fulfillment behavior changes are part of this Procurement checkpoint.

## Fulfillment retry continuation — base 4458674

Verified `/Users/heinz/git/kitchensink-logistics`, `feature/logistics`, base
44586746902d39d67d528c3491b89cac667d4620. Initial working tree already contained
FulfillmentServiceTest changes for committed fulfillment-retry-field-proposal.md;
these were preserved and completed. Inventory PARTIAL (existing 37-test checkpoint),
Procurement PARTIAL (existing 15-test checkpoint), Fulfillment PARTIAL, coupled
journal posting BLOCKED on Workflow/Accounting. No source was regenerated.
Referenced specs/agents/00-shared-contract.md is absent; the logistics role spec
contains the supplied shared contract. No shared instruction file was changed.

FUL-IDEM-03: reproduced two expected-exception failures with the two targeted
service/database tests (2 failures, zero errors/skips) before the correction.
Shipment and carrier-event replays now compare persisted text fields independently
in addition to compatible legacy hashes. FUL-EXCEPTION-02: resolution history
retains the accepted 240-character notes verbatim, structured resolution stays on
the exception. Exact retries retain IDs/history/physical effects. No public
signature, schema, migration, dependency, journal or shared UI change.

Java 25 focused regression command:
`./mvnw -pl erp-fulfillment -am test -Dtest=FulfillmentServiceTest#shipmentReplayComparesAddressFieldsIndependently+trackingReplayComparesTextFieldsAndResolutionRetainsMaximumNotes -Dsurefire.failIfNoSpecifiedTests=false`
PASS 2/0/0/0 after correction (before extra maximum-plus-one/changed-notes
assertions). Logs /tmp/logistics-fulfillment-field-before.log and
/tmp/logistics-fulfillment-field-after.log. Full focused verify/Javadoc is running;
final proof below must supersede this pending statement. No runtime was started.

Fulfillment focused checkpoint: Java 25
`./mvnw -pl erp-fulfillment -am verify javadoc:javadoc` PASS outside sandbox at
2026-12-12 15:36:26 Europe/Athens. Surefire XML: Foundation 4, CRM 16, Catalog 13,
Pricing 10, Inventory 37, Quotations 9, Sales 9, Fulfillment 9: 107 total,
zero failures/errors/skips. Includes the added 241-character rejection and changed
terminal resolution-note checks. Existing Javadoc missing-tag warnings remain.
Log /tmp/logistics-fulfillment-field-verify.log. Fulfillment JaCoCo unit/database/MVC:
889/1060 lines (83.87%), 237/376 branches (63.03%); targets remain unmet.
Owned files: Fulfillment API/service/test/README, logistics status/handoff.
Next: pin this commit and run clean reactor/module-path verification; then resume
inventory rule/negative-path audit while awaiting accepted cross-owner contracts.

## Inventory concurrent serial uniqueness evidence

INV-SERIAL-03 adds a synchronized race between two distinct drafts containing the
same serial in different bins at different costs. Exactly one posting succeeds;
the loser remains DRAFT with no movement/layer. Assert winner bin, one unit, exact
11.00 or 17.00 valuation, one serial/event/layer, stable winner retries, rejected
loser retry and safe loser cancellation. Either scheduler winner is valid; bounded
latches/futures and unique entity/database fixtures avoid sleeps/order dependence.
No production contract/source/schema changed. First focused run failed compilation
because the new assertion import was missing; corrected it and reran Java 25
`./mvnw -pl erp-inventory -am verify` outside sandbox. PASS at 2026-12-12 15:39:26
Europe/Athens: Foundation 4, Catalog 13, Inventory 38 tests, zero failures/errors/
skips. Log /tmp/logistics-serial-race-verify-final.log. No gates disabled.

## User redirection to demo data

User explicitly redirected this session to spec 25. Subsequent implementation and
actual persistent loading are documented in docs/agents/demo-data/status.md and
handoff.md. Logistics code checkpoints: 1a65c58 Fulfillment field-boundary correction;
4408a64 concurrent serial receipt regression. Immutable 1a65c58 full clean verify
PASS 335/0/0/0 (log /tmp/logistics-pinned-1a65c58-verify.log). External master sync
368234c introduced an Accounting QA reproduction; immutable 4408a64 full verify
failed that pre-existing reversal test. No merge issued here. Later external
78fdb8b changed Manufacturing contracts. No Logistics production source changed
in those merges. User-requested demo module fb0cfaa and root wiring 92f6095 have
focused clean verification and actual named-runtime/restart proof in the new notes.

## Logistics resumption — base 4f726b4

User resumed specs 06/07/10; demo data belongs to Integration and is not edited.
Verified clean `/Users/heinz/git/kitchensink-logistics`, feature/logistics,
4f726b470bef8b8e3cd97695249e8efcf67a44b2. Inventory/Procurement/Fulfillment PARTIAL;
receipt-time matching snapshot and dated partial consumption contracts remain
pending; coupled journal E2E BLOCKED on Workflow/Core/Finance. Existing complete
operations and evidence preserved. No branch sync or merge issued.

Ready slice: INV-SERIAL-04 document-wide duplicate serial validation. Published
receipt-serial-lines-proposal.md before implementation. Existing postReceipt checks
only persisted stock before writing all receipt lines, leaving same-document
serial duplicates unchecked across lines. Regression and correction underway.
No new migration/registration/dependency or shared presentation resource planned.

INV-SERIAL-04 focused checkpoint: Java 25
`./mvnw -pl erp-inventory -am verify javadoc:javadoc` PASS at 2026-12-12 18:31:41
Europe/Athens. Foundation 4, Catalog 13, Inventory 42 (service 35, MVC 6, QA 1):
59 tests total, zero failures/errors/skips. Log /tmp/logistics-serial-lines-verify.log.
Existing missing-tag Javadoc warnings remain, no doclint suppression. Includes
new-draft duplicate rejection, legacy persisted duplicate refusal with no effects,
recovery/cancel, valid distinct serials/repeated SKU costs, same-text/different-SKU
identity, stable posting retry, existing concurrent competing receipts and the
real POST/error/detail-page regression. Physical-only semantics unchanged.
Next: commit this owned correction, verify the immutable full reactor, then resume
remaining ready Procurement/Fulfillment validation work. No demo-data edits.

Inventory committed as f6b4b27; immutable full reactor running in
/tmp/kitchensink-logistics-f6b4b27-gv8n09v8, log
/tmp/logistics-pinned-f6b4b27-verify.log. Unit/database/MVC coverage: Inventory
1302/1474 lines (88.33%), 459/615 branches (74.63%), below business targets.

Next ready Procurement slice: PROC-SOURCE-02. Published sourcing-note-boundary-
proposal.md before code. Both new database tests reproduced baseline errors:
2 tests / zero assertion failures / 2 IllegalArgumentException errors / zero skips
because valid 240-character notes overflowed prefixed bid-history strings. Log
/tmp/logistics-sourcing-notes-before.log. Correction stores accepted closure/
selected rationale directly; structured statuses still identify the actions.
No migration, wiring, consumer signature, stock or journal change. Focused
Procurement verify/Javadoc is running; final evidence below supersedes pending.

PROC-SOURCE-02 Java 25 `./mvnw -pl erp-procurement -am verify javadoc:javadoc`
PASS outside sandbox at 2026-12-12 18:38:07 Europe/Athens. Includes two new
real-database boundary/recovery cases, actual RFQ/bid states, selected PO price/
quantity evidence and zero Inventory movements. Existing Javadoc missing-tag
warnings remain. Log /tmp/logistics-sourcing-notes-verify.log. No schema or
contract signature changed. New Integration review is in shipment-workflow-review.md.

Procurement committed as 11b17cc. Focused verify/Javadoc: 103/0/0/0 total, including
Procurement 17, Inventory 42; Procurement coverage 999/1189 lines (84.02%),
253/413 branches (61.26%), below targets. No module registration/schema change.

FF-RETURN-03 is the next ready unchanged-signature Fulfillment correction.
Published return-inspection-note-proposal.md before code. The new real database/MVC
regression reproduced 1 test / zero assertion failures / 1 error / zero skips on
valid 240-character inspection notes: Invalid history detail. Log
/tmp/logistics-inspection-notes-before.log. Correction removes the history prefix;
structured line identity/condition/notes and per-line audit remain. Tests verify
RESTOCKABLE and DAMAGED partial receipts, overflow quarantine preservation,
classification immutability, exact pre/post-disposition retries, full note rendering,
5.00 restock cost versus zero damaged on-hand value, and unchanged shipment issue.
Focused Fulfillment verify/Javadoc is running. No demo-data or shared file changed.

FF-RETURN-03 focused Java 25
`./mvnw -pl erp-fulfillment -am verify javadoc:javadoc` PASS outside sandbox at
2026-12-12 18:42:15 Europe/Athens. Log /tmp/logistics-inspection-notes-verify.log.
Includes max-note correction, both partial disposition paths, no stock effects on
inspection, stable full snapshots/retries and real detail-page notes. Existing
missing-tag Javadoc warnings remain. No test/coverage/doclint gate disabled.

## Next continuation — base 1f73bc2

Verified clean assigned worktree/branch at 1f73bc2fcc90573011e73e54708218ec50d102b2.
Earlier Logistics fixes are merged in this owner-synchronized baseline; no merge,
fetch or branch switch issued here. Inventory, Procurement and Fulfillment PARTIAL;
existing cross-owner dated/partial-consumption, matching valuation migration and
Workflow journal E2E blockers remain. Demo-data stays with Integration.

Published posting-eligibility-proposal.md before implementing INV-ELIG-01/02.
Draft receipt posting currently bypasses storage/Catalog eligibility rechecks;
transfer destination storage can also change after draft/dispatch. Historical
successful retries must remain valid after eligibility changes. Regression first.

INV-ELIG-01/02/03 focused Java 25 `./mvnw -pl erp-inventory -am verify
javadoc:javadoc` PASS at 2026-12-12 19:56:11 Europe/Athens. Log
/tmp/logistics-eligibility-verify-complete.log. All current service/concurrency/MVC
cases passed, including form reactivation/historical retry. Baseline 3/3/0/0
proved stale receipt and transfer destination acceptance. Initial corrected run
exposed the separate generated-reference-length defect in the race fixture; the
next run's race assertion assumed SQL zero had scale six. Corrected that assertion
to numeric equality; no production quantity or scale policy changed. The reference
issue is explicitly proposed in generated-movement-reference-proposal.md for the
next slice. Existing Javadoc missing-tag warnings remain; no checks disabled.

Eligibility committed as 1aa65aa: focused verify/Javadoc PASS 64/0/0/0 total
(Inventory 47: service 39, MVC 7, QA 1). No schema, journal or wiring change.

INV-REF-01: generated-movement-reference-proposal.md published before code.
Four new maximum-reference regressions reproduced 4 tests / zero assertion
failures / 4 errors / zero skips: generated movement references incorrectly reused
the 20-character business code validator. Log /tmp/logistics-reference-before.log.
Correction uses the existing 40-character movement-column bound for derived keys
only; external receipt/reservation/transfer/count refs remain 20. No schema,
truncation, business key regeneration or alternate source ID. Focused Inventory
verify/Javadoc is running; final evidence below supersedes this pending statement.

INV-REF-01 Java 25 `./mvnw -pl erp-inventory -am verify javadoc:javadoc` PASS at
2026-12-12 19:59:38 Europe/Athens. Log /tmp/logistics-reference-verify.log. Valid
maximum caller refs now produce exact derived event text and serial history;
reservation, transfer receipt/reversal and count retries preserve original IDs,
quantities and captured costs. Existing missing-tag Javadoc warnings remain.
No test, module, doclint or coverage gate disabled. No cross-owner source changed.

Generated references committed as a8f96ac, focused verify/Javadoc PASS 68/0/0/0
(Inventory 51: service 43, MVC 7, QA 1). Module coverage 1312/1483 lines (88.47%),
463/619 branches (74.80%); JdbcInventoryService 1169/1264 lines (92.48%), 457/605
branches (75.54%). Branch target remains unmet. Immutable combined full verification
is running from git archive a8f96ac in /tmp/kitchensink-logistics-a8f96ac-191b37lw;
log /tmp/logistics-pinned-a8f96ac-verify.log. Core/Finance/Manufacturing/Integration
handoff is updated in contracts.md; proposals are not treated as externally accepted.

## Continuation from cdfbef6

Verified clean assigned Logistics worktree/branch at
cdfbef63b319c4534b5c09179186686308833931. Earlier source is preserved; owner sync
includes Integration demo-data work, not edited here. Inventory/Procurement/
Fulfillment remain PARTIAL. Next ready slice: Inventory public input/read boundary
matrix, starting INV-VALID-01 serialized quantities that leak ArithmeticException
through intValueExact. Proposal serialized-quantity-validation-proposal.md precedes
code. Cross-owner partial consumption, valuation snapshots and financial E2E remain
pending; no branch sync/merge issued by this continuation.

INV-VALID-01/02/03/04, INV-READ-04/05, INV-STATE-01 focused Java 25
`./mvnw -pl erp-inventory -am verify javadoc:javadoc` PASS at 2026-12-12 21:43:45
Europe/Athens, log /tmp/logistics-inventory-boundary-matrix-verify.log. Earlier
clean verify/Javadoc PASS at 21:39:45, log
/tmp/logistics-input-boundaries-clean-verify.log. Expanded matrices are public
command/read/physical-state assertions, not private helper or getter tests.
Inventory service coverage 1206/1264 lines (95.41%), 519/605 branches (85.79%),
meeting focused business floors. Confirm clean full-pin measurements before final
handoff. Existing missing-tag Javadoc warnings remain. No schema, wiring, journal,
Sales, Workflow, demo-data or other-owner source changed.

## Numeric range continuation — base f238226

Verified clean assigned Logistics worktree/branch at
f2382269aadcb5656a9a85ef3f14d1228908b425. Earlier implementation preserved.
Inventory PARTIAL (coverage floors met), Procurement/Fulfillment PARTIAL; financial
orchestration contracts remain pending. Owner baseline expands Java support to
25–27 with Java 25 still default; this assignment continues testing Java 25 without
changing shared versions/instructions. New proposal inventory-numeric-range-
proposal.md precedes scalar/derived value overflow regressions. No owner sync/merge
issued. Demo data remains owned by Integration and is not edited.

INV-RANGE-01/02 final Java 25 `./mvnw -pl erp-inventory -am clean verify
javadoc:javadoc` PASS at 2026-12-12 23:47:44 Europe/Athens. Log
/tmp/logistics-inventory-range-clean-verify.log. Includes exact quantity/cost/value
bounds, conversion overflow, multi-line atomic rollback, corrected maximum value
and full depletion, actual form errors, and the existing cumulative bin-capacity
rollback test (its SQL-constraint behavior is intentionally unchanged). No source
outside Inventory and Logistics notes changed; no check disabled. Shared JaCoCo
0.8.16 came from owner baseline, not a local version edit. Existing missing-tag
Javadoc warnings remain. Parcel range proposal is pending as the next owned slice.

Inventory range committed as 053806c; clean focused verify/Javadoc PASS 82/0/0/0.
Inventory service coverage 95.43%/85.97%, module 91.87%/85.65% line/branch.

FF-RANGE-01 parcel proposal precedes the next correction. Four independent
weight/dimension regressions reproduced 4/4/0/0 on baseline, all leaked SQL
DataIntegrityViolationException instead of business validation. Log
/tmp/logistics-parcel-range-before.log. Correction reuses the existing exact-decimal
helper with explicit weight/dimension maxima; no schema/rounding/signature change.
Tests cover each maximum, overflow, positivity/precision, unchanged snapshots/
audit/stock, reference correction and actual parcel form rendering. Focused verify
is running; final result below supersedes pending. Owner baseline pins Boot 4.2.0,
JaCoCo 0.8.16; these are not Logistics version changes. Runtime remains Java 25.

FF-RANGE-01 Java 25 `./mvnw -pl erp-fulfillment -am verify javadoc:javadoc`
PASS at 2026-12-12 23:53:12 Europe/Athens: 143/0/0/0 total, including Fulfillment
15 (13 service/parameterized/MVC cases, 1 controller, 1 separate QA) and Inventory
64. Log /tmp/logistics-parcel-range-verify.log. All four measurement maxima and
independent rejection paths, minimum form recovery and unchanged stock/history are
included. Existing Javadoc missing-tag warnings remain. No test/module/coverage/
doclint check disabled. Combined immutable full-reactor proof follows the commit.

## Supplier catalog collision continuation — 2026-12-13 00:05 Europe/Athens

PROC-CAT-01 / PC-004: proposal supplier-catalog-collision-proposal.md precedes
correction to unchanged setSupplierCatalogItem. Baseline real DB test reproduced
1 test / 1 failure / 0 errors/skips: update leaked DuplicateKeyException instead
of the business validation error already used for insert. Log
/tmp/logistics-procurement-catalog-before.log. Both writes now share the same
collision translation. Tests cover normalized code, different-supplier scope,
insert/update collisions, no changed snapshots/audit/stock, same-ID correction and
real POST error/correction. No schema/rounding/signature or journal changes.

Java 25 `./mvnw -pl erp-procurement -am verify javadoc:javadoc` PASS at
2026-12-13 00:05:22 Europe/Athens: 130/0/0/0 total, Procurement 20. Log
/tmp/logistics-procurement-catalog-verify.log. Existing Javadoc warnings remain;
no checks disabled. Public Javadoc/README clarify the tested existing uniqueness
policy. No full combined-reactor proof of this latest slice yet. Financial E2E and
coverage limits remain. Rounding inconsistency recorded for owner decision in
handoff; existing requisition calculation is preserved.

## Procurement public boundary matrix — 2026-12-13 00:13 Europe/Athens

PC-001–015: added six public database matrices for supplier control/contract terminal
history, supplier/catalog eligibility and field bounds, policy/rating calculations,
malformed/100-line documents, cancelled requisitions, RFQ/bid eligibility, all seven
search families and immutable entity-scoped reads. Mutations use real committed
service transactions in disposable contexts, not an outer test transaction. The
partial receipt/return scenario preserves received 2 / returned 1 and no physical
movements. README records feature-to-rule-to-test traceability; no production
behavior change in this matrix slice.

Java 25 `./mvnw -pl erp-procurement -am clean verify javadoc:javadoc` PASS at
2026-12-13 00:13:59 Europe/Athens: 136/0/0/0, Procurement 26. Log
/tmp/logistics-procurement-boundaries-clean-verify.log. Coverage: Procurement module
1056/1189 lines (88.81%), 345/413 branches (83.54%); JdbcProcurementService
955/982 lines (97.25%), 340/387 branches (87.86%), meeting both module/business
floors in this focused pin. Existing Javadoc warnings remain. Early new-test build
needed explicit generic types for null-containing fixture lists; first search run
incorrectly assumed newly created entities deny the default viewer. Fixed the test
by revoking membership through Platform before denial assertions; no access policy
changed. Combined full-reactor proof follows the commit, not assumed from older pins.

## Procurement dated FX continuation — 2026-12-13 00:17 Europe/Athens

PROC-FX-01 / PC-005/010: proposal procurement-fx-history-proposal.md precedes
correction to approval FX lookup. Both requisition/PO submission now read supported
Pricing result pages and select the latest explicit rate on/before their existing
dates. Same-currency handling, original rounding, snapshots, schema and journals
unchanged. Baseline two tests: 2/0/2/0, log /tmp/logistics-procurement-fx-before.log;
101 newer observations hid eligible historical rates and even explicit correction
could not recover. Tests cover exact-date selection, EUR 90/80 captured amounts,
missing-rate no-effects, recovery and later observations preserving approval values.
One corrected-run fixture tried replacing an immutable Pricing pair/date; moved the
later observation to a distinct date, without changing Pricing behavior.

Java 25 `./mvnw -pl erp-procurement -am clean verify javadoc:javadoc` PASS at
2026-12-13 00:17:50 Europe/Athens: 138/0/0/0, Procurement 28. Log
/tmp/logistics-procurement-fx-clean-verify.log. Module 1063/1196 lines (88.88%),
354/423 branches (83.69%); service 962/989 lines (97.27%), 349/397 branches
(87.91%). Existing Javadoc warnings remain. Public documentation clarifies date/
snapshot semantics. Pricing's own page ceiling remains; a targeted as-of read for
larger histories needs the Pricing owner. No unbounded-history claim or private
Pricing table access. Combined full proof follows the commit; financial E2E pending.

## Fulfillment null return payload — 2026-12-13 00:22 Europe/Athens

FF-RETURN-VALID-01 proposal return-payload-validation-proposal.md precedes correction
to unchanged receiveReturn. Baseline two public-command cases failed (2/2/0/0):
List.copyOf threw NullPointerException before the intended business validation.
Log /tmp/logistics-fulfillment-null-return-before.log. Null list now rejects
explicitly; copied input permits the existing null-line validation to run. No
schema, identity/hash, quantity rounding, authorization or disposition change.
Tests confirm unchanged approval/stock/issue effects/audit and 0.25-unit corrected
same-reference receipt/replay into quarantine. Test DB_CLOSE_DELAY changed from -1
to 0 so dirty contexts release their disposable DB; the first combined run exposed
two committed return fixtures leaking into an older total-count assertion. No
production or persistent developer DB touched. Initial fixture import corrected.

Java 25 `./mvnw -pl erp-fulfillment -am verify javadoc:javadoc` PASS at
2026-12-13 00:22:45 Europe/Athens: 145/0/0/0, Fulfillment 17. Log
/tmp/logistics-fulfillment-null-return-verify.log. Existing Javadoc warnings remain;
no checks disabled. Follow-up ready: Fulfillment public operation/read matrix and
combined full-reactor pin. Broader financial integration remains pending.

## Fulfillment operation matrix — 2026-12-13 00:26 Europe/Athens

Four real public transaction matrices cover reservation selections/partial picks,
split 0.4 + 0.6 parcel contents/correction/frozen packing, manual exception/delivery
validation, and return payload/inspection/disposition genealogy. No production
behavior changes in this test slice. README contains rule-to-test traceability.
Java 25 `./mvnw -pl erp-fulfillment -am clean verify javadoc:javadoc` PASS at
00:26:05: 149/0/0/0, Fulfillment 21. Log
/tmp/logistics-fulfillment-boundaries-clean-verify.log. Module 962/1063 lines
(90.50%), 295/380 branches (77.63%); service 808/837 lines (96.54%), 290/350
branches (82.86%). Business branch floor still unmet. Next ready work: public
Fulfillment paging/entity read bounds and final combined pin. Financial E2E pending.

## Fulfillment paging/read correction — 2026-12-13 00:31 Europe/Athens

FF-READ-VALID-01 proposal fulfillment-page-arithmetic-proposal.md precedes four-line
correction: widen page before adding 1 in every search hasNext formula. Existing
page/offset policy and filters unchanged. Baseline four independent real API cases
failed 4/4/0/0 (false expected, true returned), log
/tmp/logistics-fulfillment-page-before.log. Expanded public read matrix covers real
counts/pages, maximum offset, invalid offsets/size/text, literal filters, entity
access, immutable documents/history and original issue/empty quarantine effects.
Additional draft-order/country/code/return-retry and carrier transit/exception cases
preserve quantities and genealogy. No schema/consumer signature or journal changes.

Java 25 `./mvnw -pl erp-fulfillment -am clean verify javadoc:javadoc` PASS at
2026-12-13 00:31:04 Europe/Athens: 153/0/0/0, Fulfillment 25. Log
/tmp/logistics-fulfillment-page-clean-verify.log. Module 967/1063 lines (90.97%),
309/380 branches (81.32%); service 813/837 lines (97.13%), 304/350 branches
(86.86%). Both module/business floors now met in this focused pin. A first combined
read run counted an older committed rollback-test fixture; that existing non-outer-
transaction test now dirties its context after completion, with DB_CLOSE_DELAY=0,
so committed fixtures are actually isolated. Missing assertFalse import corrected
before regression measurement. No checks disabled. Combined immutable full-reactor
verification follows the commit; whole-scope financial E2E is still pending.
