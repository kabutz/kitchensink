// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.projects.api.ProjectCostSummary;
import org.kitchensink.erp.projects.api.ProjectStatus;

/** One authorized Projects page with exact, page-scoped totals per project currency.
 * @param entity selected legal entity
 * @param statusFilter optional exact lifecycle filter
 * @param page zero-based page number
 * @param pageSize maximum rows requested from Projects
 * @param hasNext whether Projects reports another page
 * @param rows unchanged project and cost-summary pairs in owner order
 */
public record ProjectMarginReport(LegalEntity entity, ProjectStatus statusFilter, int page,
                                  int pageSize, boolean hasNext, List<ProjectMarginRow> rows) {
    /** Defensively copies the page and rejects results that violate selected-entity scope.
     * @throws NullPointerException if the entity or rows are missing
     * @throws IllegalArgumentException when the page is invalid, contains duplicate projects, or has foreign data
     */
    public ProjectMarginReport {
        Objects.requireNonNull(entity, "entity");
        rows = List.copyOf(rows);
        if (entity.id() < 1 || page < 0 || page > 1000 || pageSize < 1 || pageSize > 100
                || rows.size() > pageSize) {
            throw new IllegalArgumentException("Invalid project margin report page.");
        }
        Set<Long> projectIds = new HashSet<>();
        for (ProjectMarginRow row : rows) {
            if (row.project().entityId() != entity.id()
                    || !row.project().currency().equals(row.costSummary().currency())
                    || statusFilter != null && row.project().status() != statusFilter
                    || !projectIds.add(row.project().id())) {
                throw new IllegalArgumentException("Projects returned duplicate or out-of-scope margin data.");
            }
        }
    }

    /** Returns immutable totals over only the rows on this page, sorted by currency code.
     * @return one exact total per represented currency; currencies are never combined
     */
    public List<ProjectMarginCurrencyTotal> currencyTotals() {
        Map<String, CurrencyAccumulator> totalsByCurrency = new TreeMap<>();
        for (ProjectMarginRow row : rows) {
            String currency = row.costSummary().currency();
            totalsByCurrency.computeIfAbsent(currency, ignored -> new CurrencyAccumulator())
                    .add(row.costSummary());
        }
        return totalsByCurrency.entrySet().stream()
                .map(entry -> entry.getValue().toTotal(entry.getKey()))
                .toList();
    }

    /** Indicates whether a previous zero-based page exists.
     * @return {@code true} when the current page is not the first page
     */
    public boolean hasPrevious() {
        return page > 0;
    }

    private static final class CurrencyAccumulator {
        private BigDecimal budgetAmount = BigDecimal.ZERO;
        private BigDecimal approvedCostAmount = BigDecimal.ZERO;
        private BigDecimal budgetVariance = BigDecimal.ZERO;
        private BigDecimal remainingBudget = BigDecimal.ZERO;
        private BigDecimal acceptedMilestoneAmount = BigDecimal.ZERO;
        private BigDecimal estimatedMargin = BigDecimal.ZERO;

        private void add(ProjectCostSummary summary) {
            budgetAmount = budgetAmount.add(summary.budgetAmount());
            approvedCostAmount = approvedCostAmount.add(summary.approvedCostAmount());
            budgetVariance = budgetVariance.add(summary.budgetVariance());
            remainingBudget = remainingBudget.add(summary.remainingBudget());
            acceptedMilestoneAmount = acceptedMilestoneAmount.add(summary.acceptedMilestoneAmount());
            estimatedMargin = estimatedMargin.add(summary.estimatedMargin());
        }

        private ProjectMarginCurrencyTotal toTotal(String currency) {
            return new ProjectMarginCurrencyTotal(currency, budgetAmount, approvedCostAmount, budgetVariance,
                    remainingBudget, acceptedMilestoneAmount, estimatedMargin);
        }
    }
}