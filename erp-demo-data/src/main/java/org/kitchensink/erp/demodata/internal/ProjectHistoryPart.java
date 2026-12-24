// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectChangeRequest;
import org.kitchensink.erp.projects.api.ProjectChangeRequestStatus;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectCostSummary;
import org.kitchensink.erp.projects.api.ProjectMilestone;
import org.kitchensink.erp.projects.api.ProjectMilestoneStatus;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceEmployee;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;

/** Adds date-bounded project work from approved Workforce timesheets using only the two owning public APIs. */
public final class ProjectHistoryPart implements DemoPart {
    private static final BigDecimal FOUR_HOURS = new BigDecimal("4.00");
    private static final BigDecimal TASK_HOURS = new BigDecimal("48.00");
    private static final BigDecimal MFG_BUDGET = new BigDecimal("2500.00");
    private static final BigDecimal WHOLESALE_BUDGET = new BigDecimal("5000.00");
    private static final BigDecimal RETAIL_BUDGET = new BigDecimal("7500.00");
    private static final BigDecimal MFG_REDUCTION = new BigDecimal("-1800.00");
    private static final BigDecimal MFG_REDUCED_BUDGET = new BigDecimal("700.00");
    private static final String MASTER_PROJECT_REFERENCE = "DEMO-PROJECT-001";
    private static final List<Company> COMPANIES = List.of(
            new Company("DEMO-MFG", "MFG", MFG_BUDGET, new BigDecimal("3000.00")),
            new Company("DEMO-WHOLESALE", "WHL", WHOLESALE_BUDGET, new BigDecimal("6000.00")),
            new Company("DEMO-RETAIL", "RTL", RETAIL_BUDGET, new BigDecimal("9000.00")));

    private final PlatformService platform;
    private final ProjectsService projects;
    private final WorkforceService workforce;

