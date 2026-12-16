// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.JobExecutionFailure;
import org.kitchensink.erp.platform.api.PlatformJobRunner;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies explicit Platform job-console success, failure, permission, history, and rollback behavior. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:platform_job_console_test;DB_CLOSE_DELAY=-1"
})
@Import(PlatformJobConsoleTest.FaultConfiguration.class)
class PlatformJobConsoleTest {
    @Autowired
    FaultingJdbcTemplate jdbc;

    @Autowired
    PlatformService platform;

    @Autowired
    PlatformJobRunner jobRunner;

    @Autowired
    PlatformTransactionManager transactions;

    /** Explicit runs record outcomes; unexpected failures roll back work and persist a separate failure record. */
    @Test
    void consoleRunsAreExplicitAndKeepTheirFailureBoundaries() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        platform.createLegalEntity(admin, "JOB-CONSOLE", "Job console test entity", "EUR");
        long entityId = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("JOB-CONSOLE"))
                .findFirst()
                .orElseThrow()
                .id();
        HomeController console = new HomeController(platform, jobRunner);
        MockHttpSession adminSession = new MockHttpSession();
        adminSession.setAttribute("persona", "admin");
        adminSession.setAttribute("entityId", entityId);

        assertTrue(platform.configurationSnapshots(admin, entityId, 0, 10).entries().isEmpty());
        assertTrue(platform.configurationReadinessHistory(admin, entityId, 0, 10).entries().isEmpty());
        assertTrue(platform.jobExecutionFailures(admin, entityId, 0, 10).entries().isEmpty());

        var snapshotMessage = new RedirectAttributesModelMap();
        assertEquals("redirect:/jobs", console.runConfigurationSnapshot(adminSession, snapshotMessage));
        assertEquals("Configuration snapshot completed.", snapshotMessage.getFlashAttributes().get("message"));
        var snapshot = platform.configurationSnapshots(admin, entityId, 0, 10).entries().getFirst();
        assertEquals("admin", snapshot.actorId());
        assertEquals(0, snapshot.openPeriods());
        assertEquals(0, snapshot.activeLocations());

        var failedReadinessMessage = new RedirectAttributesModelMap();
        assertEquals("redirect:/jobs/readiness",
                console.runConfigurationReadiness(adminSession, failedReadinessMessage));
        assertEquals("Readiness check failed; see the recorded counts.",
                failedReadinessMessage.getFlashAttributes().get("error"));
        var failedReadiness = platform.configurationReadinessHistory(admin, entityId, 0, 10).entries().getFirst();
        assertFalse(failedReadiness.passed());
        assertEquals(0, failedReadiness.openPeriods());
        assertEquals(0, failedReadiness.activeLocations());
        assertTrue(platform.jobExecutionFailures(admin, entityId, 0, 10).entries().isEmpty());

        platform.createFiscalPeriod(admin, entityId, "Console FY", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        platform.createLocation(admin, entityId, "CONSOLE-SITE", "Console site");
        var passedReadinessMessage = new RedirectAttributesModelMap();
        assertEquals("redirect:/jobs/readiness", console.runConfigurationReadiness(adminSession, passedReadinessMessage));
        assertEquals("Readiness check passed.", passedReadinessMessage.getFlashAttributes().get("message"));
        var readinessHistory = platform.configurationReadinessHistory(admin, entityId, 0, 10).entries();
        assertEquals(2, readinessHistory.size());
        assertTrue(readinessHistory.getFirst().passed());
        assertEquals(1, readinessHistory.getFirst().openPeriods());
        assertEquals(1, readinessHistory.getFirst().activeLocations());
        assertEquals(failedReadiness, readinessHistory.get(1));

        jdbc.failNextAudit();
        var failedSnapshotMessage = new RedirectAttributesModelMap();
        assertEquals("redirect:/jobs/failures", console.runConfigurationSnapshot(adminSession, failedSnapshotMessage));
        String failureMessage = failedSnapshotMessage.getFlashAttributes().get("error").toString();
        JobExecutionFailure failure = platform.jobExecutionFailures(admin, entityId, 0, 10).entries().getFirst();
        assertEquals(PlatformJobType.CONFIGURATION_SNAPSHOT, failure.jobType());
        assertEquals("admin", failure.actorId());
        assertTrue(failureMessage.contains(failure.reference().toString()));
        assertFalse(failureMessage.contains("Injected platform test failure"));
        assertEquals(1, platform.configurationSnapshots(admin, entityId, 0, 10).entries().size());
        assertEquals(1, platform.searchAudit(admin, "Job execution failed:", 0, 10).entries().size());

        platform.createLegalEntity(admin, "JOB-CONSOLE-OTHER", "Other job entity", "EUR");
        long otherEntityId = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("JOB-CONSOLE-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        assertTrue(platform.jobExecutionFailures(admin, otherEntityId, 0, 10).entries().isEmpty());

        var snapshotsBeforeDeniedRun = platform.configurationSnapshots(admin, entityId, 0, 10).entries();
        var readinessBeforeDeniedRun = platform.configurationReadinessHistory(admin, entityId, 0, 10).entries();
        var failuresBeforeDeniedRun = platform.jobExecutionFailures(admin, entityId, 0, 10).entries();
        MockHttpSession viewerSession = new MockHttpSession();
        viewerSession.setAttribute("persona", "viewer");
        viewerSession.setAttribute("entityId", entityId);
        var deniedMessage = new RedirectAttributesModelMap();
        assertEquals("redirect:/", console.runConfigurationSnapshot(viewerSession, deniedMessage));
        assertTrue(deniedMessage.getFlashAttributes().containsKey("error"));
        assertThrows(SecurityException.class, () -> jobRunner.runReadiness(viewer, entityId));
        assertThrows(SecurityException.class, () -> platform.jobExecutionFailures(viewer, entityId, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> jobRunner.runReadiness(admin, -1));
        assertEquals(snapshotsBeforeDeniedRun, platform.configurationSnapshots(admin, entityId, 0, 10).entries());
        assertEquals(readinessBeforeDeniedRun,
                platform.configurationReadinessHistory(admin, entityId, 0, 10).entries());
        assertEquals(failuresBeforeDeniedRun, platform.jobExecutionFailures(admin, entityId, 0, 10).entries());

        int snapshotsBeforeRollback = platform.configurationSnapshots(admin, entityId, 0, 10).entries().size();
        int readinessBeforeRollback = platform.configurationReadinessHistory(admin, entityId, 0, 10).entries().size();
        int auditBeforeRollback = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.runConfigurationSnapshot(admin, entityId);
            assertEquals(snapshotsBeforeRollback + 1,
                    platform.configurationSnapshots(admin, entityId, 0, 10).entries().size());
            assertTrue(platform.runConfigurationReadiness(admin, entityId));
            assertEquals(readinessBeforeRollback + 1,
                    platform.configurationReadinessHistory(admin, entityId, 0, 10).entries().size());
            status.setRollbackOnly();
        });
        assertEquals(snapshotsBeforeRollback, platform.configurationSnapshots(admin, entityId, 0, 10).entries().size());
        assertEquals(readinessBeforeRollback,
                platform.configurationReadinessHistory(admin, entityId, 0, 10).entries().size());
        assertEquals(auditBeforeRollback, platform.audit(admin).size());

        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertThrows(IllegalStateException.class, () -> jobRunner.runSnapshot(admin, entityId));
            assertThrows(IllegalStateException.class, () -> jobRunner.runReadiness(admin, entityId));
            status.setRollbackOnly();
        });
        assertEquals(snapshotsBeforeRollback, platform.configurationSnapshots(admin, entityId, 0, 10).entries().size());
        assertEquals(readinessBeforeRollback,
                platform.configurationReadinessHistory(admin, entityId, 0, 10).entries().size());
        assertEquals(failuresBeforeDeniedRun, platform.jobExecutionFailures(admin, entityId, 0, 10).entries());
    }

    /** Supplies a one-shot failure on the job audit insert so rollback and independent failure recording are observable. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FaultConfiguration {
        /** Creates the JDBC template used by Platform services in this test context. */
        @Bean
        @Primary
        FaultingJdbcTemplate faultingJdbcTemplate(DataSource dataSource) {
            return new FaultingJdbcTemplate(dataSource);
        }
    }

    /** Injects one controlled audit-write failure while delegating all other operations to H2. */
    static class FaultingJdbcTemplate extends JdbcTemplate {
        private final AtomicBoolean failNextAudit = new AtomicBoolean();

        /** Creates the failure-injecting template. */
        FaultingJdbcTemplate(DataSource dataSource) {
            super(dataSource);
        }

        /** Fails the next organization audit insert only. */
        void failNextAudit() {
            failNextAudit.set(true);
        }

        @Override
        public int update(String sql, Object... args) throws DataAccessException {
            if (sql.startsWith("INSERT INTO organization_audit") && failNextAudit.compareAndSet(true, false)) {
                throw new DataAccessResourceFailureException("Injected platform test failure");
            }
            return super.update(sql, args);
        }
    }
}