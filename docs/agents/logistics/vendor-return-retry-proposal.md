<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Vendor return retry proposal

AI-generated educational example. Not production software.

PROPOSED until owner acceptance and merge. Existing public signature:
`org.kitchensink.erp.procurement.api.ProcurementService.returnToSupplier(Actor actor,
long entityId, long receiptId, int lineNumber, String reference, BigDecimal quantity,
LocalDate returnedOn, String reason) -> long`.

Entity/reference is the durable retry key. An exact normalized retry returns the
existing supplier-return record ID before cumulative quantity validation; a changed
receipt/line/quantity/date/reason under that key raises IllegalArgumentException.
The original return record is immutable. New return dates cannot precede receipt.
This deliberately replaces unique-key/over-return errors for exact successful
retries, including a return of the entire received quantity.

The existing entity lock and REQUIRED transaction cover lookup, new return record,
PO returned-quantity reconciliation, audit and history. Repeated commands append
none of these. Reads of the receipt and PO still validate the owning entity and
ADMIN is required even on retries. No stock, credit note or journal is posted:
RECORDED remains a purchasing-only intermediate state pending Workflow.

No signature, migration, dependency or root-wiring change. Verify simultaneous
whole-receipt return retries, changed payload, date boundary, quantities/history,
permission/entity isolation, maximum reason and over-return rollback. AP/Workflow
must retain original return/receipt/order-line references rather than invent a
second physical reversal or accounting source.

The 240-character reason is stored verbatim in return history without an appended
integration suffix that would exceed the existing 240-character history column.
RECORDED status, module UI and audit still disclose pending stock/financial effects;
no historical note or schema is rewritten. Historical exact retries are checked
before new-return date/cumulative eligibility, so they cannot acquire a second effect.
