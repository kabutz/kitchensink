// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Exact sum of current-page Projects estimates in one currency.
 * @param currency project functional currency; no conversion is performed
 * @param budgetAmount sum of project budget ceilings
 * @param approvedCostAmount sum of approved project cost snapshots
 * @param budgetVariance sum of approved cost minus budget
 * @param remainingBudget sum of budget minus approved cost
 * @param acceptedMilestoneAmount sum of accepted milestone amounts
 * @param estimatedMargin sum of accepted milestone amounts minus approved costs
 */
public record ProjectMarginCurrencyTotal(String currency, BigDecimal budgetAmount,
                                         BigDecimal approvedCostAmount, BigDecimal budgetVariance,
                                         BigDecimal remainingBudget, BigDecimal acceptedMilestoneAmount,
                                         BigDecimal estimatedMargin) {
    /** Validates the currency and exact amounts.
     * @throws NullPointerException when a currency or amount is missing
     * @throws IllegalArgumentException when the currency code is blank
     */
    public ProjectMarginCurrencyTotal {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(budgetAmount, "budgetAmount");
        Objects.requireNonNull(approvedCostAmount, "approvedCostAmount");
        Objects.requireNonNull(budgetVariance, "budgetVariance");
        Objects.requireNonNull(remainingBudget, "remainingBudget");
        Objects.requireNonNull(acceptedMilestoneAmount, "acceptedMilestoneAmount");
        Objects.requireNonNull(estimatedMargin, "estimatedMargin");
        if (currency.isBlank()) {
            throw new IllegalArgumentException("Project currency is required.");
        }
    }
}