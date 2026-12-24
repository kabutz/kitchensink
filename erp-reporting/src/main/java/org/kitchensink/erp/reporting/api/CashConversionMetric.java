// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * One DSO, DIO, or DPO calculation with its source balances, average, flow, and day result.
 * Available values are in the selected entity's functional currency.
 *
 * @param openingBalance ledger balance through the day before the report starts, when available
 * @param closingBalance ledger balance through the inclusive report end, when available
 * @param averageBalance arithmetic mean of opening and closing balances, when both are available
 * @param periodFlow selected gross document flow or COGS for the inclusive reporting interval
 * @param daysOutstanding result rounded to two decimals using HALF_UP, or null when unavailable
 * @param status measure availability
 * @param unavailableReason explanation when the measure cannot be calculated
 */
public record CashConversionMetric(BigDecimal openingBalance, BigDecimal closingBalance, BigDecimal averageBalance,
                                   BigDecimal periodFlow, BigDecimal daysOutstanding,
                                   CashConversionStatus status, String unavailableReason) {
    /** Validates that available metrics have complete inputs and unavailable metrics explain their state. */
    public CashConversionMetric {
        Objects.requireNonNull(status, "status");
        if (status == CashConversionStatus.AVAILABLE) {
            Objects.requireNonNull(openingBalance, "openingBalance");
            Objects.requireNonNull(closingBalance, "closingBalance");
            Objects.requireNonNull(averageBalance, "averageBalance");
            Objects.requireNonNull(periodFlow, "periodFlow");
            Objects.requireNonNull(daysOutstanding, "daysOutstanding");
            if (unavailableReason != null) {
                throw new IllegalArgumentException("An available metric cannot have an unavailable reason.");
            }
        } else if (daysOutstanding != null || unavailableReason == null || unavailableReason.isBlank()) {
            throw new IllegalArgumentException("An unavailable metric requires a reason and no day result.");
        }
    }
}