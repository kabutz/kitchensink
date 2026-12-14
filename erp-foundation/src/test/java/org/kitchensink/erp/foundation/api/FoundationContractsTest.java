// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies exact arithmetic, explicit units and bounded immutable paging contracts.
 */
class FoundationContractsTest {
    private static final Currency EUR = Currency.getInstance("EUR");

    /** Verifies exact arithmetic, explicit rounding, and currency isolation. */
    @Test
    void moneyKeepsPrecisionUntilExplicitRoundingAndRejectsMixedCurrency() {
        Money amount = new Money(new BigDecimal("19.995"), EUR);

        assertEquals(new BigDecimal("39.990"), amount.add(amount).amount());
        assertEquals(new BigDecimal("0.000"), amount.subtract(amount).amount());
        assertEquals(new BigDecimal("39.990"), amount.multiply(new BigDecimal("2")).amount());
        assertEquals(new BigDecimal("20.00"), amount.rounded(2, RoundingMode.HALF_UP).amount());
        assertThrows(IllegalArgumentException.class,
                () -> amount.add(new Money(new BigDecimal("1.00"), Currency.getInstance("USD"))));
        assertThrows(IllegalArgumentException.class, () -> amount.rounded(-1, RoundingMode.HALF_UP));
    }

    /** Verifies unit normalization and same-unit arithmetic. */
    @Test
    void quantityUsesCanonicalUnitsAndRejectsCrossUnitArithmetic() {
        Quantity kilograms = new Quantity(new BigDecimal("1.250"), "kg");

        assertEquals("KG", kilograms.unitCode());
        assertEquals(new BigDecimal("2.500"), kilograms.add(kilograms).amount());
        assertEquals(new BigDecimal("0.000"), kilograms.subtract(kilograms).amount());
        assertEquals(new BigDecimal("2.500"), kilograms.multiply(new BigDecimal("2")).amount());
        assertThrows(IllegalArgumentException.class,
                () -> kilograms.add(new Quantity(new BigDecimal("1"), "g")));
        assertThrows(IllegalArgumentException.class, () -> new Quantity(BigDecimal.ONE, " "));
        assertThrows(IllegalArgumentException.class, () -> new Quantity(BigDecimal.ONE, "ß"));
    }

    /** Verifies bounded paging and defensive result snapshots. */
    @Test
    void pageContractsValidateBoundsAndCopyResults() {
        PageRequest request = new PageRequest(0, 2);
        var mutableItems = new java.util.ArrayList<>(List.of("a", "b"));
        Page<String> result = new Page<>(mutableItems, request, true);

        mutableItems.add("c");
        assertEquals(List.of("a", "b"), result.items());
        assertTrue(result.hasNext());
        assertThrows(UnsupportedOperationException.class, () -> result.items().add("c"));
        assertThrows(IllegalArgumentException.class, () -> new PageRequest(1001, 10));
        assertThrows(IllegalArgumentException.class, () -> new PageRequest(0, 101));
        assertFalse(new Page<>(List.of("only"), request, false).hasNext());
    }

    /** Verifies that entity identifiers cannot represent non-persisted keys. */
    @Test
    void entityIdsMustReferToPersistedPositiveKeys() {
        assertEquals(1L, new EntityId(1).value());
        assertThrows(IllegalArgumentException.class, () -> new EntityId(0));
    }
}
