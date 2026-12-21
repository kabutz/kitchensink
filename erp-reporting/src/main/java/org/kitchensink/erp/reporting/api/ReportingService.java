// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.projects.api.ProjectStatus;

/** Read-only financial, inventory, and project reports composed from public owner-module queries. */
public interface ReportingService {
    /**
     * Reads one entity's profit-and-loss and balance-sheet statements consistently.
     * The P&amp;L range is inclusive; the balance sheet is inclusive through {@code asOf}.
     * Its {@code CURRENT-RESULT} row is cumulative through {@code asOf}, not bounded
     * by the selected P&amp;L range.
     *
     * @param actor selected persona requesting the report
     * @param entityId accessible legal entity
     * @param startsOn inclusive P&amp;L start date
     * @param endsOn inclusive P&amp;L end date, not after {@code asOf}
     * @param asOf inclusive balance-sheet date
     * @return immutable entity and source statement values in functional currency
     * @throws IllegalArgumentException if a date is missing or the date range is invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    FinancialDashboard financialDashboard(Actor actor, long entityId,
                                          LocalDate startsOn, LocalDate endsOn,
                                          LocalDate asOf);

    /**
     * Reads one page of project management estimates from the Projects owner API.
     * Currency totals cover only the returned page and remain separated by project currency.
     *
     * @param actor administrator requesting employee-cost estimates
     * @param entityId selected legal entity
     * @param status optional exact project status filter
     * @param page zero-based page, at most 1000
     * @return the bounded project page and its per-currency estimates
     * @throws IllegalArgumentException for an invalid entity or page
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectMarginReport projectMargin(Actor actor, long entityId, ProjectStatus status, int page);

    /**
     * Reads inventory valuation and movement age from Risk for one accessible legal entity.
     * The selected age threshold is inclusive and measured from the last Inventory movement.
     *
     * @param actor selected persona requesting the report
     * @param entityId accessible legal entity
     * @param asOf inclusive assessment date
     * @param daysSinceLastMovement inclusive minimum movement age for obsolete classification
     * @return the authorized entity and exact public Risk assessment, in functional currency
     * @throws IllegalArgumentException if the date is missing or the threshold is negative
     * @throws SecurityException if the actor cannot access the entity
     */
    InventoryAgingReport inventoryAging(Actor actor, long entityId, LocalDate asOf,
                                        int daysSinceLastMovement);

    /**
     * Reads overdue receivables and payables from Risk for one accessible legal entity.
     * Source bucket values are retained without conversion or AR/AP netting.
     *
     * @param actor selected persona requesting the report
     * @param entityId accessible legal entity
     * @param asOf inclusive aging date
     * @return the exact Risk bucket rows, entity currency context, and separate ledger totals
     * @throws IllegalArgumentException if the as-of date is missing
     * @throws SecurityException if the actor cannot access the entity
     */
    OverdueBalancesReport overdueBalances(Actor actor, long entityId, LocalDate asOf);

    /**
     * Builds entity-wide utilization from Workforce's exact, current-state source totals.
     * This aggregate is administrator-only because totals may identify employees in small entities.
     *
     * @param actor administrator requesting the report
     * @param entityId accessible legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date
     * @return the full-period summary and Workforce's source generation instant
     * @throws IllegalArgumentException if dates or entity are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    WorkforceUtilizationReport workforceUtilization(Actor actor, long entityId,
                                                      LocalDate startsOn, LocalDate endsOn);

    /**
     * Builds a bounded administrator-only detail page independently of the full-period summary.
     *
     * @param actor administrator requesting employee details
     * @param entityId accessible legal entity
     * @param startsOn inclusive first local date
     * @param endsOn inclusive final local date
     * @param page zero-based page index, from 0 to 1000
     * @param size requested page size, from 1 to 100
     * @return the selected Workforce employee rows and source generation instant
     * @throws IllegalArgumentException if dates, entity, page, or size are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    WorkforceUtilizationDetailPage workforceUtilizationEmployeePage(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn, int page, int size);
}