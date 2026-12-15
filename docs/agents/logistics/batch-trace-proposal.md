<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Exact batch movement trace

AI-generated educational example. Not production software.

PROPOSED for owner review/merge. New InventoryService query:
`org.kitchensink.erp.inventory.api.InventoryService.traceBatch(Actor actor,
long entityId, long skuId, String batchCode, int page, int size)
-> InventoryPage<InventoryTraceEntry>`.

Batch identity is entity/SKU/canonical batch code; a serial uses its exact serial
code as batch code, lots use their stored uppercase code, and bulk uses @BULK.
Trim surrounding whitespace but preserve code case. Codes are 1–60 characters and
must exist in Inventory metadata, even if quantity is now zero or the SKU retired.
Never substitute fuzzy reference/description matches for this identity.

`org.kitchensink.erp.inventory.api.InventoryTraceEntry` carries entityId,
movementId, reference, sourceType, sourceReference, movementDate, description,
explicit immutable entity currency, immutable batch expiresOn, nullable restockable
(for RETURN only), nullable sourceIssueMovementId/sourceIssueMovementLineNumber
for RETURN genealogy, and the matching InventoryMovementLine snapshot. One entry is
one selected line, not a whole mixed-SKU document. Original event/line identity
is stable; quantities/costs are recorded line values, not a recalculated running
balance. Scrap return quantity does not imply an on-hand addition. Reservation-only
changes and zero-variance count headers are not physical movement lines.

Read access validates the entity. Missing/foreign SKU-batch identity and bad paging
raise IllegalArgumentException; denied entity raises SecurityException. A malformed
RETURN missing its disposition evidence fails as an invariant, not a guessed flag.
Paging is over matching lines ordered movement date descending, event ID descending,
line number ascending; page 0–1000, size 1–100, LIMIT size+1 determines hasNext.
Expired/depleted lots and issued/scrapped serials retain their physical trace.

GET /inventory/trace uses the query, with exact identity/paging preserved in links.
Lot/serial/movement pages link to it; no placeholder or outbound route is added.
Only physical history is shown, with actual expiry, return disposition and currency.
No quantity mutation, journal, migration, root registration or new module edge.
Verify receipt/issue/transfer reversal/return genealogy, same code on another SKU,
line-level paging, depletion, role/entity failures and actual rendered links/details.
