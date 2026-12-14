// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently verifies SUB-008 renewal rollback, replay, and concurrent exactly-once effects. */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_qa_renewal_recovery;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionsQaRenewalRecoveryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate PERIOD_START = LocalDate.of(2026, 4, 15);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 5, 15);
    private static final LocalDate NEXT_DUE_DATE = LocalDate.of(2026, 6, 15);
    private static final BigDecimal MONTHLY_FEE = new BigDecimal("20.00");

    @Autowired
    private SubscriptionService subscriptions;
    @Autowired
    private PlatformService platform;
    @Autowired
    private CrmService crm;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private SubscriptionTestApplication.TestClock clock;

    /** Creates the fixed-time entity for real database-backed renewals. */
    @BeforeEach
    void setUp() {
        clock.setDate(DUE_DATE);
        platform.legalEntity(ADMIN, 1);
    }

    /** A failure after calculation must roll back the preview, date, history, and inbox notice. */
    @Test
    void rollsBackRenewalEffectsAndCommitsOnePreviewOnRetry() {
        String reference = "SUB-QA-ROLLBACK";
        long contractId = contract(reference);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, DUE_DATE));
            throw new IllegalStateException("Simulated failure after renewal calculation");
        }));

        assertEquals(DUE_DATE, subscriptions.contract(VIEWER, 1, contractId).nextBillingDate());
        assertRenewalEffects(reference, contractId, 0);

        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, DUE_DATE));
        assertEquals(NEXT_DUE_DATE, subscriptions.contract(VIEWER, 1, contractId).nextBillingDate());
        assertRenewalEffects(reference, contractId, 1);
        assertPreview(reference, contractId);

        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, DUE_DATE));
        assertRenewalEffects(reference, contractId, 1);
    }

    /** Two synchronized runs for one due entity cycle persist one period and one local notice. */
    @Test
    void concurrentSameEntityRenewalsCreateExactlyOnePeriodAndNotice() throws Exception {
        String reference = "SUB-QA-CONCURRENT-RENEWAL";
        long contractId = contract(reference);

        List<Integer> created = concurrently(() -> subscriptions.previewRenewals(ADMIN, 1, DUE_DATE));

        assertEquals(1, created.stream().mapToInt(Integer::intValue).sum());
        assertEquals(NEXT_DUE_DATE, subscriptions.contract(VIEWER, 1, contractId).nextBillingDate());
        assertRenewalEffects(reference, contractId, 1);
        assertPreview(reference, contractId);
    }

    private long contract(String reference) {
        long accountId = crm.createAccount(ADMIN, 1, reference,
                "Subscription QA recovery customer", AccountType.ORGANIZATION, null,
                reference + "-ID", null);
        long planId = subscriptions.createPlan(ADMIN, 1, reference + "-PLAN", reference + " plan",
                MONTHLY_FEE, "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        return subscriptions.createContract(ADMIN, 1, reference, accountId, planId, PERIOD_START);
    }

    private void assertRenewalEffects(String reference, long contractId, int expectedCount) {
        assertEquals(expectedCount, count("SELECT COUNT(*) FROM subscription_billing_preview "
                + "WHERE entity_id = ? AND contract_id = ?", 1, contractId));
        assertEquals(expectedCount, count("SELECT COUNT(*) FROM subscription_history "
                + "WHERE entity_id = ? AND contract_id = ? AND event_type = 'PREVIEW_CREATED'",
                1, contractId));
        String notice = "Subscription renewal preview ready for " + reference + " due " + DUE_DATE;
        assertEquals(expectedCount, count("SELECT COUNT(*) FROM local_notification "
                + "WHERE entity_id = ? AND recipient = ? AND message = ?", 1, ADMIN.id(), notice));
    }

    private void assertPreview(String reference, long contractId) {
        var page = subscriptions.searchBillingPreviews(VIEWER, 1, reference, 0, 10);
        assertEquals(1, page.total());
        SubscriptionBillingPreview preview = page.entries().getFirst();
        assertEquals(contractId, preview.contractId());
        assertEquals(PERIOD_START, preview.periodStart());
        assertEquals(DUE_DATE.minusDays(1), preview.periodEnd());
        assertEquals(DUE_DATE, preview.dueOn());
        assertEquals(0, MONTHLY_FEE.compareTo(preview.amount()));
        assertEquals("PREVIEW", preview.status());
    }

    private int count(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Integer.class, arguments);
    }

    private static <T> List<T> concurrently(Callable<T> command) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> awaitAndRun(ready, start, command));
            var second = executor.submit(() -> awaitAndRun(ready, start, command));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
    }

    private static <T> T awaitAndRun(CountDownLatch ready, CountDownLatch start,
                                     Callable<T> command) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent renewal was not released");
        }
        return command.call();
    }
}
