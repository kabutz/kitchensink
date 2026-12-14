<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Logistics handoff

AI-generated educational example. Not production software.

## Latest handoff evidence

Combined vendor-return and Fulfillment physical source implementation is d4e240a;
e5bb396 is notes only. Inventory adjustment/lot implementation is 598909e; terminal
retry code is 4ed8e29 with proposal 25748de. All are present in pinned efd7ca0.
A clean git-archive copy of efd7ca0b06e51ab18617c27dfb6f352ca056f5b6 passed full
Java 25 verify at 2026-12-12 12:35:40 Europe/Athens: 321 tests, zero failures/errors/
skips, including 13 packaged named-module cases. Inventory 31, Procurement 13,
Fulfillment 7. Surefire confirms Java 25.0.4.1. Logs/artifacts are under
/tmp/logistics-pinned-efd7ca0-verify.log and /tmp/kitchensink-logistics-verify.NTxcLd.
No runtime server was left manually running. Later Accounting QA work in b67fc5a
is outside the pinned test result; logistics source is unchanged from the pin.

Scope stays PARTIAL: coverage floors, typed/dated partial reservation effects and
journal coupling are not complete. New stock-effect APIs report physical results,
not financial eligibility. Read/date/idempotency and source-lineage contracts are
in the owned proposals below. External acceptance/consumer work remains pending.


Scope remains PARTIAL; coupled accounting integration is BLOCKED. Review the
[contract proposal](contracts.md) before dependent implementation. Owner acceptance
and merge are pending; no contract acceptance or journal verification is invented.

## Review and merge order

1. Baseline implementation: 16edff5a74faaed8de5af7254879f4acc808d6e3.
2. 0e1f3fd: receipt post retry returns its original event under the entity lock.
3. ab14033: issue selection retry checks, inactive allocation eligibility,
   concurrent reserve and purchasing receipt tests, pending-accounting labels.
4. Return/read checkpoint: cumulative original issue-cost allocation for partial
   returns (including scrap), and public entity-scoped movement lookup. Final
   verification passed; included in this checkpoint. See status.md for results.

Core registration already exists. No root wiring, dependency, module descriptor,
shared shell or migration change is needed for these corrections. Migration
reservations remain Inventory V06001–V06999, Procurement V07001–V07999 and
Fulfillment V10001–V10999. Existing applied migrations are unchanged.

## Integration requests

- Core: agree immutable order/line identity and reservation ownership across Sales
  and Inventory. Fulfillment already validates selected order membership and matching
  SKU/quantity/ACTIVE state; preserve this rather than introduce another ownership
  implementation. Agree partial reservation consume/release with idempotent keys.
- Finance/Integration: orchestrate physical receipt/accrual, shipment/COGS, returns,
  fiscal-period guard and journals in one local transaction with stable source keys.
  Procurement RECORDED and Inventory POSTED are explicitly local states; they do
  not mean accounting posted. Execute the spec 00 numerical case and reconcile
  quantities/layers/control accounts before final release. No E2E journal test ran.
- Manufacturing: current consume is whole-reservation only. Agree partial command,
  unit/currency snapshots and cost results before dependent production code.
- AP: link procurement receipt/order line snapshots to stock event IDs and matched
  invoice references atomically; current purchasing receipts do not add stock.
- Quality/Service/Finance: agree return disposition and scrap-cost result reads;
  cumulative original-line allocation now prevents cent creation on partial returns,
  but no journal or independent scrap-cost accounting contract is provided.
- UI: migrate owned feature templates to the shared shell after presentation
  handoff; current markup is preserved apart from explicit accounting-state labels.

## QA and release gates

Trace IDs INV-IDEM-01/02, INV-ALLOC-01/02, INV-COST-01, INV-READ-01 and
PROC-IDEM-01 map to concrete tests in status.md and the inventory README.
Database tests use actual Flyway schema and synchronized concurrent commands;
none uses developer databases or sleeps. Existing Fulfillment rollback tests verify
that a later invalid reservation undoes earlier issue and Sales quantity effects.

Full Java 25 clean verify passed at ab14033, including 11 DistributionIT cases.
The final return/read focused verify and Javadoc passed (14 inventory tests), with
existing missing documentation warnings. Final full reactor PASS: 154 tests, zero failures/errors/skips, including all
11 packaged DistributionIT cases.
Coverage remains below business targets; do not mark the assigned scope complete.

Core/QA gate request: DistributionIT.verifyCoverage currently measures
app/platform/foundation/CRM/catalog/pricing/accounting/sales. It omits inventory,
procurement and fulfillment from overall and per-business checks. Passing that
reactor cannot establish their spec 00 coverage compliance. Extend gates through
owner review once coverage is sufficient; do not lower targets.

## Continuation

