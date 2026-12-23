// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Exact non-negative accepted source value for a good output line in the owning entity's functional currency.
 *
 * @param functionalCurrency ISO currency code of the owning legal entity
 * @param amount complete source value attributed to one good output line
 */
public record AcceptedOutputValue(String functionalCurrency, BigDecimal amount) {
    /** Validates one exact-cent accepted value. */
    public AcceptedOutputValue {
        Objects.requireNonNull(functionalCurrency, "functionalCurrency");
        Objects.requireNonNull(amount, "amount");
        if (!functionalCurrency.matches("[A-Z]{3}") || amount.signum() < 0 || amount.scale() > 2) {
            throw new IllegalArgumentException("Accepted output value is invalid");
        }
    }
}