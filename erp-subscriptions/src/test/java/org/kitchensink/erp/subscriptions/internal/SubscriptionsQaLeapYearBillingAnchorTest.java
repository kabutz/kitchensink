// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independently checks leap-year month-end billing anchors and catch-up idempotency. */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_qa_leap_billing_anchor;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
@Transactional
@Rollback
class SubscriptionsQaLeapYearBillingAnchorTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2024, 1, 31);
    private static final LocalDate THROUGH = LocalDate.of(2024, 5, 31);

    @Autowired private SubscriptionService subscriptions;
    @Autowired private CrmService crm;
    @Autowired private PlatformService platform;
    @Autowired private SubscriptionTestApplication.TestClock clock;

    /** Catches up four anchored cycles across leap February and resumes day 31 in March and May. */
    @Test
    void januaryEndContractClampsLeapMonthThenResumesOriginalBillingDay() {
        clock.setDate(THROUGH);
        platform.legalEntity(ADMIN, 1);
        long customerId = crm.createAccount(ADMIN, 1, "SUB-QA-LEAP-CUSTOMER",
                "Subscription leap-year customer", AccountType.ORGANIZATION, null,
                "SUB-QA-LEAP-CUSTOMER-ID", null);
        long planId = subscriptions.createPlan(ADMIN, 1, "SUB-QA-LEAP-PLAN", "Leap-year plan",
                new BigDecimal("31.00"), "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-QA-LEAP-CONTRACT",
                customerId, planId, START);

        assertEquals(31, subscriptions.contract(VIEWER, 1, contractId).billingDay());
        assertEquals(LocalDate.of(2024, 2, 29), subscriptions.contract(VIEWER, 1, contractId)
                .nextBillingDate());
        assertEquals(4, subscriptions.previewRenewals(ADMIN, 1, THROUGH));

        List<SubscriptionBillingPreview> previews = subscriptions.searchBillingPreviews(VIEWER, 1,
                        "SUB-QA-LEAP-CONTRACT", 0, 10).entries().stream()
                .sorted(Comparator.comparing(SubscriptionBillingPreview::periodStart))
                .toList();
        assertEquals(List.of(
                        LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 29),
                        LocalDate.of(2024, 3, 31), LocalDate.of(2024, 4, 30)),
                previews.stream().map(SubscriptionBillingPreview::periodStart).toList());
        assertEquals(List.of(
                        LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 30),
                        LocalDate.of(2024, 4, 29), LocalDate.of(2024, 5, 30)),
                previews.stream().map(SubscriptionBillingPreview::periodEnd).toList());
        assertEquals(List.of(
                        LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 31),
                        LocalDate.of(2024, 4, 30), LocalDate.of(2024, 5, 31)),
                previews.stream().map(SubscriptionBillingPreview::dueOn).toList());
        assertEquals(List.of("31.00", "31.00", "31.00", "31.00"),
                previews.stream().map(preview -> preview.amount().toPlainString()).toList());
        assertEquals("PREVIEW", previews.getFirst().status());
        assertEquals(LocalDate.of(2024, 6, 30), subscriptions.contract(VIEWER, 1, contractId)
                .nextBillingDate());

        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, THROUGH));
        var afterRetry = subscriptions.searchBillingPreviews(VIEWER, 1,
                "SUB-QA-LEAP-CONTRACT", 0, 10);
        assertEquals(4, afterRetry.total());
        assertEquals(previews.stream().map(SubscriptionBillingPreview::id).toList(),
                afterRetry.entries().stream()
                        .sorted(Comparator.comparing(SubscriptionBillingPreview::periodStart))
                        .map(SubscriptionBillingPreview::id).toList());
    }
}