Zero-stock reorder pagination is corrected in 1a7bcaa. Dispatched transfer
reversal is implemented in this checkpoint. Next ready inventory work: review
terminal retries, remaining traceability/negative/rollback coverage and full rule
matrix. Review
remaining procurement/fulfillment workflows independently of stale global module
completion claims. Upgrade from a previous integration DB is unverified; no schema
change was made here. Keep handoffs PROPOSED until accepted and merged.

## Continuation from cedf54e

INV-READ-02/03 correct stock query paging and never-stocked reorder visibility.
Two tests reproduced omissions/false hasNext before correction. Focused Java 25
verify passes, including real MVC Next-page coverage over 21 reorder-only bins.
The query filters/orders/pages one stock/transit/reorder union and avoids empty
rows beside a visible batch. No signature/migration/wiring change is needed.
Next additive Inventory reversal proposal is in transfer-reversal-proposal.md;
no dependent implementation or accounting acceptance is claimed.

Transfer reversal API: see transfer-reversal-proposal.md (PROPOSED until accepted
and merged). The owned implementation is now present with physical confirmation
form and exact cost/quantity/serial/lot restoration. No cross-module production
consumer was added. INV-TRANSFER-01 through 05 cover conservation, rollback/recovery,
receive/reversal concurrency, real form and conflicting movement reference. Final
full reactor verification pending. Source and existing entity lock remain the
transaction boundary; Workflow/Finance still need to coordinate any journals.

## Verified continuation result

1a7bcaa publishes the stock/reorder pagination correction. This checkpoint publishes
reverseDispatchedTransfer and the physical confirmation form. Full Java 25 clean
verify PASS: 225 tests, zero failures/errors/skips; Inventory 24, Procurement 11,
Fulfillment 6, packaged acceptance 12. Focused Javadoc passed with existing warnings.
Inventory measured line/branch coverage 85.08%/63.54% remains below targets.

Reversal's state/cost/quantity/lot/serial/idempotency and race/rollback/recovery paths
have database coverage; MVC verifies the actual form and role/date rejection. A
new packaged reversal HTTP/CSRF/restart scenario is requested from Integration
alongside future journal orchestration; this checkpoint does not claim either.
The existing packaged named-module suite passed unchanged. Review proposal and
physical reversal before adding dependent accounting consumers. No schema/root
registration change is needed. No shared or QA-owned files were edited.

## Terminal retry checkpoint

Baseline advanced externally to 7e53123 during this continuation; this agent did
not merge branches. terminal-retry-proposal.md describes the unchanged-signature
release/fulfill/dispatch/receive contracts. Completed effects return original IDs;
released reservations require the original normalized reason; cancelled/incompatible
states and unauthorized retries still fail. The old repeated receipt error assertion
is intentionally changed to original-ID equality. Concurrent duplicates and competing
release/consume tests verify quantities, costs, serial/history/event/layer counts.
Focused Java 25 verify + Javadoc PASS: Inventory 27, Catalog 12, Foundation 4,
zero failures/errors/skips; existing documentation warnings remain. No migration,
wiring, dependency or dependent consumer changed. Proposal acceptance remains pending.

## Adjustment and lot validation checkpoint

Code for terminal retries is 4ed8e29; its separate proposal is 25748de. Current
adjustment-validation-proposal.md fixes 60-character dotted lot selection, rejects
non-lot reservation selectors, binds adjustment keys to cost/date/reason/lot/serial/
expiry snapshots, and preserves maximum reason length without redundant prefix.
Two prior regressions failed as expected, then focused verify/Javadoc and full
Java 25 clean verify passed (316 tests, zero failures/errors/skips; Inventory 31).
Inventory coverage 1195/1373 lines and 378/541 branches still misses targets.
No migration/root wiring/edge/gate change. New consumer behavior is PROPOSED until
owner acceptance; no dependent production implementation or journal is added.

## Vendor returns and Fulfillment physical source proposals

vendor-return-retry-proposal.md defines exact entity/reference retry matching for
recorded supplier returns and maximum reason/date boundaries; implementation and
10 service tests pass focused verification/Javadoc. No physical stock/journal effect.
fulfillment-stock-effects-proposal.md defines shipmentStockEffects/returnStockEffects
and signed cost/quantity/currency/lineage DTOs. Implementation uses merged Inventory
movement reads, not foreign tables, and renders real effects on both detail pages.
Focused Fulfillment service/MVC verify and Javadoc pass (5 service scenarios).
Final root verification pending. No migration, wiring, descriptor or dependency edge
change. New external consumers remain owner-mediated; proposal acceptance is pending.

## Final vendor-return / Fulfillment source-read checkpoint

