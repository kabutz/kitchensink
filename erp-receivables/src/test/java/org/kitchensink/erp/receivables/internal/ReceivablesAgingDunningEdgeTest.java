// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.AgingBucket;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.DunningLevel;
import org.kitchensink.erp.receivables.api.DunningNotice;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/**
 * Covers aging bucket boundaries, collection-state changes, dunning snapshots and paging edges.
 */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_aging_dunning_edge;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration"
})
@Transactional
@Rollback
class ReceivablesAgingDunningEdgeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final BigDecimal INVOICE_GROSS = new BigDecimal("120.00");
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired
    private ReceivablesService receivables;
    @Autowired
    private CrmService crm;
    @Autowired
    private PricingService pricing;
    @Autowired
    private PlatformService platform;
    @Autowired
    private JdbcTemplate jdbc;

    private String suffix;
    private String taxCategory;
    private long accountId;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1)
                .stream()
                .noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        accountId = crm.createAccount(ADMIN, 1, "AR-EDGE-CUSTOMER-" + suffix,
                "AR edge customer " + suffix, AccountType.ORGANIZATION, null,
                "AR-EDGE-CUSTOMER-ID-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        taxCategory = "AR-EDGE-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "AR edge VAT " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        receivables.configurePaymentTerms(ADMIN, 1, 0);
    }

    @Test
    void agingAndCollectionsReflectExactBoundariesAndOpenBalances() {
        Map<Integer, Long> invoicesByDaysOverdue = new HashMap<>();
        for (int days : List.of(0, 1, 29, 30, 31, 59, 60, 61, 90, 91)) {
            invoicesByDaysOverdue.put(days,
                    postedInvoice("AR-EDGE-" + days + "-" + suffix, DATE.minusDays(days)));
        }
        allocate(invoicesByDaysOverdue.get(1), new BigDecimal("20.00"), "PARTIAL");

        List<AgingBucket> agingBeforeSettlement = receivables.aging(VIEWER, 1, DATE);
        assertBucket(agingBeforeSettlement, AgingBucketCode.CURRENT, "120.00", 1);
        assertBucket(agingBeforeSettlement, AgingBucketCode.DAYS_1_30, "340.00", 3);
        assertBucket(agingBeforeSettlement, AgingBucketCode.DAYS_31_60, "360.00", 3);
        assertBucket(agingBeforeSettlement, AgingBucketCode.DAYS_61_90, "240.00", 2);
        assertBucket(agingBeforeSettlement, AgingBucketCode.DAYS_90_PLUS, "120.00", 1);
        assertThrows(IllegalArgumentException.class, () -> receivables.aging(VIEWER, 1, null));

        List<DunningNotice> notices = receivables.simulateDunning(VIEWER, 1, DATE);
        Map<Long, DunningNotice> noticeByInvoice = notices.stream()
                .collect(Collectors.toMap(DunningNotice::invoiceId, notice -> notice));
        assertEquals(9, notices.size());
        assertFalse(noticeByInvoice.containsKey(invoicesByDaysOverdue.get(0)));
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(1), DunningLevel.L1, "100.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(29), DunningLevel.L1, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(30), DunningLevel.L2, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(31), DunningLevel.L2, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(59), DunningLevel.L2, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(60), DunningLevel.L3, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(61), DunningLevel.L3, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(90), DunningLevel.L3, "120.00");
        assertNotice(noticeByInvoice, invoicesByDaysOverdue.get(91), DunningLevel.L3, "120.00");
        assertThrows(IllegalArgumentException.class, () -> receivables.simulateDunning(VIEWER, 1, null));

        allocate(invoicesByDaysOverdue.get(30), INVOICE_GROSS, "SETTLED");
        List<AgingBucket> agingAfterSettlement = receivables.aging(VIEWER, 1, DATE);
        assertBucket(agingAfterSettlement, AgingBucketCode.CURRENT, "120.00", 1);
        assertBucket(agingAfterSettlement, AgingBucketCode.DAYS_1_30, "220.00", 2);
        assertBucket(agingAfterSettlement, AgingBucketCode.DAYS_31_60, "360.00", 3);
        assertBucket(agingAfterSettlement, AgingBucketCode.DAYS_61_90, "240.00", 2);
        assertBucket(agingAfterSettlement, AgingBucketCode.DAYS_90_PLUS, "120.00", 1);
        List<DunningNotice> noticesAfterSettlement = receivables.simulateDunning(VIEWER, 1, DATE);
        assertEquals(8, noticesAfterSettlement.size());
        assertFalse(noticesAfterSettlement.stream()
                .anyMatch(notice -> notice.invoiceId() == invoicesByDaysOverdue.get(30)));

        var firstPage = receivables.collectionsQueue(VIEWER, 1, "", 0, 2);
        assertEquals(9, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(invoicesByDaysOverdue.get(91), firstPage.entries()
                .getFirst()
                .id());
        assertEquals(invoicesByDaysOverdue.get(90), firstPage.entries()
                .get(1)
                .id());
        var lastPage = receivables.collectionsQueue(VIEWER, 1, "", 4, 2);
        assertEquals(1, lastPage.entries().size());
        assertFalse(lastPage.hasNext());

        var filtered = receivables.collectionsQueue(VIEWER, 1,
                "AR-EDGE-91-" + suffix, 0, 10);
        assertEquals(1, filtered.total());
        assertEquals(invoicesByDaysOverdue.get(91), filtered.entries()
                .getFirst()
                .id());

        var beyondRange = receivables.collectionsQueue(VIEWER, 1, "",
                Integer.MAX_VALUE, 100);
        assertTrue(beyondRange.entries().isEmpty());
        assertFalse(beyondRange.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.collectionsQueue(VIEWER, 1, "", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.collectionsQueue(VIEWER, 1, "", 0, 0));
    }

    @Test
    void dunningSnapshotsAreEntityScopedAndStableAfterSettlement() {
        long invoiceId = postedInvoice("AR-EDGE-SNAPSHOT-" + suffix, DATE.minusDays(1));
        String sourceKey = "AR-EDGE-DUNNING-" + suffix;
        int runCountBeforeSimulation = countDunningRuns(1, sourceKey);
        assertEquals(1, receivables.simulateDunning(VIEWER, 1, DATE).size());
        assertEquals(runCountBeforeSimulation, countDunningRuns(1, sourceKey));
        assertThrows(SecurityException.class,
                () -> receivables.runDunningSimulation(VIEWER, 1, DATE, sourceKey));

        long runId = receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey);
        var savedRun = receivables.dunningRun(VIEWER, 1, runId);
        assertEquals(1, savedRun.noticeCount());
        assertEquals(INVOICE_GROSS, savedRun.notices()
                .getFirst()
                .openBalance());

        allocate(invoiceId, INVOICE_GROSS, "SNAPSHOT-SETTLEMENT");
        assertTrue(receivables.simulateDunning(VIEWER, 1, DATE).isEmpty());
        String settledKey = sourceKey + "-SETTLED";
        long settledRunId = receivables.runDunningSimulation(ADMIN, 1, DATE, settledKey);
        assertEquals(0, receivables.dunningRun(VIEWER, 1, settledRunId)
                .noticeCount());
        assertEquals(runId, receivables.runDunningSimulation(ADMIN, 1, DATE, sourceKey));
        assertEquals(1, receivables.dunningRun(VIEWER, 1, runId)
                .notices()
                .size());
        assertThrows(IllegalArgumentException.class, () -> receivables.runDunningSimulation(
                ADMIN, 1, DATE.plusDays(1), sourceKey));

        long openInvoiceId = postedInvoice("AR-EDGE-OPEN-ENTITY-1-" + suffix, DATE.minusDays(1));
        assertEquals(1, receivables.simulateDunning(VIEWER, 1, DATE).size());
        assertEquals(openInvoiceId, receivables.collectionsQueue(VIEWER, 1, "", 0, 10)
                .entries().getFirst().id());
        assertEquals(1, receivables.aging(VIEWER, 1, DATE).stream()
                .mapToInt(AgingBucket::invoiceCount).sum());

        String otherEntityCode = "AR-EDGE-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "AR edge entity " + suffix, "EUR");
        LegalEntity otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst().orElseThrow();
        long otherEntityRunId = receivables.runDunningSimulation(ADMIN, otherEntity.id(),
                DATE, sourceKey);
        assertNotEquals(runId, otherEntityRunId);
        assertEquals(otherEntity.id(),
                receivables.dunningRun(ADMIN, otherEntity.id(), otherEntityRunId)
                        .entityId());
        assertTrue(receivables.dunningRun(ADMIN, otherEntity.id(), otherEntityRunId)
                .notices().isEmpty());
        assertTrue(receivables.collectionsQueue(ADMIN, otherEntity.id(), "", 0, 10)
                .entries().isEmpty());
        assertEquals(0, receivables.aging(ADMIN, otherEntity.id(), DATE).stream()
                .mapToInt(AgingBucket::invoiceCount).sum());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.dunningRun(ADMIN, otherEntity.id(), runId));
    }

    private long postedInvoice(String reference, LocalDate invoiceDate) {
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, reference,
                reference + "-KEY", accountId, "EUR", invoiceDate, "DE",
                List.of(new ManualInvoiceLineRequest(null, "AR edge item", BigDecimal.ONE,
                        new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private void allocate(long invoiceId, BigDecimal amount, String suffixPart) {
        String paymentReference = "AR-EDGE-PAY-" + suffixPart + "-" + suffix;
        long paymentId = receivables.recordPayment(ADMIN, 1, paymentReference,
                paymentReference + "-KEY", accountId, amount, "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, amount);
    }

    private int countDunningRuns(long entityId, String sourceKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM receivables_dunning_run "
                + "WHERE entity_id = ? AND source_key = ?", Integer.class, entityId, sourceKey);
    }

    private void assertBucket(List<AgingBucket> buckets, AgingBucketCode code,
                              String amount, int invoiceCount) {
        AgingBucket bucket = buckets.stream()
                .filter(candidate -> candidate.code() == code)
                .findFirst()
                .orElseThrow();
        assertEquals(new BigDecimal(amount), bucket.amount());
        assertEquals(invoiceCount, bucket.invoiceCount());
    }

    private void assertNotice(Map<Long, DunningNotice> noticeByInvoice, long invoiceId,
                              DunningLevel level, String openBalance) {
        DunningNotice notice = noticeByInvoice.get(invoiceId);
        assertEquals(level, notice.level());
        assertEquals(new BigDecimal(openBalance), notice.openBalance());
    }
}
