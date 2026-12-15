<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment physical stock-effect reads

AI-generated educational example. Not production software.

PROPOSED until owner review/merge. Logistics owns both the Inventory provider and
Fulfillment consumer; these reads use InventoryService.movement from the merged
inventory contract, never Inventory tables or an alternate stock implementation.

New `org.kitchensink.erp.fulfillment.api.FulfillmentService` queries:
- `List<FulfillmentStockEffect> shipmentStockEffects(Actor, long entityId, long shipmentId)`
- `List<FulfillmentStockEffect> returnStockEffects(Actor, long entityId, long returnId)`

`org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect` carries entityId,
shipmentId, nullable returnId, salesLineNumber, inventoryMovementId and
inventoryMovementLineNumber, sourceIssueMovementId/sourceIssueMovementLineNumber,
skuId/sku, base unitCode, original batchCode/nullable serialCode, binId, positive physical
quantity, signed stockQuantityChange, signed stockValueChange, explicit immutable
entity functional currency, movementDate and StockEffectType. Types are
SHIPMENT_ISSUE (negative quantity/value), RETURN_RESTOCK (positive quantity/value),
RETURN_SCRAP (physical returned quantity but zero on-hand/value change).

Stable posting-source identity is entity + inventoryMovementId + lineNumber;
sourceIssueMovementId is genealogy, NOT a second posting source. Original shipment
issues remain unchanged after returns; combine distinct issue and return effects
for reconciliation. Inventory movement/layer extended cost is authoritative; reads
perform no new unit-cost multiplication/rounding and never substitute carrier rates.
Platform documents entity functional currency as immutable. Reads validate entity
access and document existence; missing/foreign IDs fail, unauthorized entity fails,
and an existing document without physical effects returns an empty list. Missing or
inconsistent persisted movement evidence is an invariant failure, not a zero result.

No mutation, journal, financial eligibility or accounting-completion claim. Workflow
must coordinate the physical command, reads and Accounting journal in one REQUIRED
transaction with fiscal-period and posting-idempotency guards. Finance/Quality/
Service consumers remain owner-mediated. No migration, wiring or new module edge.

Disposition retries additionally compare posted action movement dates/destination
bin against the new request. Exact retries have no effect; changed date/bin fails.
A null date is a domain validation error even on retry. Completed disposition with
no physical action evidence is an invariant failure. Shipment confirmation should
read its returned Inventory event by exact ID rather than bounded text search.
Verify positive/negative/empty reads, original EUR 20 issue and EUR 5 partial restock,
scrap zero effects, original/source IDs, immutable retries, changed date/bin,
permissions, entity isolation, and no new quantity/cost/history effects from reads.

The immutable shipment snapshot supplies salesOrderId for salesLineNumber; the
shipmentId remains part of every stock effect, including partial returns. Bin is
source for issue and disposition target for returns (scrap adds no on-hand stock).
Detail pages render the same API results with escaped Thymeleaf text. New source
reads and existing Inventory movements are physical-only, not a financial posting
eligibility or completed orchestration claim.

Date limitation: shipment issue dates currently follow Inventory.fulfillReservation's
reservation-date policy; these reads preserve that date and do not invent a newer
confirmation date. Returns preserve the operator-supplied disposition date. Workflow
must agree the dated consumption/posting contract and fiscal-period guard before
using any of these physical sources for journals. No historical event is rewritten.
