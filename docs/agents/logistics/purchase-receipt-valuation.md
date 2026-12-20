<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Purchase receipt valuation evidence for stock posting

AI-generated educational example. Not production software.

- **Work package:** KS-REC-245 / issue #896; review correction KS-REC-279 / issue #973.
- **Status:** PROPOSED only. Procurement receipt-time price/currency evidence, a
  matching API and Procurement-linked Workflow posting are unavailable. Inventory
  already exposes physical receipt draft/post APIs; the missing capability is the
  Procurement-linked Workflow bridge. This proposal adds no application code,
  approved Inventory cost, journal or accounting policy. Parent #209 remains blocked.
- **Original reviewed proposal:** blob `fbf8f96c242065ad44b492f57315e3bb7b256e5b`,
  integrated by PR #918 at source commit `afd7fbada2b3d99fa4991aef1501718a925805e9`.
- **Corrected historical baseline:** `origin/master`
  `93d7d3d4cafcf3fcb94ed60c3f4abacd49cd1df2` (the former `93d7d4d4...` was a typo).
- **Current correction evidence baseline:** `origin/master`
  `01de117b383d9842ba7bc21a71300a3904ce5e93`.

## Existing contracts and gaps

- **Procurement:** [`recordReceipt` / `receipt`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L127-L148)
  persist entity/source, date, PO line, quantity/unit, SKU, lot and an optional single
  supplier serial,
  but no receipt-time price, currency or Inventory movement link
  ([`PurchaseReceiptLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseReceiptLine.java#L7-L9)).
  The PO header currency and amendable line price are public
  ([`PurchaseOrder`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrder.java#L9-L12),
  [`PurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrderLine.java#L7-L11),
  [`amendPurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L121-L123)); receipt schema originates in immutable `V07001`, with return reversal added by `V07002`.
- **Catalog / Inventory:** Catalog owns unit factors/conversion
  ([`convertQuantity`](../../../erp-catalog/src/main/java/org/kitchensink/erp/catalog/api/CatalogService.java#L31-L45)).
  Inventory owns destination bin, tracking, physical receipt and base quantity. Its
  `unitCost` is required **per base unit**, not the PO source unit; `createReceipt`
  creates a draft and `postReceipt` creates physical stock/FIFO layers/movement without
  an Accounting journal ([`InventoryService`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java#L29-L56),
  [`StockItemRequest`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/StockItemRequest.java#L9-L24)).
  A receipt has one header-level bin and SERIAL tracking requires one identifier per
  base unit. Inventory receipt references accept 1–20 uppercase letters, digits,
  `_` or `-` ([`JdbcInventoryService`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L2405-L2410)).
- **Workflow / Finance:** Architecture permits Workflow to depend on Procurement,
  Inventory and Accounting, but the current Workflow POM/module descriptor and
  configuration have no Procurement edge/service. The app already reads both modules;
  that does not make Workflow able to read Procurement
  ([`specs/00-architecture.md`](../../../specs/00-architecture.md#L28-L53),
  [`workflow module-info`](../../../erp-workflow/src/main/java/module-info.java),
  [`WorkflowConfiguration`](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/config/WorkflowConfiguration.java)).
  Procurement-linked Workflow posting is absent; the existing Procurement and Inventory
  operations are separate physical/purchasing actions. Receipt source identity/date is
  not an accepted amount, FX or journal contract
  ([`financial-postings.md`](../../financial-postings.md#L6-L36)).

## Proposed minimal public evidence

Extend the existing, unimplemented
`ProcurementService.receiptMatchingSnapshot(Actor actor, long entityId, long receiptId)`
proposal in [`procurement-matching-snapshot-gap.md`](procurement-matching-snapshot-gap.md),
not a competing API or second DTO. Reconcile source price/currency with that proposal's
broader evidence fields; its FX and landed-cost fields also remain proposed and do not
authorize valuation. The candidate immutable Procurement-owned
`PurchaseReceiptMatchingSnapshot` contains entity/receipt/PO/supplier identity,
`sourceKey`, reference, `receivedOn`, PO currency and per-line PO-line identity, SKU,
source quantity/unit, receipt-time PO unit price, lot and supplier serial. It records
source purchasing evidence, **not an approved Inventory value**. Legacy receipts
without stored price are `UNAVAILABLE`; no later PO price, amendment, catalog price or
supplier-catalog price may be used to reconstruct one. New source price evidence also
remains non-postable until Finance approves its valuation boundary.

For source evidence, `sourceExtension = source quantity × PO unit price` remains in PO
currency and source units. For example, `2 PACK × EUR 12/PACK = EUR 24` for `12 EA`
when Catalog defines `6 EA/PACK`. This is not a functional-currency Inventory value.
`StockItemRequest.unitCost` is per base unit, has no currency field, and Inventory
values `baseQuantity × unitCost`; passing `EUR 12/PACK` as `EUR 12/EA` would post
`EUR 144`, which is incorrect and must be rejected by the regression. Do not substitute
`EUR 2/EA` as an approved cost merely because it is the same-currency arithmetic
quotient. Keep the valuation `UNAVAILABLE` and Workflow posting disabled until Finance
decides cost source, functional currency/FX source/date and rounding. Do not add a
currency conversion, rounding rule, landed-cost allocation or accounting result here.
`receivedOn` is a source event date, not an approved journal date.

Inventory's existing physical receipt calculation rounds `baseQuantity × unitCost`
HALF_UP to cents for the layer/movement line (for example, `3 EA × EUR 0.333333`
stores EUR 1.00). That is an existing Inventory boundary, not a decision about
converting PO currency or allocating receipt values; do not infer a Finance policy
from this calculation.

Procurement's source unit price/currency and Inventory's physical cost cannot be
silently equated. The Finance review's illustrative partial receipts (4 at EUR 10,
then 6 at EUR 12 after an amendment) total EUR 112 in receipt-time PO-price evidence;
the current Payables path clears `10 × EUR 12 = EUR 120` from the invoice line's PO
price ([`JdbcPayablesService`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/internal/JdbcPayablesService.java#L464-L493)).
This proposal does not reconcile that difference or claim that a receipt snapshot
changes Payables clearing.

## Partial receipt, amendment and replay

For one PO line of 10 EA at EUR 10/EA, receive 4 EA; amend only the remaining
six to EUR 12/EA and receive them. Persist separate immutable source snapshots
(4 at EUR 10, 6 at EUR 12); their source extensions are EUR 40 and EUR 72. Amendment
history has no effective date to reconstruct receipt price. The EUR 112 total is
purchasing evidence only, not an accepted functional Inventory cost or Payables
accrual/clearing amount.

Replay already compares original order/reference/date and normalized lines,
excluding price ([contract](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L127-L137),
[`verifyReceiptRetry`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/internal/JdbcProcurementService.java#L1308-L1324)). Current code loads the PO before the source-key check ([`recordReceipt`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/internal/JdbcProcurementService.java#L1040-L1054)). Any future priced receipt command must lock the entity, resolve the source key, compare the canonical request with the stored receipt, and return the stored price snapshot before consulting mutable PO price. Only a genuinely new key may read the current PO/Catalog and atomically capture source price/currency with the receipt/quantity. The source-key hash covers caller-controlled entity/PO identity, normalized reference/date, ordered line identity, quantity/unit, lot and serial; first creation captures the resulting PO price/currency in the same immutable snapshot and transaction. On exact replay, compare the saved request hash before consulting mutable PO prices, then return the stored price/currency unchanged. Any changed caller payload conflicts without duplicate effects. This preserves [`replay rules`](procurement-receipt-replay-proposal.md) without inventing a financial source key.

`sourceKey` is a Procurement command retry key, not financial identity. Use
`(entityId, receiptId, receiptLineNumber)` for receipt lines; candidate Accounting
source type/reference remains proposed ([`financial-postings.md`](../../financial-postings.md#L62-L83)).

## Posting, lifecycle, module edges and migrations

- **No executable posting command is proposed yet.** `recordReceipt` creates a
  `RECORDED` Procurement event only. A future Procurement-linked Workflow operation
  may coordinate public Procurement and Inventory contracts, but it must remain
  deferred until Finance approves the Inventory cost source, functional currency/FX
  source/date and rounding. No command signature, Inventory cost, or posting
  availability is authorized here. Workflow must not infer zero or use the PO price
  as `unitCost`. A separately accepted cost-free physical-draft workflow is an
  alternative only if its own semantics are approved; this proposal neither defines
  nor enables one.
- **Durable result/replay boundary:** if future Workflow posting is approved, persist
  a Workflow-owned result mapping for each `(entityId, procurementReceiptId,
  procurementReceiptLineNumber)` to the Inventory receipt ID, stable movement ID and
  movement-line number, together with the destination bin and canonical request hash.
  Check this mapping before `InventoryService.createReceipt`: an exact retry returns
  the saved links without creating another draft, and a changed payload/bin conflicts.
  Inventory's duplicate receipt reference is a conflict, not permission to adopt an
  arbitrary draft. `postReceipt`'s stable movement-ID retry is usable only after the
  original Inventory receipt ID is known. Capture returned Inventory line IDs from
  the posted movement; do not reconstruct them from memo text or mutable PO order.
- **Module ownership:** Procurement owns receipt-time source price/currency evidence;
  Inventory owns physical receipt, quantity, lots/serials and FIFO layers; Workflow
  owns any cross-module command and durable result/link; Accounting alone owns journals.
  The allowed DAG already permits Workflow → Procurement and Workflow → Inventory,
  but current `erp-workflow/pom.xml` and `module-info.java` omit Procurement. At
  implementation/registration, add the direct Maven dependency and JPMS `requires`,
  use only public Procurement/Inventory APIs, inject the new Workflow bean through
  `WorkflowConfiguration`, and add app-level registration assertions. Do not add a
  Procurement → Workflow edge or cross-module table writes. The app's existing
  dependencies on both modules do not confer Workflow module readability.
- **Registration evidence:** extend
  [`WorkflowServiceRegistrationTest`](../../../erp-app/src/test/java/org/kitchensink/erp/app/WorkflowServiceRegistrationTest.java)
  to assert the future Workflow service bean, `workflowModule.canRead(ProcurementService.class.getModule())`,
  and that Procurement cannot read Workflow. Assert discovery/application of the
  proposed Workflow link migration on fresh and upgraded databases, retained checksums,
  and equivalent schema. Registration in the canonical app does not make a proposal
  available before that implementation and verification land.
- **Physical boundary:** Inventory's existing `postReceipt` creates stock/balances,
  FIFO layers and a movement atomically, joins the caller transaction, and writes no
  Accounting journal. This proposed physical-only receipt does not invoke
  `PlatformService.requireOpenFiscalPeriodForPosting` and creates no journal; fiscal
  period, journal date, accrual, AP and tax policy remain Finance/Accounting decisions.
  Any future journal workflow is a separate accepted operation and must use the
  required period guard in its journal transaction.
- **Quantity/cost and reference limits:** `StockItemRequest.unitCost` is per base unit;
  Catalog converts quantity independently. One Inventory receipt has one header bin,
  so all lines for a Procurement receipt must use that bin; reject/defer multi-bin
  allocation rather than split or post multiple receipts implicitly. Procurement has
  one `supplierSerial` per line while Inventory SERIAL requires one serial per base
  unit. Until a serial-list contract is accepted, reject a SERIAL line before creating
  any Inventory draft unless the converted base quantity is exactly one and its one
  `supplierSerial` is present and valid; never omit or fabricate identifiers.
  Inventory's receipt reference accepts at most 20
  characters; a deterministic candidate is `PR` plus uppercase base-36 Procurement
  receipt ID (at most 15 characters for positive `BIGINT`). Do not truncate; retain
  the unique entity/reference constraint as a collision guard.
- **Migration ownership:** Procurement owns any additive source-price/currency
  snapshot migration; current head is `V07002`, so `V07003` is the next candidate,
  subject to reconciliation with the broader matching-snapshot proposal. Workflow owns
  any durable receipt-to-Inventory result/link migration. Current integrated Workflow
  head is already `V23007__subscription_billing_batch_jobs.sql`; do not reuse it. If a
  link table is retained, `V23008` is the next candidate, subject to Core coordinating
  global order and registration. The `V23007` value in the original #973 criteria
  predates that integrated migration. No Inventory migration is proposed. Never edit
  an applied versioned migration. Core must update the as-built graph/migration record
  in `docs/module-dependencies.md`, which currently reports Procurement only through
  `V07001` and does not record the current Workflow head.
- **Cancel / return:** Procurement cancellation affects only open PO quantity; it
  does not cancel a recorded receipt. Inventory may cancel only an unposted DRAFT;
  posted receipts are immutable and need a separately approved compensating event.
  `returnToSupplier` and its reversal are purchasing-only events, with no stock or
  journal effect. A future physical return
  must link its partial returned quantity to the original Procurement receipt line,
  posted Inventory movement/line and cost layer; missing or mismatched evidence fails
  closed. A supplier credit is a separate Payables event linked to its actual posted
  invoice line and amount, not inferred from a receipt, current PO price or return
  quantity. Never rewrite receipt snapshots or conflate physical returns and credits.
- **Legacy history:** old receipts have no price/currency snapshots. Report source
  valuation as `UNAVAILABLE` and fail closed; do not infer from current PO, amendment
  time, supplier catalog or guessed FX. Corrections require provenance and a separately
  reviewed event, not an automatic backfill.

## Decisions and future regression evidence

- **Finance decisions remain open:** accepted Inventory cost source; functional
  currency and FX source/rate/date; cost conversion and rounding; landed-cost basis;
  invoice variance, tax, accrual and journal date/accounts; Payables receipt matching;
  and physical-return valuation versus supplier-credit amount. This proposal selects
  none. The receipt-posting command remains unavailable until the cost boundary is
  accepted.
- **Future receipt/replay tests:** preserve separate immutable source evidence for 4
  at EUR 10 and 6 at EUR 12 after amendment, restart and exact first-key replay; exact
  replay returns stored price before mutable PO reads, while changed payload/key reuse
  rejects. For `2 PACK × 6 EA/PACK` at EUR 12/PACK, assert 12 base EA and EUR 24 source
  extension, reject EUR 144, and assert no Inventory posting while accepted functional
  cost is `UNAVAILABLE`.
- **Tracking/bin tests:** SERIAL quantity conversion must equal provided serial count;
  until Procurement accepts a serial-list contract, multi-unit SERIAL lines reject
  before any Inventory draft. Same-SKU serial duplication rejects. All receipt lines
  use one destination bin; changed-bin replay conflicts. Verify deterministic
  `PR` + base-36 reference fits the 20-character Inventory bound without truncation.
- **Atomicity/registration tests:** a later invalid Procurement line rolls back the
  Procurement receipt/snapshot and PO quantity. A failed future Workflow/Inventory
  attempt leaves the already-recorded Procurement receipt `RECORDED`, but no Inventory
  draft, movement, balance, FIFO layer, Workflow link or audit. Inject failure after a
  prior line/layer effect and after `postReceipt` before Workflow link persistence;
  assert the outer Inventory/Workflow transaction rolls all of those effects back.
  Concurrent same-source requests and exact retries after file-H2 restart produce one
  movement/link; changed payload/bin and foreign-entity retries reject without effects.
  Assert no Accounting journal is written and no fiscal-period guard is called by this
  physical-only path.
- **Return/credit tests:** partial return remains linked to its original receipt
  line, posted Inventory movement/line and cost layer, before and after invoice posting;
  a supplier credit remains separately linked to the actual invoice line/amount.
  Missing/mismatched movement or credit evidence fails closed; exact return retry and
  reversal do not duplicate physical effects or infer a credit. PO cancellation and
  returns never rewrite the source snapshot; legacy source valuation remains
  `UNAVAILABLE`.
- **Migration tests:** on fresh install and upgrade from the current integrated
  baseline, apply `V07003` and, if used, `V23008` with validation/checksums enabled;
  preserve every prior checksum and compare resulting schema. Keep the existing
  `WorkflowServiceRegistrationTest` `V25001` upgrade fixture, while verifying the
  current integrated Procurement `V07002` / Workflow `V23007` history and the
  appropriate `OUT_OF_ORDER` state for each late lower-range migration. For
  `V07003`, also upgrade a database made from the current integrated revision before
  that migration; for `V23008`, verify the current Workflow history before adding it.
  Do not treat component tests as proof of this missing cross-module path.

## Review-finding traceability — issue #973

- **Finance #7874341695:** corrected the historical `93d7d4d4` typo to
  `93d7d3d4`; defined PO source extension versus Inventory cost and the EUR 24/EUR 144
  PACK case; kept functional valuation unavailable pending Finance; added return-to-
  original-movement/layer and separate invoice-credit evidence plus before/after-
  invoice regressions. Existing component tests do not establish this integration.
- **Core #7874383999:** documented the required Workflow → Procurement Maven/JPMS
  edge, public-contract-only dependency, Workflow bean and app registration assertions;
  defined serial-per-base-unit and one-bin rejection boundaries; identified current
  migration heads and fresh/upgrade/checksum/ordering evidence. V23007 was already
  applied on the current baseline, so V23008 is the candidate instead. Core-owned
  `docs/module-dependencies.md` is explicitly identified for reconciliation at
  registration and is not changed by this Logistics proposal.
- **Integration #7881573069:** narrowed the unavailable capability to the
  Procurement-linked Workflow bridge; stated no journal or fiscal-period guard for
  physical-only posting; gated the Workflow command on Finance cost/FX/rounding;
  specified late-line and post-receipt/link rollback, restart/concurrency, changed-bin
  and foreign-entity retry evidence, plus a deterministic Inventory reference within
  its 20-character limit.

The focused component tests cited in the parent reviews remain component evidence,
not coverage of this missing receipt/Workflow integration. This documentation-only
correction did not rerun them and adds no application tests.

This remains a documentation-only proposal: no API, application code, test, SQL
migration, Inventory posting or accounting policy is added here. No application tests
were run for this documentation change. `specs/05-accounting.md`,
`specs/06-inventory.md`, `specs/07-procurement.md`, `specs/23-workflow.md`,
`docs/financial-postings.md` and the existing replay/matching proposals remain the
owning requirements and decisions.