// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks concurrent exact retries against real subscription database transactions.
 */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionConcurrencyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START_DATE = LocalDate.of(2026, 5, 15);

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

    /**
     * Concurrent equal plan and contract commands must return one persisted identity each.
     */
    @Test
    void concurrentExactRetriesCreateOnePlanAndContract() throws Exception {
        platform.legalEntity(ADMIN, 1);
        long accountId = crm.createAccount(ADMIN, 1, "SUB-CONCURRENT-CUSTOMER",
                "Subscription Concurrency Customer", AccountType.ORGANIZATION, null,
                "SUB-CONCURRENT-CUSTOMER-ID", null);

        var planIds = concurrently(() -> subscriptions.createPlan(ADMIN, 1, "SUB-CONCURRENT-PLAN",
                "Concurrent Plan", new BigDecimal("31.00"), "EUR", new BigDecimal("10"),
                new BigDecimal("2.50"), BigDecimal.ZERO));
        long planId = planIds.getFirst();
        assertEquals(planId, planIds.getLast());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM subscription_plan "
                + "WHERE entity_id = 1 AND code = 'SUB-CONCURRENT-PLAN'", Integer.class));

        var contractIds = concurrently(() -> subscriptions.createContract(ADMIN, 1,
                "SUB-CONCURRENT-CONTRACT", accountId, planId, START_DATE));
        long contractId = contractIds.getFirst();
        assertEquals(contractId, contractIds.getLast());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM subscription_contract "
                + "WHERE entity_id = 1 AND reference = 'SUB-CONCURRENT-CONTRACT'", Integer.class));
        assertEquals(1, subscriptions.rateHistory(ADMIN, 1, contractId).size());
    }

    /**
     * A concurrent reuse of a plan code with different terms must reject one command.
     */
    @Test
    void concurrentConflictingPlanTermsRejectOnePayload() throws Exception {
        var accepted = concurrently(
                () -> createPlanIfAccepted("Concurrent Plan A"),
                () -> createPlanIfAccepted("Concurrent Plan B"));
        assertEquals(1, accepted.stream()
                .filter(Boolean::booleanValue)
                .count());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM subscription_plan "
                + "WHERE entity_id = 1 AND code = 'SUB-CONCURRENT-CONFLICT'", Integer.class));
    }

    /** Concurrent changes serialize exact retries and reject a conflicting rate on the same effective date. */
    @Test
    void concurrentMidCycleRateChangesSerializeRetriesAndConflicts() throws Exception {
        clock.setDate(START_DATE);
        platform.legalEntity(ADMIN, 1);
        long accountId = crm.createAccount(ADMIN, 1, "SUB-CONCURRENT-RATE-CUSTOMER",
                "Subscription Rate Concurrency Customer", AccountType.ORGANIZATION, null,
                "SUB-CONCURRENT-RATE-CUSTOMER-ID", null);
        long initialPlan = subscriptions.createPlan(ADMIN, 1, "SUB-CONCURRENT-RATE-INITIAL",
                "Initial Rate", new BigDecimal("30.00"), "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        long exactPlan = subscriptions.createPlan(ADMIN, 1, "SUB-CONCURRENT-RATE-EXACT",
                "Exact Rate", new BigDecimal("40.00"), "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        long firstConflictPlan = subscriptions.createPlan(ADMIN, 1, "SUB-CONCURRENT-RATE-A",
                "Conflicting Rate A", new BigDecimal("50.00"), "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        long secondConflictPlan = subscriptions.createPlan(ADMIN, 1, "SUB-CONCURRENT-RATE-B",
                "Conflicting Rate B", new BigDecimal("60.00"), "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-CONCURRENT-RATE-CONTRACT",
                accountId, initialPlan, START_DATE.minusDays(20));

        var exactRetries = concurrently(
                () -> changePlanIfAccepted(contractId, exactPlan, START_DATE, "Exact mid-cycle retry"),
                () -> changePlanIfAccepted(contractId, exactPlan, START_DATE, "Exact mid-cycle retry"));
        assertTrue(exactRetries.stream().allMatch(Boolean::booleanValue));

        LocalDate conflictEffectiveOn = START_DATE.plusDays(1);
        var conflictingChanges = concurrently(
                () -> changePlanIfAccepted(contractId, firstConflictPlan, conflictEffectiveOn, "Conflicting rate"),
                () -> changePlanIfAccepted(contractId, secondConflictPlan, conflictEffectiveOn, "Conflicting rate"));
        assertEquals(1, conflictingChanges.stream()
                .filter(Boolean::booleanValue)
                .count());
        assertEquals(3, subscriptions.rateHistory(ADMIN, 1, contractId).size());
        assertEquals(2, subscriptions.history(ADMIN, 1, contractId).stream()
                .filter(event -> event.eventType().equals("PLAN_CHANGED"))
                .count());
    }

    private boolean changePlanIfAccepted(long contractId, long planId, LocalDate effectiveOn, String reason) {
        try {
            subscriptions.changePlan(ADMIN, 1, contractId, planId, effectiveOn, reason);
            return true;
        } catch (IllegalArgumentException expected) {
            return false;
        }
    }

    private boolean createPlanIfAccepted(String name) {
        try {
            subscriptions.createPlan(ADMIN, 1, "SUB-CONCURRENT-CONFLICT", name,
                    new BigDecimal("31.00"), "EUR", new BigDecimal("10"),
                    new BigDecimal("2.50"), BigDecimal.ZERO);
            return true;
        } catch (IllegalArgumentException expected) {
            return false;
        }
    }

    private static <T> java.util.List<T> concurrently(Callable<T> command) throws Exception {
        return concurrently(command, command);
    }

    private static <T> java.util.List<T> concurrently(Callable<T> firstCommand, Callable<T> secondCommand)
            throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> awaitAndRun(ready, start, firstCommand));
            var second = executor.submit(() -> awaitAndRun(ready, start, secondCommand));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return java.util.List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
    }

    private static <T> T awaitAndRun(CountDownLatch ready, CountDownLatch start, Callable<T> command)
            throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Subscription retry was not released.");
        }
        return command.call();
    }
}
