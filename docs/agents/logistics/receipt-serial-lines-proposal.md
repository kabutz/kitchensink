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
