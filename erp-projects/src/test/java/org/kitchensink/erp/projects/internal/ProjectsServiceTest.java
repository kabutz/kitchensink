// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectBillingPreviewStatus;
import org.kitchensink.erp.projects.api.ProjectChangeRequest;
import org.kitchensink.erp.projects.api.ProjectChangeRequestStatus;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectMilestone;
import org.kitchensink.erp.projects.api.ProjectMilestoneStatus;
import org.kitchensink.erp.projects.api.ProjectPage;
import org.kitchensink.erp.projects.api.ProjectResourceAllocation;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Exercises project scheduling against the actual Flyway schema and neighboring module APIs. */
@SpringBootTest(classes = ProjectsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:projects_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ProjectsServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2028, 2, 1);
    private static final LocalDate END = LocalDate.of(2028, 11, 30);

    @Autowired
    private ProjectsService projects;
    @Autowired
    private CrmService crm;
    @Autowired
    private PlatformService platform;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private MockMvc mvc;
    @Test
    void createsProjectWithExactBudgetAndIdempotentReplay() {
        long entityId = newEntity();
        long customerId = customer(entityId);
        String reference = reference("PRJ");
        String key = "create:" + UUID.randomUUID();
        long projectId = projects.createProject(ADMIN, entityId, reference, "Fictional installation",
                customerId, START, END, new BigDecimal("1250.00"), key);

        assertEquals(projectId, projects.createProject(ADMIN, entityId, reference, "Fictional installation",
                customerId, START, END, new BigDecimal("1250.0"), key));
        Project project = projects.project(ADMIN, entityId, projectId);
        assertEquals("EUR", project.currency());
        assertEquals(new BigDecimal("1250.00"), project.budgetAmount());
        assertEquals(ProjectStatus.ACTIVE, project.status());
        assertEquals("Fictional installation", project.name());
        assertEquals(customerId, project.customerAccountId());

        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Fictional installation", customerId, START, END,
                new BigDecimal("1250.00"), key));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference, "Fictional installation", customer(entityId), START, END,
                new BigDecimal("1250.00"), key));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference, "Fictional installation", customerId, START.plusDays(1), END,
                new BigDecimal("1250.00"), key));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference, "Fictional installation", customerId, START, END.minusDays(1),
                new BigDecimal("1250.00"), key));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference, "Fictional installation", customerId, START, END,
                new BigDecimal("1251.00"), key));
    }

    @Test
    void rejectsChangedIdempotencyPayloadAndInvalidBudgetOrDateRange() {
        long entityId = newEntity();
        long customerId = customer(entityId);
        String reference = reference("PRJ");
        String key = "replay:" + UUID.randomUUID();
        projects.createProject(ADMIN, entityId, reference, "Original", customerId,
                START, END, new BigDecimal("100.00"), key);

        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference, "Changed", customerId, START, END, new BigDecimal("100.00"), key));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Too precise", customerId, START, END,
                new BigDecimal("1.001"), "budget:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Reversed", customerId, END, START,
                BigDecimal.ZERO, "dates:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Negative", customerId, START, END,
                new BigDecimal("-0.01"), "negative:" + UUID.randomUUID()));
    }

    @Test
    void searchesProjectsLiterallyWithStableBoundedPages() {
        long entityId = newEntity();
        createProject(entityId, "PRJ-A", "first:" + UUID.randomUUID());
        createProject(entityId, "PRJ-B", "second:" + UUID.randomUUID());

        var firstPage = projects.searchProjects(ADMIN, entityId, "PRJ-", ProjectStatus.ACTIVE, 0, 1);
        var secondPage = projects.searchProjects(ADMIN, entityId, "PRJ-", ProjectStatus.ACTIVE, 1, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.entries().size());
        assertFalse(secondPage.hasNext());
        assertTrue(projects.searchProjects(ADMIN, entityId, "PRJ-%", null, 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> projects.searchProjects(ADMIN, entityId, "", null, 0, 101));
    }

    @Test
    void enforcesProjectParentAndTaskDateBoundariesAndExactHours() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "tasks:" + UUID.randomUUID());
        long parentId = projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Parent work",
                null, START, START.plusDays(20), new BigDecimal("8.50"));
        long childId = projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Child work",
                parentId, START.plusDays(1), START.plusDays(2), new BigDecimal("2.5"));

        var child = projects.searchTasks(ADMIN, entityId, projectId, "Child", 0, 10).entries().getFirst();
        assertEquals(childId, child.id());
        assertEquals(new BigDecimal("2.50"), child.plannedHours());
        assertEquals(parentId, child.parentTaskId());
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Before project", null, START.minusDays(1), START,
                BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Outside parent", parentId, START.plusDays(19), START.plusDays(21),
                BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Precise hours", null, START, START, new BigDecimal("1.001")));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Zero hours", null, START, START, BigDecimal.ZERO));
    }

    @Test
    void dependencyEdgesAreIdempotentCycleSafeAndDateConstrained() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "dependency:" + UUID.randomUUID());
        long first = task(entityId, projectId, START, START);
        long second = task(entityId, projectId, START.plusDays(2), START.plusDays(2));
        long third = task(entityId, projectId, START.plusDays(4), START.plusDays(4));

        long edge = projects.addTaskDependency(ADMIN, entityId, projectId, first, second);
        assertEquals(edge, projects.addTaskDependency(ADMIN, entityId, projectId, first, second));
        projects.addTaskDependency(ADMIN, entityId, projectId, second, third);
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, entityId, projectId, third, first));
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, entityId, projectId, first, first));
        assertEquals(2, projects.taskDependencies(ADMIN, entityId, projectId).size());

        long adjacent = task(entityId, projectId, START.plusDays(1), START.plusDays(1));
        projects.addTaskDependency(ADMIN, entityId, projectId, first, adjacent);
        long late = task(entityId, projectId, START.plusDays(9), START.plusDays(10));
        long early = task(entityId, projectId, START.plusDays(10), START.plusDays(10));
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, entityId, projectId, late, early));

        long root = task(entityId, projectId, START.plusDays(10), START.plusDays(10));
        long left = task(entityId, projectId, START.plusDays(11), START.plusDays(11));
        long right = task(entityId, projectId, START.plusDays(11), START.plusDays(11));
        long merge = task(entityId, projectId, START.plusDays(12), START.plusDays(12));
        long independentPredecessor = task(entityId, projectId, START.plusDays(8), START.plusDays(8));
        projects.addTaskDependency(ADMIN, entityId, projectId, root, left);
        projects.addTaskDependency(ADMIN, entityId, projectId, root, right);
        projects.addTaskDependency(ADMIN, entityId, projectId, left, merge);
        projects.addTaskDependency(ADMIN, entityId, projectId, right, merge);
        projects.addTaskDependency(ADMIN, entityId, projectId, independentPredecessor, root);
    }

    @Test
    void taskLifecycleEnforcesPredecessorAndChildCompletion() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "task-state:" + UUID.randomUUID());
        long predecessor = task(entityId, projectId, START, START);
        long successor = task(entityId, projectId, START.plusDays(2), START.plusDays(2));
        projects.addTaskDependency(ADMIN, entityId, projectId, predecessor, successor);

        assertThrows(IllegalStateException.class, () -> projects.changeTaskStatus(ADMIN, entityId,
                projectId, successor, ProjectTaskStatus.IN_PROGRESS));
        assertEquals(ProjectTaskStatus.IN_PROGRESS,
                projects.changeTaskStatus(ADMIN, entityId, projectId, predecessor,
                        ProjectTaskStatus.IN_PROGRESS).status());
        long laterTask = task(entityId, projectId, START.plusDays(3), START.plusDays(3));
        assertThrows(IllegalStateException.class, () -> projects.addTaskDependency(ADMIN, entityId,
                projectId, predecessor, laterTask));
        assertEquals(ProjectTaskStatus.COMPLETE,
                projects.changeTaskStatus(ADMIN, entityId, projectId, predecessor,
                        ProjectTaskStatus.COMPLETE).status());
        projects.changeTaskStatus(ADMIN, entityId, projectId, successor, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, successor, ProjectTaskStatus.COMPLETE);

        long parent = task(entityId, projectId, START.plusDays(10), START.plusDays(20));
        long child = projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Fictional child task",
                parent, START.plusDays(11), START.plusDays(12), BigDecimal.ONE);
        projects.changeTaskStatus(ADMIN, entityId, projectId, parent, ProjectTaskStatus.IN_PROGRESS);
        assertThrows(IllegalStateException.class, () -> projects.changeTaskStatus(ADMIN, entityId,
                projectId, parent, ProjectTaskStatus.COMPLETE));
        projects.changeTaskStatus(ADMIN, entityId, projectId, child, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, child, ProjectTaskStatus.COMPLETE);
        assertEquals(ProjectTaskStatus.COMPLETE,
                projects.changeTaskStatus(ADMIN, entityId, projectId, parent,
                        ProjectTaskStatus.COMPLETE).status());
        assertThrows(IllegalStateException.class, () -> projects.changeTaskStatus(ADMIN, entityId,
                projectId, parent, ProjectTaskStatus.IN_PROGRESS));
    }

    @Test
    void milestoneAcceptanceAndBillingPreviewAreTaskGatedTransactionalAndIdempotent() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "milestone:" + UUID.randomUUID());
        long taskId = task(entityId, projectId, START, START.plusDays(3));
        long milestoneId = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL"),
                "Fictional delivery milestone", START.plusDays(4), new BigDecimal("950.00"));
        projects.linkMilestoneTask(ADMIN, entityId, projectId, milestoneId, taskId);
        projects.linkMilestoneTask(ADMIN, entityId, projectId, milestoneId, taskId);
        assertEquals(1, projects.milestoneTasks(ADMIN, entityId, projectId, milestoneId).size());
        assertThrows(IllegalStateException.class, () -> projects.acceptMilestone(ADMIN, entityId,
                projectId, milestoneId, START.plusDays(5), "Fictional acceptance", "accept:" + UUID.randomUUID()));

        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
        String acceptanceKey = "accept:" + UUID.randomUUID();
        ProjectMilestone[] acceptedInRolledBackTransaction = new ProjectMilestone[1];
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            acceptedInRolledBackTransaction[0] = projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId,
                    START.plusDays(5), "Fictional acceptance", acceptanceKey);
            status.setRollbackOnly();
        });
        assertEquals(ProjectMilestoneStatus.PLANNED,
                projects.searchMilestones(ADMIN, entityId, projectId, "", 0, 10).entries().getFirst().status());

        ProjectMilestone accepted = projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId,
                START.plusDays(5), "Fictional acceptance", acceptanceKey);
        assertEquals(ProjectMilestoneStatus.ACCEPTED, accepted.status());
        assertEquals(accepted, projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId,
                START.plusDays(5), "Fictional acceptance", acceptanceKey));
        assertEquals(1, projects.milestoneTasks(ADMIN, entityId, projectId, milestoneId).size());
        assertThrows(IllegalStateException.class, () -> projects.acceptMilestone(ADMIN, entityId,
                projectId, milestoneId, START.plusDays(5), "Changed acceptance", "accept:changed"));
        assertThrows(IllegalStateException.class, () -> projects.linkMilestoneTask(ADMIN, entityId,
                projectId, milestoneId, taskId));

        String previewKey = "preview:" + UUID.randomUUID();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            projects.createMilestoneBillingPreview(ADMIN, entityId, projectId, milestoneId, previewKey);
            status.setRollbackOnly();
        });
        assertTrue(projects.billingPreviews(ADMIN, entityId, projectId, 0, 10).entries().isEmpty());
        var preview = projects.createMilestoneBillingPreview(ADMIN, entityId, projectId, milestoneId, previewKey);
        assertEquals(ProjectBillingPreviewStatus.PREVIEW, preview.status());
        assertEquals(new BigDecimal("950.00"), preview.amount());
        assertEquals("EUR", preview.currency());
        assertEquals(accepted.acceptedOn(), preview.acceptedOn());
        assertEquals(preview, projects.createMilestoneBillingPreview(ADMIN, entityId, projectId, milestoneId,
                previewKey));
        assertThrows(IllegalStateException.class, () -> projects.createMilestoneBillingPreview(ADMIN,
                entityId, projectId, milestoneId, "preview:different-key"));
        long secondMilestone = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL"),
                "Second accepted milestone", START.plusDays(6), new BigDecimal("100.00"));
        projects.linkMilestoneTask(ADMIN, entityId, projectId, secondMilestone, taskId);
        assertThrows(IllegalArgumentException.class, () -> projects.acceptMilestone(ADMIN, entityId,
                projectId, secondMilestone, START.plusDays(5), "Second acceptance", acceptanceKey));
        projects.acceptMilestone(ADMIN, entityId, projectId, secondMilestone, START.plusDays(5),
                "Second acceptance", "accept-second:" + UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestoneBillingPreview(ADMIN,
                entityId, projectId, secondMilestone, previewKey));
        assertEquals(1, projects.billingPreviews(ADMIN, entityId, projectId, 0, 10).entries().size());
        assertTrue(acceptedInRolledBackTransaction[0] != null);
        assertThrows(SecurityException.class, () -> projects.createMilestoneBillingPreview(VIEWER,
                entityId, projectId, milestoneId, "viewer-preview:" + UUID.randomUUID()));
        long otherEntityId = newEntity();
        long otherProjectId = createProject(otherEntityId, reference("PRJ"), "preview-entity:" + UUID.randomUUID());
        assertTrue(projects.billingPreviews(ADMIN, otherEntityId, otherProjectId, 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> projects.billingPreviews(ADMIN,
                otherEntityId, projectId, 0, 10));
    }

    @Test
    void milestoneValidatesScopeDatesCurrencyAmountAndAdminRole() {
        long entityId = newEntity();
        long otherEntityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "milestone-validation:" + UUID.randomUUID());

        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, reference("MIL"), "Outside dates", START.minusDays(1), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, reference("MIL"), "Too precise", START, new BigDecimal("1.001")));
        assertThrows(SecurityException.class, () -> projects.createMilestone(VIEWER, entityId,
                projectId, reference("MIL"), "Unauthorized", START, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, otherEntityId,
                projectId, reference("MIL"), "Wrong entity", START, BigDecimal.ONE));
        long futureMilestone = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL"),
                "Future acceptance", START, BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> projects.acceptMilestone(ADMIN, entityId,
                projectId, futureMilestone, LocalDate.of(2029, 1, 1), "Future", "future-acceptance"));

        long zeroAmountMilestone = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL"),
                "Non-billable milestone", START, BigDecimal.ZERO);
        long taskId = task(entityId, projectId, START, START);
        projects.linkMilestoneTask(ADMIN, entityId, projectId, zeroAmountMilestone, taskId);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
        projects.acceptMilestone(ADMIN, entityId, projectId, zeroAmountMilestone, START.plusDays(1),
                "Fictional no-charge acceptance", "accept-zero:" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> projects.createMilestoneBillingPreview(ADMIN,
                entityId, projectId, zeroAmountMilestone, "preview-zero:" + UUID.randomUUID()));
    }

    @Test
    void approvedWorkforceSnapshotsRollUpBudgetAndMarginWithBoundedCorrections() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "costs:" + UUID.randomUUID());
        long taskId = task(entityId, projectId, START, START.plusDays(4));
        long milestoneId = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL"),
                "Fictional cost milestone", START.plusDays(5), new BigDecimal("950.00"));
        projects.linkMilestoneTask(ADMIN, entityId, projectId, milestoneId, taskId);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
        projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId, START.plusDays(6),
                "Fictional delivery accepted", "accept-costs:" + UUID.randomUUID());

        String timeKey = "time-snapshot:" + UUID.randomUUID();
        ProjectCostSnapshot time = projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY,
                101, 1, "WFTS-101", "EMP-EDU-01", START.plusDays(2), new BigDecimal("5.00"),
                new BigDecimal("400.00"), "EUR", "WF-APP-101", "ADMIN-EDU", timeKey);
        assertEquals(time, projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY,
                101, 1, "WFTS-101", "EMP-EDU-01", START.plusDays(2), new BigDecimal("5.00"),
                new BigDecimal("400.00"), "EUR", "WF-APP-101", "ADMIN-EDU", timeKey));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 101, 1, "WFTS-101", "EMP-EDU-01", START.plusDays(2),
                new BigDecimal("5.00"), new BigDecimal("401.00"), "EUR", "WF-APP-101", "ADMIN-EDU", timeKey));
        ProjectCostSnapshot expense = projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 202, 1,
                "WFEX-202", "TRAVEL", START.plusDays(3), new BigDecimal("120.00"), "EUR",
                "WF-APP-202", "ADMIN-EDU", "expense-snapshot:" + UUID.randomUUID());

        var initial = projects.costSummary(ADMIN, entityId, projectId);
        assertEquals(new BigDecimal("1250.00"), initial.budgetAmount());
        assertEquals(new BigDecimal("520.00"), initial.approvedCostAmount());
        assertEquals(new BigDecimal("-730.00"), initial.budgetVariance());
        assertEquals(new BigDecimal("730.00"), initial.remainingBudget());
        assertEquals(new BigDecimal("950.00"), initial.acceptedMilestoneAmount());
        assertEquals(new BigDecimal("430.00"), initial.estimatedMargin());
        assertEquals(2, initial.snapshotCount());
        long otherEntityId = newEntity();
        long otherProjectId = createProject(otherEntityId, reference("PRJ"), "cost-entity:" + UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> projects.costSummary(ADMIN, otherEntityId, projectId));
        var otherSummary = projects.costSummary(ADMIN, otherEntityId, otherProjectId);
        assertEquals(new BigDecimal("0.00"), otherSummary.approvedCostAmount());
        assertEquals(new BigDecimal("0.00"), otherSummary.acceptedMilestoneAmount());
        assertEquals(new BigDecimal("0.00"), otherSummary.estimatedMargin());

        String correctionKey = "expense-correction:" + UUID.randomUUID();
        ProjectCostSnapshot correction = projects.recordApprovedCostCorrection(ADMIN, entityId, projectId,
                expense.id(), 303, 1,
                "WFEX-COR-303", "WF-APP-COR-303", "ADMIN-EDU", BigDecimal.ZERO,
                new BigDecimal("-20.00"), correctionKey);
        assertEquals(correction, projects.recordApprovedCostCorrection(ADMIN, entityId, projectId,
                expense.id(), 303, 1, "WFEX-COR-303", "WF-APP-COR-303", "ADMIN-EDU",
                BigDecimal.ZERO, new BigDecimal("-20.00"), correctionKey));
        var corrected = projects.costSummary(ADMIN, entityId, projectId);
        assertEquals(new BigDecimal("500.00"), corrected.approvedCostAmount());
        assertEquals(new BigDecimal("450.00"), corrected.estimatedMargin());
        assertEquals(3, corrected.snapshotCount());
        String finalCorrectionKey = "expense-final-correction:" + UUID.randomUUID();
        ProjectCostSnapshot finalCorrection = projects.recordApprovedCostCorrection(ADMIN, entityId, projectId,
                expense.id(), 304, 1, "WFEX-COR-304", "WF-APP-COR-304", "ADMIN-EDU",
                BigDecimal.ZERO, new BigDecimal("-100.00"), finalCorrectionKey);
        assertEquals(finalCorrection, projects.recordApprovedCostCorrection(ADMIN, entityId, projectId,
                expense.id(), 304, 1, "WFEX-COR-304", "WF-APP-COR-304", "ADMIN-EDU",
                BigDecimal.ZERO, new BigDecimal("-100.00"), finalCorrectionKey));
        var fullyCorrected = projects.costSummary(ADMIN, entityId, projectId);
        assertEquals(new BigDecimal("400.00"), fullyCorrected.approvedCostAmount());
        assertEquals(new BigDecimal("550.00"), fullyCorrected.estimatedMargin());
        assertEquals(4, fullyCorrected.snapshotCount());
        String timeCorrectionKey = "time-correction:" + UUID.randomUUID();
        ProjectCostSnapshot timeCorrection = projects.recordApprovedCostCorrection(ADMIN, entityId, projectId,
                time.id(), 306, 1, "WFTS-COR-306", "WF-APP-COR-306", "ADMIN-EDU",
                new BigDecimal("-2.00"), new BigDecimal("-160.00"), timeCorrectionKey);
        assertEquals(timeCorrection, projects.recordApprovedCostCorrection(ADMIN, entityId, projectId,
                time.id(), 306, 1, "WFTS-COR-306", "WF-APP-COR-306", "ADMIN-EDU",
                new BigDecimal("-2.00"), new BigDecimal("-160.00"), timeCorrectionKey));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedCostCorrection(ADMIN,
                entityId, projectId, time.id(), 307, 1, "WFTS-COR-307", "WF-APP-COR-307", "ADMIN-EDU",
                new BigDecimal("-4.00"), new BigDecimal("-50.00"), "hours-over-correction:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedCostCorrection(ADMIN,
                entityId, projectId, expense.id(), 308, 1, "WFEX-COR-308", "WF-APP-COR-308", "ADMIN-EDU",
                BigDecimal.ONE, new BigDecimal("-1.00"), "expense-hours:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedCostCorrection(ADMIN,
                entityId, projectId, expense.id(), 309, 1, "WFEX-COR-309", "WF-APP-COR-309", "ADMIN-EDU",
                BigDecimal.ZERO, BigDecimal.ZERO, "zero-correction:" + UUID.randomUUID()));
        var afterTimeCorrection = projects.costSummary(ADMIN, entityId, projectId);
        assertEquals(new BigDecimal("240.00"), afterTimeCorrection.approvedCostAmount());
        assertEquals(new BigDecimal("710.00"), afterTimeCorrection.estimatedMargin());
        assertEquals(5, afterTimeCorrection.snapshotCount());
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedCostCorrection(ADMIN,
                entityId, projectId, expense.id(), 305, 1, "WFEX-COR-305", "WF-APP-COR-305", "ADMIN-EDU",
                BigDecimal.ZERO, new BigDecimal("-1.00"), "expense-over-correction:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 205, 1, "WFEX-205", "TRAVEL", START.plusDays(3),
                new BigDecimal("20.00"), "GBP", "WF-APP-205", "ADMIN-EDU", "expense-wrong-currency"));
        assertThrows(SecurityException.class, () -> projects.costSummary(VIEWER, entityId, projectId));
        assertTrue(projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 4).hasNext());
        assertEquals(1, projects.searchCostSnapshots(ADMIN, entityId, projectId, 1, 4).entries().size());
        assertFalse(projects.searchCostSnapshots(ADMIN, entityId, projectId, 1, 4).hasNext());
    }

    @Test
    void approvedSnapshotReplayRejectsChangedSourceFields() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "snapshot-payload:" + UUID.randomUUID());
        long otherProjectId = createProject(entityId, reference("PRJ"), "snapshot-other:" + UUID.randomUUID());
        long taskId = task(entityId, projectId, START, START.plusDays(5));
        long otherTaskId = task(entityId, projectId, START, START.plusDays(5));
        long otherProjectTaskId = task(entityId, otherProjectId, START, START.plusDays(5));
        String key = "snapshot-payload-key:" + UUID.randomUUID();
        projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1,
                "WFTS-401", "EMP-EDU-01", START.plusDays(1), new BigDecimal("3.00"),
                new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key);

        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, otherProjectId, otherProjectTaskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01",
                START.plusDays(1), new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR",
                "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, otherTaskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01",
                START.plusDays(1), new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR",
                "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 402, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 2, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-CHANGED", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-02", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(2),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("4.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("151.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-CHANGED", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-OTHER", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 401, 1, "WFTS-401", "TRAVEL", START.plusDays(1),
                new BigDecimal("150.00"), "EUR", "WF-APP-401", "ADMIN-EDU", key));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN,
                entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, 401, 1, "WFTS-401", "EMP-EDU-01", START.plusDays(1),
                new BigDecimal("3.00"), new BigDecimal("150.00"), "GBP", "WF-APP-401", "ADMIN-EDU", key));
    }

    @Test
    void resourceAllocationsAreTaskBoundedExactIdempotentAndSearchable() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "allocation:" + UUID.randomUUID());
        long taskId = projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Fictional installation",
                null, START, START.plusDays(5), new BigDecimal("8.00"));
        String allocationKey = "allocation:" + UUID.randomUUID();
        String allocationReference = reference("ALC");

        long firstId = projects.createResourceAllocation(ADMIN, entityId, projectId, taskId,
                allocationReference, "EMP-EDU-01", START.plusDays(1), START.plusDays(2),
                new BigDecimal("3.5"), allocationKey);
        assertEquals(firstId, projects.createResourceAllocation(ADMIN, entityId, projectId, taskId,
                allocationReference, "EMP-EDU-01", START.plusDays(1), START.plusDays(2),
                new BigDecimal("3.50"), allocationKey));

        ProjectResourceAllocation first = projects.searchResourceAllocations(ADMIN, entityId, projectId,
                "EMP-EDU-01", 0, 10).entries().getFirst();
        assertEquals(taskId, first.taskId());
        assertEquals(new BigDecimal("3.50"), first.allocatedHours());
        assertEquals("EMP-EDU-01", first.resourceReference());

        long secondId = projects.createResourceAllocation(ADMIN, entityId, projectId, taskId,
                reference("ALC"), "EMP-EDU-01", START.plusDays(1), START.plusDays(4),
                new BigDecimal("4.50"), "allocation-second:" + UUID.randomUUID());
        assertTrue(secondId != firstId);
        ProjectPage<ProjectResourceAllocation> firstPage = projects.searchResourceAllocations(ADMIN, entityId,
                projectId, "EMP-EDU-01", 0, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, projects.searchResourceAllocations(ADMIN, entityId, projectId,
                "EMP-EDU-01", 1, 1).entries().size());
        assertThrows(IllegalArgumentException.class, () -> projects.createResourceAllocation(ADMIN,
                entityId, projectId, taskId, reference("ALC"), "EMP-EDU-01", START.plusDays(1),
                START.plusDays(4), new BigDecimal("0.01"), "allocation-overflow:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createResourceAllocation(ADMIN,
                entityId, projectId, taskId, reference("ALC"), "EMP-EDU-01", START.minusDays(1),
                START, BigDecimal.ONE, "allocation-outside:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createResourceAllocation(ADMIN,
                entityId, projectId, taskId, reference("ALC"), "EMP-EDU-01", START, START,
                new BigDecimal("0.001"), "allocation-precision:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createResourceAllocation(ADMIN,
                entityId, projectId, taskId, allocationReference, "EMP-EDU-01", START.plusDays(1),
                START.plusDays(2), new BigDecimal("3.00"), "allocation-changed-key:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createResourceAllocation(ADMIN,
                entityId, projectId, taskId, reference("ALC"), "EMP-EDU-01", START.plusDays(1),
                START.plusDays(2), new BigDecimal("3.00"), allocationKey));
        assertThrows(SecurityException.class, () -> projects.createResourceAllocation(VIEWER, entityId,
                projectId, taskId, reference("ALC"), "EMP-EDU-01", START, START,
                BigDecimal.ONE, "allocation-viewer:" + UUID.randomUUID()));
        assertEquals(2, projects.searchResourceAllocations(ADMIN, entityId, projectId,
                "EMP-EDU-01", 0, 10).entries().size());
        assertTrue(projects.searchResourceAllocations(ADMIN, entityId, projectId,
                "%", 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> projects.searchResourceAllocations(ADMIN,
                newEntity(), projectId, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> projects.searchResourceAllocations(ADMIN,
                entityId, projectId, "", 0, 101));

        long completeTask = projects.addTask(ADMIN, entityId, projectId, reference("TSK"),
                "Completed task", null, START, START, BigDecimal.ONE);
        projects.changeTaskStatus(ADMIN, entityId, projectId, completeTask, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, completeTask, ProjectTaskStatus.COMPLETE);
        assertThrows(IllegalStateException.class, () -> projects.createResourceAllocation(ADMIN, entityId,
                projectId, completeTask, reference("ALC"), "EMP-EDU-02", START, START,
                BigDecimal.ONE, "allocation-complete:" + UUID.randomUUID()));
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
        assertEquals(firstId, projects.createResourceAllocation(ADMIN, entityId, projectId, taskId,
                allocationReference, "EMP-EDU-01", START.plusDays(1), START.plusDays(2),
                new BigDecimal("3.50"), allocationKey));
    }

    @Test
    void resourceAllocationWriteRollsBackWithItsProjectRecord() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "allocation-rollback:" + UUID.randomUUID());
        long taskId = projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Rollback allocation task",
                null, START, START.plusDays(2), BigDecimal.ONE);
        String allocationReference = reference("ALC");
        String key = "allocation-rollback:" + UUID.randomUUID();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            projects.createResourceAllocation(ADMIN, entityId, projectId, taskId, allocationReference,
                    "EMP-EDU-04", START, START.plusDays(1), BigDecimal.ONE, key);
            status.setRollbackOnly();
        });

        assertTrue(projects.searchResourceAllocations(ADMIN, entityId, projectId, "", 0, 10)
                .entries().isEmpty());
        assertTrue(projects.createResourceAllocation(ADMIN, entityId, projectId, taskId, allocationReference,
                "EMP-EDU-04", START, START.plusDays(1), BigDecimal.ONE, key) > 0);
    }

    @Test
    void projectChangeRequestsApplyApprovedAdjustmentsAndPreserveBaseline() {
        long entityId = newEntity();
        long customerId = customer(entityId);
        String projectReference = reference("PRJ");
        String creationKey = "change-project:" + UUID.randomUUID();
        long projectId = projects.createProject(ADMIN, entityId, projectReference, "Change request project",
                customerId, START, END, new BigDecimal("1250.00"), creationKey);
        String requestReference = reference("CRQ");
        String submissionKey = "change-submit:" + UUID.randomUUID();
        LocalDate extendedEnd = END.plusDays(14);

        ProjectChangeRequest submitted = projects.submitChangeRequest(ADMIN, entityId, projectId,
                requestReference, "Fictional customer scope extension", new BigDecimal("250.00"),
                extendedEnd, submissionKey);
        assertEquals(ProjectChangeRequestStatus.SUBMITTED, submitted.status());
        assertEquals(new BigDecimal("1250.00"), submitted.baselineBudgetAmount());
        assertEquals(END, submitted.baselineEndsOn());
        assertEquals(submitted, projects.submitChangeRequest(ADMIN, entityId, projectId, requestReference,
                "Fictional customer scope extension", new BigDecimal("250.0"), extendedEnd, submissionKey));
        assertEquals(new BigDecimal("1250.00"), projects.project(ADMIN, entityId, projectId).budgetAmount());
        assertEquals(END, projects.project(ADMIN, entityId, projectId).endsOn());
        assertThrows(IllegalStateException.class, () -> projects.submitChangeRequest(ADMIN, entityId, projectId,
                reference("CRQ"), "Second pending request", BigDecimal.ONE, extendedEnd,
                "second-pending:" + UUID.randomUUID()));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            projects.resolveChangeRequest(ADMIN, entityId, projectId, submitted.id(), true,
                    "Rolled-back approval", "change-rollback:" + UUID.randomUUID());
            status.setRollbackOnly();
        });
        assertEquals(ProjectChangeRequestStatus.SUBMITTED,
                projects.searchChangeRequests(ADMIN, entityId, projectId, requestReference, 0, 10)
                        .entries().getFirst().status());
        assertEquals(new BigDecimal("1250.00"), projects.project(ADMIN, entityId, projectId).budgetAmount());

        String approvalKey = "change-approve:" + UUID.randomUUID();
        ProjectChangeRequest approved = projects.resolveChangeRequest(ADMIN, entityId, projectId,
                submitted.id(), true, "Approved for course scenario", approvalKey);
        assertEquals(ProjectChangeRequestStatus.APPROVED, approved.status());
        assertEquals(approved, projects.resolveChangeRequest(ADMIN, entityId, projectId,
                submitted.id(), true, "Approved for course scenario", approvalKey));
        Project revised = projects.project(ADMIN, entityId, projectId);
        assertEquals(new BigDecimal("1500.00"), revised.budgetAmount());
        assertEquals(extendedEnd, revised.endsOn());
        assertEquals(new BigDecimal("1250.00"), revised.baselineBudgetAmount());
        assertEquals(END, revised.baselineEndsOn());
        assertEquals(projectId, projects.createProject(ADMIN, entityId, projectReference,
                "Change request project", customerId, START, END, new BigDecimal("1250.00"), creationKey));
        assertEquals(new BigDecimal("1500.00"), projects.costSummary(ADMIN, entityId, projectId).budgetAmount());
        assertThrows(IllegalStateException.class, () -> projects.resolveChangeRequest(ADMIN, entityId,
                projectId, submitted.id(), false, "Changed decision", "change-reject:" + UUID.randomUUID()));

        ProjectChangeRequest second = projects.submitChangeRequest(ADMIN, entityId, projectId,
                reference("CRQ"), "Fictional budget reduction", new BigDecimal("-100.00"),
                extendedEnd, "change-second:" + UUID.randomUUID());
        ProjectChangeRequest rejected = projects.resolveChangeRequest(ADMIN, entityId, projectId,
                second.id(), false, "Rejected for this test", "change-reject-second:" + UUID.randomUUID());
        assertEquals(ProjectChangeRequestStatus.REJECTED, rejected.status());
        assertEquals(revised, projects.project(ADMIN, entityId, projectId));
        ProjectPage<ProjectChangeRequest> requests = projects.searchChangeRequests(ADMIN, entityId, projectId,
                "Fictional", 0, 1);
        assertEquals(1, requests.entries().size());
        assertTrue(requests.hasNext());
        assertEquals(1, projects.searchChangeRequests(ADMIN, entityId, projectId,
                "Fictional", 1, 1).entries().size());
    }

    @Test
    void changeRequestValidationAndRoleBoundariesAreEnforced() {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "change-validation:" + UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "Missing delta", null, END.plusDays(1), "null-delta"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "Too precise", new BigDecimal("1.001"), END.plusDays(1),
                "precise-delta"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "No change", BigDecimal.ZERO, END, "no-change"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "Shorten schedule", BigDecimal.ZERO, END.minusDays(1),
                "shorten-schedule"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "Negative revised budget", new BigDecimal("-1300.00"),
                END, "negative-budget"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "Null end date", BigDecimal.ONE, null, "null-end"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entityId,
                projectId, reference("CRQ"), "   ", BigDecimal.ONE, END.plusDays(1), "blank-reason"));
        assertThrows(SecurityException.class, () -> projects.submitChangeRequest(VIEWER, entityId, projectId,
                reference("CRQ"), "Unauthorized", BigDecimal.ONE, END.plusDays(1), "viewer-request"));
        assertThrows(IllegalArgumentException.class, () -> projects.searchChangeRequests(ADMIN, entityId,
                projectId, "", 0, 101));
        assertThrows(IllegalArgumentException.class, () -> projects.searchChangeRequests(ADMIN, newEntity(),
                projectId, "", 0, 10));
    }

    @Test
    void invalidInputsAndUnknownScopedReferencesAreRejected() {
        long entityId = newEntity();
        long customerId = customer(entityId);
        String projectReference = reference("PRJ");
        String projectKey = "validation:" + UUID.randomUUID();
        long projectId = projects.createProject(ADMIN, entityId, projectReference, "Validation project",
                customerId, START, END, BigDecimal.TEN, projectKey);
        long otherProjectId = createProject(entityId, reference("PRJ"), "validation-other:" + UUID.randomUUID());

        assertThrows(IllegalArgumentException.class,
                () -> projects.project(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                "lower-case", "Invalid reference", customerId, START, END, BigDecimal.ONE,
                "invalid-reference:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), " ", customerId, START, END, BigDecimal.ONE,
                "blank-name:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Null start", customerId, null, END, BigDecimal.ONE,
                "null-start:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Null budget", customerId, START, END, null,
                "null-budget:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Large budget", customerId, START, END,
                new BigDecimal("1000000000000000000.00"), "large-budget:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Invalid key", customerId, START, END, BigDecimal.ONE, "space not allowed"));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "Null key", customerId, START, END, BigDecimal.ONE, null));
        long nonCustomerId = crm.createAccount(ADMIN, entityId, reference("CUS"), "Fictional non-customer",
                AccountType.ORGANIZATION, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                reference("PRJ"), "No customer identity", nonCustomerId, START, END, BigDecimal.ONE,
                "no-customer:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, entityId,
                projectReference, "Duplicate reference", customerId, START, END, BigDecimal.TEN,
                "duplicate-reference:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                null, "Missing reference", null, START, START, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), " ", null, START, START, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Null hours", null, START, START, null));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Negative hours", null, START, START, new BigDecimal("-1.00")));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Null end", null, START, null, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "After project", null, START, END.plusDays(1), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                reference("TSK"), "Missing parent", Long.MAX_VALUE, START, START, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.searchProjects(ADMIN, entityId,
                "", null, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> projects.searchProjects(ADMIN, entityId,
                null, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> projects.searchProjects(ADMIN, entityId,
                "x".repeat(101), null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> projects.searchProjects(ADMIN, entityId,
                "", null, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> projects.searchProjects(ADMIN, entityId,
                "", null, 0, 0));

        long taskId = task(entityId, projectId, START, START.plusDays(2));
        var planned = projects.searchTasks(ADMIN, entityId, projectId, "", 0, 10).entries().getFirst();
        assertThrows(IllegalArgumentException.class, () -> projects.addTask(ADMIN, entityId, projectId,
                planned.reference(), "Duplicate task", null, START, START, BigDecimal.ONE));
        assertEquals(planned, projects.changeTaskStatus(ADMIN, entityId, projectId, taskId,
                ProjectTaskStatus.PLANNED));
        assertThrows(IllegalStateException.class, () -> projects.changeTaskStatus(ADMIN, entityId,
                projectId, taskId, ProjectTaskStatus.COMPLETE));
        assertThrows(IllegalArgumentException.class, () -> projects.changeTaskStatus(ADMIN, entityId,
                projectId, taskId, null));
        assertThrows(IllegalArgumentException.class, () -> projects.addTaskDependency(ADMIN, entityId,
                projectId, taskId, Long.MAX_VALUE));

        String milestoneReference = reference("MIL");
        long milestoneId = projects.createMilestone(ADMIN, entityId, projectId, milestoneReference,
                "Searchable milestone", START.plusDays(1), BigDecimal.ONE);
        assertEquals(1, projects.searchMilestones(ADMIN, entityId, projectId,
                "Searchable", 0, 10).entries().size());
        assertTrue(projects.searchMilestones(ADMIN, entityId, projectId,
                "%", 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> projects.searchMilestones(ADMIN, entityId,
                projectId, "", 0, 101));
        assertThrows(IllegalArgumentException.class, () -> projects.searchMilestones(ADMIN, entityId,
                projectId, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> projects.milestoneTasks(ADMIN, entityId,
                projectId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> projects.linkMilestoneTask(ADMIN, entityId,
                projectId, milestoneId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> projects.linkMilestoneTask(ADMIN, entityId,
                projectId, milestoneId, task(entityId, otherProjectId, START, START)));
        assertThrows(IllegalStateException.class, () -> projects.acceptMilestone(ADMIN, entityId,
                projectId, milestoneId, START.plusDays(2), "No linked tasks", "no-tasks:" + UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> projects.createMilestoneBillingPreview(ADMIN,
                entityId, projectId, milestoneId, "preview-planned:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, "lower-case", "Bad reference", START, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, reference("MIL"), "Null date", null, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, reference("MIL"), "Late due date", END.plusDays(1), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, reference("MIL"), "Precise amount", START, new BigDecimal("1.001")));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, reference("MIL"), "Negative amount", START, new BigDecimal("-1.00")));
        assertThrows(IllegalArgumentException.class, () -> projects.createMilestone(ADMIN, entityId,
                projectId, milestoneReference, "Duplicate milestone", START, BigDecimal.ONE));

        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM, 0, 1, "WFEX-INVALID", "TRAVEL", START,
                BigDecimal.ONE, "EUR", "WF-APP-INVALID", "ADMIN-EDU", "invalid-source:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM, 501, 1, "WFEX-OUTSIDE", "TRAVEL", START.minusDays(1),
                BigDecimal.ONE, "EUR", "WF-APP-OUTSIDE", "ADMIN-EDU", "outside-date:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM, 502, 1, "WFEX-BLANK", " ", START,
                BigDecimal.ONE, "EUR", "WF-APP-BLANK", "ADMIN-EDU", "blank-category:" + UUID.randomUUID()));
        projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM, 503, 1,
                "WFEX-UNALLOCATED", "OVERHEAD", START, BigDecimal.ZERO, "EUR",
                "WF-APP-UNALLOCATED", "ADMIN-EDU", "unallocated-expense:" + UUID.randomUUID());
    }

    @Test
    void entityAndRoleChecksAreEnforcedOnCommandsAndReads() {
        long entityId = newEntity();
        long otherEntityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "scope:" + UUID.randomUUID());

        assertEquals(projectId, projects.project(VIEWER, entityId, projectId).id());
        assertThrows(IllegalArgumentException.class, () -> projects.project(ADMIN, otherEntityId, projectId));
        assertThrows(SecurityException.class, () -> projects.addTask(VIEWER, entityId, projectId,
                reference("TSK"), "Unauthorized task", null, START, START, BigDecimal.ONE));
    }

    @Test
    void auditAndProjectCreateRollBackTogether() {
        long entityId = newEntity();
        long customerId = customer(entityId);
        long[] projectId = new long[1];
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            projectId[0] = projects.createProject(ADMIN, entityId, reference("PRJ"), "Rollback candidate",
                    customerId, START, END, BigDecimal.ZERO, "rollback:" + UUID.randomUUID());
            status.setRollbackOnly();
        });

        assertThrows(IllegalArgumentException.class, () -> projects.project(ADMIN, entityId, projectId[0]));
    }

    @Test
    void portfolioRendersThroughThePublishedPlatformShell() throws Exception {
        mvc.perform(get("/projects").sessionAttr("persona", "admin").sessionAttr("entityId", 1L))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ks-app-shell")))
                .andExpect(view().name("projects/index"));
    }

    @Test
    void projectDetailRendersTaskAndMilestoneWorkflow() throws Exception {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "detail:" + UUID.randomUUID());
        long taskId = task(entityId, projectId, START, START.plusDays(1));
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
        long milestoneId = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL"),
                "Fictional detail milestone", START.plusDays(2), new BigDecimal("950.00"));
        projects.linkMilestoneTask(ADMIN, entityId, projectId, milestoneId, taskId);
        projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId, START.plusDays(3),
                "Fictional acceptance", "detail-accept:" + UUID.randomUUID());
        projects.createMilestoneBillingPreview(ADMIN, entityId, projectId, milestoneId,
                "detail-preview:" + UUID.randomUUID());
        projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM, 901, 1,
                "WFEX-DETAIL-901", "TRAVEL", START.plusDays(2), new BigDecimal("500.00"), "EUR",
                "WF-APP-DETAIL-901", "ADMIN-EDU", "detail-cost:" + UUID.randomUUID());

        mvc.perform(get("/projects/{id}", projectId).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("projects/detail"))
                .andExpect(content().string(containsString("ks-app-shell")))
                .andExpect(content().string(containsString("Task resource allocation")))
                .andExpect(content().string(containsString("Project change requests")))
                .andExpect(content().string(containsString("Billing eligibility snapshots")))
                .andExpect(content().string(containsString("EUR 500.00")))
                .andExpect(content().string(containsString("EUR 950.00")))
                .andExpect(content().string(containsString("EUR 450.00")));
        mvc.perform(get("/projects/{id}", projectId).sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Estimated margin"))))
                .andExpect(content().string(not(containsString("Approved cost"))));
    }

    @Test
    void resourceAllocationFormSubmitsAPlanningRecord() throws Exception {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "allocation-form:" + UUID.randomUUID());
        long taskId = projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Fictional assigned task",
                null, START, START.plusDays(4), new BigDecimal("2.00"));

        mvc.perform(post("/projects/{id}/resource-allocations", projectId)
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("taskId", Long.toString(taskId)).param("reference", reference("ALC"))
                        .param("resourceReference", "EMP-EDU-03")
                        .param("startsOn", START.plusDays(1).toString())
                        .param("endsOn", START.plusDays(2).toString())
                        .param("allocatedHours", "1.50")
                        .param("idempotencyKey", "allocation-form:" + UUID.randomUUID()))
                .andExpect(status().is3xxRedirection());
        assertEquals(1, projects.searchResourceAllocations(ADMIN, entityId, projectId,
                "EMP-EDU-03", 0, 10).entries().size());
    }

    @Test
    void changeRequestFormsSubmitAndApproveProjectAmendments() throws Exception {
        long entityId = newEntity();
        long projectId = createProject(entityId, reference("PRJ"), "change-form:" + UUID.randomUUID());
        String requestReference = reference("CRQ");

        mvc.perform(post("/projects/{id}/change-requests", projectId)
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("reference", requestReference).param("reason", "Fictional request from UI")
                        .param("budgetDelta", "25.00").param("requestedEndsOn", END.plusDays(5).toString())
                        .param("idempotencyKey", "change-form:" + UUID.randomUUID()))
                .andExpect(status().is3xxRedirection());
        ProjectChangeRequest request = projects.searchChangeRequests(ADMIN, entityId, projectId,
                requestReference, 0, 10).entries().getFirst();
        mvc.perform(post("/projects/{id}/change-requests/{requestId}/resolve", projectId, request.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                        .param("approve", "true").param("resolutionNote", "Approved from UI")
                        .param("idempotencyKey", "change-form-approval:" + UUID.randomUUID()))
                .andExpect(status().is3xxRedirection());
        assertEquals(ProjectChangeRequestStatus.APPROVED,
                projects.searchChangeRequests(ADMIN, entityId, projectId, requestReference, 0, 10)
                        .entries().getFirst().status());
        assertEquals(new BigDecimal("1275.00"), projects.project(ADMIN, entityId, projectId).budgetAmount());
    }

    private long createProject(long entityId, String projectReference, String key) {
        return projects.createProject(ADMIN, entityId, projectReference, "Fictional project " + projectReference,
                customer(entityId), START, END, new BigDecimal("1250.00"), key);
    }

    private long task(long entityId, long projectId, LocalDate startsOn, LocalDate endsOn) {
        return projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Fictional task",
                null, startsOn, endsOn, new BigDecimal("1.00"));
    }

    private long customer(long entityId) {
        String reference = reference("CUS");
        return crm.createAccount(ADMIN, entityId, reference, "Fictional Projects test customer",
                AccountType.ORGANIZATION, null, reference + "-ID", null);
    }

    private long newEntity() {
        String code = "OPS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional Projects test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
