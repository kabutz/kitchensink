<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Procurement historical receipt replay

AI-generated educational example. Not production software.

PROPOSED for owner acceptance. Existing public signature remains
`org.kitchensink.erp.procurement.api.ProcurementService.recordReceipt(Actor,
long entityId, long purchaseOrderId, String sourceKey, String reference,
LocalDate receivedOn, List<PurchaseReceiptLineRequest>) -> long`.

PROC-IDEM-03: after authorization and the owning entity transaction lock, a known
entity/sourceKey compares normalized order/reference/date and ordered line payload
against original recorded snapshots. Exact replay returns original receipt ID even
if the SKU is now discontinued or the order closed. It does not re-run current
Catalog eligibility, change quantities, history, audit, stock or journals. New keys
still require current active Catalog SKU/unit eligibility and open acknowledged PO.
Changed line/unit/lot/serial/quantity/date/order/reference is rejected. Payload and
entity validation remain; no relaxed new-receipt eligibility is implied.

PROC-AMEND-02: the documented 240-character amendment reason must fit both the
immutable amendment snapshot and history without hidden prefix overflow. Store
that reason verbatim in history; line identity remains on the amendment snapshot.

No new migration, module dependency, root wiring or orchestration. Tests cover
historical retry after Catalog retirement/PO closure, payload mismatch, new-key
rejection, unchanged purchasing counts and absence of physical effects, plus
maximum amendment reason and retained prior price/quantity snapshots.
