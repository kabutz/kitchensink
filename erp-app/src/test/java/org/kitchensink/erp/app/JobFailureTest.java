// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.PlatformJobRunner;
import org.kitchensink.erp.platform.api.JobExecutionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises job failures against the actual transaction manager and database. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:job_failure_test;DB_CLOSE_DELAY=-1"
})
@Import(JobFailureTest.FaultConfiguration.class)
class JobFailureTest {
    @Autowired FaultDataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformService platform;
    @Autowired PlatformJobRunner jobRunner;
    @Autowired PlatformTransactionManager transactions;

    /** Failing job work rolls back, failure history commits, and a later retry succeeds. */
    @Test
    void consoleRecordsInfrastructureFailuresAndRecovers() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        HomeController controller = new HomeController(platform, jobRunner);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        dataSource.failSnapshots = true;
        dataSource.failReadiness = true;
        try {
            var snapshotMessage = new RedirectAttributesModelMap();
            assertEquals("redirect:/jobs/failures", controller.runConfigurationSnapshot(session, snapshotMessage));
            assertTrue(snapshotMessage.getFlashAttributes().get("error").toString().contains("failed"));
            assertTrue(snapshotMessage.getFlashAttributes().get("error").toString()
                    .matches(".*Reference: [0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"));
            UUID reference = platform.jobExecutionFailures(admin, 1, 0, 10).entries().getFirst().reference();
            assertTrue(snapshotMessage.getFlashAttributes().get("error").toString().contains(reference.toString()));
            var readinessMessage = new RedirectAttributesModelMap();
            assertEquals("redirect:/jobs/failures", controller.runConfigurationReadiness(session, readinessMessage));
            assertTrue(readinessMessage.getFlashAttributes().get("error").toString().contains("could not run"));
            assertTrue(platform.configurationSnapshots(admin, 1, 0, 10).entries().isEmpty());
            assertTrue(platform.configurationReadinessHistory(admin, 1, 0, 10).entries().isEmpty());
        } finally {
            dataSource.failSnapshots = false;
            dataSource.failReadiness = false;
        }
        var firstPage = platform.jobExecutionFailures(admin, 1, 0, 1);
        assertTrue(firstPage.hasNext());
        assertEquals(PlatformJobType.CONFIGURATION_READINESS, firstPage.entries().getFirst().jobType());
        var secondPage = platform.jobExecutionFailures(admin, 1, 1, 1);
        assertFalse(secondPage.hasNext());
        assertEquals(PlatformJobType.CONFIGURATION_SNAPSHOT, secondPage.entries().getFirst().jobType());
        assertEquals("admin", firstPage.entries().getFirst().actorId());
        assertEquals(2, platform.searchAudit(admin, "Job execution failed:", 0, 10).entries().size());
        var model = new ExtendedModelMap();
        assertEquals("app/job-failures", controller.jobFailures("", null, 0, session, model));
        assertEquals(2, ((org.kitchensink.erp.platform.api.JobExecutionFailurePage) model.get("result")).entries().size());
        platform.createLegalEntity(admin, "FAIL-OTHER", "Other entity", "EUR");
        long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("FAIL-OTHER"))
                .findFirst().orElseThrow().id();
        assertTrue(platform.jobExecutionFailures(admin, other, 0, 10).entries().isEmpty());
        platform.recordJobExecutionFailure(admin, other, PlatformJobType.CONFIGURATION_READINESS, UUID.randomUUID());
        assertEquals(2, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
        assertEquals(1, platform.jobExecutionFailures(admin, other, 0, 10).entries().size());
        assertThrows(SecurityException.class, () -> platform.jobExecutionFailures(viewer, 1, 0, 10));
        assertThrows(SecurityException.class, () -> platform.recordJobExecutionFailure(viewer, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> platform.jobExecutionFailures(admin, 1, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.jobExecutionFailures(admin, 1, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> platform.jobExecutionFailures(admin, -1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.recordJobExecutionFailure(admin, 1, null, UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> platform.recordJobExecutionFailure(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, null));
        assertThrows(IllegalArgumentException.class, () -> platform.recordJobExecutionFailure(admin, -1, PlatformJobType.CONFIGURATION_SNAPSHOT, UUID.randomUUID()));
        assertThrows(DataAccessException.class, () -> platform.recordJobExecutionFailure(admin, 1,
                PlatformJobType.CONFIGURATION_SNAPSHOT, firstPage.entries().getFirst().reference()));
        assertEquals(2, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
        assertEquals("redirect:/jobs", controller.runConfigurationSnapshot(session, new RedirectAttributesModelMap()));
        assertEquals("redirect:/jobs/readiness", controller.runConfigurationReadiness(session, new RedirectAttributesModelMap()));
        assertEquals(1, platform.configurationSnapshots(admin, 1, 0, 10).entries().size());
        assertEquals(1, platform.configurationReadinessHistory(admin, 1, 0, 10).entries().size());
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.recordJobExecutionFailure(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, UUID.randomUUID());
            status.setRollbackOnly();
        });
        assertEquals(3, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
        dataSource.failAudit = true;
        try {
            assertThrows(DataAccessException.class, () -> platform.recordJobExecutionFailure(admin, 1, PlatformJobType.CONFIGURATION_READINESS, UUID.randomUUID()));
            assertEquals(3, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
            dataSource.failSnapshots = true;
            try {
                assertThrows(DataAccessException.class,
                        () -> controller.runConfigurationSnapshot(session, new RedirectAttributesModelMap()));
                assertEquals(3, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
            } finally {
                dataSource.failSnapshots = false;
            }
        } finally {
            dataSource.failAudit = false;
        }
        dataSource.failSnapshots = true;
        dataSource.runtimeFailure = true;
        try {
            assertEquals("redirect:/jobs/failures",
                    controller.runConfigurationSnapshot(session, new RedirectAttributesModelMap()));
            assertEquals(4, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
        } finally {
            dataSource.failSnapshots = false;
            dataSource.runtimeFailure = false;
        }
        dataSource.failNextAudit = true;
        assertEquals("redirect:/jobs/failures", controller.runConfigurationSnapshot(session, new RedirectAttributesModelMap()));
        assertEquals(1, platform.configurationSnapshots(admin, 1, 0, 10).entries().size());
        assertEquals(5, platform.jobExecutionFailures(admin, 1, 0, 10).entries().size());
        jdbc.update("INSERT INTO job_execution_failure (entity_id, actor_id, job_type, failed_at) "
                + "VALUES (1, 'admin', 'CONFIGURATION_SNAPSHOT', CURRENT_TIMESTAMP)");
        assertEquals(null, platform.jobExecutionFailures(admin, 1, 0, 10).entries().getFirst().reference());
        int auditCount = platform.audit(admin).size();
        var snapshots = platform.jobExecutionFailures(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, 0, 2);
        assertEquals(2, snapshots.entries().size());
        assertTrue(snapshots.hasNext());
        assertEquals(2, platform.jobExecutionFailures(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, 1, 2).entries().size());
        var lastSnapshots = platform.jobExecutionFailures(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, 2, 2);
        assertEquals(1, lastSnapshots.entries().size());
        assertFalse(lastSnapshots.hasNext());
        assertEquals(1, platform.jobExecutionFailures(admin, 1, PlatformJobType.CONFIGURATION_READINESS, 0, 10).entries().size());
        assertTrue(platform.jobExecutionFailures(admin, other, PlatformJobType.CONFIGURATION_SNAPSHOT, 0, 10).entries().isEmpty());
        UUID snapshotReference = secondPage.entries().getFirst().reference();
        assertEquals(snapshotReference, platform.searchJobExecutionFailures(admin, 1, snapshotReference.toString().toUpperCase(),
                PlatformJobType.CONFIGURATION_SNAPSHOT, 0, 10).entries().getFirst().reference());
        assertTrue(platform.searchJobExecutionFailures(admin, 1, snapshotReference.toString(),
                PlatformJobType.CONFIGURATION_READINESS, 0, 10).entries().isEmpty());
        assertTrue(platform.searchJobExecutionFailures(admin, other, snapshotReference.toString(), null, 0, 10).entries().isEmpty());
        assertTrue(platform.searchJobExecutionFailures(admin, 1, "%", null, 0, 10).entries().isEmpty());
        assertTrue(platform.searchJobExecutionFailures(admin, 1, "_", null, 0, 10).entries().isEmpty());
        assertEquals(6, platform.searchJobExecutionFailures(admin, 1, "", null, 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class, () -> platform.searchJobExecutionFailures(admin, 1, null, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchJobExecutionFailures(admin, 1, "x".repeat(37), null, 0, 10));
        assertThrows(SecurityException.class, () -> platform.searchJobExecutionFailures(viewer, 1, "", null, 0, 10));
        assertThrows(SecurityException.class, () -> platform.jobExecutionFailures(viewer, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.jobExecutionFailures(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, 1001, 1));
        assertEquals(auditCount, platform.audit(admin).size());
        int historyBeforeStandalone = platform.jobExecutionFailures(admin, 1, 0, 100).entries().size();
        int snapshotCount = platform.configurationSnapshots(admin, 1, 0, 100).entries().size();
        dataSource.failSnapshots = true;
        try {
            JobExecutionException failure = assertThrows(JobExecutionException.class, () -> jobRunner.runSnapshot(admin, 1));
            assertEquals(failure.reference(), platform.jobExecutionFailures(admin, 1, 0, 1).entries().getFirst().reference());
            assertFalse(failure.getMessage().contains("Injected test failure"));
            assertTrue(failure.getCause() instanceof DataAccessException);
            assertEquals(snapshotCount, platform.configurationSnapshots(admin, 1, 0, 100).entries().size());
        } finally {
            dataSource.failSnapshots = false;
        }
        dataSource.failReadiness = true;
        try {
            JobExecutionException failure = assertThrows(JobExecutionException.class, () -> jobRunner.runReadiness(admin, 1));
            assertEquals(failure.reference(), platform.jobExecutionFailures(admin, 1, 0, 1).entries().getFirst().reference());
        } finally {
            dataSource.failReadiness = false;
        }
        assertEquals(historyBeforeStandalone + 2, platform.jobExecutionFailures(admin, 1, 0, 100).entries().size());
        int historyBeforeInvalidCalls = platform.jobExecutionFailures(admin, 1, 0, 100).entries().size();
        assertThrows(SecurityException.class, () -> jobRunner.runSnapshot(viewer, 1));
        assertThrows(IllegalArgumentException.class, () -> jobRunner.runReadiness(admin, -1));
        assertEquals(historyBeforeInvalidCalls, platform.jobExecutionFailures(admin, 1, 0, 100).entries().size());
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertThrows(IllegalStateException.class, () -> jobRunner.runSnapshot(admin, 1));
            assertThrows(IllegalStateException.class, () -> jobRunner.runReadiness(admin, 1));
            status.setRollbackOnly();
        });
        assertEquals(historyBeforeStandalone + 2, platform.jobExecutionFailures(admin, 1, 0, 100).entries().size());
        dataSource.failSnapshots = true;
        dataSource.failAudit = true;
        try {
            assertThrows(DataAccessException.class, () -> jobRunner.runSnapshot(admin, 1));
            assertEquals(historyBeforeStandalone + 2, platform.jobExecutionFailures(admin, 1, 0, 100).entries().size());
            assertEquals(snapshotCount, platform.configurationSnapshots(admin, 1, 0, 100).entries().size());
        } finally {
            dataSource.failSnapshots = false;
            dataSource.failAudit = false;
        }
        jobRunner.runSnapshot(admin, 1);
        assertEquals(snapshotCount + 1, platform.configurationSnapshots(admin, 1, 0, 100).entries().size());
        assertFalse(jobRunner.runReadiness(admin, 1));
        int failuresBeforeConcurrent = platform.jobExecutionFailures(admin, 1, 0, 100).entries().size();
        int auditBeforeConcurrent = platform.audit(admin).size();
        var start = new CountDownLatch(1);
        dataSource.failSnapshots = true;
        try (var workers = Executors.newFixedThreadPool(2)) {
            var one = workers.submit(() -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return assertThrows(JobExecutionException.class, () -> jobRunner.runSnapshot(admin, 1)).reference();
            });
            var two = workers.submit(() -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return assertThrows(JobExecutionException.class, () -> jobRunner.runSnapshot(admin, 1)).reference();
            });
            start.countDown();
            UUID firstReference = one.get(10, TimeUnit.SECONDS);
            UUID secondReference = two.get(10, TimeUnit.SECONDS);
            assertFalse(firstReference.equals(secondReference));
            assertEquals(1, platform.searchJobExecutionFailures(admin, 1, firstReference.toString(), null, 0, 10).entries().size());
            assertEquals(1, platform.searchJobExecutionFailures(admin, 1, secondReference.toString(), null, 0, 10).entries().size());
            assertEquals(failuresBeforeConcurrent + 2, platform.jobExecutionFailures(admin, 1, 0, 100).entries().size());
            assertEquals(auditBeforeConcurrent + 2, platform.audit(admin).size());
            assertEquals(snapshotCount + 1, platform.configurationSnapshots(admin, 1, 0, 100).entries().size());
        } finally {
            dataSource.failSnapshots = false;
        }
    }

    /** Creates a real H2 datasource with opt-in JDBC failure injection. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FaultConfiguration {
        @Bean
        FaultDataSource dataSource() {
            return new FaultDataSource();
        }
    }

    /** Fails selected writes while delegating all other JDBC work to H2. */
    static class FaultDataSource extends AbstractDataSource {
        private final DriverManagerDataSource delegate = new DriverManagerDataSource(
                "jdbc:h2:mem:job_failure_test;DB_CLOSE_DELAY=-1", "sa", "");
        volatile boolean failSnapshots;
        volatile boolean failReadiness;
        volatile boolean failAudit;
        volatile boolean failNextAudit;
        volatile boolean runtimeFailure;

        @Override
        public Connection getConnection() throws SQLException {
            return wrap(delegate.getConnection());
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return wrap(delegate.getConnection(username, password));
        }

        private Connection wrap(Connection connection) {
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(connection, args);
                        } catch (InvocationTargetException ex) {
                            throw ex.getCause();
                        }
                        if (method.getName().equals("prepareStatement") && args[0] instanceof String sql
                                && result instanceof PreparedStatement statement) {
                            return Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
                                    new Class<?>[]{PreparedStatement.class}, (p, m, a) -> {
                                        if (m.getName().equals("executeUpdate")
                                                && ((failSnapshots && sql.startsWith("INSERT INTO configuration_snapshot_job"))
                                                || (failReadiness && sql.startsWith("INSERT INTO configuration_readiness_job"))
                                                || ((failAudit || failNextAudit) && sql.startsWith("INSERT INTO organization_audit")))) {
                                            failNextAudit = false;
                                            if (runtimeFailure) {
                                                throw new IllegalStateException("Injected test failure");
                                            }
                                            throw new SQLException("Injected test failure", "23000");
                                        }
                                        try {
                                            return m.invoke(statement, a);
                                        } catch (InvocationTargetException ex) {
                                            throw ex.getCause();
                                        }
                                    });
                        }
                        return result;
                    });
        }
    }
}
