// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.util.Objects;

/** Full-period order-intake measures kept separate for one source currency.
 * @param currency ISO currency code captured by Sales
 * @param unclassifiedSubmittedOrderCount submitted orders whose source channel is unclassified
 * @param metrics complete order and adjustment totals, independent of the displayed group page
 */
public record SalesOrderIntakeCurrencyTotal(String currency, long unclassifiedSubmittedOrderCount,
                                             SalesOrderIntakeMetrics metrics) {
    /** Validates the currency and unclassified count.
     * @throws NullPointerException if currency or metrics are missing
     * @throws IllegalArgumentException if the currency or count is invalid
     */
    public SalesOrderIntakeCurrencyTotal {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(metrics, "metrics");
        if (!currency.matches("[A-Z]{3}") || unclassifiedSubmittedOrderCount < 0
                || unclassifiedSubmittedOrderCount > metrics.submittedOrderCount()) {
            throw new IllegalArgumentException("Sales order-intake currency total is invalid.");
        }
    }
}