Full Java 25 clean verify PASS at 598909e plus owned changes: 319 tests, zero
failures/errors/skips. Inventory 31, Procurement 13, Fulfillment 7, packaged
DistributionIT 13. Focused verify/Javadoc also passed; existing warnings remain.
Read-only physical effects are visible on both actual detail pages through the
same public APIs. Existing named-module/restart checks passed. No journal effect,
migration, wiring, descriptor, dependency, shared UI or other-owner source change.

Inventory line/branch coverage 87.04%/69.87%, Procurement 83.57%/59.37%, Fulfillment
83.16%/62.09% remain under targets. Next ready work: remaining API negative/rollback/
trace coverage and accepted UI-shell adoption; review Inventory return/count retry
contracts. Partial Manufacturing consumption needs durable per-allocation remaining
quantity/owner/request snapshots. Coordinate any new lower-version Inventory
migration with Core/Integration and prove fresh + prior-integration DB upgrade;
no outOfOrder/repair/baseline/reset shortcut was introduced. Workflow still owns
physical/journal coupling, posting guards and spec 00 numerical E2E verification.

Finance date review: current Inventory fulfillReservation records reservedOn as the
issue business date. Stock-effect reads expose that original date faithfully; they
do not replace it with shipment confirmation time. Agree a dated consumption and
fiscal-period boundary before journal orchestration. This is an integration request,
not a claim that the physical source date is already financially eligible.

Both vendor-return and Fulfillment implementation landed in d4e240a because the
shared index already contained both owned slices. e5bb396 contains verification
notes only; its subject is broader than its actual diff. No history was rewritten.

Final verification uses a pinned archive of efd7ca0b06e51ab18617c27dfb6f352ca056f5b6
because external syncs continued changing the active checkout during tests.
The archive is under /tmp/kitchensink-logistics-verify.NTxcLd; its disposable test
DBs and generated build outputs are not committed. Logistics source is unchanged
between e5bb396 and the later b67fc5a sync; later Accounting QA work belongs to QA.
No merge/reset/rebase/push was issued by this agent to force a stable tree.

## Count / physical return / serial completion proposal

count-and-physical-return-proposal.md covers unchanged-signature exact count/return
retries, stale opening-count snapshots and serial 0/1 rules. Positive adjustments
cannot duplicate known serials, including in-transit ones. MISSING serials with
zero on-hand across bins can be recovered explicitly; other known serials must use
bounded return/transfer paths. Exact historical retries never restore reissued
serial availability or redo count variance. Maximum return reason fits without
truncation; new returns cannot precede original issue. No migration or journals.
Four regressions reproduced the prior stale/duplicate/date defects. Focused Java 25
verify/Javadoc PASS (Inventory 35, Catalog 13, Foundation 4); final MISSING/found
recovery regression separately PASS. Immutable full-reactor verification follows
this checkpoint. External acceptance/consumer coordination remains pending.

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

## Fulfillment retry field boundaries — continuation from 4458674

Committed proposal fulfillment-retry-field-proposal.md remains PROPOSED pending
owner acceptance. Unchanged FulfillmentService signatures; exact request retries
must preserve text-field boundaries. Implementation retains old hashes, compares
stored destination/evidence fields, and retains full accepted exception notes in
history. New regression tests reproduce both old hash-boundary failures, then
verify unchanged physical effects, exact retries and max-length resolution.
No migration/root registration/module edge/UI contract change needed. Review this
owned correction after 4458674; no automatic push or merge. Full-scope blockers
remain: dated partial reservation consumption/ownership, immutable receipt-time
monetary matching snapshots with coordinated migration upgrade, Workflow/Finance
atomic posting and Integration numerical E2E, and business coverage targets.

Java 25 focused verify/Javadoc PASS 2026-12-12 15:36:26 Europe/Athens:
107 tests, zero failures/errors/skips, Fulfillment 9. Coverage line/branch
83.87%/63.03%, below targets. See status for exact command/log. Full reactor
proof will follow on an immutable archive; no journal E2E claim.

INV-SERIAL-03 test-only checkpoint follows the Fulfillment correction 1a65c58:
competing distinct serial receipt postings are synchronized across two bins;
verify one winner, exact cost/stock, no losing FIFO/event effects, retry and
cancellation recovery. Java 25 Inventory focused verify PASS: 55 tests total,
Inventory 38, zero failures/errors/skips. No production API or migration change.

User redirected to spec 25: see docs/agents/demo-data/handoff.md for implemented
module fb0cfaa, separate registration 92f6095 and actual seeded database/runtime.
Logistics 1a65c58 full immutable verify PASS 335 tests; 4408a64 full immutable verify
was blocked by externally merged AccountingQaReversalInactiveAccountTest. No
Logistics merge or push issued. Cross-owner orchestration remains pending.

