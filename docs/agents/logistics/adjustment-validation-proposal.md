<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Adjustment retry and lot grammar correction

AI-generated educational example. Not production software.

PROPOSED for owner review; no dependent production consumer is changed.
Existing `org.kitchensink.erp.inventory.api.InventoryService.reserve` and negative
`adjust` must accept the same optional lot code as receipt/positive adjustment:
1–60 letters/digits/period/underscore/hyphen, normalized uppercase. Empty optional
selection is unchanged; lot-tracked adjustments still require their lot. The old
warehouse-code grammar (20 characters, no periods) was incorrectly reused.

`InventoryService.adjust` keeps its signature and entity/reference retry key.
Retries compare normalized base quantity, direction/bin/SKU, business date, reason,
lot/serial selections and (for additions) original unit cost and lot expiry. Serial
order and convertible input units may differ when the physical request is identical.
Negative input cost/expiry do not control FIFO selection and are not cost snapshots.
Changed effective payload raises IllegalArgumentException without another effect.
The original movement lines and immutable batch expiry supply the snapshots; no
migration or hash table is needed. Addition description stores the reason directly,
without a redundant prefix, so the public 240-character reason fits the existing
240-character column. Older descriptions and line memos remain immutable.

ADMIN/entity access, REQUIRED transaction/entity lock, exact quantities and physical
only/no-journal ownership are unchanged. Test valid 60-character dotted lots,
invalid boundaries, equivalent unit retry, reordered serials, changed cost/date/
reason/lot/serial/expiry and exact persisted movement counts/valuation.

Reservation tracking-field correction: lot selection is only valid for a LOT SKU.
Bulk/serial reservations reject it even if it happens to match a stored batch or
serial identifier. Rejected requests leave reservation/serial state unchanged.
