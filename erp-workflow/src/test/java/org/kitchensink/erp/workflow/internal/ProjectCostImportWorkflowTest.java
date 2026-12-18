// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workflow.api.ProjectCostImportWorkflowService;
import org.kitchensink.erp.workflow.api.ProjectExpenseImport;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseClaim;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies atomic, idempotent import of approved Workforce expense claims into Projects through Workflow. */
@SpringBootTest(classes = ProjectCostImportTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProjectCostImportWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2030, 6, 1);
    private static final LocalDate END = LocalDate.of(2030, 6, 30);
    private static final LocalDate INCURRED = LocalDate.of(2030, 6, 10);
    private static final BigDecimal AMOUNT = new BigDecimal("42.50");
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private ProjectsService projects;
    @Autowired private WorkforceService workforce;
    @Autowired private ProjectCostImportWorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long entityId;
    private long employeeId;
    private long projectId;
    private long taskId;

    /** Registers an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", ProjectCostImportWorkflowTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates a fresh EUR entity with an employee, an active project and one task. */
    @BeforeEach
    void setUpEntity() {
        ProjectCostImportTestApplication.clearFault();
        suffix = Integer.toString(RUN.incrementAndGet());
        entityId = entity("PCI" + suffix);
        employeeId = employee(entityId);
        projectId = project(entityId, "PRJ");
        taskId = task(entityId, projectId, "TSK");
    }

    /** Never leaves an armed fault for another test. */
    @AfterEach
    void disarmFault() {
        ProjectCostImportTestApplication.clearFault();
    }

    /** An approved claim becomes one typed Projects snapshot with exact source evidence; retries are no-ops. */
    @Test
    void importsApprovedClaimOnceWithExactSourceEvidence() {
        WorkforceExpenseClaim claim = approvedClaim("A", INCURRED, AMOUNT);
        int auditsBefore = auditCount();

        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, "pci-a-" + suffix);

        ProjectCostSnapshot snapshot = imported.snapshot();
        assertEquals(ProjectCostSnapshotType.EXPENSE, snapshot.type());
        assertEquals(ProjectCostSourceKind.EXPENSE_CLAIM, snapshot.sourceKind());
        assertEquals(claim.id(), snapshot.sourceDocumentId());
        assertEquals(claim.id(), snapshot.sourceLineId());
        assertEquals(claim.reference(), snapshot.sourceReference());
        assertEquals(claim.reference(), snapshot.approvalReference());
        assertEquals("admin", claim.decidedBy());
        assertEquals("ADMIN", snapshot.approvedBy());
        assertEquals(claim.decidedBy(), snapshot.approvedBy().toLowerCase(Locale.ROOT));
        assertEquals("TRAVEL", snapshot.description());
        assertEquals(INCURRED, snapshot.serviceDate());
        assertEquals(AMOUNT, snapshot.amount());
        assertEquals("EUR", snapshot.currency());
        assertNull(snapshot.quantity());
        assertEquals(projectId, snapshot.projectId());
        assertEquals(taskId, snapshot.taskId());
        assertEquals(claim.reference(), imported.claimReference());
        assertEquals(ADMIN.id(), imported.importedBy());
        // Projects audits the snapshot it records; Workflow audits the coordinated import.
        assertEquals(auditsBefore + 2, auditCount());
        assertTrue(platform.audit(ADMIN).stream().anyMatch(entry -> entry.toString().contains(
                "Project cost snapshot " + snapshot.id() + " recorded")));
        assertTrue(platform.audit(ADMIN).stream().anyMatch(entry -> entry.toString().contains(
                "expense claim " + claim.reference() + " (" + claim.id() + ")")));

        assertEquals(imported, workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, "pci-a-" + suffix));
        assertEquals(imported, workflow.projectExpenseImport(ADMIN, entityId, claim.id()).orElseThrow());
        assertEquals(List.of(snapshot), snapshots(projectId));
        assertEquals(auditsBefore + 2, auditCount());
        assertEquals(WorkforceApprovalStatus.APPROVED, claim(claim.id()).status());
    }

    /** A claim decided by another Platform persona maps that actual decider, not the importing actor. */
    @Test
    void mapsTheActualDeciderNotTheImportingActor() {
        String deciderId = "workflow_bot-2";
        platform.createLocalPersona(ADMIN, deciderId, "Workflow Bot Two", Actor.Role.ADMIN);
        Actor decider = new Actor(deciderId, Actor.Role.ADMIN);
        WorkforceExpenseClaim submitted = submittedClaim(entityId, employeeId, "BOT", INCURRED, AMOUNT);
        WorkforceExpenseClaim claim = workforce.decideExpenseClaim(decider, entityId, submitted.id(),
                WorkforceApprovalStatus.APPROVED, "Approved by the second fictional administrator.");

        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, "pci-b-" + suffix);

        assertEquals(deciderId, claim.decidedBy());
        assertEquals("WORKFLOW_BOT-2", imported.snapshot().approvedBy());
        assertEquals(deciderId, imported.snapshot().approvedBy().toLowerCase(Locale.ROOT));
        assertEquals(ADMIN.id(), imported.importedBy());
        assertEquals(imported, workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, "pci-b-" + suffix));
        assertEquals(List.of(imported.snapshot()), snapshots(projectId));
    }

    /** The contract test vector maps exactly and reverses; malformed deciders are rejected, not repaired. */
    @Test
    void approverMappingFollowsTheAcceptedContractVector() {
        for (String decidedBy : List.of("admin", "workflow_bot-2", "a_9", "0", "a".repeat(40))) {
            String approvedBy = ProjectCostImportWorkflowServiceImpl.approvedBy(decidedBy);
            assertEquals(decidedBy.toUpperCase(Locale.ROOT), approvedBy);
            assertEquals(decidedBy, approvedBy.toLowerCase(Locale.ROOT));
        }
        assertEquals("ADMIN", ProjectCostImportWorkflowServiceImpl.approvedBy("admin"));
        assertEquals("WORKFLOW_BOT-2", ProjectCostImportWorkflowServiceImpl.approvedBy("workflow_bot-2"));
        assertEquals("A_9", ProjectCostImportWorkflowServiceImpl.approvedBy("a_9"));
        for (String malformed : Arrays.asList(null, "", "Admin", "ADMIN", "-admin", "_admin", " admin",
                "admin ", "ad min", "admin.ops", "a".repeat(41))) {
            assertThrows(IllegalArgumentException.class,
                    () -> ProjectCostImportWorkflowServiceImpl.approvedBy(malformed), String.valueOf(malformed));
        }
    }

    /** The task is optional; without it the snapshot is project-level. */
    @Test
    void importsWithoutTaskAtProjectLevel() {
        WorkforceExpenseClaim claim = approvedClaim("N", END, new BigDecimal("0.01"));
        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, null, "pci-n-" + suffix);
        assertNull(imported.taskId());
        assertNull(imported.snapshot().taskId());
        assertEquals(new BigDecimal("0.01"), imported.snapshot().amount());
        assertEquals(END, imported.snapshot().serviceDate());
    }

    /** Changed target or key, and a key reused for another claim, reject without writes. */
    @Test
    void conflictingRetriesRejectWithoutWrites() {
        WorkforceExpenseClaim claim = approvedClaim("C1", INCURRED, AMOUNT);
        WorkforceExpenseClaim other = approvedClaim("C2", INCURRED, AMOUNT);
        long otherProjectId = project(entityId, "PRJ2");
        String key = "pci-c-" + suffix;
        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, key);
        int auditsBefore = auditCount();

        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), otherProjectId, null, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, null, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, key + "-other"));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, other.id(), projectId, taskId, key));

        assertEquals(imported, workflow.projectExpenseImport(ADMIN, entityId, claim.id()).orElseThrow());
        assertTrue(workflow.projectExpenseImport(ADMIN, entityId, other.id()).isEmpty());
        assertEquals(List.of(imported.snapshot()), snapshots(projectId));
        assertTrue(snapshots(otherProjectId).isEmpty());
        assertEquals(auditsBefore, auditCount());
        assertEquals(1, linkCount());
    }

    /** Unapproved, unknown, foreign and out-of-range sources or targets reject before any write. */
    @Test
    void ineligibleSourcesAndTargetsRejectWithoutWrites() {
        WorkforceExpenseClaim submitted = submittedClaim("S", INCURRED, AMOUNT);
        WorkforceExpenseClaim rejected = workforce.decideExpenseClaim(ADMIN, entityId,
                submittedClaim("R", INCURRED, AMOUNT).id(), WorkforceApprovalStatus.REJECTED, "Not project work.");
        WorkforceExpenseClaim approved = approvedClaim("OK", INCURRED, AMOUNT);
        long foreignEntityId = entity("PCIF" + suffix);
        long foreignClaimId = approvedClaim(foreignEntityId, employee(foreignEntityId), "F", INCURRED, AMOUNT).id();
        long foreignProjectId = project(foreignEntityId, "FPRJ");
        long otherProjectTaskId = task(entityId, project(entityId, "PRJ3"), "TSK3");
        WorkforceExpenseClaim early = approvedClaim("E", START.minusDays(1), AMOUNT);
        int auditsBefore = auditCount();
        String key = "pci-x-" + suffix;

        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, submitted.id(), projectId, taskId, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, rejected.id(), projectId, taskId, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, 9_999_999L, projectId, taskId, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, foreignClaimId, projectId, taskId, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, approved.id(), foreignProjectId, null, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, approved.id(), projectId, otherProjectTaskId, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, early.id(), projectId, taskId, key));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, approved.id(), projectId, taskId, "bad key!"));
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, 0, projectId, taskId, key));
        assertThrows(SecurityException.class, () -> workflow.importApprovedExpenseClaim(
                VIEWER, entityId, approved.id(), projectId, taskId, key));
        assertThrows(SecurityException.class,
                () -> workflow.projectExpenseImport(VIEWER, entityId, approved.id()));

        assertTrue(snapshots(projectId).isEmpty());
        assertEquals(0, linkCount());
        assertEquals(auditsBefore, auditCount());
        assertEquals(approved.id(), workflow.importApprovedExpenseClaim(
                ADMIN, entityId, approved.id(), projectId, taskId, key).claimId());
    }

    /** A same-numbered TIME_ENTRY snapshot is a distinct typed source; a same-kind duplicate rejects. */
    @Test
    void typedSourceKindKeepsSameNumberedSourcesDistinct() {
        WorkforceExpenseClaim claim = approvedClaim("T", INCURRED, AMOUNT);
        ProjectCostSnapshot timeSnapshot = projects.recordApprovedTimeSnapshot(ADMIN, entityId, projectId, taskId,
                ProjectCostSourceKind.TIME_ENTRY, claim.id(), claim.id(), "WT-FIXTURE-" + suffix,
                "EMP-FIXTURE", INCURRED, new BigDecimal("1.00"), new BigDecimal("10.00"), "EUR",
                "WT-FIXTURE-" + suffix, "ADMIN", "pci-time-" + suffix);

        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, "pci-t-" + suffix);
        assertEquals(ProjectCostSourceKind.EXPENSE_CLAIM, imported.snapshot().sourceKind());
        assertEquals(List.of(timeSnapshot, imported.snapshot()), snapshots(projectId));

        WorkforceExpenseClaim direct = approvedClaim("D", INCURRED, AMOUNT);
        projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM,
                direct.id(), direct.id(), direct.reference(), direct.category(), direct.incurredOn(),
                direct.amount(), direct.currency(), direct.reference(), direct.decidedBy().toUpperCase(Locale.ROOT),
                "pci-direct-" + suffix);
        assertThrows(IllegalArgumentException.class, () -> workflow.importApprovedExpenseClaim(
                ADMIN, entityId, direct.id(), projectId, null, "pci-d-" + suffix));
        assertTrue(workflow.projectExpenseImport(ADMIN, entityId, direct.id()).isEmpty());
        assertEquals(3, snapshots(projectId).size());
    }

    /** A failure after the Projects snapshot or the audit event rolls every write back; retry then succeeds. */
    @Test
    void participantFailuresRollBackThenRetrySucceeds() {
        WorkforceExpenseClaim claim = approvedClaim("F", INCURRED, AMOUNT);
        int auditsBefore = auditCount();
        String key = "pci-f-" + suffix;
        for (String method : List.of("recordApprovedExpenseSnapshot", "recordAuditEvent")) {
            ProjectCostImportTestApplication.failAfter(method);
            assertThrows(IllegalStateException.class, () -> workflow.importApprovedExpenseClaim(
                    ADMIN, entityId, claim.id(), projectId, taskId, key), method);
            assertTrue(snapshots(projectId).isEmpty(), method);
            assertTrue(workflow.projectExpenseImport(ADMIN, entityId, claim.id()).isEmpty(), method);
            assertEquals(0, linkCount(), method);
            assertEquals(auditsBefore, auditCount(), method);
            assertEquals(WorkforceApprovalStatus.APPROVED, claim(claim.id()).status(), method);
        }
        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, key);
        assertEquals(List.of(imported.snapshot()), snapshots(projectId));
        assertEquals(auditsBefore + 2, auditCount());
    }

    /** Concurrent identical imports converge on one snapshot and one link. */
    @Test
    void concurrentIdenticalImportsConverge() throws Exception {
        WorkforceExpenseClaim claim = approvedClaim("P", INCURRED, AMOUNT);
        String key = "pci-p-" + suffix;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<ProjectExpenseImport> first = CompletableFuture.supplyAsync(
                    () -> importAfter(start, claim.id(), key), executor);
            CompletableFuture<ProjectExpenseImport> second = CompletableFuture.supplyAsync(
                    () -> importAfter(start, claim.id(), key), executor);
            start.countDown();
            ProjectExpenseImport imported = first.get(30, TimeUnit.SECONDS);
            assertEquals(imported, second.get(30, TimeUnit.SECONDS));
            assertEquals(List.of(imported.snapshot()), snapshots(projectId));
            assertEquals(1, linkCount());
        } finally {
            executor.shutdownNow();
        }
    }

    /** Committed links and snapshots survive reopening the file-H2 database. */
    @Test
    void importSurvivesFileDatabaseReload() {
        WorkforceExpenseClaim claim = approvedClaim("L", INCURRED, AMOUNT);
        ProjectExpenseImport imported = workflow.importApprovedExpenseClaim(
                ADMIN, entityId, claim.id(), projectId, taskId, "pci-l-" + suffix);

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ProjectCostImportTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl(), "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off").run()) {
            ProjectCostImportWorkflowService reloadedWorkflow =
                    reloaded.getBean(ProjectCostImportWorkflowService.class);
            assertEquals(imported, reloadedWorkflow.projectExpenseImport(ADMIN, entityId, claim.id()).orElseThrow());
            assertEquals(imported, reloadedWorkflow.importApprovedExpenseClaim(
                    ADMIN, entityId, claim.id(), projectId, taskId, "pci-l-" + suffix));
        }
    }

    private ProjectExpenseImport importAfter(CountDownLatch start, long claimId, String key) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release concurrent imports.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to import.", exception);
        }
        return workflow.importApprovedExpenseClaim(ADMIN, entityId, claimId, projectId, taskId, key);
    }

    private long entity(String code) {
        platform.createLegalEntity(ADMIN, code, "Fictional project cost entity " + code, "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private long employee(long ownerEntityId) {
        long teamId = workforce.createTeam(ADMIN, ownerEntityId, "PCI-TEAM-" + suffix, "Fictional team " + suffix);
        return workforce.createEmployee(ADMIN, ownerEntityId, teamId, "PCI-EMP-" + suffix,
                "Fictional employee " + suffix, new BigDecimal("20.0000"), 20);
    }

    private long project(long ownerEntityId, String code) {
        String reference = "PCI-" + code + "-" + suffix;
        long customerId = crm.createAccount(ADMIN, ownerEntityId, reference + "-CUS", "Fictional customer",
                AccountType.ORGANIZATION, null, reference + "-ID", null);
        return projects.createProject(ADMIN, ownerEntityId, reference, "Fictional cost project", customerId,
                START, END, new BigDecimal("1000.00"), "project:" + reference);
    }

    private long task(long ownerEntityId, long ownerProjectId, String code) {
        return projects.addTask(ADMIN, ownerEntityId, ownerProjectId, "PCI-" + code + "-" + suffix,
                "Fictional task", null, START, END, new BigDecimal("8.00"));
    }

    private WorkforceExpenseClaim submittedClaim(String code, LocalDate incurredOn, BigDecimal amount) {
        return submittedClaim(entityId, employeeId, code, incurredOn, amount);
    }

    private WorkforceExpenseClaim submittedClaim(long ownerEntityId, long ownerEmployeeId, String code,
                                                 LocalDate incurredOn, BigDecimal amount) {
        String reference = "PCI-EXP-" + code + "-" + suffix;
        return workforce.submitExpenseClaim(ADMIN, ownerEntityId, ownerEmployeeId, reference, incurredOn, "TRAVEL",
                "Fictional project travel", reference + "-RCPT", amount, reference + "-KEY");
    }

    private WorkforceExpenseClaim approvedClaim(String code, LocalDate incurredOn, BigDecimal amount) {
        return approvedClaim(entityId, employeeId, code, incurredOn, amount);
    }

    private WorkforceExpenseClaim approvedClaim(long ownerEntityId, long ownerEmployeeId, String code,
                                                LocalDate incurredOn, BigDecimal amount) {
        WorkforceExpenseClaim submitted = submittedClaim(ownerEntityId, ownerEmployeeId, code, incurredOn, amount);
        return workforce.decideExpenseClaim(ADMIN, ownerEntityId, submitted.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional project expense approved.");
    }

    private WorkforceExpenseClaim claim(long claimId) {
        return workforce.expenseClaims(ADMIN, entityId).stream()
                .filter(claim -> claim.id() == claimId).findFirst().orElseThrow();
    }

    private List<ProjectCostSnapshot> snapshots(long ownerProjectId) {
        return projects.searchCostSnapshots(ADMIN, entityId, ownerProjectId, 0, 100).entries();
    }

    private int linkCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_project_expense_import WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private int auditCount() {
        return platform.audit(ADMIN).size();
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("project-cost-import").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }
}
