// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.util.Objects;

/** One aggregate-only page row for a channel, customer, or product in one currency.
 * @param dimension grouping basis
 * @param dimensionId stable channel name or entity-scoped customer/SKU identifier
 * @param reference captured Sales channel/customer reference or SKU code
 * @param name captured customer name or product description; channel rows use the channel name
 * @param currency order currency; amounts are never converted or combined across currencies
 * @param metrics group totals computed over the complete cohort, not just the displayed page
 * @param dimensionSharePercent submitted order net divided by the full-period amount in this currency
 */
public record SalesOrderIntakeGroup(SalesOrderIntakeDimension dimension, String dimensionId, String reference,
        String name, String currency, SalesOrderIntakeMetrics metrics, SalesReportRatio dimensionSharePercent) {
    /** Validates group identity and its snapshot values.
     * @throws NullPointerException if required identity or metrics are missing
     * @throws IllegalArgumentException if an identity or currency is invalid
     */
    public SalesOrderIntakeGroup {
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(dimensionId, "dimensionId");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(metrics, "metrics");
        Objects.requireNonNull(dimensionSharePercent, "dimensionSharePercent");
        if (dimensionId.isBlank() || reference.isBlank() || name.isBlank() || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Sales order-intake group identity is invalid.");
        }
    }

    /** Preserves the original constructor with a not-applicable share when no cohort denominator is supplied.
     * @param dimension grouping basis
     * @param dimensionId stable channel name or entity-scoped customer/SKU identifier
     * @param reference captured Sales channel/customer reference or SKU code
     * @param name captured customer name or product description; channel rows use the channel name
     * @param currency order currency
     * @param metrics group totals
     */
    public SalesOrderIntakeGroup(SalesOrderIntakeDimension dimension, String dimensionId, String reference,
            String name, String currency, SalesOrderIntakeMetrics metrics) {
        this(dimension, dimensionId, reference, name, currency, metrics, SalesReportRatio.notApplicable());
    }
}