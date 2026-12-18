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
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Projects-owned cost snapshots without asserting authority for Workforce source approvals. */
@SpringBootTest(classes = ProjectsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:projects_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class ProjectsCostSnapshotRegressionTest {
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

    /** Checks replay, conflict, entity/currency isolation and persisted cost rollups. */
    @Test
    void timeAndExpenseSnapshotsReplayExactlyAndRemainEntityAndCurrencyScoped() {
        long euroEntity = newEntity("EUR");
        long euroProject = createProject(euroEntity);
        long euroTask = task(euroEntity, euroProject);
        String timeKey = "snapshot-time:" + UUID.randomUUID();
        ProjectCostSnapshot time = timeSnapshot(euroEntity, euroProject, euroTask, 901, 1,
                "WFTS-EDU-901", new BigDecimal("5.00"), new BigDecimal("400.00"), "EUR", timeKey);

        assertEquals(ProjectCostSnapshotType.TIME, time.type());
        assertEquals("WFTS-EDU-901", time.sourceReference());
        assertEquals("WF-APP-901", time.approvalReference());
        assertEquals("ADMIN-EDU", time.approvedBy());
        assertEquals("EMP-EDU-01", time.resourceReference());
        assertEquals(time, timeSnapshot(euroEntity, euroProject, euroTask, 901, 1,
                "WFTS-EDU-901", new BigDecimal("5.0"), new BigDecimal("400.0"), "EUR", timeKey));
        assertThrows(IllegalArgumentException.class, () -> timeSnapshot(euroEntity, euroProject, euroTask,
                901, 1, "WFTS-EDU-901", new BigDecimal("5.00"), new BigDecimal("401.00"), "EUR", timeKey));
        assertThrows(IllegalArgumentException.class, () -> timeSnapshot(euroEntity, euroProject, euroTask,
                901, 1, "WFTS-EDU-901", new BigDecimal("5.00"), new BigDecimal("400.00"), "EUR",
                "snapshot-time-duplicate:" + UUID.randomUUID()));

        String expenseKey = "snapshot-expense:" + UUID.randomUUID();
        ProjectCostSnapshot expense = expenseSnapshot(euroEntity, euroProject, euroTask, 902, 1,
                "WFEX-EDU-902", new BigDecimal("120.00"), "EUR", expenseKey);
        assertEquals(ProjectCostSnapshotType.EXPENSE, expense.type());
        assertEquals(expense, expenseSnapshot(euroEntity, euroProject, euroTask, 902, 1,
                "WFEX-EDU-902", new BigDecimal("120.0"), "EUR", expenseKey));
        assertThrows(IllegalArgumentException.class, () -> expenseSnapshot(euroEntity, euroProject, euroTask,
                902, 1, "WFEX-EDU-902", new BigDecimal("121.00"), "EUR", expenseKey));
        assertThrows(IllegalArgumentException.class, () -> expenseSnapshot(euroEntity, euroProject, euroTask,
                902, 1, "WFEX-EDU-902", new BigDecimal("120.00"), "EUR",
                "snapshot-expense-duplicate:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> expenseSnapshot(euroEntity, euroProject, euroTask,
                903, 1, "WFEX-EDU-903", new BigDecimal("10.00"), "GBP",
                "snapshot-wrong-currency:" + UUID.randomUUID()));

        var euroSummary = projects.costSummary(ADMIN, euroEntity, euroProject);
        assertEquals(new BigDecimal("520.00"), euroSummary.approvedCostAmount());
        assertEquals(new BigDecimal("-730.00"), euroSummary.budgetVariance());
        assertEquals(new BigDecimal("730.00"), euroSummary.remainingBudget());
        assertEquals(BigDecimal.ZERO.setScale(2), euroSummary.acceptedMilestoneAmount());
        assertEquals(new BigDecimal("-520.00"), euroSummary.estimatedMargin());
        assertEquals(2, euroSummary.snapshotCount());
        assertEquals("EUR", euroSummary.currency());
        var euroSnapshots = projects.searchCostSnapshots(ADMIN, euroEntity, euroProject, 0, 10).entries();
        assertEquals(2, euroSnapshots.size());
        assertTrue(euroSnapshots.contains(time));
        assertTrue(euroSnapshots.contains(expense));

        long poundEntity = newEntity("GBP");
        long poundProject = createProject(poundEntity);
        long poundTask = task(poundEntity, poundProject);
        ProjectCostSnapshot poundTime = timeSnapshot(poundEntity, poundProject, poundTask, 901, 1,
                "WFTS-EDU-901", new BigDecimal("2.00"), new BigDecimal("50.00"), "GBP", timeKey);
        var poundSummary = projects.costSummary(ADMIN, poundEntity, poundProject);
        assertEquals(new BigDecimal("50.00"), poundSummary.approvedCostAmount());
        assertEquals(new BigDecimal("-1200.00"), poundSummary.budgetVariance());
        assertEquals(new BigDecimal("1200.00"), poundSummary.remainingBudget());
        assertEquals(new BigDecimal("-50.00"), poundSummary.estimatedMargin());
        assertEquals(1, poundSummary.snapshotCount());
        assertEquals("GBP", poundSummary.currency());
        assertEquals(poundTime, projects.searchCostSnapshots(ADMIN, poundEntity, poundProject, 0, 10)
                .entries().getFirst());

        assertThrows(IllegalArgumentException.class, () -> projects.costSummary(ADMIN, poundEntity, euroProject));
        assertThrows(IllegalArgumentException.class,
                () -> projects.searchCostSnapshots(ADMIN, poundEntity, euroProject, 0, 10));
        assertThrows(SecurityException.class, () -> projects.costSummary(VIEWER, euroEntity, euroProject));
        assertThrows(SecurityException.class, () -> projects.searchCostSnapshots(VIEWER, euroEntity, euroProject,
                0, 10));
        assertThrows(SecurityException.class, () -> projects.recordApprovedTimeSnapshot(VIEWER, euroEntity,
                euroProject, euroTask, ProjectCostSourceKind.TIME_ENTRY, 904, 1, "WFTS-VIEWER-904", "EMP-EDU-01", START.plusDays(2),
                BigDecimal.ONE, BigDecimal.ONE, "EUR", "WF-APP-904", "ADMIN-EDU", "viewer-snapshot"));
    }

    /** Confirms signed corrections replay while remaining bounded by original time and expense rows. */
    @Test
    void signedCorrectionsReplayAndCannotExceedOriginalHoursOrCost() {
        long entityId = newEntity("EUR");
        long projectId = createProject(entityId);
        long taskId = task(entityId, projectId);
        ProjectCostSnapshot time = timeSnapshot(entityId, projectId, taskId, 911, 1,
                "WFTS-EDU-911", new BigDecimal("5.00"), new BigDecimal("400.00"), "EUR",
                "correction-time-source:" + UUID.randomUUID());
        ProjectCostSnapshot expense = expenseSnapshot(entityId, projectId, taskId, 912, 1,
                "WFEX-EDU-912", new BigDecimal("120.00"), "EUR", "correction-expense-source:" + UUID.randomUUID());

        String timeKey = "time-correction:" + UUID.randomUUID();
        ProjectCostSnapshot timeCorrection = correction(entityId, projectId, time, 913, "WFTS-COR-EDU-913",
                new BigDecimal("-2.00"), new BigDecimal("-160.00"), timeKey);
        assertEquals(ProjectCostSnapshotType.CORRECTION, timeCorrection.type());
        assertEquals(timeCorrection, correction(entityId, projectId, time, 913, "WFTS-COR-EDU-913",
                new BigDecimal("-2.0"), new BigDecimal("-160.0"), timeKey));

        String expenseKey = "expense-correction:" + UUID.randomUUID();
        ProjectCostSnapshot expenseCorrection = correction(entityId, projectId, expense, 914,
                "WFEX-COR-EDU-914", BigDecimal.ZERO, new BigDecimal("-20.00"), expenseKey);
        assertEquals(expenseCorrection, correction(entityId, projectId, expense, 914,
                "WFEX-COR-EDU-914", BigDecimal.ZERO, new BigDecimal("-20.0"), expenseKey));

        var corrected = projects.costSummary(ADMIN, entityId, projectId);
        assertEquals(new BigDecimal("340.00"), corrected.approvedCostAmount());
        assertEquals(new BigDecimal("-910.00"), corrected.budgetVariance());
        assertEquals(new BigDecimal("910.00"), corrected.remainingBudget());
        assertEquals(new BigDecimal("-340.00"), corrected.estimatedMargin());
        assertEquals(4, corrected.snapshotCount());

        assertThrows(IllegalArgumentException.class, () -> correction(entityId, projectId, time,
                915, "WFTS-COR-EDU-915", new BigDecimal("-4.00"), new BigDecimal("-50.00"),
                "time-over-correction:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> correction(entityId, projectId, expense,
                916, "WFEX-COR-EDU-916", BigDecimal.ZERO, new BigDecimal("-101.00"),
                "expense-over-correction:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> correction(entityId, projectId, timeCorrection,
                917, "WFTS-COR-EDU-917", new BigDecimal("-1.00"), new BigDecimal("-1.00"),
                "correction-of-correction:" + UUID.randomUUID()));
        assertEquals(4, projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10).entries().size());
        assertEquals(new BigDecimal("340.00"), projects.costSummary(ADMIN, entityId, projectId)
                .approvedCostAmount());
    }

    /** Verifies rollback releases snapshot/source keys and leaves the cost summary unchanged. */
    @Test
    void snapshotAndCostSummaryRollBackTogetherAndSourceCanBeRetried() {
        long entityId = newEntity("EUR");
        long projectId = createProject(entityId);
        long taskId = task(entityId, projectId);
        String key = "snapshot-rollback:" + UUID.randomUUID();
        ProjectCostSnapshot[] rolledBack = new ProjectCostSnapshot[1];

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            rolledBack[0] = expenseSnapshot(entityId, projectId, taskId, 921, 1,
                    "WFEX-EDU-921", new BigDecimal("123.45"), "EUR", key);
            status.setRollbackOnly();
        });
        assertTrue(rolledBack[0].id() > 0);
        assertTrue(projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10).entries().isEmpty());
        assertEquals(BigDecimal.ZERO.setScale(2), projects.costSummary(ADMIN, entityId, projectId)
                .approvedCostAmount());
        assertEquals(0, projects.costSummary(ADMIN, entityId, projectId).snapshotCount());

        ProjectCostSnapshot committed = expenseSnapshot(entityId, projectId, taskId, 921, 1,
                "WFEX-EDU-921", new BigDecimal("123.45"), "EUR", key);
        assertEquals(committed, projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10)
                .entries().getFirst());
        assertEquals(new BigDecimal("123.45"), projects.costSummary(ADMIN, entityId, projectId)
                .approvedCostAmount());
        assertEquals(1, projects.costSummary(ADMIN, entityId, projectId).snapshotCount());
    }

    @Test
    void sameNumericSourceIdsOfDifferentKindsCoexistAndStayDistinct() {
        long entityId = newEntity("EUR");
        long projectId = createProject(entityId);
        long taskId = task(entityId, projectId);
        String timeKey = "same-id-time:" + UUID.randomUUID();
        String expenseKey = "same-id-expense:" + UUID.randomUUID();
        ProjectCostSnapshot time = timeSnapshot(entityId, projectId, taskId, 441, 441,
                "WT-441", new BigDecimal("2.25"), new BigDecimal("90.00"), "EUR", timeKey);
        ProjectCostSnapshot expense = expenseSnapshot(entityId, projectId, taskId, 441, 441,
                "WC-441", new BigDecimal("30.00"), "EUR", expenseKey);

        assertEquals(ProjectCostSourceKind.TIME_ENTRY, time.sourceKind());
        assertEquals(ProjectCostSourceKind.EXPENSE_CLAIM, expense.sourceKind());
        assertNotEquals(time.id(), expense.id());
        // Exact replays return their own snapshot, not the other kind's.
        assertEquals(time, timeSnapshot(entityId, projectId, taskId, 441, 441,
                "WT-441", new BigDecimal("2.25"), new BigDecimal("90.00"), "EUR", timeKey));
        assertEquals(expense, expenseSnapshot(entityId, projectId, taskId, 441, 441,
                "WC-441", new BigDecimal("30.00"), "EUR", expenseKey));
        // Same-kind duplicates under a second key and reuse of a key for another kind conflict.
        assertThrows(IllegalArgumentException.class, () -> timeSnapshot(entityId, projectId, taskId, 441, 441,
                "WT-441", new BigDecimal("2.25"), new BigDecimal("90.00"), "EUR", "other:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> expenseSnapshot(entityId, projectId, taskId, 441, 441,
                "WC-441", new BigDecimal("30.00"), "EUR", "other:" + UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> expenseSnapshot(entityId, projectId, taskId, 441, 441,
                "WT-441", new BigDecimal("30.00"), "EUR", timeKey));
        // A correction has its own source identity even when its numbers equal an original's.
        ProjectCostSnapshot correction = correction(entityId, projectId, time, 441, "WTC-441",
                new BigDecimal("-1.00"), new BigDecimal("-40.00"), "same-id-correction:" + UUID.randomUUID());
        assertEquals(ProjectCostSourceKind.CORRECTION, correction.sourceKind());
        assertEquals(3, projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10).entries().size());
        assertEquals(new BigDecimal("80.00"), projects.costSummary(ADMIN, entityId, projectId)
                .approvedCostAmount());
        // The same numeric IDs remain independent in another entity.
        long otherEntity = newEntity("EUR");
        long otherProject = createProject(otherEntity);
        assertEquals(ProjectCostSourceKind.EXPENSE_CLAIM, expenseSnapshot(otherEntity, otherProject,
                task(otherEntity, otherProject), 441, 441, "WC-441", new BigDecimal("30.00"), "EUR",
                expenseKey).sourceKind());
    }

    @Test
    void commandsRejectMismatchedOrMissingSourceKindWithoutWriting() {
        long entityId = newEntity("EUR");
        long projectId = createProject(entityId);
        long taskId = task(entityId, projectId);
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN, entityId,
                projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 1, 1, "WT-1", "EMP-EDU-01",
                START.plusDays(2), BigDecimal.ONE, BigDecimal.ONE, "EUR", "WF-APP-1", "ADMIN-EDU", "k1"));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedTimeSnapshot(ADMIN, entityId,
                projectId, taskId, null, 1, 1, "WT-1", "EMP-EDU-01", START.plusDays(2), BigDecimal.ONE,
                BigDecimal.ONE, "EUR", "WF-APP-1", "ADMIN-EDU", "k2"));
        assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN, entityId,
                projectId, taskId, ProjectCostSourceKind.CORRECTION, 1, 1, "WC-1", "TRAVEL", START.plusDays(3),
                BigDecimal.ONE, "EUR", "WF-APP-1", "ADMIN-EDU", "k3"));
        assertTrue(projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10).entries().isEmpty());
    }

    private ProjectCostSnapshot timeSnapshot(long entityId, long projectId, long taskId,
                                             long documentId, long lineId, String sourceReference,
                                             BigDecimal hours, BigDecimal cost, String currency, String key) {
        return projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId, taskId, ProjectCostSourceKind.TIME_ENTRY, documentId, lineId,
                sourceReference, "EMP-EDU-01", START.plusDays(2), hours, cost, currency,
                "WF-APP-" + documentId, "ADMIN-EDU", key);
    }

    private ProjectCostSnapshot expenseSnapshot(long entityId, long projectId, Long taskId,
                                                long documentId, long lineId, String sourceReference,
                                                BigDecimal amount, String currency, String key) {
        return projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, documentId, lineId,
                sourceReference, "TRAVEL", START.plusDays(3), amount, currency,
                "WF-APP-" + documentId, "ADMIN-EDU", key);
    }

    private ProjectCostSnapshot correction(long entityId, long projectId, ProjectCostSnapshot original,
                                            long documentId, String sourceReference, BigDecimal hours,
                                            BigDecimal amount, String key) {
        return projects.recordApprovedCostCorrection(ADMIN, entityId, projectId, original.id(), documentId, 1,
                sourceReference, "WF-APP-" + documentId, "ADMIN-EDU", hours, amount, key);
    }

    private long createProject(long entityId) {
        String reference = reference("PRJ");
        return projects.createProject(ADMIN, entityId, reference, "Fictional snapshot project",
                customer(entityId), START, END, new BigDecimal("1250.00"), "project:" + UUID.randomUUID());
    }

    private long task(long entityId, long projectId) {
        return projects.addTask(ADMIN, entityId, projectId, reference("TSK"), "Fictional snapshot task",
                null, START, END, new BigDecimal("8.00"));
    }

    private long customer(long entityId) {
        String reference = reference("CUS");
        return crm.createAccount(ADMIN, entityId, reference, "Fictional snapshot customer",
                AccountType.ORGANIZATION, null, reference + "-ID", null);
    }

    private long newEntity(String currency) {
        String code = "OPS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional snapshot entity", currency);
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
