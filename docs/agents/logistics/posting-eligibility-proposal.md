<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Inventory posting eligibility

AI-generated educational example. Not production software.

PROPOSED correction to unchanged `org.kitchensink.erp.inventory.api.InventoryService`
`postReceipt(Actor,long,long) -> long`, `dispatchTransfer(Actor,long,long) -> long`
and `receiveTransfer(Actor,long,long) -> long`.

INV-ELIG-01: an unposted receipt must revalidate its active destination bin/warehouse
and ACTIVE Catalog SKUs before creating any movement, balance, layer or serial state.
Draft-time eligibility is not authorization for later posting after deactivation.
Rejected receipts stay DRAFT, with immutable entered snapshots; reactivate eligible
storage/SKUs to retry or cancel/recreate for a permanently discontinued SKU.

INV-ELIG-02: new transfer dispatch requires active source and destination storage;
new transfer receipt requires active destination storage. A receipt can finish
existing in-transit goods even when the source storage or SKU was subsequently
retired: this is relocation, not a fresh Catalog stock acquisition. Rejection
preserves DRAFT or DISPATCHED state and original quantities/cost/transit/serials.
Reactivation permits recovery; reversals keep their existing separate rules.

Historical POSTED/DISPATCHED/RECEIVED retries return original event IDs before
current eligibility checks, without physical/history/audit effects. Existing
entity lock serializes storage/lifecycle changes and physical commands; public
Catalog lifecycle changes use that same entity lock. No schema, migration, module
edge, journal, public signature or consumer implementation changes. Invalid new
effects throw IllegalArgumentException. Actor/entity checks still precede retries.

Test stale draft eligibility, no partial effects for multi-line receipts, source/
destination warehouse/bin changes, retired-SKU transfer receipt, recovery, immutable
terminal retries, concurrent destination deactivation/receipt and real form errors.
External acceptance remains pending; no earlier physical history is rewritten.
