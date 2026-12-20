// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectChangeRequest;
import org.kitchensink.erp.projects.api.ProjectChangeRequestStatus;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectCostSummary;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Verifies an approved budget reduction changes overrun, not approved cost or estimated margin. */
class ProjectBudgetOverrunTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2028, 2, 1);
    private static final LocalDate END = LocalDate.of(2028, 11, 30);
    private static final BigDecimal ORIGINAL_BUDGET = new BigDecimal("100.00");
    private static final BigDecimal APPROVED_COST = new BigDecimal("100.00");
    private static final BigDecimal MILESTONE_AMOUNT = new BigDecimal("125.00");

    @TempDir
    private Path temporaryDirectory;

    @Test
    void approvedReductionCreatesOverrunWithoutChangingCostOrMarginAfterDatabaseReopen() {
        Path database = temporaryDirectory.resolve("projects-budget-overrun");
        Scenario scenario;
        try (ConfigurableApplicationContext context = openDatabase(database)) {
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            ProjectsService projects = context.getBean(ProjectsService.class);
            platform.createLegalEntity(ADMIN, "OPS-BUDGET-OVERRUN", "Fictional overrun entity", "EUR");
            long entityId = platform.searchLegalEntities(ADMIN, "OPS-BUDGET-OVERRUN", 0, 10)
                    .entries().getFirst().id();
            long customerId = crm.createAccount(ADMIN, entityId, "OVERRUN-CUSTOMER",
                    "Fictional overrun customer", AccountType.ORGANIZATION, null, "OVERRUN-CUSTOMER-ID", null);
            long projectId = projects.createProject(ADMIN, entityId, "OVERRUN-PROJECT",
                    "Fictional project with approved budget", customerId, START, END,
                    ORIGINAL_BUDGET, "overrun-project-create");
            long taskId = projects.addTask(ADMIN, entityId, projectId, "OVERRUN-TASK",
                    "Complete accepted milestone work", null, START, END, new BigDecimal("8.00"));
            projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
            projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
            long milestoneId = projects.createMilestone(ADMIN, entityId, projectId, "OVERRUN-MILESTONE",
                    "Accepted project milestone", END, MILESTONE_AMOUNT);
            projects.linkMilestoneTask(ADMIN, entityId, projectId, milestoneId, taskId);
            projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId, END,
                    "Fictional milestone accepted", "overrun-milestone-accept");

            ProjectCostSnapshot expense = projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId,
                    taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 1001, 1, "WFEX-EDU-OVERRUN-1001",
                    "TRAVEL", START.plusDays(20), APPROVED_COST, "EUR", "WF-APP-OVERRUN-1001",
                    "ADMIN-EDU", "overrun-approved-expense");
            assertEquals(ProjectCostSnapshotType.EXPENSE, expense.type());
            assertEquals(ProjectCostSourceKind.EXPENSE_CLAIM, expense.sourceKind());
            assertEquals(new BigDecimal("100.00"), expense.amount());
            assertEquals("WF-APP-OVERRUN-1001", expense.approvalReference());
            assertBudgetSummary(projects, entityId, projectId, ORIGINAL_BUDGET, APPROVED_COST,
                    BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), MILESTONE_AMOUNT,
                    new BigDecimal("25.00"), 1);

            ProjectChangeRequest rejectedRequest = projects.submitChangeRequest(ADMIN, entityId, projectId,
                    "OVERRUN-CUT-REJECTED", "Proposed reduction awaiting decision", new BigDecimal("-20.00"),
                    END, "overrun-cut-rejected-submit");
            assertEquals(ProjectChangeRequestStatus.SUBMITTED, rejectedRequest.status());
            assertBudgetSummary(projects, entityId, projectId, ORIGINAL_BUDGET, APPROVED_COST,
                    BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), MILESTONE_AMOUNT,
                    new BigDecimal("25.00"), 1);
            rejectedRequest = projects.resolveChangeRequest(ADMIN, entityId, projectId, rejectedRequest.id(),
                    false, "Reduction not approved", "overrun-cut-rejected-decision");
            assertEquals(ProjectChangeRequestStatus.REJECTED, rejectedRequest.status());
            assertBudgetSummary(projects, entityId, projectId, ORIGINAL_BUDGET, APPROVED_COST,
                    BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), MILESTONE_AMOUNT,
                    new BigDecimal("25.00"), 1);

            ProjectChangeRequest submittedReduction = projects.submitChangeRequest(ADMIN, entityId, projectId,
                    "OVERRUN-CUT-APPROVED", "Approved scope reduction", new BigDecimal("-20.00"), END,
                    "overrun-cut-approved-submit");
            assertEquals(ORIGINAL_BUDGET, submittedReduction.baselineBudgetAmount());
            assertEquals(ORIGINAL_BUDGET, submittedReduction.budgetBefore());
            ProjectChangeRequest approvedReduction = projects.resolveChangeRequest(ADMIN, entityId, projectId,
                    submittedReduction.id(), true, "Approved reduction", "overrun-cut-approved-decision");
            assertEquals(ProjectChangeRequestStatus.APPROVED, approvedReduction.status());
            assertEquals(submittedReduction.id(), approvedReduction.id());
            assertEquals(approvedReduction, projects.resolveChangeRequest(ADMIN, entityId, projectId,
                    submittedReduction.id(), true, "Approved reduction", "overrun-cut-approved-decision"));
            assertBudgetSummary(projects, entityId, projectId, new BigDecimal("80.00"), APPROVED_COST,
                    new BigDecimal("20.00"), new BigDecimal("-20.00"), MILESTONE_AMOUNT,
                    new BigDecimal("25.00"), 1);
            assertEquals(ORIGINAL_BUDGET, projects.project(ADMIN, entityId, projectId).baselineBudgetAmount());
            assertEquals(END, projects.project(ADMIN, entityId, projectId).baselineEndsOn());
            assertEquals(List.of(expense), projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10)
                    .entries());
            assertEquals(2, projects.searchChangeRequests(ADMIN, entityId, projectId, "", 0, 10)
                    .entries().size());
            assertThrows(SecurityException.class, () -> projects.costSummary(VIEWER, entityId, projectId));
            assertThrows(SecurityException.class,
                    () -> projects.searchCostSnapshots(VIEWER, entityId, projectId, 0, 10));
            scenario = new Scenario(entityId, projectId, rejectedRequest, approvedReduction, expense);
        }

        try (ConfigurableApplicationContext context = openDatabase(database)) {
            ProjectsService projects = context.getBean(ProjectsService.class);
            var project = projects.project(ADMIN, scenario.entityId(), scenario.projectId());
            assertEquals(new BigDecimal("80.00"), project.budgetAmount());
            assertEquals(ORIGINAL_BUDGET, project.baselineBudgetAmount());
            assertEquals(END, project.baselineEndsOn());
            assertBudgetSummary(projects, scenario.entityId(), scenario.projectId(), new BigDecimal("80.00"),
                    APPROVED_COST, new BigDecimal("20.00"), new BigDecimal("-20.00"), MILESTONE_AMOUNT,
                    new BigDecimal("25.00"), 1);
            assertEquals(List.of(scenario.expense()), projects.searchCostSnapshots(ADMIN, scenario.entityId(),
                    scenario.projectId(), 0, 10).entries());

            List<ProjectChangeRequest> requests = projects.searchChangeRequests(ADMIN, scenario.entityId(),
                    scenario.projectId(), "", 0, 10).entries();
            assertEquals(2, requests.size());
            ProjectChangeRequest persistedRejected = requests.stream()
                    .filter(request -> request.id() == scenario.rejectedRequest().id()).findFirst().orElseThrow();
            ProjectChangeRequest persistedApproved = requests.stream()
                    .filter(request -> request.id() == scenario.approvedRequest().id()).findFirst().orElseThrow();
            assertEquals(ProjectChangeRequestStatus.REJECTED, persistedRejected.status());
            assertEquals(ProjectChangeRequestStatus.APPROVED, persistedApproved.status());
            assertEquals(ORIGINAL_BUDGET, persistedRejected.baselineBudgetAmount());
            assertEquals(ORIGINAL_BUDGET, persistedRejected.budgetBefore());
            assertEquals(ORIGINAL_BUDGET, persistedApproved.baselineBudgetAmount());
            assertEquals(ORIGINAL_BUDGET, persistedApproved.budgetBefore());
            assertEquals(new BigDecimal("-20.00"), persistedApproved.budgetDelta());
            assertEquals(scenario.approvedRequest(), projects.resolveChangeRequest(ADMIN, scenario.entityId(),
                    scenario.projectId(), scenario.approvedRequest().id(), true, "Approved reduction",
                    "overrun-cut-approved-decision"));
            assertEquals(new BigDecimal("80.00"), projects.project(ADMIN, scenario.entityId(),
                    scenario.projectId()).budgetAmount());
            assertThrows(SecurityException.class,
                    () -> projects.costSummary(VIEWER, scenario.entityId(), scenario.projectId()));
            assertThrows(SecurityException.class, () -> projects.searchCostSnapshots(VIEWER,
                    scenario.entityId(), scenario.projectId(), 0, 10));
        }
    }

    private ConfigurableApplicationContext openDatabase(Path database) {
        return new SpringApplicationBuilder(ProjectsTestApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath(),
                        "--spring.datasource.username=sa",
                        "--spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                                + "classpath:META-INF/kitchensink/crm/db/migration,"
                                + "classpath:META-INF/kitchensink/projects/db/migration",
                        "--spring.aop.proxy-target-class=false",
                        "--spring.main.banner-mode=off");
    }

    private void assertBudgetSummary(ProjectsService projects, long entityId, long projectId,
                                     BigDecimal budget, BigDecimal approvedCost, BigDecimal variance,
                                     BigDecimal remaining, BigDecimal milestoneAmount, BigDecimal margin,
                                     long snapshotCount) {
        ProjectCostSummary summary = projects.costSummary(ADMIN, entityId, projectId);
        assertEquals(budget, summary.budgetAmount());
        assertEquals(approvedCost, summary.approvedCostAmount());
        assertEquals(variance, summary.budgetVariance());
        assertEquals(remaining, summary.remainingBudget());
        assertEquals(milestoneAmount, summary.acceptedMilestoneAmount());
        assertEquals(margin, summary.estimatedMargin());
        assertEquals(snapshotCount, summary.snapshotCount());
        assertEquals("EUR", summary.currency());
    }

    private record Scenario(long entityId, long projectId, ProjectChangeRequest rejectedRequest,
                            ProjectChangeRequest approvedRequest, ProjectCostSnapshot expense) {}
}