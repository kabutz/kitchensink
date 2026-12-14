// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * An exact decimal amount with an explicit ISO currency.
 *
 * <p>Construction and arithmetic never round implicitly. Call {@link #rounded(int, RoundingMode)}
 * at a documented business boundary when a currency-specific rounding decision is required.</p>
 *
 * @param amount exact decimal amount
 * @param currency ISO currency
 */
public record Money(BigDecimal amount, Currency currency) {
    /**
     * Creates an exact currency amount without applying rounding.
     *
     * @throws NullPointerException if amount or currency is null
     */
    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
    }

    /**
     * Adds an amount in the same currency.
     *
     * @param other amount to add
     * @return exact sum in this currency
     * @throws NullPointerException if other is null
     * @throws IllegalArgumentException if currencies differ
     */
    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    /**
     * Subtracts an amount in the same currency.
     *
     * @param other amount to subtract
     * @return exact difference in this currency
     * @throws NullPointerException if other is null
     * @throws IllegalArgumentException if currencies differ
     */
    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    /**
     * Multiplies by an exact decimal factor without rounding.
     *
     * @param factor multiplication factor
     * @return exact product in this currency
     * @throws NullPointerException if factor is null
     */
    public Money multiply(BigDecimal factor) {
        return new Money(amount.multiply(Objects.requireNonNull(factor, "factor")), currency);
    }

    /**
     * Rounds at an explicitly selected scale and rounding mode.
     *
     * @param scale number of digits after the decimal separator
     * @param roundingMode required rounding policy
     * @return rounded amount in this currency
     * @throws IllegalArgumentException if scale is negative
     * @throws NullPointerException if roundingMode is null
     */
    public Money rounded(int scale, RoundingMode roundingMode) {
        if (scale < 0) {
            throw new IllegalArgumentException("Scale must not be negative");
        }
        return new Money(amount.setScale(scale, Objects.requireNonNull(roundingMode, "roundingMode")), currency);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Money currencies must match");
        }
    }
}
