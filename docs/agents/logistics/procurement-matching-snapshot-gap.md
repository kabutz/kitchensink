<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Procurement receipt valuation snapshot — integration decision needed

AI-generated educational example. Not production software.

BLOCKED on Core/Integration migration ordering and Finance matching policy.
Current `ProcurementService.receipt(Actor,long,long)` returns durable receipt and
PO-line identities, quantity/unit, lot/serial and received date. It does not carry
receipt-time unit price, currency/approval FX or landed-cost snapshots.
`purchaseOrder(Actor,long,long)` returns the current PO line price: an amendment
on a partially received order changes that price. Consumers must not infer the
historical receipt valuation by joining a receipt to the current PO price.

Example: receive 4 of 10 EA on a EUR 40 PO (nominal receipt EUR 160), then amend
the remaining commitment to EUR 45. Current PO reads EUR 45; repricing the earlier
receipt as EUR 180 would create an unsupported EUR 20 difference. The amendment
history retains before/after prices, but a consumer must not guess receipt-time
valuation by reconstructing competing transaction timestamps.

PROPOSED persistence/API slice: append immutable receipt-time supplier/entity,
PO/order-line, currency, original unit price, per-line rounded supplier amount,
approval FX and explicit landed-cost estimate/basis snapshots at recording time.
Expose a public `ProcurementService.receiptMatchingSnapshot(Actor actor,
long entityId, long receiptId)` returning a new immutable Procurement-owned DTO;
proposed lines identify receipt/PO line, SKU, quantity/unit and source amounts.
Exact scalar field names/FX date and landed-cost allocation remain to be accepted
with Finance before dependent production code. Values are purchasing evidence,
not inventory physical cost or an AP/journal posting result.

New records can snapshot atomically under the existing entity transaction lock.
Legacy receipts must be explicitly unavailable for valuation until reviewed;
never backfill from today's amended PO and present it as historical fact. A new
migration in V07001–V07999 is needed. Core/Integration must decide discovery and
fresh + previous integration revision upgrade behavior for a lower-version
migration arriving after other modules' higher versions. No immutable migration
has been changed; no outOfOrder/repair/baseline/reset shortcut is authorized here.

Acceptance: receipt at EUR 40 remains EUR 160 after EUR 45 amendment, partial
receipts have independent immutable snapshots, retired SKU reads work, source-key
retries add nothing, failed receipt rolls snapshot and quantities back, two entities
cannot share evidence, and Finance/Workflow alone own matching/posting and reversal.
