<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Dispatched transfer reversal proposal

AI-generated educational example. Not production software.

PROPOSED for owner review; no dependent production implementation is authorized
by this document. Inventory owns this additive operation and its physical effects.

`org.kitchensink.erp.inventory.api.InventoryService.reverseDispatchedTransfer(
Actor actor, long entityId, long transferId, LocalDate returnedOn, String reason)
-> long` returns an immutable InventoryMovement ID. Existing `movement` reads it.
The key is the owning entity and transfer ID; exact date/reason retries return the
original event. Changed payload under that key is rejected.

This operation confirms all dispatched goods have physically returned to their
original source bin. DISPATCHED -> CANCELLED with a TRANSFER_REVERSAL event,
sourceReference = transfer ID; original TRANSFER_OUT remains immutable. DRAFT
cancellation still has no movement. RECEIVED transfers cannot use this operation;
a separately authorized ordinary transfer is needed to move received goods back.
No partial reversal or amendment is implied. Operator action must say that stock
is physically back at source, and disclose pending accounting.

ADMIN and entity access are required. The source bin/warehouse must be active;
returnedOn must be on/after dispatch date and reason nonblank/max 240 characters.
Invalid state, missing/foreign transfer or changed retry payload raises
IllegalArgumentException; denied actor raises SecurityException. Missing persisted
allocation/event for an allegedly effected state is an invariant failure.

REQUIRED transaction and existing entity lock span event, exact allocation
quantities/costs, new source FIFO layers, serial state, transfer status, audit and
history. Restore captured allocation extended values, never recompute cents from
rounded unit cost. Transit disappears only in that transaction. Serial identities,
lot/expiry and original batch IDs are preserved. Reversal and destination receipt
race under the same entity lock; exactly one succeeds. No journal is written.
Workflow must couple any future reversal accounting using the returned stable event
ID and entity currency; this proposal does not claim that integration exists.

No new migration, cross-module dependency, registration or shared UI change is
required: CANCELLED is already a supported terminal transfer state. Test exact
quantity/value conservation including fractional-cent layers, lot/serial identity,
retries, invalid states/dates, active-storage validation, rollback on a conflicting
movement reference, actor/entity isolation and synchronized receipt/reversal race.

Owned implementation and verification: additive API, JDBC command, controller and
transfer form are implemented in this checkpoint. Full Java 25 reactor verification
passed (225 tests, including 24 Inventory and 12 packaged acceptance cases).
INV-TRANSFER-01 through 05 cover the proposed physical behavior. Owner acceptance
and dependent accounting integration remain pending; status stays PROPOSED.
