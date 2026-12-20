<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Receipt serial identity across lines

AI-generated educational example. Not production software.

PROPOSED correction to unchanged `org.kitchensink.erp.inventory.api.InventoryService`
`createReceipt(Actor,long,String,long,LocalDate,String,List<StockItemRequest>) -> long`
and `postReceipt(Actor,long,long) -> long`.

INV-SERIAL-04: serial identity is entity + SKU + canonical serial code. A receipt
cannot contain that identity twice, even on different lines. New drafts reject
before persistence. Posting independently checks the entire persisted draft,
covering old drafts/imported data, before creating movement, FIFO, quantity or
serial-state effects. Different SKUs may use the same serial text; repeated SKU
lines with distinct serials remain valid, each with its captured cost. Serial
normalization and entity/actor requirements remain unchanged. Identical successful
post retries still return the original event before eligibility checks.

Use the existing entity lock and REQUIRED transaction; no schema, migration,
module edge, consumer signature, journal or shared UI change. New malformed
requests throw IllegalArgumentException. Legacy invalid drafts remain DRAFT,
with no new event/layer/state/audit; operators can cancel and recreate correctly.
No historical posted record is rewritten or retroactively removed.

Tests must reproduce the cross-line duplicate, cover mixed bulk/serial lines,
normalized codes, legacy malformed draft posting, rollback/no effects, cancellation
and recovery, valid repeated SKU lines with distinct serials, stable post retry
and different-SKU serial identity. This proposal is pending owner acceptance.

## Persisted serial canonicalization

Proposed Inventory-owner decision: choose (b), reject any noncanonical serial
saved in a draft. A saved serial must already equal the value accepted by the
existing receipt serial normalization and grammar (including removal of
surrounding whitespace). Posting must validate the entire persisted draft for
canonical values before duplicate and registered-serial checks; it must not
silently normalize or rewrite saved line values. For canonical values, duplicate
and existing-serial checks continue to use the entity + SKU + canonical serial
identity.

If any saved serial is noncanonical, reject posting and leave the receipt
unchanged in DRAFT so the operator can cancel and recreate it through the
supported receipt API. Rejection must produce no movement, FIFO layer, balance
change, serial-state change, document-history entry or audit effect. This
decision does not change successful post retries or authorize any new API,
migration or posting capability; the proposal remains PROPOSED.

Required persisted-draft regression cases for the implementing issue:

- Same-SKU values `SN-1` and ` SN-1 ` across saved lines are rejected, with the
  draft unchanged and no movement, FIFO layer, balance, serial-state or audit
  effect.
- An imported saved value ` SN-1 ` when canonical `SN-1` is already registered
  for that entity and SKU is rejected with the same unchanged-draft and no-effect
  assertions. A canonical saved value matching an existing serial remains an
  existing-serial conflict and must also be rejected without effects.
