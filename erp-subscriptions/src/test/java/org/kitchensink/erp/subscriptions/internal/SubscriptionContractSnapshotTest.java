// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshotEntry;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies point-in-time contract and effective-rate reads through the public subscription service.
 */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_contract_snapshot_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionContractSnapshotTest {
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
     * Checks inclusive starts and rate dates, exclusive cancellation and historical status independence.
     */
    @Test
    @Transactional
    void contractsAsOfUsesEffectiveTermsAndEndOfDayBoundaries() {
        LocalDate mayFifth = LocalDate.of(2026, 5, 5);
        LocalDate maySeventh = LocalDate.of(2026, 5, 7);
        LocalDate mayNinth = LocalDate.of(2026, 5, 9);
        LocalDate juneFirst = LocalDate.of(2026, 6, 1);
        clock.setDate(mayFifth);

        long accountId = customer("SUB-SNAPSHOT-CUSTOMER");
        long originalPlan = plan("SUB-SNAPSHOT-ORIGINAL", "Original rate", "30.00", "20.00");
        long replacementPlan = plan("SUB-SNAPSHOT-REPLACEMENT", "Replacement rate", "50.00", "60.00");
        long futurePlan = plan("SUB-SNAPSHOT-FUTURE", "Future rate", "70.00", "80.00");
        long cancellingContract = subscriptions.createContract(ADMIN, 1, "SUB-SNAPSHOT-CANCELS",
                accountId, originalPlan, mayFifth);
        subscriptions.changePlan(ADMIN, 1, cancellingContract, replacementPlan, maySeventh, "Scheduled upgrade");
        subscriptions.cancelContract(ADMIN, 1, cancellingContract, mayNinth, "Scheduled cancellation");
        long startingContract = subscriptions.createContract(ADMIN, 1, "SUB-SNAPSHOT-STARTS",
                accountId, originalPlan, maySeventh);
        subscriptions.changePlan(ADMIN, 1, startingContract, futurePlan, juneFirst, "Future upgrade");

        int historyCountBeforeRead = subscriptions.history(VIEWER, 1, cancellingContract).size();
        SubscriptionContractSnapshot startDateSnapshot = subscriptions.contractsAsOf(VIEWER, 1, mayFifth);
        assertEquals(1, startDateSnapshot.contracts().size());
        assertEquals(cancellingContract, startDateSnapshot.contracts().getFirst().contractId());
        assertEquals(1, startDateSnapshot.entityId());
        assertEquals(mayFifth, startDateSnapshot.asOfDate());
        assertEquals("EUR", startDateSnapshot.currency());
        assertEquals(mayFifth, startDateSnapshot.contracts().getFirst().rate().effectiveOn());
        assertEquals("30.00", startDateSnapshot.contracts().getFirst().rate().monthlyFee().toPlainString());
        assertEquals(historyCountBeforeRead, subscriptions.history(VIEWER, 1, cancellingContract).size());
        assertEquals(0, subscriptions.searchBillingPreviews(VIEWER, 1, "SUB-SNAPSHOT", 0, 10).total());

        clock.setDate(maySeventh);
        SubscriptionContractSnapshot beforeStartSnapshot = subscriptions.contractsAsOf(VIEWER, 1,
                maySeventh.minusDays(1));
        assertEquals(List.of(cancellingContract), contractIds(beforeStartSnapshot));

        SubscriptionContractSnapshot rateEffectiveSnapshot = subscriptions.contractsAsOf(VIEWER, 1, maySeventh);
        assertEquals(List.of(cancellingContract, startingContract), contractIds(rateEffectiveSnapshot));
        assertEquals("EUR", rateEffectiveSnapshot.currency());
        assertEquals("50.00", rateEffectiveSnapshot.contracts().getFirst().rate().monthlyFee().toPlainString());
        assertEquals("60.00", rateEffectiveSnapshot.contracts().getFirst()
                .rate().minimumCommitment().toPlainString());
        assertEquals(maySeventh, rateEffectiveSnapshot.contracts().getFirst().rate().effectiveOn());
        assertEquals(originalPlan, rateEffectiveSnapshot.contracts().getLast().rate().planId());

        clock.setDate(mayNinth);
        assertEquals(1, subscriptions.previewRenewals(ADMIN, 1, mayNinth));
        assertEquals("CANCELLED", subscriptions.contract(VIEWER, 1, cancellingContract).status().name());
        SubscriptionContractSnapshot beforeCancellationSnapshot = subscriptions.contractsAsOf(VIEWER, 1,
                mayNinth.minusDays(1));
        assertEquals(List.of(cancellingContract, startingContract), contractIds(beforeCancellationSnapshot));
        assertEquals(mayNinth, beforeCancellationSnapshot.contracts().getFirst().cancelledOn());
        assertEquals(replacementPlan, beforeCancellationSnapshot.contracts().getFirst().rate().planId());
        assertEquals(List.of(startingContract), contractIds(subscriptions.contractsAsOf(VIEWER, 1, mayNinth)));

        clock.setDate(juneFirst);
        SubscriptionContractSnapshot beforeFutureRateSnapshot = subscriptions.contractsAsOf(VIEWER, 1,
                juneFirst.minusDays(1));
        assertEquals(originalPlan, beforeFutureRateSnapshot.contracts().getFirst().rate().planId());
        SubscriptionContractSnapshot futureRateSnapshot = subscriptions.contractsAsOf(VIEWER, 1, juneFirst);
        assertEquals(futurePlan, futureRateSnapshot.contracts().getFirst().rate().planId());
        assertEquals(juneFirst, futureRateSnapshot.contracts().getFirst().rate().effectiveOn());
        assertThrows(UnsupportedOperationException.class, () -> futureRateSnapshot.contracts().clear());
    }

    /**
     * Checks required and entity-local dates, accessible-entity scope, and empty snapshot metadata.
     */
    @Test
    @Transactional
    void contractsAsOfValidatesDateAndEntityAndReturnsCompleteEmptySnapshot() {
        assertThrows(IllegalArgumentException.class, () -> subscriptions.contractsAsOf(VIEWER, 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.contractsAsOf(VIEWER, 1, TODAY.plusDays(1)));

        platform.setEntityTimeZone(ADMIN, 1, "Pacific/Honolulu");
        assertThrows(IllegalArgumentException.class, () -> subscriptions.contractsAsOf(VIEWER, 1, TODAY));
        platform.setEntityTimeZone(ADMIN, 1, "UTC");

        SubscriptionContractSnapshot emptySnapshot = subscriptions.contractsAsOf(VIEWER, 1, TODAY);
        assertEquals(1, emptySnapshot.entityId());
        assertEquals(TODAY, emptySnapshot.asOfDate());
        assertEquals("EUR", emptySnapshot.currency());
        assertTrue(emptySnapshot.contracts().isEmpty());

        platform.createLegalEntity(ADMIN, "SUB-SNAPSHOT-OTHER", "Other snapshot entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("SUB-SNAPSHOT-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class, () -> subscriptions.contractsAsOf(VIEWER, otherEntity, TODAY));
        SubscriptionContractSnapshot otherEntitySnapshot = subscriptions.contractsAsOf(ADMIN, otherEntity, TODAY);
        assertEquals("USD", otherEntitySnapshot.currency());
        assertTrue(otherEntitySnapshot.contracts().isEmpty());
    }

    private long customer(String reference) {
        return crm.createAccount(ADMIN, 1, reference, "Subscription snapshot test customer",
                AccountType.ORGANIZATION, null, reference + "-ID", null);
    }

    private long plan(String code, String name, String monthlyFee, String minimumCommitment) {
        return subscriptions.createPlan(ADMIN, 1, code, name, new BigDecimal(monthlyFee), "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal(minimumCommitment));
    }

    private static List<Long> contractIds(SubscriptionContractSnapshot snapshot) {
        return snapshot.contracts().stream()
                .map(SubscriptionContractSnapshotEntry::contractId)
                .toList();
    }
}