    /** Creates the project and workforce history part.
     * @param platform entity directory and currency owner
     * @param projects project, task, milestone, budget and cost-snapshot owner
     * @param workforce employee and approved time-entry owner
     */
    public ProjectHistoryPart(PlatformService platform, ProjectsService projects, WorkforceService workforce) {
        this.platform = platform;
        this.projects = projects;
        this.workforce = workforce;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "PROJECT-HISTORY";
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Historical project work and approved time";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        int records = 0;
        for (int index = 0; index < COMPANIES.size(); index++) {
            records += createCompanyHistory(actor, context, index, COMPANIES.get(index));
        }
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, records);
    }

    private int createCompanyHistory(Actor actor, DemoLoadContext context, int index, Company company) {
        LegalEntity entity = platform.legalEntities(actor).stream().filter(row -> row.code().equals(company.code()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + company.code()));
        Project customerSource = projects.searchProjects(actor, entity.id(), MASTER_PROJECT_REFERENCE,
                        ProjectStatus.ACTIVE, 0, 100).entries().stream()
                .filter(row -> row.reference().equals(MASTER_PROJECT_REFERENCE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo master project is missing for " + company.code()));
        List<WorkforceEmployee> employees = workforce.employees(actor, entity.id()).stream()
                .filter(WorkforceEmployee::active).sorted(Comparator.comparing(WorkforceEmployee::reference)).toList();
        if (employees.isEmpty()) {
            throw new IllegalStateException("Demo employees are missing for " + company.code());
        }

        LocalDate startsOn = context.historyStartsOn();
        LocalDate endsOn = context.endDate();
        String projectReference = "DEMO-HISTORY-PROJECT-" + company.suffix();
        long projectId = projects.createProject(actor, entity.id(), projectReference,
                "Two-year kitchen installation history", customerSource.customerAccountId(), startsOn, endsOn,
                company.initialBudget(), projectReference + "-SEED");
        long firstTaskId = projects.addTask(actor, entity.id(), projectId,
                "DEMO-HISTORY-TASK-" + company.suffix() + "-01", "Plan the showroom installation", null,
                startsOn, endsOn, TASK_HOURS);
        long secondTaskId = projects.addTask(actor, entity.id(), projectId,
                "DEMO-HISTORY-TASK-" + company.suffix() + "-02", "Coordinate fixtures and handover", null,
                startsOn, endsOn, TASK_HOURS);

        long milestoneId = projects.createMilestone(actor, entity.id(), projectId,
                "DEMO-HISTORY-MILESTONE-" + company.suffix(), "Installation handover accepted", endsOn,
                company.milestoneAmount());
        projects.linkMilestoneTask(actor, entity.id(), projectId, milestoneId, firstTaskId);
        projects.linkMilestoneTask(actor, entity.id(), projectId, milestoneId, secondTaskId);

        int timeEntryCount = recordApprovedTime(actor, context, entity, projectId, projectReference,
                firstTaskId, secondTaskId, company.suffix(), employees);
        projects.changeTaskStatus(actor, entity.id(), projectId, firstTaskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(actor, entity.id(), projectId, firstTaskId, ProjectTaskStatus.COMPLETE);
        projects.changeTaskStatus(actor, entity.id(), projectId, secondTaskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(actor, entity.id(), projectId, secondTaskId, ProjectTaskStatus.COMPLETE);
        ProjectMilestone accepted = projects.acceptMilestone(actor, entity.id(), projectId, milestoneId, endsOn,
                "Both planned tasks are complete after the dated Workforce time history.",
                "DEMO-HISTORY-MILESTONE-ACCEPT-" + company.suffix());
        if (accepted.status() != ProjectMilestoneStatus.ACCEPTED) {
            throw new IllegalStateException("Demo project milestone was not accepted for " + company.code());
        }

        if (index == 0) {
            ProjectChangeRequest reduction = projects.submitChangeRequest(actor, entity.id(), projectId,
                    "DEMO-HISTORY-BUDGET-" + company.suffix(),
                    "Approved scope reduction after historical time exceeded the revised budget.",
                    MFG_REDUCTION, endsOn, "DEMO-HISTORY-BUDGET-SUBMIT-" + company.suffix());
            ProjectChangeRequest approved = projects.resolveChangeRequest(actor, entity.id(), projectId,
                    reduction.id(), true, "Approved the deterministic project budget reduction.",
                    "DEMO-HISTORY-BUDGET-APPROVE-" + company.suffix());
            if (approved.status() != ProjectChangeRequestStatus.APPROVED
                    || approved.baselineBudgetAmount().compareTo(MFG_BUDGET) != 0) {
                throw new IllegalStateException("Demo project budget reduction did not preserve its baseline.");
            }
        }

        Project project = projects.project(actor, entity.id(), projectId);
        ProjectCostSummary summary = projects.costSummary(actor, entity.id(), projectId);
        if (project.status() != ProjectStatus.ACTIVE || summary.snapshotCount() != timeEntryCount) {
            throw new IllegalStateException("Demo project history did not retain all approved time costs.");
        }
        if (index == 0) {
            if (project.budgetAmount().compareTo(MFG_REDUCED_BUDGET) != 0
                    || summary.approvedCostAmount().compareTo(summary.budgetAmount()) <= 0) {
                throw new IllegalStateException("Demo Manufacturing project does not show its approved budget overrun.");
            }
            context.scenarioSink().accept(new DemoScenario(0, entity.id(), "A project running over budget",
                    "Approved Workforce time cost of " + summary.approvedCostAmount().toPlainString() + " EUR exceeds "
                            + "the current " + summary.budgetAmount().toPlainString() + " EUR budget after an approved "
                            + "1,800.00 EUR reduction from the 2,500.00 EUR baseline. No invoice or ledger posting.",
                    "/projects/" + project.id()));
        } else if (summary.approvedCostAmount().compareTo(summary.budgetAmount()) >= 0) {
            throw new IllegalStateException("Only the Manufacturing history project should exceed its budget.");
        }

        return 6 + 2 * timeEntryCount + (index == 0 ? 1 : 0);
    }

    private int recordApprovedTime(Actor actor, DemoLoadContext context, LegalEntity entity, long projectId,
                                   String projectReference, long firstTaskId, long secondTaskId,
                                   String companySuffix, List<WorkforceEmployee> employees) {
        SplittableRandom random = context.random(key() + ":" + companySuffix + ":workdays");
        int entryCount = 0;
        int monthIndex = 0;
        YearMonth month = YearMonth.from(context.historyStartsOn());
        while (!month.atDay(1).isAfter(context.endDate())) {
            List<LocalDate> workdays = workingDays(month, context.historyStartsOn(), context.endDate());
            if (!workdays.isEmpty()) {
                LocalDate workDate = workdays.get(random.nextInt(workdays.size()));
                WorkforceEmployee employee = employees.get(monthIndex % employees.size());
                long taskId = monthIndex % 2 == 0 ? firstTaskId : secondTaskId;
                String taskReference = "DEMO-HISTORY-TASK-" + companySuffix + (monthIndex % 2 == 0 ? "-01" : "-02");
                String monthCode = String.format(java.util.Locale.ROOT, "%04d%02d",
                        month.getYear(), month.getMonthValue());
                String timeReference = "DEMO-HISTORY-TIME-" + companySuffix + "-" + monthCode;
                WorkforceTimeEntry submitted = workforce.recordTimeEntry(actor, entity.id(), employee.id(),
                        timeReference, workDate, FOUR_HOURS, projectReference, taskReference,
                        timeReference + "-SUBMIT");
                WorkforceTimeEntry approved = workforce.decideTimeEntry(actor, entity.id(), submitted.id(),
                        WorkforceApprovalStatus.APPROVED, "Approved deterministic historical project time.");
                BigDecimal cost = FOUR_HOURS.multiply(employee.hourlyRate()).setScale(2, RoundingMode.HALF_UP);
                projects.recordApprovedTimeSnapshot(actor, entity.id(), projectId, taskId,
                        ProjectCostSourceKind.TIME_ENTRY, approved.id(), approved.id(), approved.reference(),
                        employee.reference(), approved.workDate(), approved.hours(), cost, entity.currency(),
                        "APP-" + approved.reference(), approved.decidedBy().toUpperCase(Locale.ROOT),
                        "DHPC-" + companySuffix + "-" + monthCode);
                entryCount++;
            }
            monthIndex++;
            month = month.plusMonths(1);
        }
        if (entryCount < 23) {
            throw new IllegalStateException("Demo project history must cover nearly all months in the two-year window.");
        }
        return entryCount;
    }

    private static List<LocalDate> workingDays(YearMonth month, LocalDate historyStartsOn, LocalDate historyEndsOn) {
        LocalDate first = month.atDay(1).isBefore(historyStartsOn) ? historyStartsOn : month.atDay(1);
        LocalDate last = month.atEndOfMonth().isAfter(historyEndsOn) ? historyEndsOn : month.atEndOfMonth();
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            if (day.getDayOfWeek().getValue() <= DayOfWeek.FRIDAY.getValue()) {
                days.add(day);
            }
        }
        return List.copyOf(days);
    }

    private record Company(String code, String suffix, BigDecimal initialBudget, BigDecimal milestoneAmount) {}
}