## Receipt document-wide serial validation — base 4f726b4

Proposal receipt-serial-lines-proposal.md published before implementation; unchanged
InventoryService signatures. INV-SERIAL-04 binds serial uniqueness to entity/SKU
across every receipt line. New draft creation validates before persistence; posting
rechecks persisted drafts before physical effects. Different SKUs retain independent
serial identity. No historical movement correction, migration, dependency, journal
or root wiring required. Only owned Inventory API/service/template/tests/README
and Logistics notes change. Integration demo-data files are not edited.

Initial regression command ran existing concurrent serial receipt test plus two
new failures: 3 tests, 2 expected-exception failures, zero errors/skips. Both new
requests were accepted by baseline implementation. First compile attempt used an
incorrect audit API name in the new test; corrected to PlatformService.audit before
this reproduction. Log /tmp/logistics-serial-lines-sandbox-before.log. Correction
and positive identity/real-form coverage are undergoing focused verification.

Focused Java 25 Inventory verify/Javadoc PASS 2026-12-12 18:31:41 Europe/Athens:
59/0/0/0 across prerequisites; Inventory 42 (35 service, 6 MVC, 1 separate QA).
Log /tmp/logistics-serial-lines-verify.log. New proposal remains PROPOSED for
external acceptance. No gate/threshold/schema/wiring change; whole scope PARTIAL.

## Procurement sourcing note boundary checkpoint

PROC-SOURCE-02 proposal sourcing-note-boundary-proposal.md precedes correction to
unchanged closeRequestForQuote/selectBid signatures. Valid 240-character closure/
award notes no longer overflow bid history through extra prefixes; accepted text
is retained verbatim, decision values/statuses remain unchanged. Baseline two
regressions errored exactly on history-note length; corrected focused build is
running. No migration, financial coupling, module edge or root registration.

Owner feedback for Integration/Core/Finance: shipment-workflow-review.md reviews the
existing proposed Workflow contract against actual Logistics code. It distinguishes
rollback of new confirmation from accounting recovery of previously committed
physical confirmation, and preserves the reservation-date limitation. No workflow
implementation, new UI route or cross-owner API acceptance is claimed. Integration
owns final orchestration and real public-API journal E2E verification.

PROC-SOURCE-02 focused verify/Javadoc PASS 2026-12-12 18:38:07 Europe/Athens,
log /tmp/logistics-sourcing-notes-verify.log. Reproduced baseline 2/0/2/0; correction
covers valid 240 and rejected 241 notes, RFQ/bid/decision/PO snapshots and no stock
writes. Existing Javadoc warnings remain. Whole-scope coverage/posting gates remain.

## Fulfillment inspection note boundary

FF-RETURN-03 proposal return-inspection-note-proposal.md precedes correction to
unchanged inspectReturnLine signature. Accepted 240-character notes are retained
on the line and in history without overflowing a prefix. Classification/line ID
remain in the return snapshot and line-specific audit. Baseline regression errored
on history detail length; corrected focused build is running. Covers two partial
quarantine receipts, 241 rejection, immutable classification, pre/post-disposition
retries, restock/scrap exact effects and real rendered notes. No journal, new
route, migration, dependency or root change.

FF-RETURN-03 focused verify/Javadoc PASS 2026-12-12 18:42:15 Europe/Athens,
log /tmp/logistics-inspection-notes-verify.log. Valid 240-char observations retained;
241 rejects; .25 restock restores 5.00 and .25 damaged restores 0.00; repeated
inspection/disposition adds nothing. No new journal path or schema. Proposal stays
PROPOSED for external acceptance; full assigned scope remains PARTIAL.

## Final verified review order for this continuation

1. f6b4b27 — Inventory receipt serial uniqueness across lines; API/service,
   existing-draft guard, operator guidance and 4 new service/MVC regressions.
2. 11b17cc — Procurement RFQ closure/award note boundaries; unchanged signatures,
   immutable monetary evidence, max/max+one and PO snapshot tests. Includes the
   owner feedback in shipment-workflow-review.md.
3. 2416b33 — Fulfillment return inspection note boundary; partial restock/damage,
   quarantine, exact value/quantity, immutable retries and actual rendered notes.

Immutable f6b4b27 full Java 25 clean verify PASS 2026-12-12 18:42:49 Europe/Athens:
354/0/0/0, DistributionIT 13. Log /tmp/logistics-pinned-f6b4b27-verify.log, archived
source /tmp/kitchensink-logistics-f6b4b27-gv8n09v8. Later Procurement focused
verify/Javadoc PASS 103/0/0/0; later Fulfillment focused verify/Javadoc PASS
114/0/0/0. Combined final clean verification belongs at owner-mediated Integration;
the earlier full pin is not evidence that these later source commits ran in it.
No public API signature, module edge, root wiring, applied migration or journal
path changed. No demo-data changes, branch sync, merge or push. Updated status
contains actual module/business coverage and continuation instructions. These
owned corrections are ready for review, not full scope acceptance or financial E2E.

