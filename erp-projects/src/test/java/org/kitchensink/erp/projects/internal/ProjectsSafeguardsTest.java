// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectChangeRequestStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;

/** PRJ-005/012/014 committed transactions, concurrent replay and failure recovery. */
@SpringBootTest(classes = ProjectsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:projects_safeguards;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration"
})
class ProjectsSafeguardsTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2028, 2, 1);
    private static final LocalDate END = LocalDate.of(2028, 11, 30);
    @Autowired private ProjectsService projects;
    @Autowired private CrmService crm;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private PlatformService platform;

    /** Exact duplicates serialize; invalid graph changes leave committed history unchanged. */
    @Test
    void dependencyReplaySerializesAndCannotCrossProjectOrEntityBoundaries() throws Exception {
        long project = project("GRAPH");
        long first = task(project, "FIRST", 0);
        long second = task(project, "SECOND", 1);
        long third = task(project, "THIRD", 2);
        var ids = concurrently(() -> projects.addTaskDependency(ADMIN, 1, project, first, second));
        assertEquals(ids.getFirst(), ids.getLast());
        assertEquals(1, count("projects_task_dependency", project));
        projects.addTaskDependency(ADMIN, 1, project, second, third);
        long sameDay = task(project, "SAME-DAY", 0);
        int history = count("projects_history", project);
        int audit = audits();
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, 1, project, third, first));
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, 1, project, first, first));
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, 1, project, first, sameDay));
        long otherProject = project("OTHER");
        long foreignTask = task(otherProject, "FOREIGN", 4);
        assertThrows(IllegalArgumentException.class,
                () -> projects.addTaskDependency(ADMIN, 1, project, first, foreignTask));
        long entity = otherEntity();
        assertThrows(IllegalArgumentException.class,
                () -> projects.addTaskDependency(ADMIN, entity, project, first, second));
        assertThrows(IllegalArgumentException.class,
                () -> projects.taskDependencies(ADMIN, entity, project));
        assertThrows(SecurityException.class,
                () -> projects.addTaskDependency(VIEWER, 1, project, first, second));
        assertEquals(history, count("projects_history", project));
        // Other project/entity setup legitimately writes audit rows; rejected graph writes do not.
        int beforeReplay = audits();
        assertEquals(ids.getFirst(), projects.addTaskDependency(ADMIN, 1, project, first, second));
        assertEquals(beforeReplay, audits());
        assertTrue(beforeReplay > audit);
        assertThrows(IllegalStateException.class, () -> projects.changeTaskStatus(ADMIN, 1,
                project, second, ProjectTaskStatus.IN_PROGRESS));
        projects.changeTaskStatus(ADMIN, 1, project, first, ProjectTaskStatus.IN_PROGRESS);
        assertEquals(ids.getFirst(), projects.addTaskDependency(ADMIN, 1, project, first, second));
        assertThrows(IllegalStateException.class,
                () -> projects.addTaskDependency(ADMIN, 1, project, first, third));
        projects.changeTaskStatus(ADMIN, 1, project, first, ProjectTaskStatus.COMPLETE);
        projects.changeTaskStatus(ADMIN, 1, project, second, ProjectTaskStatus.IN_PROGRESS);
        assertEquals(2, projects.taskDependencies(VIEWER, 1, project).size());
    }

    /** A late audit failure rolls back the edge and history, allowing a clean retry. */
    @Test
    void dependencyAuditFailureRollsBackAndRetryRecovers() {
        long project = project("EDGE-RECOVERY");
        long first = task(project, "REC-FIRST", 0);
        long second = task(project, "REC-SECOND", 1);
        int history = count("projects_history", project);
        int audit = audits();
        failAudit("Project task dependency added:");
        assertThrows(DataIntegrityViolationException.class,
                () -> projects.addTaskDependency(ADMIN, 1, project, first, second));
        assertTrue(projects.taskDependencies(ADMIN, 1, project).isEmpty());
        assertEquals(history, count("projects_history", project));
        assertEquals(audit, audits());
        long edge = projects.addTaskDependency(ADMIN, 1, project, first, second);
        assertEquals(edge, projects.addTaskDependency(ADMIN, 1, project, first, second));
        assertEquals(1, count("projects_task_dependency", project));
        assertEquals(history + 1, count("projects_history", project));
        assertEquals(audit + 1, audits());
    }

    /** Concurrent approval applies a delta once; later adjustments never replace the baseline. */
    @Test
    void concurrentChangeReplayPreservesOriginalBaselineAcrossSuccessiveApprovals() throws Exception {
        long project = project("BASELINE");
        var submitted = concurrently(() -> projects.submitChangeRequest(ADMIN, 1, project,
                "BASELINE-ADD", "Scope extension", new BigDecimal("250.00"), END.plusDays(2), "add"));
        assertEquals(submitted.getFirst(), submitted.getLast());
        var first = submitted.getFirst();
        int history = count("projects_history", project);
        int audit = audits();
        var decisions = concurrently(() -> projects.resolveChangeRequest(ADMIN, 1, project,
                first.id(), true, "Approved", "approve-add"));
        assertEquals(decisions.getFirst(), decisions.getLast());
        assertEquals(history + 1, count("projects_history", project));
        assertEquals(audit + 1, audits());
        assertEquals(new BigDecimal("1500.00"), projects.project(ADMIN, 1, project).budgetAmount());
        var reduction = projects.submitChangeRequest(ADMIN, 1, project, "BASELINE-ZERO",
                "Remove remaining budget", new BigDecimal("-1500.00"), END.plusDays(2), "zero");
        assertEquals(new BigDecimal("1500.00"), reduction.budgetBefore());
        assertEquals(END.plusDays(2), reduction.endsOnBefore());
        assertEquals(new BigDecimal("1250.00"), reduction.baselineBudgetAmount());
        projects.resolveChangeRequest(ADMIN, 1, project, reduction.id(), true, "Approved zero", "approve-zero");
        var current = projects.project(VIEWER, 1, project);
        assertEquals(new BigDecimal("0.00"), current.budgetAmount());
        assertEquals(new BigDecimal("1250.00"), current.baselineBudgetAmount());
        assertEquals(END, current.baselineEndsOn());
        assertEquals(END.plusDays(2), current.endsOn());
        history = count("projects_history", project);
        audit = audits();
        assertEquals(decisions.getFirst(), projects.submitChangeRequest(ADMIN, 1, project, "BASELINE-ADD",
                "Scope extension", new BigDecimal("250.0"), END.plusDays(2), "add"));
        assertEquals(decisions.getFirst(), projects.resolveChangeRequest(ADMIN, 1, project,
                first.id(), true, "Approved", "approve-add"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, 1, project,
                "BASELINE-ADD", "Changed payload", new BigDecimal("250.00"), END.plusDays(2), "add"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, 1, project,
                "NEGATIVE", "Below zero", new BigDecimal("-0.01"), END.plusDays(2), "negative"));
        assertThrows(IllegalStateException.class, () -> projects.resolveChangeRequest(ADMIN, 1, project,
                first.id(), false, "Approved", "approve-add"));
        assertThrows(IllegalStateException.class, () -> projects.resolveChangeRequest(ADMIN, 1, project,
                first.id(), true, "Changed note", "approve-add"));
        assertEquals(current, projects.project(ADMIN, 1, project));
        assertEquals(history, count("projects_history", project));
        assertEquals(audit, audits());
    }

    /** Submission/approval audit failures preserve the request, budget, schedule and original baseline. */
    @Test
    void changeRequestFailuresAndDeniedCommandsLeaveNoPartialEffects() {
        long project = project("CHANGE-RECOVERY");
        var original = projects.project(ADMIN, 1, project);
        long entity = otherEntity();
        int history = count("projects_history", project);
        int audit = audits();
        failAudit("Project change request submitted:");
        assertThrows(DataIntegrityViolationException.class, () -> projects.submitChangeRequest(ADMIN, 1,
                project, "RECOVERY-ADD", "Extension", BigDecimal.ONE, END.plusDays(1), "recovery-add"));
        assertTrue(projects.searchChangeRequests(ADMIN, 1, project, "", 0, 10).entries().isEmpty());
        assertEquals(history, count("projects_history", project));
        assertEquals(audit, audits());
        var request = projects.submitChangeRequest(ADMIN, 1, project, "RECOVERY-ADD", "Extension",
                BigDecimal.ONE, END.plusDays(1), "recovery-add");
        history++;
        audit++;
        assertThrows(IllegalStateException.class, () -> projects.submitChangeRequest(ADMIN, 1, project,
                "ANOTHER", "Another pending", BigDecimal.ONE, END, "another"));
        assertThrows(SecurityException.class, () -> projects.resolveChangeRequest(VIEWER, 1, project,
                request.id(), true, "Approve", "recovery-approve"));
        assertThrows(IllegalArgumentException.class, () -> projects.resolveChangeRequest(ADMIN, entity, project,
                request.id(), true, "Approve", "recovery-approve"));
        assertThrows(IllegalArgumentException.class, () -> projects.submitChangeRequest(ADMIN, entity, project,
                "FOREIGN-CHANGE", "Foreign", BigDecimal.ONE, END, "foreign"));
        assertEquals(history, count("projects_history", project));
        assertEquals(audit, audits());
        failAudit("Project change request approved:");
        assertThrows(DataIntegrityViolationException.class, () -> projects.resolveChangeRequest(ADMIN, 1,
                project, request.id(), true, "Approve", "recovery-approve"));
        assertEquals(original, projects.project(ADMIN, 1, project));
        assertEquals(request, projects.searchChangeRequests(ADMIN, 1, project, "", 0, 10).entries().getFirst());
        assertEquals(ProjectChangeRequestStatus.SUBMITTED, request.status());
        assertEquals(history, count("projects_history", project));
        assertEquals(audit, audits());
        var approved = projects.resolveChangeRequest(ADMIN, 1, project, request.id(), true,
                "Approve", "recovery-approve");
        assertEquals(ProjectChangeRequestStatus.APPROVED, approved.status());
        assertEquals(new BigDecimal("1251.00"), projects.project(ADMIN, 1, project).budgetAmount());
        assertEquals(END.plusDays(1), projects.project(ADMIN, 1, project).endsOn());
        assertEquals(original.baselineBudgetAmount(), projects.project(ADMIN, 1, project).baselineBudgetAmount());
        assertEquals(original.baselineEndsOn(), projects.project(ADMIN, 1, project).baselineEndsOn());
        assertEquals(history + 1, count("projects_history", project));
        assertEquals(audit + 1, audits());
    }

    /** Creates a distinct, deterministic fictional project using public CRM/Projects commands. */
    private long project(String reference) {
        long customer = crm.createAccount(ADMIN, 1, reference + "-CUSTOMER", "Fictional customer",
                AccountType.ORGANIZATION, null, reference + "-ID", null);
        return projects.createProject(ADMIN, 1, reference, "Fictional installation", customer,
                START, END, new BigDecimal("1250.00"), reference + "-create");
    }

    /** Creates a one-day task; adjacent dates are the minimum valid dependency gap. */
    private long task(long project, String reference, int day) {
        return projects.addTask(ADMIN, 1, project, reference, "Fictional task", null,
                START.plusDays(day), START.plusDays(day), BigDecimal.ONE);
    }

    /** Creates an accessible second entity to test scope validation separately from access denial. */
    private long otherEntity() {
        String code = "SCOPE-" + audits();
        platform.createLegalEntity(ADMIN, code, "Fictional other entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    /** Reads persisted owned side effects; table names are fixed test literals. */
    private int count(String table, long project) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE project_id = ?",
                Integer.class, project);
    }

    /** Reads committed audit count, independent of a command's transaction. */
    private int audits() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
    }

    /** Injects only the final external audit failure; Projects logic and SQL remain real. */
    private void failAudit(String prefix) {
        doThrow(new DataIntegrityViolationException("Injected audit failure")).doCallRealMethod()
                .when(platform).recordAuditEvent(eq(ADMIN), startsWith(prefix));
    }

    /** Releases two callers together and bounds readiness and result waits without sleeps. */
    private <T> List<T> concurrently(Callable<T> action) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<T> gated = () -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return action.call();
            };
            var first = executor.submit(gated);
            var second = executor.submit(gated);
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            return List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
    }
}
