// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

/**
 * An exact decimal quantity in one canonical unit code.
 *
 * <p>This type does not convert between units or round values. Unit definitions and conversion
 * rules remain owned by Catalog.</p>
 *
 * @param amount exact quantity; signed amounts are permitted for movement deltas
 * @param unitCode unit identifier, normalized to uppercase ASCII
 */
public record Quantity(BigDecimal amount, String unitCode) {
    /**
     * Creates an exact quantity and normalizes its unit code.
     *
     * @throws NullPointerException if amount or unitCode is null
     * @throws IllegalArgumentException if the unit code is blank or malformed
     */
    public Quantity {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(unitCode, "unitCode");
        unitCode = unitCode.trim();
        if (!unitCode.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,19}")) {
            throw new IllegalArgumentException("Unit code must contain 1 to 20 ASCII letters, digits, dots, underscores or hyphens");
        }
        unitCode = unitCode.toUpperCase(Locale.ROOT);
    }

    /**
     * Adds a quantity expressed in the same unit.
     *
     * @param other quantity to add
     * @return exact sum in this unit
     * @throws NullPointerException if other is null
     * @throws IllegalArgumentException if unit codes differ
     */
    public Quantity add(Quantity other) {
        requireSameUnit(other);
        return new Quantity(amount.add(other.amount), unitCode);
    }

    /**
     * Subtracts a quantity expressed in the same unit.
     *
     * @param other quantity to subtract
     * @return exact difference in this unit
     * @throws NullPointerException if other is null
     * @throws IllegalArgumentException if unit codes differ
     */
    public Quantity subtract(Quantity other) {
        requireSameUnit(other);
        return new Quantity(amount.subtract(other.amount), unitCode);
    }

    /**
     * Multiplies by an exact decimal factor without rounding.
     *
     * @param factor multiplication factor
     * @return exact product in this unit
     * @throws NullPointerException if factor is null
     */
    public Quantity multiply(BigDecimal factor) {
        return new Quantity(amount.multiply(Objects.requireNonNull(factor, "factor")), unitCode);
    }

    private void requireSameUnit(Quantity other) {
        Objects.requireNonNull(other, "other");
        if (!unitCode.equals(other.unitCode)) {
            throw new IllegalArgumentException("Quantity units must match");
        }
    }
}