## Posting eligibility continuation — base 1f73bc2

Proposal posting-eligibility-proposal.md precedes correction to unchanged Inventory
postReceipt/dispatchTransfer/receiveTransfer APIs. New effects recheck active storage;
new acquisition receipt also rechecks ACTIVE Catalog SKUs. Existing terminal retries
remain historical and bypass current eligibility. Transfer receipt may finish after
source/SKU retirement because it relocates previously dispatched stock.

Baseline three regressions failed expected-exception assertions (3/3/0/0), log
/tmp/logistics-eligibility-before.log. Correction tests multi-line no-effect rejection,
reactivation, discontinued cancellation, immutable retries, serial transit and cost,
warehouse/bin deactivation, synchronized receipt/deactivation and real form feedback.
No migration/dependency/wiring/journal change. First focused verification exposed
an existing generated movement-reference limit: a valid 18-character transfer ref
plus suffix was rejected by the 20-character movement validator despite VARCHAR(40).
Shortened only the eligibility race fixture to isolate that separate defect; its
explicit boundary proposal/regression is the next slice, not discarded evidence.

Eligibility final Java 25 focused verify/Javadoc PASS 2026-12-12 19:56:11 Europe/
Athens, log /tmp/logistics-eligibility-verify-complete.log. Includes independent
saved-draft revalidation, multi-line atomic rejection, active storage recovery,
retired-SKU transit completion, synchronized destination deactivation and real MVC
error/retry behavior. Race zero uses numeric comparison (SQL returns scale-zero
COALESCE), without imposing a new public decimal-scale contract. Existing Javadoc
warnings and overall coverage backlog remain. Generated movement-reference fix is
separately proposed next; do not broaden public 20-character business codes.

## Generated movement reference bounds — next slice

INV-REF-01 proposal generated-movement-reference-proposal.md precedes correction.
Four maximum-length operations failed baseline on movement-reference validation:
reservation consumption, transfer dispatch/receipt, dispatch reversal and count.
Retain public business-code bound 20, validate internal generated movement refs
against existing VARCHAR(40); no new schema, suffix scheme, source identity or
consumer API. Tests cover exact derived text, captured costs, serial history,
retry identity and rejected 21-character external input. Focused verify pending.

Generated-reference focused verify/Javadoc PASS 2026-12-12 19:59:38 Europe/Athens,
log /tmp/logistics-reference-verify.log. All current Inventory/MVC/concurrency tests
included, alongside four new max-reference regressions and external-bound rejection.
No migration, wiring or new journal path. Immutable combined full-reactor proof
will follow this commit; no acceptance claim until actual results are recorded.

## Final continuation review order and full proof

1. 1aa65aa — INV-ELIG-01/02/03: posting-time storage/Catalog checks, no-effect
   rejection, reactivation/retry, existing in-transit retirement handling, synchronized
   receipt/deactivation and actual receipt form feedback.
2. a8f96ac — INV-REF-01: generated movement references use existing 40-character
   bound; public business refs remain 20; maximum reservation/transfer/reversal/count
   keys work with exact serial/quantity/cost/retry evidence. No migration or re-keying.

Combined exact source a8f96ac7b3edc790e04eb30edf91f632195f5684 passed Java 25
`./mvnw clean verify` at 2026-12-12 20:15:18 Europe/Athens: 370/0/0/0,
Inventory 51, Procurement 17, Fulfillment 10, DistributionIT 13. Report XMLs all
identify JVM 25.0.4.1. Immutable source archive
/tmp/kitchensink-logistics-a8f96ac-191b37lw; log
/tmp/logistics-pinned-a8f96ac-verify.log. Earlier focused verify/Javadoc passes
64 and 68 tests, no failures/errors/skips; existing Javadoc warnings remain.

Module line/branch coverage: Inventory 88.47%/74.80%, Procurement 84.02%/61.26%,
Fulfillment 84.23%/64.36%; targets are not all met. These corrections are reviewable,
not full assigned-scope acceptance. No shared wiring, module edge, journal path,
schema, demo-data file, other-owner source, database reset, merge or push changed.
No old physical history was rewritten. New proposals remain pending external owner
acceptance despite actual implementation/verification. Continue with the remaining
negative-path matrix and cross-owner contracts listed in current status.

## Serialized quantity and public boundary continuation — base cdfbef6

