// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionUsage;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks replay of exact meter readings separately from creation of new usage.
 */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_meter_replay_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionMeterReplayTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate TODAY = LocalDate.of(2026, 5, 15);

    @Autowired
    private SubscriptionService subscriptions;
    @Autowired
    private PlatformService platform;
    @Autowired
    private CrmService crm;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SubscriptionTestApplication.TestClock clock;

    @BeforeEach
    void setClock() {
        clock.setDate(TODAY);
    }

    @Test
    @Transactional
    void matchingReplaySurvivesCancellationAndChangedPayloadFails() {
        long contractId = contract("SUB-METER-REPLAY-CANCELLED", TODAY);
        SubscriptionUsage usage = subscriptions.recordUsage(ADMIN, 1, contractId, TODAY,
                "meter-replay-cancelled", new BigDecimal("12"), TODAY);
        subscriptions.cancelContract(ADMIN, 1, contractId, TODAY, "Replay after cancellation");

        SubscriptionUsage replay = subscriptions.recordUsage(ADMIN, 1, contractId, TODAY,
                "meter-replay-cancelled", new BigDecimal("12.000000"), TODAY);
        assertEquals(usage.id(), replay.id());
        assertEquals(0, new BigDecimal("12").compareTo(replay.quantity()));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId, TODAY,
                        "meter-replay-cancelled", new BigDecimal("13"), TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId, TODAY,
                        "meter-replay-new-key", new BigDecimal("1"), TODAY));

        assertEquals(1, count("SELECT COUNT(*) FROM subscription_usage "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));
    }

    @Test
    @Transactional
    void replayOnScheduledAndPreviewedCyclesCreatesNoNewSideEffects() {
        long contractId = contract("SUB-METER-REPLAY-STATES", TODAY.minusDays(30));
        SubscriptionUsage usage = subscriptions.recordUsage(ADMIN, 1, contractId,
                TODAY.minusDays(30), "meter-replay-state", new BigDecimal("4"), TODAY);
        subscriptions.previewRenewals(ADMIN, 1, TODAY);

        assertEquals(usage.id(), subscriptions.recordUsage(ADMIN, 1, contractId,
                        TODAY.minusDays(30), "meter-replay-state", new BigDecimal("4"), TODAY)
                .id());
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                        TODAY.minusDays(30), "meter-new-after-preview",
                        new BigDecimal("1"), TODAY));

        subscriptions.cancelContract(ADMIN, 1, contractId, TODAY.plusDays(1),
                "Scheduled replay cancellation");
        assertEquals(usage.id(), subscriptions.recordUsage(ADMIN, 1, contractId,
                        TODAY.minusDays(30), "meter-replay-state", new BigDecimal("4"), TODAY)
                .id());

        assertEquals(1, count("SELECT COUNT(*) FROM subscription_usage "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));
    }

    @Test
    @Transactional
    void futurePeriodAndBeforeServicePeriodAreRejectedButHistoricalEntryIsAllowed() {
        long futureContract = contract("SUB-METER-FUTURE", TODAY.plusDays(1));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, futureContract, TODAY.plusDays(1),
                        "meter-future-period", BigDecimal.ONE, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, futureContract, TODAY,
                        "meter-before-start", BigDecimal.ONE, TODAY));

        long historicalContract = contract("SUB-METER-HISTORICAL", TODAY.minusDays(20));
        SubscriptionUsage usage = subscriptions.recordUsage(ADMIN, 1, historicalContract,
                TODAY.minusDays(20), "meter-historical-late", new BigDecimal("3"), TODAY);
        assertEquals(3, usage.quantity().intValue());
    }

    @Test
    void concurrentIdenticalReadingsCreateOneRowAndForeignViewerWritesFail() throws Exception {
        long contractId = contract("SUB-METER-CONCURRENT", TODAY);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Long> command = () -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent meter replay was not released");
                }
                return subscriptions.recordUsage(ADMIN, 1, contractId, TODAY,
                                "meter-concurrent-identical", new BigDecimal("7"), TODAY)
                        .id();
            };
            Future<Long> first = executor.submit(command);
            Future<Long> second = executor.submit(command);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
        assertEquals(1, count("SELECT COUNT(*) FROM subscription_usage "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));

        assertThrows(SecurityException.class,
                () -> subscriptions.recordUsage(VIEWER, 1, contractId, TODAY,
                        "meter-viewer-denied", BigDecimal.ONE, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, -1, contractId, TODAY,
                        "meter-other-entity", BigDecimal.ONE, TODAY));
    }

    private long contract(String reference, LocalDate startsOn) {
        platform.legalEntity(ADMIN, 1);
        long accountId = crm.createAccount(ADMIN, 1, reference + "-CUSTOMER",
                "Meter replay customer", AccountType.ORGANIZATION, null,
                reference + "-CUSTOMER-ID", null);
        String planCode = reference + "-PLAN";
        if (planCode.length() > 30) {
            planCode = planCode.substring(0, 30);
        }
        long planId = subscriptions.createPlan(ADMIN, 1, planCode,
                "Meter replay plan", BigDecimal.ZERO, "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        return subscriptions.createContract(ADMIN, 1, reference, accountId, planId, startsOn);
    }

    private int count(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Integer.class, arguments);
    }
}
