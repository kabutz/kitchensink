// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;

/**
 * Non-posting management view of project budget use, accepted billables and estimated margin.
 * @param budgetAmount project budget ceiling
 * @param approvedCostAmount signed sum of approved cost snapshots
 * @param budgetVariance approved cost minus budget
 * @param remainingBudget budget minus approved cost
 * @param acceptedMilestoneAmount sum of accepted milestone amounts
 * @param estimatedMargin accepted milestone amount minus approved cost; not accounting profit
 * @param snapshotCount number of snapshot and correction rows included
 * @param currency entity functional currency
 */
public record ProjectCostSummary(BigDecimal budgetAmount, BigDecimal approvedCostAmount,
                                 BigDecimal budgetVariance, BigDecimal remainingBudget,
                                 BigDecimal acceptedMilestoneAmount, BigDecimal estimatedMargin,
                                 long snapshotCount, String currency) {
}