Proposal serialized-quantity-validation-proposal.md precedes correction to existing
Inventory APIs. Fractional or oversized serialized base quantities now compare
exactly against serial count and return IllegalArgumentException rather than an
ArithmeticException/HTTP 500. Valid fractional package inputs remain valid when
base quantity is whole. Existing unit/cost precision and idempotency are unchanged.
Baseline targeted run: 2 tests, 1 unexpected-exception-type failure, zero errors/
skips; valid converted whole-unit control passed. Log
/tmp/logistics-serial-quantity-before.log. Correction covers all three former
intValueExact sites, including direct reservation allocation.

Public boundary matrices also cover receipt payload/100-line acceptance and zero
rejection residue; warehouse active/entity location links, scoped uniqueness and
activation no-ops; count/adjustment/reorder boundaries; closed lifecycle states;
eight read families' bounds/membership; cross-entity document identity and immutable
read snapshots. Actual receipt POST validation/recovery is tested. StockItemRequest
Javadoc now correctly says non-lot tracking rejects lot fields (existing behavior).

First corrected matrix run assumed surrounding whitespace support on reservation
status; adjusted the test to supported case-insensitive input without changing
unrelated filtering. Clean verify/Javadoc then passed at 21:39:45. Expanded final
focused verify/Javadoc passed 2026-12-12 21:43:45 Europe/Athens, log
/tmp/logistics-inventory-boundary-matrix-verify.log. Existing missing-tag warnings
remain; no coverage/doclint/test/module check disabled. Combined clean full proof
follows the owned commit; external API acceptance and journal E2E are not claimed.

## Final verified review checkpoint — bbb83d6

Review bbb83d6: three integer-narrowing comparisons replaced by exact serialized
base quantity/count comparisons; unchanged API signatures and physical effects for
valid requests. Includes public receipt/input/search/entity/state matrices and
actual form validation recovery. Tests assert stock, layers, cost, audit, immutable
snapshots and retry evidence; no private-helper or getter-only coverage inflation.

Exact bbb83d6e3e15ec2a164bcd146517d14520f30d06 Java 25 clean verify PASS at
2026-12-12 21:50:23 Europe/Athens: 386/0/0/0. Inventory 60, Procurement 18,
Fulfillment 10, DistributionIT 13; all report XMLs identify JVM 25.0.4.1. Archive
/tmp/kitchensink-logistics-bbb83d6-22i48mue; log
/tmp/logistics-pinned-bbb83d6-verify.log. Final focused verify/Javadoc PASS
77/0/0/0; earlier clean focused PASS 74/0/0/0. Existing missing-tag warnings remain.

Clean-pin Inventory module coverage 91.77%/85.30% line/branch; business service
95.41%/85.79%, meeting both floors. This does not certify full scope, Procurement/
Fulfillment coverage compliance or coupled financial E2E. No schema, wiring, other-
owner source, demo-data change, shared snapshot install, reset, merge or push.
New contract clarification stays PROPOSED pending explicit external owner acceptance.
Next: schema numeric-range review and remaining Procurement/Fulfillment public
boundary/coverage matrices; cross-owner blockers remain as listed in current status.

## Inventory numeric bound continuation — base f238226

Proposal inventory-numeric-range-proposal.md precedes correction to unchanged
Inventory APIs. Existing DECIMAL(19,6) quantity/base cost and DECIMAL(19,2) captured
value bounds now validate as business errors. Existing rounding, schema, source
identity, aggregate valuation and cumulative bin-capacity rollback remain.
Baseline three public-command regressions reproduced 3/3/0/0: leaked SQL overflow
instead of IllegalArgumentException. Log /tmp/logistics-inventory-range-before.log.

Correction tests exact max zero-cost quantities, conversion overflow, count/reorder/
reservation/issue, maximum value/full depletion, multi-line atomic posting failure,
cancel/correct/retry and real form feedback. No new journal path, root registration,
module edge, consumer signature, migration or other-owner source. Parcel numeric
bounds are separately proposed for the next Fulfillment slice, not implemented by
this Inventory checkpoint. Java 25 remains the explicit test runtime despite the
owner-expanded 25–27 baseline; shared version settings are not edited here.

Inventory range final clean verify/Javadoc PASS on Java 25 at 2026-12-12 23:47:44
Europe/Athens; log /tmp/logistics-inventory-range-clean-verify.log. All current
Inventory unit/database/concurrency/MVC tests included. No schema expansion or
rounding change; existing cumulative-capacity rollback behavior remains tested.
No whole-scope financial E2E or external proposal acceptance is implied.

## Parcel numeric bound slice

