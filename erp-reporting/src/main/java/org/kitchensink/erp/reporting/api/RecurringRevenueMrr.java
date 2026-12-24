// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Contracted point-in-time monthly and annual run-rate in the entity's functional currency. */
public record RecurringRevenueMrr(String currency, long activeContractCount, BigDecimal monthlyRecurringRevenue,
        BigDecimal annualRecurringRevenue, BigDecimal averagePerActiveContract, AverageStatus averageStatus) {
    /** State of the active-contract average when its denominator is empty. */
    public enum AverageStatus { CALCULATED, NOT_APPLICABLE }

    /** Validates the complete aggregate and its denominator state. */
    public RecurringRevenueMrr {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(monthlyRecurringRevenue, "monthlyRecurringRevenue");
        Objects.requireNonNull(annualRecurringRevenue, "annualRecurringRevenue");
        Objects.requireNonNull(averageStatus, "averageStatus");
        if (activeContractCount < 0 || averageStatus == AverageStatus.CALCULATED
                && (activeContractCount == 0 || averagePerActiveContract == null)
                || averageStatus == AverageStatus.NOT_APPLICABLE
                        && (activeContractCount != 0 || averagePerActiveContract != null)) {
            throw new IllegalArgumentException("Recurring-revenue average state does not match its contract count.");
        }
    }
}