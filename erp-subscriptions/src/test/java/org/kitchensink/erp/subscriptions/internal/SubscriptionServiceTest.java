// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises subscription contracts against the actual Flyway schema and neighboring module APIs.
 */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_service_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionServiceTest {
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
    private SubscriptionTestApplication.TestClock clock;

    @BeforeEach
    void resetClock() {
        clock.setDate(TODAY);
    }

    /**
     * Checks immutable plan and contract creation, validation, search paging and entity scope.
     */
    @Test
    @Transactional
    void plansContractsSearchAndOwnership() {
        long accountId = customer("SUB-TEST-CUSTOMER");
        long planId = plan("SUB-TEST", "Standard", "31.00", "10", "2.50", "0");
        assertEquals(planId, plan("SUB-TEST", "Standard", "31.00", "10.000000", "2.50", "0.00"));
        assertThrows(IllegalArgumentException.class,
                () -> plan("SUB-TEST", "Changed", "31.00", "10", "2.50", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> plan("SUB-TEST", "Standard", "32.00", "10", "2.50", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> plan("SUB-TEST", "Standard", "31.00", "11", "2.50", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> plan("SUB-TEST", "Standard", "31.00", "10", "3.00", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> plan("SUB-TEST", "Standard", "31.00", "10", "2.50", "1.00"));
        assertThrows(SecurityException.class,
                () -> subscriptions.createPlan(VIEWER, 1, "SUB-DENIED", "Denied",
                        bd("1.00"), "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createPlan(ADMIN, 1, "SUB-USD", "Wrong currency",
                        bd("1.00"), "USD", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createPlan(ADMIN, 1, "SUB-ISO", "Unknown currency",
                        bd("1.00"), "XXX", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createPlan(ADMIN, 1, " ", "Blank", bd("1.00"),
                        "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createPlan(ADMIN, 1, "SUB-NEGATIVE", "Negative",
                        bd("-1.00"), "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createPlan(ADMIN, 1, "SUB-SCALE", "Scale",
                        bd("1.001"), "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createPlan(ADMIN, 1, "SUB-PRECISION", "Precision",
                        bd("10000000000000000.00"), "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        plan("SUB-TEST-SECOND", "Second plan", "10.00", "0", "0", "0");

        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-NULL-DATE", accountId, planId, null));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-NO-ACCOUNT", 999_999, planId, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-NO-PLAN", accountId, 999_999, TODAY));
        long otherAccountId = customer("SUB-TEST-CUSTOMER-2");
        long otherPlanId = plan("SUB-TEST-THIRD", "Third plan", "12.00", "0", "0", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-TEST-CONTRACT",
                accountId, planId, TODAY);
        assertEquals(contractId, subscriptions.createContract(ADMIN, 1, "SUB-TEST-CONTRACT",
                accountId, planId, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-TEST-CONTRACT",
                        accountId, planId, TODAY.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-TEST-CONTRACT",
                        otherAccountId, planId, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-TEST-CONTRACT",
                        accountId, otherPlanId, TODAY));
        long secondContractId = subscriptions.createContract(ADMIN, 1, "SUB-TEST-CONTRACT-2",
                accountId, planId, TODAY);

        var firstPlanPage = subscriptions.searchPlans(VIEWER, 1, "sub-test", 0, 1);
        assertEquals(1, firstPlanPage.entries().size());
        assertTrue(firstPlanPage.hasNext());
        assertTrue(subscriptions.searchPlans(VIEWER, 1, "", 0, 1).hasNext());
        assertFalse(subscriptions.searchPlans(VIEWER, 1, "", 2, 1).hasNext());
        assertEquals(1, subscriptions.searchContracts(VIEWER, 1, "", null, 0, 1)
                .entries()
                .size());
        assertTrue(subscriptions.searchContracts(VIEWER, 1, "", SubscriptionContractStatus.ACTIVE,
                0, 1).hasNext());
        assertEquals(secondContractId, subscriptions.contract(VIEWER, 1, secondContractId)
                .id());
        assertEquals(1, subscriptions.rateHistory(VIEWER, 1, contractId)
                .size());
        assertTrue(subscriptions.history(VIEWER, 1, contractId).stream()
                .anyMatch(event -> event.eventType().equals("CREATED")));
        assertTrue(subscriptions.searchPlans(VIEWER, 1, "not-found", 0, 10)
                .entries()
                .isEmpty());

        assertThrows(IllegalArgumentException.class, () -> subscriptions.contract(VIEWER, 1, 999_999));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.searchPlans(VIEWER, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchPlans(VIEWER, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.searchPlans(VIEWER, 1, "", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchPlans(VIEWER, 1, "", 1001, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchContracts(VIEWER, 1, "x".repeat(101), null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.searchContracts(
                VIEWER, 1, "", null, 0, 101));
        assertEquals(0, subscriptions.searchContracts(VIEWER, 1, "", null, 1000, 10)
                .entries()
                .size());

        platform.createLegalEntity(ADMIN, "SUB-TEST-OTHER", "Other subscription entity", "EUR");
        long otherEntity = platform.legalEntities(ADMIN)
                .stream()
                .filter(entity -> entity.code().equals("SUB-TEST-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        assertTrue(subscriptions.searchPlans(VIEWER, otherEntity, "", 0, 10)
                .entries()
                .isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.contract(VIEWER, otherEntity, contractId));
        assertThrows(SecurityException.class, () -> subscriptions.changePlan(
                VIEWER, 1, contractId, otherPlanId, TODAY, "Viewer must not amend rates"));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.changePlan(
                ADMIN, otherEntity, contractId, otherPlanId, TODAY, "Foreign contract"));
        assertEquals(1, subscriptions.rateHistory(VIEWER, 1, contractId).size());
        assertThrows(IllegalArgumentException.class, () -> subscriptions.contract(VIEWER, -1, contractId));
        assertFalse(subscriptions.history(VIEWER, 1, secondContractId)
                .isEmpty());
    }

    /**
     * Checks exact usage retries, boundaries, catch-up pricing, preview immutability and paging.
     */
    @Test
    @Transactional
    void usageAndRenewalPreviewsAreExactAndIdempotent() {
        long accountId = customer("SUB-TEST-METER-CUSTOMER");
        long planId = plan("SUB-METER", "Metered", "31.00", "10", "2.50", "0");
        LocalDate startsOn = TODAY.minusMonths(2).withDayOfMonth(1);
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-METER-CONTRACT",
                accountId, planId, startsOn);
        assertEquals(startsOn, subscriptions.currentPeriodStart(VIEWER, 1, contractId));
        var usage = subscriptions.recordUsage(ADMIN, 1, contractId, startsOn,
                "meter-1", bd("12"), TODAY);
        assertEquals(0, usage.quantity()
                .compareTo(subscriptions.recordUsage(ADMIN, 1, contractId, startsOn,
                        "meter-1", bd("12.000000"), TODAY).quantity()));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn, "meter-1", bd("13"), TODAY));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn.plusDays(1), "meter-wrong-period", bd("1"), TODAY));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn, "meter-negative", bd("-1"), TODAY));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn, "meter-scale", bd("1.0000001"), TODAY));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn, "meter-future", bd("1"), TODAY.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn, "meter-null-recorded", bd("1"), null));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                startsOn, "meter-1", bd("12"), TODAY.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.recordUsage(ADMIN, 1, contractId,
                null, "meter-null-period", bd("1"), TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.previewRenewals(ADMIN, 1, TODAY.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.previewRenewals(ADMIN, 1, null));
        assertEquals(2, subscriptions.previewRenewals(ADMIN, 1, TODAY));
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, TODAY));

        var previews = subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-METER", 0, 1);
        assertEquals(1, previews.entries().size());
        assertEquals(2, previews.total());
        assertTrue(previews.hasNext());
        assertEquals("31.00", previews.entries()
                .getFirst()
                .amount()
                .toPlainString());
        var earlierPreview = subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-METER", 1, 1)
                .entries().getFirst();
        assertEquals("36.00", earlierPreview.amount().toPlainString());
        assertEquals(0, usage.quantity()
                .compareTo(subscriptions.recordUsage(ADMIN, 1, contractId, startsOn,
                        "meter-1", bd("12"), TODAY).quantity()));
        var readings = subscriptions.usage(VIEWER, 1, contractId, startsOn);
        assertEquals(1, readings.size());
        assertEquals("meter-1", readings.getFirst().sourceKey());
        assertEquals(0, usage.quantity()
                .compareTo(readings.getFirst().quantity()));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.usage(VIEWER, 1, contractId, null));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchBillingPreviews(VIEWER, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchBillingPreviews(VIEWER, 1, "", 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId, startsOn,
                        "meter-after-preview", bd("1"), TODAY));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.usage(VIEWER, 1, 999_999, startsOn));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchBillingPreviews(VIEWER, -1, "", 0, 10));
        assertThrows(SecurityException.class,
                () -> subscriptions.previewRenewals(VIEWER, 1, TODAY));
        assertTrue(subscriptions.history(VIEWER, 1, contractId).stream()
                .anyMatch(event -> event.eventType()
                        .equals("PREVIEW_CREATED")));
    }

    /**
     * Checks entity-scoped billing-source reads preserve persisted preview identity without side effects.
     */
    @Test
    @Transactional
    void billingSourceResolvesImmutablePreviewByEntity() {
        long accountId = customer("SUB-BILLING-SOURCE-CUSTOMER");
        long firstPlan = plan("SUB-BILLING-SOURCE-1", "Source plan", "31.00", "10", "2.50", "0");
        LocalDate startsOn = TODAY.minusMonths(2).withDayOfMonth(1);
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-BILLING-SOURCE",
                accountId, firstPlan, startsOn);
        subscriptions.recordUsage(ADMIN, 1, contractId, startsOn, "source-usage", bd("12"), TODAY);

        assertEquals(2, subscriptions.previewRenewals(ADMIN, 1, TODAY));
        List<SubscriptionBillingPreview> previews = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-BILLING-SOURCE", 0, 10)
                .entries().stream()
                .sorted(Comparator.comparing(SubscriptionBillingPreview::periodStart))
                .toList();
        assertEquals(2, previews.size());
        SubscriptionBillingPreview firstPreview = previews.getFirst();
        SubscriptionBillingPreview secondPreview = previews.get(1);

        var source = subscriptions.resolveBillingSource(VIEWER, 1, firstPreview.id());
        assertEquals(1, source.entityId());
        assertEquals(accountId, source.accountId());
        assertEquals(firstPreview, source.preview());
        assertEquals(contractId, source.preview().contractId());
        assertEquals("SUB-BILLING-SOURCE", source.preview().contractReference());
        assertEquals(startsOn, source.preview().periodStart());
        assertEquals(LocalDate.of(2026, 3, 31), source.preview().periodEnd());
        assertEquals(LocalDate.of(2026, 4, 1), source.preview().dueOn());
        assertEquals("36.00", source.preview().amount().toPlainString());
        assertEquals("EUR", source.preview().currency());
        assertEquals("PREVIEW", source.preview().status());
        assertEquals("SUBSCRIPTION-1-" + firstPreview.id(), source.sourceKey());
        assertTrue(source.sourceKey().length() <= 60);

        var secondSource = subscriptions.resolveBillingSource(VIEWER, 1, secondPreview.id());
        assertNotEquals(source.sourceKey(), secondSource.sourceKey());
        assertEquals(source, subscriptions.resolveBillingSource(VIEWER, 1, firstPreview.id()));

        long secondPlan = plan("SUB-BILLING-SOURCE-2", "Later source plan", "50.00", "0", "0", "0");
        var contractBeforeRead = subscriptions.contract(VIEWER, 1, contractId);
        subscriptions.changePlan(ADMIN, 1, contractId, secondPlan,
                contractBeforeRead.nextBillingDate(), "Future source rate");
        var contractAfterRateChange = subscriptions.contract(VIEWER, 1, contractId);
        List<?> historyBeforeRead = subscriptions.history(VIEWER, 1, contractId);
        int noticesBeforeRead = platform.inbox(ADMIN, 1).size();

        assertEquals(source, subscriptions.resolveBillingSource(VIEWER, 1, firstPreview.id()));
        assertEquals(contractAfterRateChange, subscriptions.contract(VIEWER, 1, contractId));
        assertEquals(historyBeforeRead, subscriptions.history(VIEWER, 1, contractId));
        assertEquals(noticesBeforeRead, platform.inbox(ADMIN, 1).size());
        assertEquals(2, subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-BILLING-SOURCE", 0, 10)
                .total());

        platform.createLegalEntity(ADMIN, "SUB-SRC-OTHER", "Other source entity", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("SUB-SRC-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.resolveBillingSource(VIEWER, otherEntity, firstPreview.id()));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.resolveBillingSource(VIEWER, Long.MAX_VALUE, firstPreview.id()));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.resolveBillingSource(VIEWER, 1, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.resolveBillingSource(VIEWER, 1, 0));
    }

    /**
     * Checks rate-change precedence, scheduled cancellation, partial preview and due-date transition.
     */
    @Test
    @Transactional
    void rateChangesAndScheduledCancellationFollowLifecycle() {
        long accountId = customer("SUB-TEST-LIFECYCLE-CUSTOMER");
        long firstPlan = plan("SUB-LIFE-1", "Lifecycle one", "31.00", "0", "0", "0");
        long secondPlan = plan("SUB-LIFE-2", "Lifecycle two", "40.00", "0", "0", "0");
        long thirdPlan = plan("SUB-LIFE-3", "Lifecycle three", "50.00", "0", "0", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-LIFECYCLE",
                accountId, firstPlan, TODAY);
        LocalDate nextDue = TODAY.plusMonths(1);
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.changePlan(ADMIN, 1, contractId, secondPlan, TODAY.minusDays(1), "Retroactive"));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.changePlan(ADMIN, 1, contractId, secondPlan, null, "Missing date"));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.changePlan(ADMIN, 1, contractId, secondPlan, nextDue, " "));
        subscriptions.changePlan(ADMIN, 1, contractId, secondPlan, nextDue, "Upgrade");
        subscriptions.changePlan(ADMIN, 1, contractId, secondPlan, nextDue, "Upgrade");
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.changePlan(ADMIN, 1, contractId, thirdPlan, nextDue, "Conflicting rate"));
        assertEquals(2, subscriptions.rateHistory(VIEWER, 1, contractId)
                .size());

        assertThrows(IllegalArgumentException.class, () -> subscriptions.cancelContract(
                ADMIN, 1, contractId, TODAY.minusDays(1), "Retroactive"));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.cancelContract(ADMIN, 1, contractId, null, "Missing date"));
        LocalDate cancellationDate = TODAY.plusDays(1);
        subscriptions.cancelContract(ADMIN, 1, contractId, cancellationDate, "Scheduled end");
        subscriptions.cancelContract(ADMIN, 1, contractId, cancellationDate, "Scheduled end");
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.cancelContract(ADMIN, 1, contractId, cancellationDate, "Changed reason"));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.changePlan(ADMIN, 1, contractId, thirdPlan, nextDue, "After cancellation"));
        assertEquals(SubscriptionContractStatus.CANCELLATION_SCHEDULED,
                subscriptions.contract(VIEWER, 1, contractId).status());
        subscriptions.recordUsage(ADMIN, 1, contractId, TODAY, "before-cancel", bd("1"), TODAY);
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, TODAY));
        assertEquals(SubscriptionContractStatus.CANCELLATION_SCHEDULED,
                subscriptions.contract(VIEWER, 1, contractId).status());

        clock.setDate(cancellationDate);
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, cancellationDate));
        var contract = subscriptions.contract(VIEWER, 1, contractId);
        assertEquals(SubscriptionContractStatus.CANCELLED, contract.status());
        assertEquals(cancellationDate, contract.cancelledOn());
        var preview = subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-LIFECYCLE", 0, 10)
                .entries().getFirst();
        assertEquals(cancellationDate, preview.periodEnd());
        assertEquals("PREVIEW", preview.status());
        assertTrue(subscriptions.history(VIEWER, 1, contractId).stream()
                .anyMatch(event -> event.eventType()
                        .equals("CANCELLATION_EFFECTIVE")));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.recordUsage(ADMIN, 1, contractId, TODAY, "after-cancel", bd("1"),
                        cancellationDate));
        subscriptions.cancelContract(ADMIN, 1, contractId, cancellationDate, "Scheduled end");
        assertThrows(IllegalArgumentException.class, () -> subscriptions.cancelContract(
                ADMIN, 1, contractId, cancellationDate, "Changed reason"));

        long futureContract = subscriptions.createContract(ADMIN, 1, "SUB-FUTURE-START",
                accountId, firstPlan, TODAY.plusDays(10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.cancelContract(ADMIN, 1, futureContract, TODAY, "Before service"));

        long overdue = subscriptions.createContract(ADMIN, 1, "SUB-OVERDUE",
                accountId, firstPlan, TODAY.minusMonths(2).withDayOfMonth(1));
        assertThrows(IllegalArgumentException.class, () -> subscriptions.changePlan(
                ADMIN, 1, overdue, secondPlan, TODAY.plusMonths(1), "Preview first"));
    }

    /** Checks an effective mid-cycle rate contributes its inclusive service days to the preview. */
    @Test
    @Transactional
    void midCycleUpgradeProratesTheCurrentUnpreviewedPeriod() {
        LocalDate aprilFirst = LocalDate.of(2026, 4, 1);
        LocalDate aprilSixteenth = LocalDate.of(2026, 4, 16);
        clock.setDate(aprilSixteenth);
        long accountId = customer("SUB-TEST-MID-CYCLE-RATE-CUSTOMER");
        long oldPlan = plan("SUB-MID-CYCLE-RATE-OLD", "Old rate", "30.00", "0", "0", "0");
        long newPlan = plan("SUB-MID-CYCLE-RATE-NEW", "New rate", "60.00", "0", "0", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE-RATE",
                accountId, oldPlan, aprilFirst);

        subscriptions.changePlan(ADMIN, 1, contractId, newPlan, aprilSixteenth, "Mid-cycle upgrade");

        clock.setDate(LocalDate.of(2026, 5, 1));
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, LocalDate.of(2026, 5, 1)));
        SubscriptionBillingPreview preview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-RATE", 0, 10)
                .entries().getFirst();
        assertEquals(aprilFirst, preview.periodStart());
        assertEquals(LocalDate.of(2026, 4, 30), preview.periodEnd());
        assertEquals("45.00", preview.amount().toPlainString());

        LocalDate juneFirst = LocalDate.of(2026, 6, 1);
        clock.setDate(juneFirst);
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, juneFirst));
        SubscriptionBillingPreview mayPreview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-RATE", 0, 10)
                .entries().stream()
                .filter(row -> row.periodStart().equals(LocalDate.of(2026, 5, 1)))
                .findFirst()
                .orElseThrow();
        assertEquals("60.00", mayPreview.amount().toPlainString());
    }

    /** Checks a mid-cycle downgrade uses the same inclusive day weighting as an upgrade. */
    @Test
    @Transactional
    void midCycleDowngradeProratesTheCurrentUnpreviewedPeriod() {
        LocalDate aprilFirst = LocalDate.of(2026, 4, 1);
        LocalDate aprilSixteenth = LocalDate.of(2026, 4, 16);
        clock.setDate(aprilSixteenth);
        long accountId = customer("SUB-TEST-MID-CYCLE-DOWN-CUSTOMER");
        long oldPlan = plan("SUB-MID-CYCLE-DOWN-OLD", "Old rate", "60.00", "0", "0", "0");
        long newPlan = plan("SUB-MID-CYCLE-DOWN-NEW", "New rate", "30.00", "0", "0", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE-DOWN",
                accountId, oldPlan, aprilFirst);

        subscriptions.changePlan(ADMIN, 1, contractId, newPlan, aprilSixteenth, "Mid-cycle downgrade");

        clock.setDate(LocalDate.of(2026, 5, 1));
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, LocalDate.of(2026, 5, 1)));
        SubscriptionBillingPreview preview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-DOWN", 0, 10)
                .entries().getFirst();
        assertEquals("45.00", preview.amount().toPlainString());
    }

    /** Checks whole-period usage applies to each rate segment before the one final currency rounding. */
    @Test
    @Transactional
    void midCycleMeteredProrationUsesWholePeriodUsageAndRoundsOnce() {
        LocalDate aprilFirst = LocalDate.of(2026, 4, 1);
        LocalDate aprilSixteenth = LocalDate.of(2026, 4, 16);
        clock.setDate(aprilSixteenth);
        long accountId = customer("SUB-TEST-MID-CYCLE-METER-CUSTOMER");
        long oldPlan = plan("SUB-MID-CYCLE-METER-OLD", "Old metered rate", "20.00", "10", "2.00", "30.00");
        long newPlan = plan("SUB-MID-CYCLE-METER-NEW", "New metered rate", "40.00", "10", "3.00", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE-METER",
                accountId, oldPlan, aprilFirst);
        subscriptions.recordUsage(ADMIN, 1, contractId, aprilFirst,
                "mid-cycle-meter-reading", bd("12"), aprilSixteenth);
        subscriptions.changePlan(ADMIN, 1, contractId, newPlan, aprilSixteenth, "Metered amendment");

        clock.setDate(LocalDate.of(2026, 5, 1));
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, LocalDate.of(2026, 5, 1)));
        SubscriptionBillingPreview preview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-METER", 0, 10)
                .entries().getFirst();
        assertEquals("38.00", preview.amount().toPlainString());

        long pennyOldPlan = plan("SUB-MID-CYCLE-PENNY-OLD", "Old penny rate", "0.01", "0", "0", "0");
        long pennyNewPlan = plan("SUB-MID-CYCLE-PENNY-NEW", "New penny rate", "0.01", "0", "0", "0");
        long pennyContractId = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE-PENNY",
                accountId, pennyOldPlan, aprilFirst);
        clock.setDate(aprilSixteenth);
        subscriptions.changePlan(ADMIN, 1, pennyContractId, pennyNewPlan, aprilSixteenth, "Penny amendment");
        clock.setDate(LocalDate.of(2026, 5, 1));
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, LocalDate.of(2026, 5, 1)));
        SubscriptionBillingPreview pennyPreview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-PENNY", 0, 10)
                .entries().getFirst();
        assertEquals("0.01", pennyPreview.amount().toPlainString());
    }

    /** Checks the actual 29-day denominator for a February rate amendment in a leap year. */
    @Test
    @Transactional
    void midCycleChangeUsesActualLeapYearCycleDays() {
        LocalDate februaryFirst = LocalDate.of(2024, 2, 1);
        LocalDate februaryFifteenth = LocalDate.of(2024, 2, 15);
        clock.setDate(februaryFifteenth);
        long accountId = customer("SUB-TEST-MID-CYCLE-LEAP-CUSTOMER");
        long oldPlan = plan("SUB-MID-CYCLE-LEAP-OLD", "Old leap rate", "30.00", "0", "0", "0");
        long newPlan = plan("SUB-MID-CYCLE-LEAP-NEW", "New leap rate", "60.00", "0", "0", "0");
        long conflictPlan = plan("SUB-MID-CYCLE-LEAP-CONFLICT", "Conflicting rate", "70.00", "0", "0", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE-LEAP",
                accountId, oldPlan, februaryFirst);
        subscriptions.changePlan(ADMIN, 1, contractId, newPlan, februaryFifteenth, "Leap-year upgrade");
        subscriptions.changePlan(ADMIN, 1, contractId, newPlan, februaryFifteenth, "Leap-year upgrade");
        assertThrows(IllegalArgumentException.class, () -> subscriptions.changePlan(
                ADMIN, 1, contractId, conflictPlan, februaryFifteenth, "Conflicting amendment"));
        clock.setDate(LocalDate.of(2024, 3, 1));
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, LocalDate.of(2024, 3, 1)));
        SubscriptionBillingPreview leapPreview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-LEAP", 0, 10)
                .entries().getFirst();
        assertEquals("45.52", leapPreview.amount().toPlainString());
    }

    /** Checks inclusive cancellation, late exact replay and conflicting amendment preservation. */
    @Test
    @Transactional
    void lateMidCycleReplayPreservesCancellationPreview() {
        LocalDate aprilFirst = LocalDate.of(2026, 4, 1);
        LocalDate aprilSixteenth = LocalDate.of(2026, 4, 16);
        LocalDate aprilTwentieth = LocalDate.of(2026, 4, 20);
        clock.setDate(aprilSixteenth);
        long accountId = customer("SUB-TEST-MID-CYCLE-CANCEL-CUSTOMER");
        long aprilOldPlan = plan("SUB-MID-CYCLE-CANCEL-OLD", "Old cancel rate", "30.00", "0", "0", "0");
        long aprilNewPlan = plan("SUB-MID-CYCLE-CANCEL-NEW", "New cancel rate", "60.00", "0", "0", "0");
        long aprilConflictPlan = plan("SUB-MID-CYCLE-CANCEL-CONFLICT", "Conflicting cancel rate",
                "70.00", "0", "0", "0");
        long aprilContract = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE-CANCEL",
                accountId, aprilOldPlan, aprilFirst);
        subscriptions.changePlan(ADMIN, 1, aprilContract, aprilNewPlan, aprilSixteenth, "Cancellation-day upgrade");
        assertThrows(IllegalArgumentException.class, () -> subscriptions.changePlan(
                ADMIN, 1, aprilContract, aprilConflictPlan, aprilSixteenth.minusDays(1), "Retroactive"));
        subscriptions.cancelContract(ADMIN, 1, aprilContract, aprilTwentieth, "Cancel on amended rate");
        clock.setDate(aprilTwentieth);
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, aprilTwentieth));
        SubscriptionBillingPreview cancellationPreview = subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-CANCEL", 0, 10)
                .entries().getFirst();
        assertEquals("25.00", cancellationPreview.amount().toPlainString());
        int planChangeEvents = (int) subscriptions.history(VIEWER, 1, aprilContract).stream()
                .filter(event -> event.eventType().equals("PLAN_CHANGED"))
                .count();

        subscriptions.changePlan(ADMIN, 1, aprilContract, aprilNewPlan, aprilSixteenth, "Cancellation-day upgrade");

        assertEquals(planChangeEvents, subscriptions.history(VIEWER, 1, aprilContract).stream()
                .filter(event -> event.eventType().equals("PLAN_CHANGED"))
                .count());
        assertEquals(cancellationPreview, subscriptions.searchBillingPreviews(
                        VIEWER, 1, "SUB-MID-CYCLE-CANCEL", 0, 10).entries().getFirst());
    }

    /**
     * Checks the inclusive final service day for same-day and exact-renewal cancellations.
     */
    @Test
    @Transactional
    void cancellationIncludesStartDayAndRenewsIntoFinalDay() {
        LocalDate januaryFirst = LocalDate.of(2026, 1, 1);
        clock.setDate(januaryFirst);
        long accountId = customer("SUB-TEST-BOUNDARY-CUSTOMER");

        long startPlan = plan("SUB-BOUNDARY-START", "Start-day plan", "31.00",
                "0", "0", "0");
        long startContract = subscriptions.createContract(ADMIN, 1, "SUB-START-DAY",
                accountId, startPlan, januaryFirst);
        subscriptions.cancelContract(ADMIN, 1, startContract, januaryFirst, "End on start");
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, januaryFirst));
        List<SubscriptionBillingPreview> startPreviews =
                subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-START-DAY", 0, 10)
                        .entries();
        assertEquals(januaryFirst, startPreviews.getFirst().periodStart());
        assertEquals(januaryFirst, startPreviews.getFirst().periodEnd());
        assertEquals("1.00", startPreviews.getFirst().amount().toPlainString());
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, januaryFirst));

        LocalDate decemberFirst = LocalDate.of(2025, 12, 1);
        clock.setDate(januaryFirst);
        long renewalPlan = plan("SUB-BOUNDARY-RENEWAL", "Renewal-boundary plan", "31.00",
                "0", "0", "0");
        long renewalContract = subscriptions.createContract(ADMIN, 1, "SUB-RENEWAL-DAY",
                accountId, renewalPlan, decemberFirst);
        subscriptions.cancelContract(ADMIN, 1, renewalContract, januaryFirst, "End at renewal");
        assertEquals(2, subscriptions.previewRenewals(ADMIN, 1, januaryFirst));
        List<SubscriptionBillingPreview> renewalPreviews =
                subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-RENEWAL-DAY", 0, 10)
                        .entries().stream()
                        .sorted(Comparator.comparing(SubscriptionBillingPreview::periodStart))
                        .toList();
        assertEquals(List.of(
                        decemberFirst,
                        januaryFirst),
                renewalPreviews.stream()
                        .map(SubscriptionBillingPreview::periodStart)
                        .toList());
        assertEquals(List.of(
                        LocalDate.of(2025, 12, 31),
                        januaryFirst),
                renewalPreviews.stream()
                        .map(SubscriptionBillingPreview::periodEnd)
                        .toList());
        assertEquals(List.of("31.00", "1.00"),
                renewalPreviews.stream()
                        .map(preview -> preview.amount().toPlainString())
                        .toList());
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, januaryFirst));
    }

    /**
     * Checks that catch-up does not bill before cancellation and a retry changes no notice or period.
     */
    @Test
    @Transactional
    void scheduledMidCycleCancellationIsInclusiveAndRetrySafe() {
        LocalDate januaryFirst = LocalDate.of(2026, 1, 1);
        LocalDate januaryNinth = LocalDate.of(2026, 1, 9);
        LocalDate januaryTenth = LocalDate.of(2026, 1, 10);
        clock.setDate(januaryNinth);
        long accountId = customer("SUB-TEST-MID-CYCLE-CUSTOMER");
        long planId = plan("SUB-BOUNDARY-MID", "Mid-cycle plan", "31.00",
                "0", "0", "0");
        long contractId = subscriptions.createContract(ADMIN, 1, "SUB-MID-CYCLE",
                accountId, planId, januaryFirst);
        subscriptions.cancelContract(ADMIN, 1, contractId, januaryTenth, "Scheduled tenth");

        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, januaryNinth));
        assertTrue(subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-MID-CYCLE", 0, 10)
                .entries().isEmpty());

        clock.setDate(januaryTenth);
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, januaryTenth));
        SubscriptionBillingPreview preview =
                subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-MID-CYCLE", 0, 10)
                        .entries().getFirst();
        assertEquals(januaryFirst, preview.periodStart());
        assertEquals(januaryTenth, preview.periodEnd());
        assertEquals("10.00", preview.amount().toPlainString());
        assertEquals(SubscriptionContractStatus.CANCELLED,
                subscriptions.contract(VIEWER, 1, contractId).status());

        int noticesBeforeRetry = platform.inbox(ADMIN, 1).size();
        subscriptions.cancelContract(ADMIN, 1, contractId, januaryTenth, "Scheduled tenth");
        assertEquals(noticesBeforeRetry, platform.inbox(ADMIN, 1).size());
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, januaryTenth));
        assertEquals(1, subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-MID-CYCLE", 0, 10)
                .total());
        assertEquals(1, subscriptions.history(VIEWER, 1, contractId).stream()
                .filter(event -> event.eventType()
                        .equals("CANCELLATION_EFFECTIVE"))
                .count());
    }

    private long customer(String reference) {
        return crm.createAccount(ADMIN, 1, reference, "Subscription test customer",
                AccountType.ORGANIZATION, null, reference + "-ID", null);
    }

    private long plan(String code, String name, String monthlyFee, String includedUnits,
                      String feePerUnit, String minimumCommitment) {
        return subscriptions.createPlan(ADMIN, 1, code, name, bd(monthlyFee), "EUR",
                bd(includedUnits), bd(feePerUnit), bd(minimumCommitment));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