FF-RANGE-01 proposal parcel-numeric-range-proposal.md precedes correction to existing
createParcel. Weight caps at existing DECIMAL(12,3); dimensions at DECIMAL(12,2).
Four public-command cases reproduced independent SQL overflow failures (4/4/0/0),
log /tmp/logistics-parcel-range-before.log. New bounds reject as business errors,
exact maxima remain valid, no rounding/schema/consumer signature or stock/journal
change. Additional cases exercise positivity/precision, duplicate reference behavior,
unchanged shipment/audit/stock evidence and actual form correction/minimum rendering.
Focused verification is running. Boot 4.2.0/JaCoCo 0.8.16 are owner-baseline pins,
not changes made here; Java 25 is the actual test runtime.

Parcel focused verify/Javadoc PASS on Java 25 at 2026-12-12 23:53:12 Europe/Athens:
143/0/0/0 total; Fulfillment 15, Inventory 64. Log
/tmp/logistics-parcel-range-verify.log. This includes all four parameterized field
cases plus actual parcel POST/error/correction/rendering. Existing Javadoc warnings
remain; no disabled checks. No external acceptance or whole financial E2E claim.

## Combined numeric-bound handoff — 52c4434

Review order: 053806cf391ac1943bd7f5c4cf637ca4081d1b5c (Inventory), then
52c44340a5621ab53ca4995e2f303e117b31f650 (Fulfillment). Both owned slices are
READY_FOR_REVIEW; proposals remain PROPOSED until owner acceptance. No root wiring,
migration, public signature, DAG, rounding or journal changes. Existing cumulative
capacity overflow rollback behavior remains tested; only scalar/derived captured
value validation and parcel field bounds change.

Exact 52c4434 archive /tmp/kitchensink-logistics-52c4434-c_v5lwp9 Java 25
`./mvnw clean verify` PASS 2026-12-12 23:59:52 Europe/Athens: 406/0/0/0,
including Inventory 64, Procurement 18, Fulfillment 15 and DistributionIT 13.
Log /tmp/logistics-pinned-52c4434-verify.log; all XML reports JVM 25.0.4.1.
Focused Inventory clean verify/Javadoc 82/0/0/0; Fulfillment verify/Javadoc
143/0/0/0. Existing missing-tag warnings remain. See current status for exact
commands, baseline failures and module/business coverage numerators/denominators.

Inventory floors met; Procurement/Fulfillment branch floors still unmet. No full
receipt/COGS/return journal E2E or migration-upgrade proof claimed. Existing Core
reservation ownership/date/partial consumption and Finance historical receipt-value
snapshot contracts remain blockers for Integration's atomic orchestration. No
other-owner source or demo-data edits, persistent DB reset, snapshot install, merge
or push. Next ready work: Procurement/Fulfillment public boundary/state/read matrices.

## Procurement rounding discrepancy — owner decision requested

Read-only finding at 9d756c4: Procurement README operating policy describes a sum
of individually rounded requisition estimate lines, while global business rule
PC-005 and submitRequisition currently sum unrounded extensions and round only
the final functional amount. At two 1 EA lines priced EUR 0.0050, these produce
EUR 0.02 and EUR 0.01 respectively. Bids and POs currently sum rounded lines.
No calculation change is made without resolving the inconsistency. Core/Finance/
Integration owner review requested before changing PC-005 or historical approval
semantics. Supplier catalog collision work is independent of this decision.

## Supplier catalog collision review

PROC-CAT-01 local implementation ready for review after Java 25 focused verify/
Javadoc PASS 130/0/0/0 (Procurement 20) at 2026-12-13 00:05:22 Europe/Athens,
log /tmp/logistics-procurement-catalog-verify.log. External proposal remains
PROPOSED. New service/form tests cover duplicate update and insert, unchanged
snapshot/audit, independent supplier scope and correction under the same ID.
Baseline expected-red log /tmp/logistics-procurement-catalog-before.log (1/1/0/0).
No migration, wiring, pricing policy, stock or financial posting changes.

## Procurement public boundary matrix review

Six public database matrices (README has PC-001–015 traceability) pass Java 25
focused clean verify/Javadoc at 2026-12-13 00:13:59 Europe/Athens, 136/0/0/0,
Procurement 26. Log /tmp/logistics-procurement-boundaries-clean-verify.log.
Procurement module 88.81% line / 83.54% branch; service 97.25% / 87.86%, meeting
measured floors. No production calculation, schema, role policy, stock or financial
change. Explicitly revoke newly created entity's default viewer membership in the
test before checking denial. Financial orchestration and rounding owner decisions
remain pending; measured coverage does not certify scope acceptance.

## Dated Procurement FX review

PROC-FX-01 local correction ready for review after Java 25 focused clean verify/
Javadoc PASS 138/0/0/0 (Procurement 28), 2026-12-13 00:17:50 Europe/Athens,
log /tmp/logistics-procurement-fx-clean-verify.log. Proposal remains PROPOSED.
Historical eligible rates behind 101 newer observations now work for requisitions
and dated orders. Missing FX preserves drafts; explicit observations allow recovery;
approval snapshots retain EUR 90.00 / EUR 80.00 after later observations. No
schema/module edge/root wiring/calculation rounding or journal change. Pricing
page ceiling still applies: request a public targeted as-of observation contract
from its owner for histories beyond that ceiling; do not query private tables.
Rounding discrepancy remains a separate unresolved owner decision.

