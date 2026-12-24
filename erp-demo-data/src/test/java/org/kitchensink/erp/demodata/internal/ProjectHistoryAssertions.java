// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectChangeRequestStatus;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectMilestoneStatus;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceEmployee;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;

/** Checks seeded project histories and their approved cost evidence through Projects and Workforce APIs. */
final class ProjectHistoryAssertions {
    private static final BigDecimal FOUR_HOURS = new BigDecimal("4.00");
    private static final BigDecimal MFG_BUDGET = new BigDecimal("2500.00");
    private static final BigDecimal REDUCED_MFG_BUDGET = new BigDecimal("700.00");
    private static final BigDecimal WHOLESALE_BUDGET = new BigDecimal("5000.00");
    private static final BigDecimal RETAIL_BUDGET = new BigDecimal("7500.00");
    private static final List<Company> COMPANIES = List.of(
            new Company("DEMO-MFG", "MFG", MFG_BUDGET),
            new Company("DEMO-WHOLESALE", "WHL", WHOLESALE_BUDGET),
            new Company("DEMO-RETAIL", "RTL", RETAIL_BUDGET));

    private ProjectHistoryAssertions() {}

    /** Verifies every public project/time/cost record, the sole over-budget scenario, and deterministic summaries.
     * @param actor demo administrator
     * @param run completed seed manifest
     * @param platform entity directory
     * @param projects project, milestone and cost-snapshot owner
     * @param workforce employee and approved time-entry owner
     * @return stable per-company summaries for determinism checks
     */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
                                      ProjectsService projects, WorkforceService workforce) {
        List<String> summaries = new ArrayList<>();
        long manufacturingEntityId = 0;
        int expectedTotalEntries = expectedMonthlyEntries(run.historyStartsOn(), run.endDate()) * COMPANIES.size();
        int actualTotalEntries = 0;
        int expectedOverruns = 0;
        for (Company company : COMPANIES) {
            LegalEntity entity = platform.legalEntities(actor).stream()
                    .filter(row -> row.code().equals(company.code())).findFirst().orElseThrow();
            if (company.suffix().equals("MFG")) {
                manufacturingEntityId = entity.id();
            }
            String projectReference = "DEMO-HISTORY-PROJECT-" + company.suffix();
            List<Project> matchingProjects = projects.searchProjects(actor, entity.id(), projectReference,
                            ProjectStatus.ACTIVE, 0, 100).entries().stream()
                    .filter(project -> project.reference().equals(projectReference)).toList();
            assertEquals(1, matchingProjects.size(), company.code() + " has one historical project");
            Project project = projects.project(actor, entity.id(), matchingProjects.getFirst().id());
            assertEquals(run.historyStartsOn(), project.startsOn());
            assertEquals(run.endDate(), project.endsOn());
            assertEquals(entity.currency(), project.currency());
            assertEquals(company.initialBudget(), project.baselineBudgetAmount());

            var tasks = projects.searchTasks(actor, entity.id(), project.id(), "DEMO-HISTORY-TASK-", 0, 100)
                    .entries();
            assertEquals(2, tasks.size());
            assertTrue(tasks.stream().allMatch(task -> task.status() == ProjectTaskStatus.COMPLETE));
            assertTrue(tasks.stream().allMatch(task -> task.startsOn().equals(run.historyStartsOn())
                    && task.endsOn().equals(run.endDate())));
            Set<String> taskReferences = tasks.stream().map(task -> task.reference())
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());

            List<WorkforceEmployee> employees = workforce.employees(actor, entity.id()).stream()
                    .filter(WorkforceEmployee::active).toList();
            Map<Long, WorkforceEmployee> employeesById = new HashMap<>();
            employees.forEach(employee -> employeesById.put(employee.id(), employee));
            List<WorkforceTimeEntry> entries = workforce.timeEntries(actor, entity.id()).stream()
                    .filter(entry -> projectReference.equals(entry.projectReference()))
                    .sorted(Comparator.comparing(WorkforceTimeEntry::workDate)
                            .thenComparingLong(WorkforceTimeEntry::id)).toList();
            assertEquals(expectedMonthlyEntries(run.historyStartsOn(), run.endDate()), entries.size());
            actualTotalEntries += entries.size();
            assertTrue(entries.stream().allMatch(entry -> entry.status() == WorkforceApprovalStatus.APPROVED));
            assertTrue(entries.stream().allMatch(entry -> entry.hours().compareTo(FOUR_HOURS) == 0
                    && entry.taskReference() != null && taskReferences.contains(entry.taskReference())
                    && !entry.workDate().isBefore(run.historyStartsOn()) && !entry.workDate().isAfter(run.endDate())
                    && entry.workDate().getDayOfWeek().getValue() <= DayOfWeek.FRIDAY.getValue()));
            Set<YearMonth> months = entries.stream().map(entry -> YearMonth.from(entry.workDate()))
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
            assertEquals(expectedMonthlyEntries(run.historyStartsOn(), run.endDate()), months.size());
            Map<Long, WorkforceTimeEntry> entriesById = new HashMap<>();
            entries.forEach(entry -> entriesById.put(entry.id(), entry));

            var snapshots = projects.searchCostSnapshots(actor, entity.id(), project.id(), 0, 100).entries();
            assertEquals(entries.size(), snapshots.size());
            Set<Long> snapshottedSourceIds = new HashSet<>();
            BigDecimal snapshotCost = BigDecimal.ZERO.setScale(2);
            for (var snapshot : snapshots) {
                assertEquals(ProjectCostSnapshotType.TIME, snapshot.type());
                assertEquals(ProjectCostSourceKind.TIME_ENTRY, snapshot.sourceKind());
                assertEquals(entity.currency(), snapshot.currency());
                assertTrue(snapshottedSourceIds.add(snapshot.sourceLineId()), "no Workforce line is double-counted");
                WorkforceTimeEntry entry = entriesById.get(snapshot.sourceLineId());
                assertNotNull(entry, "each Projects cost snapshot retains a Workforce source entry");
                WorkforceEmployee employee = employeesById.get(entry.employeeId());
                assertNotNull(employee);
                BigDecimal expectedCost = entry.hours().multiply(employee.hourlyRate())
                        .setScale(2, RoundingMode.HALF_UP);
                assertEquals(expectedCost, snapshot.amount());
                assertEquals(entry.id(), snapshot.sourceDocumentId());
                assertEquals(entry.reference(), snapshot.sourceReference());
                assertEquals(employee.reference(), snapshot.resourceReference());
                assertEquals("APP-" + entry.reference(), snapshot.approvalReference());
                assertEquals(entry.workDate(), snapshot.serviceDate());
                assertEquals(entry.hours(), snapshot.quantity());
                assertEquals(entry.decidedBy().toUpperCase(Locale.ROOT), snapshot.approvedBy());
                assertEquals(project.id(), snapshot.projectId());
                snapshotCost = snapshotCost.add(snapshot.amount());
            }

            var milestones = projects.searchMilestones(actor, entity.id(), project.id(),
                    "DEMO-HISTORY-MILESTONE-" + company.suffix(), 0, 10).entries();
            assertEquals(1, milestones.size());
            var milestone = milestones.getFirst();
            assertEquals(ProjectMilestoneStatus.ACCEPTED, milestone.status());
            assertEquals(run.endDate(), milestone.acceptedOn());
            assertEquals(2, projects.milestoneTasks(actor, entity.id(), project.id(), milestone.id()).size());
            assertTrue(projects.billingPreviews(actor, entity.id(), project.id(), 0, 10).entries().isEmpty());

            var changes = projects.searchChangeRequests(actor, entity.id(), project.id(),
                    "DEMO-HISTORY-BUDGET-" + company.suffix(), 0, 10).entries();
            ProjectChangeRequestStatus expectedChangeStatus = company.suffix().equals("MFG")
                    ? ProjectChangeRequestStatus.APPROVED : null;
            if (expectedChangeStatus == null) {
                assertTrue(changes.isEmpty());
            } else {
                assertEquals(1, changes.size());
                assertEquals(expectedChangeStatus, changes.getFirst().status());
                assertEquals(new BigDecimal("-1800.00"), changes.getFirst().budgetDelta());
                assertEquals(MFG_BUDGET, changes.getFirst().baselineBudgetAmount());
            }

            var summary = projects.costSummary(actor, entity.id(), project.id());
            assertEquals(entries.size(), summary.snapshotCount());
            assertEquals(snapshotCost, summary.approvedCostAmount());
            assertEquals(project.budgetAmount(), summary.budgetAmount());
            assertTrue(summary.acceptedMilestoneAmount().signum() > 0);
            if (company.suffix().equals("MFG")) {
                assertEquals(REDUCED_MFG_BUDGET, summary.budgetAmount());
                assertTrue(summary.budgetVariance().signum() > 0);
                assertTrue(summary.remainingBudget().signum() < 0);
                expectedOverruns++;
            } else {
                assertEquals(company.initialBudget(), summary.budgetAmount());
                assertTrue(summary.budgetVariance().signum() < 0);
            }
            summaries.add(projectReference + ": " + entries.size() + " approved time entries and cost snapshots; "
                    + "approved cost " + summary.approvedCostAmount().toPlainString() + " " + entity.currency()
                    + "; current budget " + summary.budgetAmount().toPlainString() + " " + entity.currency()
                    + (company.suffix().equals("MFG") ? "; over budget" : "; within budget")
                    + "; milestone accepted");
        }

        assertEquals(expectedTotalEntries, actualTotalEntries);
        assertEquals(1, expectedOverruns);
        List<DemoScenario> overrunStories = run.scenarios().stream()
                .filter(scenario -> scenario.title().equals("A project running over budget")).toList();
        assertEquals(1, overrunStories.size());
        DemoScenario story = overrunStories.getFirst();
        assertEquals(manufacturingEntityId, story.entityId());
        assertEquals("/projects/" + projects.searchProjects(actor, manufacturingEntityId,
                "DEMO-HISTORY-PROJECT-MFG", ProjectStatus.ACTIVE, 0, 10).entries().getFirst().id(), story.path());
        assertTrue(story.expected().contains("exceeds the current 700.00 EUR budget"));
        assertTrue(story.expected().contains("2,500.00 EUR baseline")
                || story.expected().contains("2500.00 EUR baseline"));
        return List.copyOf(summaries);
    }

    private static int expectedMonthlyEntries(LocalDate start, LocalDate end) {
        int count = 0;
        YearMonth month = YearMonth.from(start);
        while (!month.atDay(1).isAfter(end)) {
            LocalDate first = month.atDay(1).isBefore(start) ? start : month.atDay(1);
            LocalDate last = month.atEndOfMonth().isAfter(end) ? end : month.atEndOfMonth();
            if (!first.isAfter(last) && first.datesUntil(last.plusDays(1))
                    .anyMatch(date -> date.getDayOfWeek().getValue() <= DayOfWeek.FRIDAY.getValue())) {
                count++;
            }
            month = month.plusMonths(1);
        }
        return count;
    }

    private record Company(String code, String suffix, BigDecimal initialBudget) {}
}