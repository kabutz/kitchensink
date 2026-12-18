// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.ProjectMarginRow;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Delegates authorized reports to their owning modules within one read snapshot. */
public class ReportingServiceImpl implements ReportingService {
    private static final String OVERDUE_LIMITATION_NOTE = "Amounts are producer-reported open balances with no "
            + "currency conversion. Legacy foreign-currency invoices may exist; AR and AP are shown separately "
            + "and are not netted.";
    private final PlatformService platform;
    private final AccountingService accounting;
    private final RiskService risk;
    private final ProjectsService projects;

    /** Creates the service from the public owning-module contracts.
     * @param platform entity authorization and metadata
     * @param accounting financial reports
     * @param risk inventory aging reports
     * @param projects project searches and cost summaries
     */
    public ReportingServiceImpl(PlatformService platform, AccountingService accounting,
                                RiskService risk, ProjectsService projects) {
        this.platform = platform;
        this.accounting = accounting;
        this.risk = risk;
        this.projects = projects;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public FinancialDashboard financialDashboard(Actor actor, long entityId,
                                                LocalDate startsOn, LocalDate endsOn,
                                                LocalDate asOf) {
        validateDates(startsOn, endsOn, asOf);
        var entity = platform.legalEntity(actor, entityId);
        var profitAndLoss = accounting.profitAndLoss(actor, entityId, startsOn, endsOn);
        var balanceSheet = accounting.balanceSheet(actor, entityId, asOf);
        return new FinancialDashboard(entity, startsOn, endsOn, asOf, profitAndLoss, balanceSheet);
    }

    private static final int PROJECT_MARGIN_PAGE_SIZE = 100;

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ProjectMarginReport projectMargin(Actor actor, long entityId, ProjectStatus status, int page) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view project cost and margin estimates.");
        }
        if (entityId < 1 || page < 0 || page > 1000) {
            throw new IllegalArgumentException("Choose a legal entity and a project page from 0 to 1000.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var projectPage = projects.searchProjects(actor, entityId, "", status,
                page, PROJECT_MARGIN_PAGE_SIZE);
        List<ProjectMarginRow> rows = new ArrayList<>();
        for (Project project : projectPage.entries()) {
            rows.add(new ProjectMarginRow(project, projects.costSummary(actor, entityId, project.id())));
        }
        return new ProjectMarginReport(entity, status, page, PROJECT_MARGIN_PAGE_SIZE,
                projectPage.hasNext() && page < 1000, rows);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public InventoryAgingReport inventoryAging(Actor actor, long entityId, LocalDate asOf,
                                               int daysSinceLastMovement) {
        validateInventoryAging(asOf, daysSinceLastMovement);
        var entity = platform.legalEntity(actor, entityId);
        var assessment = risk.obsoleteInventory(actor, entityId, asOf, daysSinceLastMovement);
        return new InventoryAgingReport(entity, assessment);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public OverdueBalancesReport overdueBalances(Actor actor, long entityId, LocalDate asOf) {
        if (asOf == null) {
            throw new IllegalArgumentException("Choose an inclusive aging as-of date.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var balances = risk.overdue(actor, entityId, asOf);
        if (balances == null) {
            throw new IllegalStateException("Risk returned no overdue balance rows.");
        }
        return new OverdueBalancesReport(entity, asOf, balances, OVERDUE_LIMITATION_NOTE);
    }


    private static void validateDates(LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        if (startsOn == null || endsOn == null || asOf == null
                || startsOn.isAfter(endsOn) || endsOn.isAfter(asOf)) {
            throw new IllegalArgumentException("Choose a valid inclusive reporting date range.");
        }
    }

    private static void validateInventoryAging(LocalDate asOf, int daysSinceLastMovement) {
        if (asOf == null || daysSinceLastMovement < 0) {
            throw new IllegalArgumentException("Choose an as-of date and a non-negative movement-age threshold.");
        }
    }
}