// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Independently verifies SUB-007 charge floors and rounding plus SUB-009 read/write access. */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_qa_charge_floors;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
@Transactional
@Rollback
class SubscriptionsQaChargeFloorTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate BILLING_DATE = LocalDate.of(2026, 6, 1);
    private static final LocalDate PERIOD_START = LocalDate.of(2026, 5, 1);

    @Autowired
    private SubscriptionService subscriptions;
    @Autowired
    private PlatformService platform;
    @Autowired
    private CrmService crm;
    @Autowired
    private SubscriptionTestApplication.TestClock clock;

    private long accountId;

    /** Creates the deterministic entity, customer, and billing date used by each case. */
    @BeforeEach
    void setUp() {
        clock.setDate(BILLING_DATE);
        platform.legalEntity(ADMIN, 1);
        accountId = crm.createAccount(ADMIN, 1, "SUB-QA-CHARGE-CUSTOMER",
                "Subscription QA charge customer", AccountType.ORGANIZATION, null,
                "SUB-QA-CHARGE-CUSTOMER-ID", null);
    }

    /** Checks below/equal/above minimum charges, a half-cent tie, and viewer permissions. */
    @Test
    void floorsUsageChargesBeforeRoundingAndAllowsViewerReadOnly() {
        long floorPlan = plan("SUB-QA-FLOOR", "20.00", "10", "2.00", "30.00");
        long belowFloor = contract("SUB-QA-FLOOR-BELOW", floorPlan, PERIOD_START);
        long atFloor = contract("SUB-QA-FLOOR-EQUAL", floorPlan, PERIOD_START);
        long aboveFloor = contract("SUB-QA-FLOOR-ABOVE", floorPlan, PERIOD_START);
        usage(belowFloor, "floor-below", "11");
        usage(atFloor, "floor-equal", "15");
        usage(aboveFloor, "floor-above", "16");

        long tiePlan = plan("SUB-QA-HALF-CENT", "0.00", "0", "0.01", "0.00");
        long halfCent = contract("SUB-QA-HALF-CENT", tiePlan, PERIOD_START);
        usage(halfCent, "half-cent", "0.5");

        assertEquals(4, subscriptions.previewRenewals(ADMIN, 1, BILLING_DATE));

        assertPreview("SUB-QA-FLOOR-BELOW", "30.00", PERIOD_START,
                BILLING_DATE.minusDays(1), BILLING_DATE);
        assertPreview("SUB-QA-FLOOR-EQUAL", "30.00", PERIOD_START,
                BILLING_DATE.minusDays(1), BILLING_DATE);
        assertPreview("SUB-QA-FLOOR-ABOVE", "32.00", PERIOD_START,
                BILLING_DATE.minusDays(1), BILLING_DATE);
        assertPreview("SUB-QA-HALF-CENT", "0.01", PERIOD_START,
                BILLING_DATE.minusDays(1), BILLING_DATE);

        assertThrows(SecurityException.class,
                () -> subscriptions.previewRenewals(VIEWER, 1, BILLING_DATE));
    }

    /** Checks SUB-007 prorates the minimum for ten active days of a 31-day cycle. */
    @Test
    void proratesTheMinimumBeforeCurrencyRounding() {
        LocalDate startsOn = LocalDate.of(2026, 1, 1);
        LocalDate cancellationDate = LocalDate.of(2026, 1, 10);
        clock.setDate(cancellationDate);
        long floorPlan = plan("SUB-QA-PARTIAL-FLOOR", "20.00", "10", "2.00", "30.00");
        long contractId = contract("SUB-QA-PARTIAL", floorPlan, startsOn);

        subscriptions.cancelContract(ADMIN, 1, contractId, cancellationDate, "QA partial cycle");
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, cancellationDate));

        assertPreview("SUB-QA-PARTIAL", "9.68", startsOn, cancellationDate, cancellationDate);
    }

    private long plan(String code, String monthlyFee, String includedUnits,
                      String feePerUnit, String minimumCommitment) {
        return subscriptions.createPlan(ADMIN, 1, code, code,
                new BigDecimal(monthlyFee), "EUR", new BigDecimal(includedUnits),
                new BigDecimal(feePerUnit), new BigDecimal(minimumCommitment));
    }

    private long contract(String reference, long planId, LocalDate startsOn) {
        return subscriptions.createContract(ADMIN, 1, reference, accountId, planId, startsOn);
    }

    private void usage(long contractId, String sourceKey, String quantity) {
        subscriptions.recordUsage(ADMIN, 1, contractId, PERIOD_START, sourceKey,
                new BigDecimal(quantity), BILLING_DATE);
    }

    private void assertPreview(String reference, String amount, LocalDate periodStart,
                               LocalDate periodEnd, LocalDate dueOn) {
        var page = subscriptions.searchBillingPreviews(VIEWER, 1, reference, 0, 10);
        assertEquals(1, page.total(), "Viewer can read the persisted preview for " + reference);
        SubscriptionBillingPreview preview = page.entries().getFirst();
        assertEquals(reference, preview.contractReference());
        assertEquals(periodStart, preview.periodStart());
        assertEquals(periodEnd, preview.periodEnd());
        assertEquals(dueOn, preview.dueOn());
        assertEquals(0, new BigDecimal(amount).compareTo(preview.amount()),
                "Unexpected amount for " + reference);
        assertEquals("PREVIEW", preview.status());
    }
}
