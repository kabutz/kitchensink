// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.ProjectMarginRow;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailRow;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationReport;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployee;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Delegates authorized reports to their owning modules within one read snapshot. */
public class ReportingServiceImpl implements ReportingService {
    private static final String OVERDUE_LIMITATION_NOTE = "Amounts are producer-reported open balances with no "
            + "currency conversion. Legacy foreign-currency invoices may exist; AR and AP are shown separately "
            + "and are not netted.";
    private static final String WORKFORCE_LIMITATION_NOTE = "Scheduled hours use local wall-clock time in the entity's "
            + "current time zone. Approved work is grouped by work date; this current-state period proxy is not "
            + "shift attendance or payroll, and later reversals or cancellations can change a rerun.";
    private static final int MAX_DETAIL_PAGE = 1000;
    private static final int MAX_DETAIL_SIZE = 100;
    private static final int DISPLAY_HOUR_SCALE = 4;
    private static final int DISPLAY_PERCENT_SCALE = 2;

    private record UtilizationValues(long availableSeconds, long overPlanSeconds, BigDecimal scheduledHours,
                                     BigDecimal approvedLeaveHours, BigDecimal availableHours,
                                     BigDecimal approvedWorkedHours, BigDecimal utilizationPercent,
                                     BigDecimal overPlanHours, WorkforceUtilizationStatus status) {}

    private final PlatformService platform;
    private final AccountingService accounting;
    private final RiskService risk;
    private final ProjectsService projects;
    private final WorkforceService workforce;

    /** Creates the service from the public owning-module contracts.
     * @param platform entity authorization and metadata
     * @param accounting financial reports
     * @param risk inventory aging reports
     * @param projects project searches and cost summaries
     * @param workforce workforce utilization source queries
     */
    public ReportingServiceImpl(PlatformService platform, AccountingService accounting,
                                RiskService risk, ProjectsService projects, WorkforceService workforce) {
        this.platform = platform;
        this.accounting = accounting;
        this.risk = risk;
        this.projects = projects;
        this.workforce = workforce;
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

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationReport workforceUtilization(Actor actor, long entityId,
                                                            LocalDate startsOn, LocalDate endsOn) {
        requireWorkforceAdministrator(actor);
        validateUtilizationDates(entityId, startsOn, endsOn);
        var entity = platform.legalEntity(actor, entityId);
        WorkforceUtilizationTotals source = workforce.workforceUtilizationTotals(actor, entityId, startsOn, endsOn);
        validateUtilizationTotals(source, entityId, startsOn, endsOn);
        UtilizationValues values = utilizationValues(source.scheduledSeconds(),
                source.approvedLeaveScheduledSeconds(), source.approvedWorkedSeconds());
        return new WorkforceUtilizationReport(entity, startsOn, endsOn, source.timeZone(), source.generatedAt(),
                source.scheduledSeconds(), source.approvedLeaveScheduledSeconds(), values.availableSeconds(),
                source.approvedWorkedSeconds(), values.overPlanSeconds(), values.scheduledHours(),
                values.approvedLeaveHours(), values.availableHours(), values.approvedWorkedHours(),
                values.utilizationPercent(), values.overPlanHours(), values.status(), WORKFORCE_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationDetailPage workforceUtilizationEmployeePage(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn, int page, int size) {
        requireWorkforceAdministrator(actor);
        validateUtilizationDates(entityId, startsOn, endsOn);
        if (page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose a utilization page from 0 to 1000 and a size from 1 to 100.");
        }
        platform.legalEntity(actor, entityId);
        WorkforceUtilizationEmployeePage source = workforce.workforceUtilizationEmployeePage(
                actor, entityId, startsOn, endsOn, page, size);
        validateUtilizationPage(source, entityId, startsOn, endsOn, page, size);
        List<WorkforceUtilizationDetailRow> rows = source.rows().stream()
                .map(ReportingServiceImpl::utilizationDetailRow).toList();
        return new WorkforceUtilizationDetailPage(entityId, startsOn, endsOn, source.timeZone(),
                source.generatedAt(), page, size, source.hasNext() && page < MAX_DETAIL_PAGE, rows);
    }

    private static WorkforceUtilizationDetailRow utilizationDetailRow(WorkforceUtilizationEmployee employee) {
        UtilizationValues values = utilizationValues(employee.scheduledSeconds(),
                employee.approvedLeaveScheduledSeconds(), employee.approvedWorkedSeconds());
        return new WorkforceUtilizationDetailRow(employee.employeeId(), employee.reference(), employee.displayName(),
                employee.scheduledSeconds(), employee.approvedLeaveScheduledSeconds(), values.availableSeconds(),
                employee.approvedWorkedSeconds(), values.overPlanSeconds(), values.scheduledHours(),
                values.approvedLeaveHours(), values.availableHours(), values.approvedWorkedHours(),
                values.utilizationPercent(), values.overPlanHours(), values.status());
    }

    private static UtilizationValues utilizationValues(long scheduledSeconds, long approvedLeaveSeconds,
                                                       long approvedWorkedSeconds) {
        if (scheduledSeconds < 0 || approvedLeaveSeconds < 0 || approvedLeaveSeconds > scheduledSeconds
                || approvedWorkedSeconds < 0) {
            throw new IllegalStateException("Workforce returned invalid utilization source totals.");
        }
        long availableSeconds = scheduledSeconds - approvedLeaveSeconds;
        long overPlanSeconds = Math.max(0, approvedWorkedSeconds - availableSeconds);
        WorkforceUtilizationStatus status = availableSeconds == 0
                ? WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY : WorkforceUtilizationStatus.CALCULATED;
        BigDecimal utilizationPercent = availableSeconds == 0 ? null
                : BigDecimal.valueOf(approvedWorkedSeconds).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(availableSeconds), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new UtilizationValues(availableSeconds, overPlanSeconds,
                displayHours(scheduledSeconds), displayHours(approvedLeaveSeconds), displayHours(availableSeconds),
                displayHours(approvedWorkedSeconds), utilizationPercent, displayHours(overPlanSeconds), status);
    }

    private static BigDecimal displayHours(long seconds) {
        return BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3_600), DISPLAY_HOUR_SCALE,
                RoundingMode.HALF_UP);
    }

    private void validateUtilizationTotals(WorkforceUtilizationTotals source, long entityId,
                                          LocalDate startsOn, LocalDate endsOn) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || source.timeZone() == null || source.generatedAt() == null) {
            throw new IllegalStateException("Workforce returned missing or out-of-scope utilization totals.");
        }
        utilizationValues(source.scheduledSeconds(), source.approvedLeaveScheduledSeconds(),
                source.approvedWorkedSeconds());
    }

    private void validateUtilizationPage(WorkforceUtilizationEmployeePage source, long entityId,
                                         LocalDate startsOn, LocalDate endsOn, int page, int size) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || source.timeZone() == null || source.generatedAt() == null
                || source.page() != page || source.size() != size || source.rows().size() > size) {
            throw new IllegalStateException("Workforce returned a missing or out-of-scope utilization page.");
        }
        source.rows().forEach(ReportingServiceImpl::utilizationDetailRow);
    }

    private static void validateUtilizationDates(long entityId, LocalDate startsOn, LocalDate endsOn) {
        if (entityId < 1 || startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an ordered inclusive date range.");
        }
    }

    private static void requireWorkforceAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view workforce utilization.");
        }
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