# Inventory

AI-generated educational example. Not production software.

`erp-inventory` owns entity-scoped warehouses, bins, balances, FIFO layers,
receipts, reservations, transfers, counts, returns, adjustments, reorder points
and immutable movement history. Its direct first-party dependencies are
foundation, platform and Catalog. It does not depend on Accounting or write any
other module's tables.

## Operating policy

All stored quantities use the SKU base unit at six decimal places. A submitted
quantity is converted through Catalog's public unit contract and rounded once
to six places using `HALF_UP`. Unit cost is per base unit; a layer's value is
rounded to cents using `HALF_UP`. For example, receiving 2 PACK at 6 base units
per PACK and EUR 2.00 per base unit creates 12 units and EUR 24.00 of stock.

Issues consume eligible FIFO layers in received order; partial consumption
apportions the layer's remaining value and retains the exact remainder for
later picks. A quantity of 10 at EUR 4.00 followed by a receipt of 5 at EUR
6.00, then an issue of 12, costs EUR 52.00 and leaves 3 units valued at EUR
18.00. Available quantity is `on_hand - reserved`; in-transit quantity is
reported separately and is not available at the destination before receipt.

Lot allocation uses FEFO by expiry and then FIFO, and rejects expired stock at
the requested movement date. Serial receipt creates one unit and one batch
per serial; a serial already posted for that SKU cannot be received again.
Transfers move allocated FIFO costs into transit at dispatch and create
destination layers at receipt. Both steps are local transactions. A return
references an issued movement line and cannot exceed its remaining unreturned
quantity; a restockable return restores the captured issue cost. Counts
snapshot expected balances when opened and post only recorded variances.

Document transitions:

| Document | Allowed transitions | Effect |
| --- | --- | --- |
| Receipt | DRAFT → POSTED or CANCELLED | Posting adds stock, FIFO layers and a movement atomically. |
| Transfer | DRAFT → DISPATCHED → RECEIVED; DRAFT → CANCELLED | Dispatch consumes source stock and records transit; receipt is the compensating destination event. |
| Reservation | ACTIVE → RELEASED or FULFILLED | Release frees availability; fulfillment issues the reserved allocations. |
| Count | DRAFT → POSTED or CANCELLED | Posting applies recorded variances and records movement/history atomically. |
| Movement | Immutable after posting | Correct an issue with a bounded return or compensating adjustment/transfer; no posted movement is edited or deleted. |

Only administrators mutate inventory. Read access is checked through Platform
for every entity-scoped operation, and each mutation plus its Platform audit
event shares a local transaction. Entity-row locking serializes balance
mutations, including concurrent issue attempts. These local personas are a
teaching convenience, not production authentication.

The module migration is `V06001__inventory_stock_control.sql`. See
`docs/business-rules.md` for rule-to-test evidence,
`docs/data-dictionary.md` for schema ownership,
`docs/data-ownership.md` for transaction and integration boundaries, and
`docs/user-guide.md` for operator steps. Physical movements do not create
accounting entries. Receipt/accrual, shipment/COGS, procurement, sales and
other cross-module effects are deferred to Workflow in prompt 23.
