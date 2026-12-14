<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Inventory scalar numeric ranges

AI-generated educational example. Not production software.

PROPOSED correction to unchanged InventoryService commands. INV-RANGE-01:
positive/nonnegative quantities and nonnegative base-unit costs must fit existing
DECIMAL(19,6): at most 9999999999999.999999, with existing six-place precision.
Validate input and converted base quantities before persistence. This covers
receipts/issues/reservations/transfers/adjustments, counted quantities and reorder
thresholds. Zero remains valid only where already allowed.

INV-RANGE-02: captured layer/movement values after the existing HALF_UP cent
rounding must fit DECIMAL(19,2), at most 99999999999999999.99. Out-of-range values
raise IllegalArgumentException rather than leaking SQL overflow. Failure after any
earlier line still rolls the entire physical transaction back. Aggregate valuation
is not restricted to one line's bound. No schema expansion, rounding change,
truncation, journal, module edge or public signature change. Existing cumulative
bin-capacity constraints and rollback remain; this does not rewrite stock history.

Test one-past scalar bounds, conversion overflow, maximum zero-cost quantity,
maximum representable line value, multi-line posting rollback, recovery/retry,
actual form error and unchanged stock/layers/events/audit. Individual scalar
acceptance does not waive representability of derived values on later commands.
External owner acceptance remains pending.
