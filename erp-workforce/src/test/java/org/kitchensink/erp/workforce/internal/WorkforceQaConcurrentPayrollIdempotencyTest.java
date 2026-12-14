// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks exact-key payroll replay when identical requests arrive concurrently. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_qa_concurrent_payroll;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.aop.proxy-target-class=false"
})
class WorkforceQaConcurrentPayrollIdempotencyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate PERIOD_START = LocalDate.of(2028, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2028, 11, 30);
    private static final int PERIOD_COUNT = 8;
    private static final String IDEMPOTENCY_KEY = "qa-concurrent-payroll-2028-11";

    @Autowired private WorkforceService workforce;
    @Autowired private PlatformService platform;

    /** Concurrent identical retries should return one run without duplicate register/audit effects. */
    @Test
    void concurrentRequestsWithSameKeyReturnTheSamePayrollRun() throws Exception {
        List<Long> entityIds = new ArrayList<>();
        for (int index = 0; index < PERIOD_COUNT; index++) {
            long entityId = newEntity();
            long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "QA payroll team");
            long employeeId = workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                    "QA payroll employee", new BigDecimal("20.0000"), 20);
            var entry = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"),
                    LocalDate.of(2028, 11, 6), BigDecimal.ONE, null, null,
                    "qa-payroll-time:" + UUID.randomUUID());
            workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                    "QA payroll time approved");
            entityIds.add(entityId);
        }

        int auditCountBefore = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(PERIOD_COUNT * 2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(PERIOD_COUNT * 2)) {
            List<java.util.concurrent.Future<Attempt>> futures = new ArrayList<>();
            for (long entityId : entityIds) {
                for (int request = 0; request < 2; request++) {
                    futures.add(executor.submit(() -> requestPreview(ready, start, entityId)));
                }
            }
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS), "All payroll requests should reach the start gate");
            } finally {
                start.countDown();
            }

            List<Attempt> attempts = new ArrayList<>();
            for (var future : futures) {
                attempts.add(future.get(30, TimeUnit.SECONDS));
            }

            List<String> rejectedRetries = new ArrayList<>();
            for (long entityId : entityIds) {
                List<Attempt> pair = attempts.stream().filter(attempt -> attempt.entityId() == entityId).toList();
                assertEquals(2, pair.size());
                List<WorkforcePayrollRun> successfulRuns = pair.stream()
                        .filter(attempt -> attempt.failure() == null)
                        .map(Attempt::run)
                        .toList();
                var persistedRuns = workforce.payrollRuns(ADMIN, entityId);
                assertEquals(1, persistedRuns.size());
                WorkforcePayrollRun persistedRun = workforce.payrollRun(ADMIN, entityId,
                        persistedRuns.getFirst().id());
                assertEquals(new BigDecimal("20.00"), persistedRun.grossAmount());
                assertEquals(new BigDecimal("2.00"), persistedRun.illustrativeWithholding());
                assertEquals(new BigDecimal("18.00"), persistedRun.netAmount());
                assertEquals(1, workforce.payrollLines(ADMIN, entityId, persistedRun.id()).size());
                if (successfulRuns.size() == 2) {
                    assertEquals(successfulRuns.getFirst().id(), successfulRuns.getLast().id());
                    assertEquals(successfulRuns.getFirst(), successfulRuns.getLast());
                    assertEquals(persistedRun, successfulRuns.getFirst());
                } else {
                    pair.stream().filter(attempt -> attempt.failure() != null).forEach(attempt ->
                            rejectedRetries.add(entityId + ": " + attempt.failure().getClass().getSimpleName()
                                    + " — " + attempt.failure().getMessage()));
                }
            }
            assertEquals(PERIOD_COUNT * 2, platform.audit(ADMIN).size() - auditCountBefore,
                    "Each single payroll snapshot should create one history and one audit event");
            assertTrue(rejectedRetries.isEmpty(), "Identical concurrent idempotent requests were rejected: "
                    + rejectedRetries);
        }
    }

    private Attempt requestPreview(CountDownLatch ready, CountDownLatch start, long entityId)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            return new Attempt(entityId, null, new IllegalStateException("Payroll start gate was not released."));
        }
        try {
            return new Attempt(entityId, workforce.generatePayrollPreview(ADMIN, entityId,
                    PERIOD_START, PERIOD_END, IDEMPOTENCY_KEY), null);
        } catch (RuntimeException exception) {
            return new Attempt(entityId, null, exception);
        }
    }

    private long newEntity() {
        String code = "QA-WF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "QA concurrent payroll entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private record Attempt(long entityId, WorkforcePayrollRun run, RuntimeException failure) { }
}