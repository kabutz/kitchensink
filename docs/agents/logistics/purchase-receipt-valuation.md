<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Purchase receipt valuation evidence for stock posting

AI-generated educational example. Not production software.

- **Work package:** KS-REC-245 / issue #896.
- **Status:** PROPOSED only; no API, migration, stock posting or accounting
  capability is available. The broader matching-snapshot proposal remains
  blocked on Finance and Core/Integration decisions.
- **Baseline:** `origin/master` `93d7d4d4cafcf3fcb94ed60c3f4abacd49cd1df2`.

## Existing contracts and gaps

- **Procurement:** [`recordReceipt` / `receipt`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L127-L148)
  persist entity/source, date, PO line, quantity/unit, SKU, lot and serial—but no
  price/currency ([`PurchaseReceiptLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseReceiptLine.java#L7-L9)).
  PO currency and amendable line price are public ([`PurchaseOrder`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrder.java#L9-L12),
  [`PurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrderLine.java#L7-L11),
  [`amendPurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L121-L123)); receipt schema is in [`V07001`](../../../erp-procurement/src/main/resources/META-INF/kitchensink/procurement/db/migration/V07001__procurement_sourcing_and_orders.sql#L193-L273).
- **Catalog / Inventory:** Catalog owns unit factors/conversion
  ([`convertQuantity`](../../../erp-catalog/src/main/java/org/kitchensink/erp/catalog/api/CatalogService.java#L31-L45)); Inventory owns bin, tracking, physical post and base quantity. Its one-bin receipt has no Procurement source/currency, and `unitCost` is per base unit ([`InventoryService`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java#L29-L56), [`StockItemRequest`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/StockItemRequest.java#L9-L24), [`InventoryReceiptLine`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryReceiptLine.java#L9-L12)).
- **Workflow / Finance:** Architecture assigns cross-module writes to Workflow and journals to Accounting ([`specs/00-architecture.md`](../../../specs/00-architecture.md#L22-L26)). No receipt-posting API exists; accepted source identity/date is not an amount, FX or journal contract ([`financial-postings.md`](../../financial-postings.md#L38-L52)).

## Proposed minimal public evidence

Extend the existing, unimplemented
`ProcurementService.receiptMatchingSnapshot(Actor actor, long entityId, long receiptId)`
proposal in [`procurement-matching-snapshot-gap.md`](procurement-matching-snapshot-gap.md),
not a competing API. Return immutable Procurement-owned
`PurchaseReceiptMatchingSnapshot`: header entity/receipt/PO/supplier IDs,
`sourceKey`, reference, `receivedOn`, PO currency; lines with receipt/PO-line
identity, SKU, source quantity/unit, receipt-time PO unit price, lot and serial;
and valuation availability. Legacy receipts without stored price are
`UNAVAILABLE`, never valued from today's PO price.

PO price/currency are purchasing evidence, not invoice/functional amounts or
approved Inventory cost; `receivedOn` is not an approved journal date. Do not
add line extensions, FX, landed-cost allocations or accounting results without
Finance's decision. Pass source quantity/unit and SKU to Inventory; Catalog
owns conversion and Inventory records base quantity/cost. Procurement captures
one supplier serial per line, but Inventory needs one per base unit for SERIAL;
require a line constraint or accepted serial-list contract, never omit/fabricate.

## Partial receipt, amendment and replay

For one PO line of 10 EA at EUR 10/EA, receive 4 EA; amend only the remaining
six to EUR 12/EA and receive them. Persist separate immutable snapshots (4 at
EUR 10, 6 at EUR 12); amendment history has no effective date to reconstruct
receipt price.

Replay already compares original order/reference/date and normalized lines,
excluding price ([contract](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L127-L137),
[`verifyReceiptRetry`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/internal/JdbcProcurementService.java#L1308-L1324)). Current code loads the PO before the source-key check ([`recordReceipt`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/internal/JdbcProcurementService.java#L1040-L1054)). For the priced contract, lock entity, find key, compare against stored receipt, and return its price before reading mutable PO price; only a new key reads current PO/Catalog and atomically captures price/currency with receipt/quantity. This preserves [`replay rules`](procurement-receipt-replay-proposal.md) while making amendment irrelevant to exact retries.

`sourceKey` is a Procurement command retry key, not financial identity. Use
`(entityId, receiptId, receiptLineNumber)` for receipt lines; candidate Accounting
source type/reference remains proposed ([`financial-postings.md`](../../financial-postings.md#L62-L83)).

## Posting, lifecycle and migrations

- **Procurement** owns receipt-time price/currency evidence. Add it only in a
  new migration in `V07001`–`V07999`; never change applied `V07001`. Reconcile
  fields with the broader blocked snapshot proposal, not duplicate it.
- **Workflow** owns orchestration and, if durable retry mapping is needed, a
  unique `(entityId, procurementReceiptId)` link to Inventory receipt/movement
  in its `V23001`–`V23999` block. Candidate command:
  `PurchaseReceiptPostingWorkflowService.postSupplierReceipt(Actor actor, long entityId, long receiptId, long destinationBinId) -> long inventoryMovementId`.
  It reads the public Procurement snapshot, creates/posts one Inventory
  receipt, and stores the link in one caller transaction. Same-source/same-bin
  retry returns the linked movement; a changed bin/source conflicts. Keep
  foreign-module tables unwritten; Core/Integration must approve migration order.
- **Inventory / tracking:** current receipt header has one bin, so one supplier
  receipt can map to one Inventory post only when all lines use that bin; do not
  split silently. Inventory owns duplicate serial checks (entity + SKU) and
  rejects a bad line before physical effects. Supplier serial is evidence, not
  proof of valid Inventory tracking data.
- **Cancel / return:** Procurement cancellation affects only open PO quantity;
  it does not cancel a recorded receipt. Inventory may cancel a DRAFT receipt,
  not a posted one. `returnToSupplier` is a separate purchasing event and
  currently changes no stock or journal. Any physical return/reversal needs a
  separate Workflow/Inventory event linked to the original line; it must not
  rewrite the receipt snapshot or infer a supplier credit.
- **History:** old receipts lack price/currency snapshots. Report valuation as
  unavailable and fail closed; do not infer from current PO, amendment time,
  supplier catalog or guessed FX. Corrections need provenance and a separate
  reviewed event, not an automatic backfill.

## Decisions and regression cases

- **Finance:** decide the cost source, FX source/date, functional currency,
  conversion/rounding, landed cost, invoice variance, tax, accrual date/accounts
  and return valuation. This proposal selects none of them.
- **Integration / Core:** accept the public snapshot and Workflow link/command,
  transaction/retry semantics, one-bin and serialized-line constraints, and
  migration ordering/upgrade behavior. No posting availability is implied.
- Verify two partial receipts at EUR 10 and EUR 12 retain their respective
  prices after amendment, restart and exact first-key replay.
- Verify identical retries create one receipt/post/link; changed payload or bin
  conflicts; concurrent retries and entity isolation have no duplicate effects.
- Verify conversion (2 PACK × 6 EA/PACK = 12 base EA) while preserving EUR 12
  per PACK source price; assert monetary unit cost only under Finance's rule.
- Fail a later Procurement line after snapshot capture: receipt, snapshot and PO
  quantity roll back. Fail Inventory on invalid bin/line/duplicate same-SKU
  serial: draft/post/link and stock/layers/movement roll back, but Procurement
  remains `RECORDED`; cover serial cardinality and entity+SKU uniqueness.
- Verify PO cancellation and vendor return do not rewrite the snapshot, and a
  legacy receipt reports unavailable valuation without current-price inference.

This documentation-only proposal changes no code, tests, SQL or accounting
policy; no application tests were run. `specs/07-procurement.md`,
`specs/06-inventory.md`, `specs/23-workflow.md` and the existing replay/matching
proposals remain the owning requirements and decisions.