## Fulfillment return payload review

FF-RETURN-VALID-01 correction ready for review after Java 25 focused verify/Javadoc
PASS 145/0/0/0 (Fulfillment 17) at 2026-12-13 00:22:45 Europe/Athens, log
/tmp/logistics-fulfillment-null-return-verify.log. Proposal stays PROPOSED. Null
list/line now raises business error without quarantine/stock/audit residue;
corrected 0.25-unit receipt and exact retry preserve genealogy. Disposable test
DB now closes on context shutdown so committed fixtures cannot pollute later tests.
No physical policy, schema, module edge or journal changes. Existing financial
orchestration blockers remain.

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

## Final combined review pin — 347bfde

Base f2382269aadcb5656a9a85ef3f14d1228908b425; final tested source
347bfde769a0e015809d40cd817005127c21c3a7. Review in branch history order:
053806c, 52c4434, 9d756c4, 42ea2f1, 6e0786c, 1dae9e7, ee83b24, 4b340ef,
347bfde. Source corrections and the public database/service/form/permission/read
matrices are READY_FOR_REVIEW; external proposals stay PROPOSED until accepted.
The final status/contract evidence is documentation only after this source pin.

Java 25 `./mvnw clean verify` from immutable archive
/var/folders/lh/tf5dfyms2nzb48m0n_qm2lwm0000gn/T/kitchensink-logistics-347bfde-m62usda7
PASS at 2026-12-13 00:36:31 Europe/Athens: 426/0/0/0, including Inventory 64,
Procurement 28, Fulfillment 25, DistributionIT 13. All XMLs identify JVM 25.0.4.1.
Log /tmp/logistics-pinned-347bfde-verify.log. Packaged JPMS/actual HTTP/restart
persistence tests passed. Module/service coverage floors met for all three owned
modules; exact numerators/denominators are at the top of status.md. This local
feature pin does not replace owner validation after merging other agents' work.

No new migration/registration, module edge, journal, precision/rounding or other-owner
source change. No push, merge, DB reset or shared snapshot install. Financial E2E
remains pending Core reservation/date/ownership and Finance immutable receipt-value
contracts plus Integration's atomic workflow and migration upgrade policy. Review
source identity/cost contracts in contracts.md; do not infer historical receipt price
from amended PO lines. Preserve explicit physical/pending-accounting states.

Separate owner decisions: requisition estimate rounding discrepancy described above;
Pricing targeted as-of lookup beyond supported page limits. Current behavior is
preserved for the former; the latter now works throughout supported result pages.
No alternate production API, private Pricing access or made-up fallback rate added.

Final exact 347bfde combined owned-module verify/Javadoc PASS on Java 25 at
2026-12-13 00:38:23 Europe/Athens: 181/0/0/0. Command
`./mvnw -pl erp-inventory,erp-procurement,erp-fulfillment -am verify javadoc:javadoc`;
log /tmp/logistics-pinned-347bfde-owned-verify-javadoc.log. Existing missing-tag
warnings remain. Standalone Javadoc first failed to resolve an uninstalled reactor
artifact; the lifecycle invocation resolved it without installing artifacts or
skipping tests. Full clean reactor remains 426/0/0/0 at the same source pin.

## KS-06-002 / #88 operator route handoff

Review additive GET /inventory `skuText`/`skuPage` using Catalog's public bounds;
GET /inventory/reservations `text`/`status`/`page` using existing Inventory bounds;
and GET /inventory `returnMovementId`/`returnLineNumber` as a paired, same-entity
ISSUE/RESERVATION source validated by Inventory.movement. Return links use immutable
movement/line identity; existing POSTs recheck quantity, scope, role and retries.
No cross-module service contract, migration, registration, journal or lifecycle
change. Issue #88 and its linked PR carry live status, actual source SHA, diff counts and
final verification. Legacy checkpoints remain historical; #87's policy question is separate.

KS-06-002 final combined source 15b1572de42a28870c8ecfc0314f0eb06a0c1fbd passed
Java 25 clean verify at 2026-12-13 19:25:00 Europe/Athens: 454/0/0/0, including
13 packaged JPMS/HTTP/restart cases. Focused Inventory verify/Javadoc: 85/0/0/0.
Module line/branch 92.47%/86.63%; service 95.43%/86.62%. Exact logs and base are
in status.md and the issue; subsequent evidence edits are documentation only.
