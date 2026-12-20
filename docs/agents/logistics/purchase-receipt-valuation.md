<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Purchase receipt valuation evidence for stock posting

AI-generated educational example. Not production software.

- **Work package:** KS-REC-245 / issue #896; review correction KS-REC-279 / issue #973.
- **Status:** Procurement-only receipt-time evidence and the matching read API are
  implemented in issue #1069's `V07003` candidate. This is source purchasing evidence,
  not Inventory cost or posting authorization. Workflow/Inventory posting, FX, tax,
  landed-cost and Accounting behavior remain out of scope; parent #209 remains blocked.
- **Original reviewed proposal:** blob `fbf8f96c242065ad44b492f57315e3bb7b256e5b`,
  integrated by PR #918 at source commit `afd7fbada2b3d99fa4991aef1501718a925805e9`.
- **Corrected historical baseline:** `origin/master`
  `93d7d3d4cafcf3fcb94ed60c3f4abacd49cd1df2` (the former `93d7d4d4...` was a typo).
- **Current correction evidence baseline:** `origin/master`
  `01de117b383d9842ba7bc21a71300a3904ce5e93`.

## Existing contracts and gaps

- **Procurement:** `recordReceipt` persists receipt-time PO unit price, source
  currency, rounded extension and valuation status in V07003; the administrator-only
  `receiptMatchingSnapshot` returns those immutable values and the receipt/PO/supplier
  identities. Legacy rows remain `UNAVAILABLE` with null amounts. The PO header
  currency and amendable line price are public
  ([`PurchaseOrder`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrder.java#L9-L12),
  [`PurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrderLine.java#L7-L11),
  [`amendPurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L121-L123)); receipt schema originates in immutable `V07001`, with return reversal in `V07002` and source-price evidence in `V07003`.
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

## Implemented Procurement matching evidence

`ProcurementService.receiptMatchingSnapshot(Actor actor, long entityId, long receiptId)`
returns the immutable Procurement-owned `PurchaseReceiptMatchingSnapshot`: entity,
receipt/PO/supplier identity, `sourceKey`, reference/date, source currency, and per-line
PO-line/SKU/quantity/unit, price, extension, status, lot and supplier-serial evidence.
This source purchasing evidence is **not an approved Inventory value**. Legacy receipts
without stored price are `UNAVAILABLE`; no later PO price, amendment, catalog price or
supplier-catalog price is used to reconstruct one.

For source evidence, `sourceExtension = receipt quantity × PO unit price`, rounded to
cents HALF_UP, remains in PO currency and source units. It is not converted through
Catalog and is not a functional-currency Inventory value. `StockItemRequest.unitCost`
is per base unit and has no currency field; a future Workflow bridge must not pass a PO
source-unit price as Inventory base-unit cost. Same-functional-currency source evidence
is `AVAILABLE`; foreign currency is `HELD` without FX conversion. Tax, FX and
landed-cost allocation remain outside this snapshot API.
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
history is not used to reconstruct receipt price. The EUR 112 total is purchasing
evidence only, not an accepted functional Inventory cost or Payables amount.

Receipt replay resolves `(entityId, sourceKey)` before loading the current PO or
Catalog. `recordReceipt` compares the original order/reference/date and normalized
line identity, quantity/unit, lot and serial payload; an exact retry returns the
stored receipt without reading amended prices or requiring an active SKU. A changed
payload fails before additional receipt lines, received quantities, history or audit
are written. Only a genuinely new key reads the current PO/Catalog and atomically
captures source price/currency/extension with the receipt. The source key remains a
Procurement retry identity, not a financial identity; the public matching snapshot
returns the immutable values by receipt ID.

`sourceKey` is a Procurement command retry key, not financial identity. Use
`(entityId, receiptId, receiptLineNumber)` for receipt lines; candidate Accounting
source type/reference remains proposed ([`financial-postings.md`](../../financial-postings.md#L62-L83)).

## Posting, lifecycle, module edges and migrations

- **No executable posting command is included.** `recordReceipt` creates a
  `RECORDED` Procurement event and matching snapshots expose its source evidence
  only. A future Procurement-linked Workflow operation may coordinate public
  Procurement and Inventory contracts, but it must not treat a PO source-unit price
  as Inventory base-unit cost or infer a zero value. No Inventory movement, FIFO
  layer, journal, AP amount, FX conversion, tax or landed-cost allocation is added by
  this issue.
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
- **Migration ownership:** Procurement owns and adds the source-price/currency
  snapshot migration `V07003`; V07001 and V07002 remain immutable. Issue #1069 makes
  no Workflow, Inventory, Accounting or Payables migration. Any future Workflow
  receipt-to-Inventory result/link needs a separate assignment and migration number
  coordinated against the verified current integrated head by Core/Integration.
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

- **Boundary decisions:** the receipt snapshot records PO source price/currency and
  per-line extension; it is `AVAILABLE` only for functional-currency receipts and
  `HELD` otherwise. FX, tax, landed cost, approved Inventory cost, invoice variance,
  accrual/journal, Payables matching and physical-return/credit coordination remain
  outside this issue. Receipt posting remains unavailable.
- **Receipt/replay tests:** `ProcurementServiceTest` covers separate immutable
  4-at-EUR-10 and 6-at-EUR-12 snapshots after amendment, exact and changed source-key
  retries, foreign-currency `HELD`, administrator/entity isolation and atomic rollback.
  `ProcurementReceiptSnapshotUpgradeTest` verifies V07002 file-database upgrade and
  restart with legacy price/currency/extension still null and `UNAVAILABLE`.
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
- **Migration tests:** issue #1069 verifies fresh application of `V07003` and a
  file-backed V07002 upgrade/restart with legacy receipt evidence still
  `UNAVAILABLE`. V07001 and V07002 checksums are unchanged. Any future Workflow
  result/link migration must use a version coordinated against the verified
  Workflow head (V23009 at the #1069 dispatch baseline), with separate fresh,
  upgrade, checksum and registration tests. Do not treat component tests as proof
  of that still-missing cross-module path.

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
not coverage of the missing receipt/Workflow integration. Those statements describe
the historical, documentation-only correction in issue #973.

## Current implementation status — issue #1069

The issue #1069 candidate adds the Procurement-owned `V07003` snapshot columns,
immutable `PurchaseReceiptMatchingSnapshot` API and regression coverage for amended
partial receipts, foreign-currency `HELD`, exact/changed retries, access isolation,
rollback and a V07002 file-database upgrade/restart. It does not add a Workflow
caller/verifier, Inventory receipt, journal, FX conversion, tax or landed-cost
allocation. `specs/05-accounting.md`, `specs/06-inventory.md`,
`specs/07-procurement.md`, `specs/23-workflow.md`, `docs/financial-postings.md` and
the matching/posting proposals remain the owning requirements for the deferred
cross-module work.