<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Generated Inventory movement reference bounds

AI-generated educational example. Not production software.

PROPOSED correction to unchanged InventoryService reserve/fulfill, transfer dispatch/
receipt/reversal and cycle-count operations. INV-REF-01: an accepted 20-character
business reference must remain usable when Inventory derives RSV-<reference> or
<reference>-OUT/-IN/-REV/-VAR. Current createMovement reuses the 20-character business
code validator, leaving otherwise-valid documents/reservations unpostable.

Use a separate internal movement-reference bound of 40 characters, matching the
existing immutable inventory_movement.reference VARCHAR(40) and serial state
last_reference VARCHAR(40). Preserve normalization/character grammar. Public caller
business references and warehouse/bin codes remain limited to 20; this proposal
does not broaden any external input or change generated text/source identities.
No truncation, hashing, alternate key generation, backfill, schema/migration/module
edge or journal change. Existing movement reference collisions remain failures.

Verify exact 20-character reference reserve/fulfill/retry, dispatch/receive/reversal
and count variance events, including serial history, exact quantity/cost conservation,
no duplicate effects and a 21-character external input rejected before persistence.
No dependent production adapter is added; external owner acceptance remains pending.
