<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Serialized quantity validation

AI-generated educational example. Not production software.

PROPOSED correction to unchanged InventoryService createReceipt/issue/createTransfer
and adjust/reserve signatures. INV-VALID-01: quantities are converted to the SKU base unit
before comparing with supplied serial count. A fractional base quantity or any
quantity not equal to that count must raise IllegalArgumentException, not leak
ArithmeticException from intValueExact. Large positive quantities must reject
without integer overflow or persistence. A fractional input package quantity is
valid when conversion yields exactly one unit per supplied serial.

Use exact BigDecimal comparison to the integer list size; no rounding, narrowing,
quantity/cost policy, field bound, schema, module edge or journal changes. Existing
positive/negative adjustment and issue semantics remain. Commands keep the entity
lock/REQUIRED transaction and must reject before document/stock/layer/audit effects.
Verify 0.5 and 2147483648 base units across acquisition, issue, transfer and both
adjustment directions; accepted 0.5 PAIR = 1 EA retains quantity/cost and retry IDs.
External owner acceptance is pending; no dependent production adapter is added.
