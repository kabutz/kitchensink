// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
 * Checks usage and renewal preview values against their existing persisted DECIMAL ranges.
 */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_billing_range_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionBillingRangeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START = LocalDate.of(2026, 5, 1);
    private static final LocalDate DUE = LocalDate.of(2026, 6, 1);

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
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setClock() {
        clock.setDate(DUE);
    }

    @Test
    @Transactional
    void usageQuantityCeilingRejectsOneMicroUnitBeyondAndCorrectedInputRerunsOnce() {
        long contractId = contract("SUB-RANGE-MAX", "0.00", "0", "0");

        subscriptions.recordUsage(ADMIN, 1, contractId, START, "range-max",
                new BigDecimal("9999999999999.999999"), START);
        IllegalArgumentException rejection = assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId, START, "range-too-far",
                        new BigDecimal("0.000001"), START));
        assertTrue(rejection.getMessage()
                .contains("contract " + "SUB-RANGE-MAX"));
        assertEquals(1, count("SELECT COUNT(*) FROM subscription_usage "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_history "
                        + "WHERE entity_id = 1 AND contract_id = ? AND event_type = 'PREVIEW_CREATED'",
                contractId));

        subscriptions.recordUsage(ADMIN, 1, contractId, START, "range-corrected",
                BigDecimal.ZERO, START);
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, DUE));
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, DUE));
    }

    @Test
    @Transactional
    void overflowingFullChargeIsRejectedAtUsageEntryBeforeSideEffects() {
        long contractId = contract("SUB-RANGE-OVERFLOW",
                "0.00", "0", "999999999999999.99");

        IllegalArgumentException rejection = assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId, START, "overflow-one",
                        new BigDecimal("10"), START));
        assertTrue(rejection.getMessage()
                .contains("contract SUB-RANGE-OVERFLOW"));
        assertTrue(rejection.getMessage().contains("period " + START));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_usage "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_billing_preview "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_history "
                        + "WHERE entity_id = 1 AND contract_id = ? AND event_type = 'PREVIEW_CREATED'",
                contractId));
        assertEquals(0, count("SELECT COUNT(*) FROM local_notification "
                + "WHERE entity_id = 1 AND message LIKE 'Subscription renewal preview ready%'"));
    }

    @Test
    @Transactional
    void legacyPreviewFullChargeOverflowFailsClearlyWithoutPreviewSideEffects() {
        long contractId = contract("SUB-RANGE-LEGACY-CHARGE",
                "0.00", "0", "999999999999999.99");
        jdbc.update("""
                INSERT INTO subscription_usage
                (entity_id, contract_id, period_start, source_key, quantity, recorded_on, created_by)
                VALUES (?, ?, ?, 'legacy-overflow', ?, ?, 'admin')
                """, 1, contractId, START, new BigDecimal("10"), START);

        IllegalArgumentException rejection = assertThrows(IllegalArgumentException.class,
                () -> subscriptions.previewRenewals(ADMIN, 1, DUE));
        assertTrue(rejection.getMessage()
                .contains("contract SUB-RANGE-LEGACY-CHARGE"));
        assertTrue(rejection.getMessage().contains("period " + START));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_billing_preview "
                + "WHERE entity_id = 1 AND contract_id = ?", contractId));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_history "
                        + "WHERE entity_id = 1 AND contract_id = ? AND event_type = 'PREVIEW_CREATED'",
                contractId));
        assertEquals(0, count("SELECT COUNT(*) FROM local_notification "
                + "WHERE entity_id = 1 AND message LIKE 'Subscription renewal preview ready%'"));
    }

    @Test
    void preexistingOutOfRangeAggregateRollsBackWholeRenewalBatch() {
        long validContract = contract("SUB-RANGE-VALID", "31.00", "0", "0");
        subscriptions.recordUsage(ADMIN, 1, validContract, START, "valid-reading",
                BigDecimal.ONE, START);
        long badContract = contract("SUB-RANGE-BAD-AGGREGATE", "31.00", "0", "0");
        jdbc.update("""
                        INSERT INTO subscription_usage
                        (entity_id, contract_id, period_start, source_key, quantity, recorded_on, created_by)
                        VALUES (?, ?, ?, 'bad-part-one', ?, ?, 'admin'),
                               (?, ?, ?, 'bad-part-two', ?, ?, 'admin')
                        """, 1, badContract, START, new BigDecimal("6000000000000.000000"), START,
                1, badContract, START, new BigDecimal("4000000000000.000000"), START);

        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        IllegalArgumentException rejection = assertThrows(IllegalArgumentException.class,
                () -> transactions.executeWithoutResult(status ->
                        subscriptions.previewRenewals(ADMIN, 1, DUE)));
        assertTrue(rejection.getMessage()
                .contains("contract SUB-RANGE-BAD-AGGREGATE"));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_billing_preview "
                + "WHERE entity_id = 1"));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_history "
                + "WHERE entity_id = 1 AND event_type = 'PREVIEW_CREATED'"));
        assertEquals(0, count("SELECT COUNT(*) FROM local_notification "
                + "WHERE entity_id = 1 AND message LIKE 'Subscription renewal preview ready%'"));
        assertEquals(START.plusMonths(1),
                subscriptions.contract(ADMIN, 1, validContract)
                        .nextBillingDate());
        jdbc.update("DELETE FROM subscription_usage WHERE entity_id = 1 "
                + "AND contract_id IN (?, ?)", validContract, badContract);
        jdbc.update("DELETE FROM subscription_billing_preview WHERE entity_id = 1 "
                + "AND contract_id IN (?, ?)", validContract, badContract);
        jdbc.update("DELETE FROM subscription_history WHERE entity_id = 1 "
                + "AND contract_id IN (?, ?)", validContract, badContract);
        jdbc.update("DELETE FROM subscription_contract_rate WHERE entity_id = 1 "
                + "AND contract_id IN (?, ?)", validContract, badContract);
        jdbc.update("DELETE FROM subscription_contract WHERE entity_id = 1 "
                + "AND id IN (?, ?)", validContract, badContract);
    }

    @Test
    void concurrentIndividuallyValidReadingsRejectTheCombinedOverflow() throws Exception {
        long contractId = contract("SUB-RANGE-CONCURRENT", "0.00", "0", "0");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> reading = () -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent reading test was not released");
                }
                try {
                    subscriptions.recordUsage(ADMIN, 1, contractId, START,
                            "range-concurrent-" + Thread.currentThread()
                                    .threadId(),
                            new BigDecimal("6000000000000.000000"), START);
                    return true;
                } catch (IllegalArgumentException overflow) {
                    return false;
                }
            };
            Future<Boolean> first = executor.submit(reading);
            Future<Boolean> second = executor.submit(reading);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(1, java.util.List.of(first.get(10, TimeUnit.SECONDS),
                            second.get(10, TimeUnit.SECONDS))
                    .stream()
                    .filter(Boolean::booleanValue)
                    .count());
            assertEquals(1, count("SELECT COUNT(*) FROM subscription_usage "
                    + "WHERE entity_id = 1 AND contract_id = ?", contractId));
        } finally {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbc.update("DELETE FROM subscription_usage WHERE entity_id = 1 AND contract_id = ?",
                        contractId);
                jdbc.update("DELETE FROM subscription_history WHERE entity_id = 1 AND contract_id = ?",
                        contractId);
                jdbc.update("DELETE FROM subscription_contract_rate WHERE entity_id = 1 AND contract_id = ?",
                        contractId);
                jdbc.update("DELETE FROM subscription_contract WHERE entity_id = 1 AND id = ?",
                        contractId);
            });
        }
    }

    private long contract(String reference, String monthlyFee, String includedUnits,
                          String feePerUnit) {
        platform.legalEntity(ADMIN, 1);
        long accountId = crm.createAccount(ADMIN, 1, reference + "-CUSTOMER",
                "Billing range customer", AccountType.ORGANIZATION, null,
                reference + "-CUSTOMER-ID", null);
        long planId = subscriptions.createPlan(ADMIN, 1, reference + "-PLAN",
                "Billing range plan", new BigDecimal(monthlyFee), "EUR",
                new BigDecimal(includedUnits), new BigDecimal(feePerUnit), BigDecimal.ZERO);
        return subscriptions.createContract(ADMIN, 1, reference, accountId, planId, START);
    }

    private int count(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Integer.class, arguments);
    }
}
