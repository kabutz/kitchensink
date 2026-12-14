<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Inventory terminal retry proposal

AI-generated educational example. Not production software.

PROPOSED until owner acceptance and merge. Inventory owns this implementation;
no dependent production consumer is changed by this proposal.

Existing `org.kitchensink.erp.inventory.api.InventoryService` signatures remain:

- `long fulfillReservation(Actor, long entityId, long reservationId)`:
  a FULFILLED retry returns the original RESERVATION movement ID. RELEASED remains
  forbidden. No additional quantity, FIFO, serial, history or audit effect occurs.
- `void releaseReservation(Actor, long entityId, long reservationId, String reason)`:
  a RELEASED retry with the same normalized reason succeeds without side effects.
  A changed reason is rejected; FULFILLED remains forbidden. The immutable release
  history supplies the initial reason (no schema change).
- `long dispatchTransfer(Actor, long entityId, long transferId)`:
  DISPATCHED or RECEIVED retries return the original TRANSFER_OUT event. CANCELLED
  still rejects dispatch, including transfers returned to source.
- `long receiveTransfer(Actor, long entityId, long transferId)`:
  RECEIVED retries return the original TRANSFER_IN event. DRAFT/CANCELLED remain
  forbidden. This intentionally replaces the old repeated-receipt error with the
  original successful result; update the explicit old test expectation accordingly.

All retries still require ADMIN/entity access and run under the existing REQUIRED
transaction and entity lock. Missing historical movement or release history for an
allegedly completed effect is IllegalStateException, never invented success. Normal
missing/foreign references, incompatible states and changed reason raise
IllegalArgumentException; role/entity denial raises SecurityException. Currency,
units, physical-only posting and existing whole-reservation semantics are unchanged.
Reservation create retries after terminal states remain rejected by the current
reserve contract; this proposal does not add partial consume/release or new keys.

Verify simultaneous duplicate fulfillment and releases, fulfillment-versus-release
race, duplicate dispatch/receipt, state/actor/entity failures, exact quantity/cost,
serial and history counts. No migration, wiring, dependency or journal change.
