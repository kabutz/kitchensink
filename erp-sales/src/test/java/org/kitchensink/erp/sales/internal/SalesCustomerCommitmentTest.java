// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderCustomerCancellationLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderPromiseLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies append-only customer commitment events independently of Sales order lifecycle changes. */
@SpringBootTest(classes = {SalesTestApplication.class, SalesCustomerCommitmentTest.SalesClockConfiguration.class},
        properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_customer_commitments;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.main.allow-bean-definition-overriding=true",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration"
})
class SalesCustomerCommitmentTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate ORDER_DATE = LocalDate.of(2030, 6, 15);
    private static final ZoneId PROMISE_ZONE = ZoneId.of("Europe/Berlin");
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final AdjustableClock TEST_CLOCK = new AdjustableClock();

    @Autowired private SalesService sales;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private AdjustableClock clock;

    private String suffix;
    private String originalTimeZone;
    private long accountId;
    private long firstSkuId;
    private long secondSkuId;
    private long caseSkuId;
    private String caseUnitCode;
    private long priceBookId;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        clock.set(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        originalTimeZone = platform.entityTimeZone(ADMIN, 1);
        platform.setEntityTimeZone(ADMIN, 1, PROMISE_ZONE.getId());
        accountId = crm.createAccount(ADMIN, 1, "SC-CUSTOMER-" + suffix, "Commitment Customer " + suffix,
                AccountType.ORGANIZATION, null, "SC-CUSTOMER-ID-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.ON_HOLD);
        String family = "SC-FAMILY-" + suffix;
        String category = "SC-CATEGORY-" + suffix;
        long familyId = catalog.createFamily(ADMIN, 1, family, "Commitment Family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Commitment Category " + suffix, null);
        catalog.createAttributeDefinition(ADMIN, 1, familyId, "PACKAGE", "Package type", false, "");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        firstSkuId = createSku("SC-SKU-A-" + suffix, family, category);
        secondSkuId = createSku("SC-SKU-B-" + suffix, family, category);
        caseUnitCode = "CASE-" + suffix;
        catalog.createUnit(ADMIN, 1, caseUnitCode, "Case " + suffix, "COUNT", new BigDecimal("12"));
        long caseRootSkuId = catalog.createProduct(ADMIN, 1, "SC-CASE-ROOT-" + suffix,
                "Case base product " + suffix, family, category, "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "",
                Map.of("PACKAGE", "BASE"));
        long caseProductId = catalog.sku(ADMIN, 1, caseRootSkuId).productId();
        caseSkuId = catalog.createVariant(ADMIN, 1, caseProductId, "SC-CASE-SKU-" + suffix,
                "Case sales unit " + suffix, caseUnitCode, TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "",
                Map.of("PACKAGE", "CASE"));
        catalog.changeLifecycle(ADMIN, 1, caseSkuId, CatalogLifecycle.ACTIVE);
        priceBookId = pricing.createPriceBook(ADMIN, 1, "SC-BOOK-" + suffix, "Commitment Book " + suffix,
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, firstSkuId, new BigDecimal("20.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, priceBookId, secondSkuId, new BigDecimal("30.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, priceBookId, caseSkuId, new BigDecimal("240.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
    }

    @AfterEach
    void restoreEntityTimeZone() {
        if (originalTimeZone != null) {
            platform.setEntityTimeZone(ADMIN, 1, originalTimeZone);
        }
    }

    /** A promise is gated by credit approval, snapshots all lines and is exact-key idempotent. */
    @Test
    void customerCommitmentRequiresApprovedCreditAndSnapshotsEveryLine() {
        long orderId = createOrder("SC-PROMISE-" + suffix);
        sales.submitOrder(ADMIN, 1, orderId);
        assertEquals(SalesOrderStatus.ON_HOLD, sales.order(ADMIN, 1, orderId).status());
        assertEquals(0, eventCount(orderId));
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCommitment(
                ADMIN, 1, orderId, "SC-PROMISE-KEY-" + suffix, promiseDate(5)));
        assertEquals(0, eventCount(orderId));

        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        platform.setEntityTimeZone(ADMIN, 1, PROMISE_ZONE.getId());
        LocalDate promisedDate = promiseDate(5);
        int historyBefore = sales.history(VIEWER, 1, orderId).size();
        int auditBefore = platform.audit(ADMIN).size();

        long eventId = sales.recordCustomerCommitment(ADMIN, 1, orderId, "SC-PROMISE-KEY-" + suffix,
                promisedDate);
        assertEquals(eventId, sales.recordCustomerCommitment(ADMIN, 1, orderId,
                "sc-promise-key-" + suffix, promisedDate));

        CommitmentEvent event = commitmentEvent(eventId);
        assertEquals("PROMISE", event.eventType());
        assertEquals(1, event.revisionNumber());
        assertEquals(promisedDate, event.promisedDate());
        assertEquals(PROMISE_ZONE.getId(), event.entityTimeZone());
        assertTrue(event.effective());
        assertNotNull(event.customerAcceptedAt());
        assertNotNull(event.recordedAt());
        assertEquals(List.of("5.000000", "3.000000"), commitmentLines(eventId).stream()
                .map(line -> line.promisedQuantity().toPlainString()).toList());
        assertEquals(List.of("EA", "EA"), commitmentLines(eventId).stream()
                .map(CommitmentLine::unitCode).toList());
        assertEquals(SalesOrderStatus.ON_HOLD, sales.order(VIEWER, 1, orderId).status());
        assertEquals(historyBefore, sales.history(VIEWER, 1, orderId).size());
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCommitment(
                ADMIN, 1, orderId, "SC-PROMISE-KEY-" + suffix, promisedDate.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCommitment(
                ADMIN, 1, orderId, "SC-PROMISE-OTHER-" + suffix, promisedDate));
        assertThrows(SecurityException.class, () -> sales.recordCustomerCommitment(
                VIEWER, 1, orderId, "SC-PROMISE-VIEWER-" + suffix, promisedDate));
        assertEquals(1, eventCount(orderId));
    }

    /** Promise, amendment and cancellation snapshots retain Catalog-converted base quantities and units. */
    @Test
    void commitmentLineSnapshotsStoreConvertedProductBaseQuantities() {
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = sales.createOrder(ADMIN, 1, "SC-BASE-PROMISE-" + suffix, accountId, priceBookId,
                ORDER_DATE, "DE", List.of(new SalesOrderLineRequest(caseSkuId, new BigDecimal("2"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        LocalDate promisedDate = promiseDate(5);

        long promiseId = sales.recordCustomerCommitment(ADMIN, 1, orderId, "SC-BASE-PROMISE-KEY-" + suffix,
                promisedDate);
        CommitmentLine promiseLine = commitmentLines(promiseId).getFirst();
        assertEquals(new BigDecimal("2.000000"), promiseLine.promisedQuantity());
        assertEquals(caseUnitCode, promiseLine.unitCode());
        assertEquals(new BigDecimal("24.000000"), promiseLine.baseQuantity());
        assertEquals("EA", promiseLine.baseUnitCode());

        long amendmentId = sales.amendCustomerCommitment(ADMIN, 1, orderId, "SC-BASE-AMEND-KEY-" + suffix,
                promisedDate.plusDays(2), List.of(new SalesOrderPromiseLineRequest(1, new BigDecimal("1.5"))));
        CommitmentLine amendmentLine = commitmentLines(amendmentId).getFirst();
        assertEquals(new BigDecimal("1.500000"), amendmentLine.promisedQuantity());
        assertEquals(new BigDecimal("18.000000"), amendmentLine.baseQuantity());
        assertEquals("EA", amendmentLine.baseUnitCode());

        long cancellationId = sales.recordCustomerCancellation(ADMIN, 1, orderId, "SC-BASE-CANCEL-KEY-" + suffix,
                List.of(new SalesOrderCustomerCancellationLineRequest(1, new BigDecimal("0.5"))));
        CancellationLine cancellationLine = cancellationLines(cancellationId).getFirst();
        assertEquals(new BigDecimal("0.500000"), cancellationLine.cancelledQuantity());
        assertEquals(caseUnitCode, cancellationLine.unitCode());
        assertEquals(new BigDecimal("6.000000"), cancellationLine.baseQuantity());
        assertEquals("EA", cancellationLine.baseUnitCode());
    }

    /** A stale Catalog reference leaves base data absent rather than inferring a conversion. */
    @Test
    void unavailableCatalogConversionLeavesBaseSnapshotUnset() {
        long orderId = approvedOpenOrder("SC-BASE-MISSING-" + suffix);
        jdbc.update("UPDATE sales_order_line SET sku_id = ? WHERE entity_id = 1 AND order_id = ? "
                        + "AND line_number = 1", Long.MAX_VALUE, orderId);

        long promiseId = sales.recordCustomerCommitment(ADMIN, 1, orderId,
                "SC-BASE-MISSING-KEY-" + suffix, promiseDate(5));

        List<CommitmentLine> lines = commitmentLines(promiseId);
        assertEquals(2, lines.size());
        assertEquals("EA", lines.getFirst().unitCode());
        assertNull(lines.getFirst().baseQuantity());
        assertNull(lines.getFirst().baseUnitCode());
        assertEquals(new BigDecimal("3.000000"), lines.get(1).baseQuantity());
        assertEquals("EA", lines.get(1).baseUnitCode());
    }

    /** Amendments preserve prior history and become effective only before the prior promised date. */
    @Test
    void customerCommitmentAmendmentsAppendCompleteSnapshotsAndRespectDueDate() {
        long orderId = approvedOpenOrder("SC-AMEND-" + suffix);
        LocalDate originalDate = promiseDate(5);
        long promiseId = sales.recordCustomerCommitment(ADMIN, 1, orderId, "SC-AMEND-PROMISE-" + suffix,
                originalDate);
        List<SalesOrderPromiseLineRequest> amendmentLines = List.of(
                new SalesOrderPromiseLineRequest(2, new BigDecimal("2")),
                new SalesOrderPromiseLineRequest(1, new BigDecimal("4")));
        LocalDate amendedDate = originalDate.plusDays(2);

        long amendmentId = sales.amendCustomerCommitment(ADMIN, 1, orderId, "SC-AMEND-KEY-" + suffix,
                amendedDate, amendmentLines);
        assertEquals(amendmentId, sales.amendCustomerCommitment(ADMIN, 1, orderId,
                "SC-AMEND-KEY-" + suffix, amendedDate, List.of(
                        new SalesOrderPromiseLineRequest(1, new BigDecimal("4.000000")),
                        new SalesOrderPromiseLineRequest(2, new BigDecimal("2.000000")))));
        CommitmentEvent effectiveAmendment = commitmentEvent(amendmentId);
        assertEquals("AMENDMENT", effectiveAmendment.eventType());
        assertEquals(2, effectiveAmendment.revisionNumber());
        assertEquals(promiseId, effectiveAmendment.previousRevisionId());
        assertEquals(amendedDate, effectiveAmendment.promisedDate());
        assertTrue(effectiveAmendment.effective());
        assertEquals(List.of("4.000000", "2.000000"), commitmentLines(amendmentId).stream()
                .map(line -> line.promisedQuantity().toPlainString()).toList());
        assertThrows(IllegalArgumentException.class, () -> sales.amendCustomerCommitment(
                ADMIN, 1, orderId, "SC-AMEND-KEY-" + suffix, amendedDate, List.of(
                        new SalesOrderPromiseLineRequest(1, new BigDecimal("3")),
                        new SalesOrderPromiseLineRequest(2, new BigDecimal("2")))));
        assertThrows(IllegalArgumentException.class, () -> sales.amendCustomerCommitment(
                ADMIN, 1, orderId, "SC-AMEND-INCOMPLETE-" + suffix, amendedDate,
                List.of(new SalesOrderPromiseLineRequest(1, BigDecimal.ONE))));
        assertEquals(SalesOrderStatus.OPEN, sales.order(ADMIN, 1, orderId).status());
        assertEquals(new BigDecimal("5.000000"), sales.order(ADMIN, 1, orderId).lines().getFirst().orderedQuantity());

        LocalDate dueToday = clock.instant().atZone(PROMISE_ZONE).toLocalDate();
        Instant dueBoundary = dueToday.atStartOfDay(PROMISE_ZONE).toInstant();
        clock.set(dueBoundary.minusSeconds(1));
        long lateOrderId = approvedOpenOrder("SC-LATE-AMEND-" + suffix);
        long latePriorId = sales.recordCustomerCommitment(ADMIN, 1, lateOrderId,
                "SC-LATE-AMEND-PROMISE-" + suffix, dueToday);
        assertTrue(commitmentEvent(latePriorId).recordedAt().isBefore(dueBoundary));
        clock.set(dueBoundary);
        long lateAmendmentId = sales.amendCustomerCommitment(ADMIN, 1, lateOrderId,
                "SC-LATE-AMEND-KEY-" + suffix, dueToday.plusDays(4), fullPromiseLines());
        CommitmentEvent lateAmendment = commitmentEvent(lateAmendmentId);
        assertEquals(latePriorId, lateAmendment.previousRevisionId());
        assertEquals(dueBoundary, lateAmendment.customerAcceptedAt());
        assertEquals(dueBoundary, lateAmendment.recordedAt());
        assertFalse(lateAmendment.effective());
        assertEquals(latePriorId, currentEffectiveCommitmentId(lateOrderId));
    }

    /** Customer cancellations are bounded by effective remaining promise and never mutate Sales quantities. */
    @Test
    void customerCancellationReducesOnlyEffectiveCommitmentQuantities() {
        long orderId = approvedOpenOrder("SC-CANCEL-" + suffix);
        long promiseId = sales.recordCustomerCommitment(ADMIN, 1, orderId, "SC-CANCEL-PROMISE-" + suffix,
                promiseDate(5));
        List<SalesOrderCustomerCancellationLineRequest> lines = List.of(
                new SalesOrderCustomerCancellationLineRequest(1, new BigDecimal("2")),
                new SalesOrderCustomerCancellationLineRequest(2, BigDecimal.ONE));
        int auditBefore = platform.audit(ADMIN).size();

        long cancellationId = sales.recordCustomerCancellation(ADMIN, 1, orderId,
                "SC-CANCEL-KEY-" + suffix, lines);
        assertEquals(cancellationId, sales.recordCustomerCancellation(ADMIN, 1, orderId,
                "SC-CANCEL-KEY-" + suffix, List.of(
                        new SalesOrderCustomerCancellationLineRequest(2, new BigDecimal("1.000000")),
                        new SalesOrderCustomerCancellationLineRequest(1, new BigDecimal("2.000000")))));
        CommitmentEvent cancellation = commitmentEvent(cancellationId);
        assertEquals("CUSTOMER_CANCELLATION", cancellation.eventType());
        assertEquals(promiseId, cancellation.previousRevisionId());
        assertTrue(cancellation.effective());
        assertEquals(List.of("2.000000", "1.000000"), cancellationLines(cancellationId).stream()
                .map(CancellationLine::cancelledQuantity).map(BigDecimal::toPlainString).toList());
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCancellation(ADMIN, 1, orderId,
                "SC-CANCEL-OVERDRAW-" + suffix,
                List.of(new SalesOrderCustomerCancellationLineRequest(1, new BigDecimal("4")))));
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCancellation(ADMIN, 1, orderId,
                "SC-CANCEL-KEY-" + suffix,
                List.of(new SalesOrderCustomerCancellationLineRequest(1, new BigDecimal("3")))));
        SalesOrder currentOrder = sales.order(VIEWER, 1, orderId);
        assertEquals(SalesOrderStatus.OPEN, currentOrder.status());
        assertEquals(BigDecimal.ZERO.setScale(6), currentOrder.lines().getFirst().cancelledQuantity());
        assertEquals(new BigDecimal("5.000000"), currentOrder.lines().getFirst().orderedQuantity());

        LocalDate dueToday = clock.instant().atZone(PROMISE_ZONE).toLocalDate();
        Instant dueBoundary = dueToday.atStartOfDay(PROMISE_ZONE).toInstant();
        clock.set(dueBoundary.minusSeconds(1));
        long lateOrderId = approvedOpenOrder("SC-LATE-CANCEL-" + suffix);
        long latePromiseId = sales.recordCustomerCommitment(ADMIN, 1, lateOrderId,
                "SC-LATE-CANCEL-PROMISE-" + suffix, dueToday);
        assertTrue(commitmentEvent(latePromiseId).recordedAt().isBefore(dueBoundary));
        clock.set(dueBoundary);
        long lateCancellationId = sales.recordCustomerCancellation(ADMIN, 1, lateOrderId,
                "SC-LATE-CANCEL-KEY-" + suffix,
                List.of(new SalesOrderCustomerCancellationLineRequest(1, BigDecimal.ONE)));
        CommitmentEvent lateCancellation = commitmentEvent(lateCancellationId);
        assertEquals(latePromiseId, lateCancellation.previousRevisionId());
        assertEquals(dueBoundary, lateCancellation.customerAcceptedAt());
        assertEquals(dueBoundary, lateCancellation.recordedAt());
        assertFalse(lateCancellation.effective());
        assertEquals(SalesOrderStatus.OPEN, sales.order(ADMIN, 1, lateOrderId).status());
        assertEquals(BigDecimal.ZERO.setScale(6),
                sales.order(ADMIN, 1, lateOrderId).lines().getFirst().cancelledQuantity());
    }

    /** Retry records and Platform audit join the caller transaction, and writes remain entity-scoped. */
    @Test
    void commitmentCommandsRollbackAndEnforceEntityIsolation() {
        long orderId = approvedOpenOrder("SC-ROLLBACK-" + suffix);
        LocalDate date = promiseDate(5);
        int auditBefore = platform.audit(ADMIN).size();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            sales.recordCustomerCommitment(ADMIN, 1, orderId, "SC-ROLLBACK-KEY-" + suffix, date);
            throw new IllegalStateException("rollback commitment transaction");
        }));
        assertEquals(0, eventCount(orderId));
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        long eventId = sales.recordCustomerCommitment(ADMIN, 1, orderId, "SC-ROLLBACK-KEY-" + suffix, date);
        assertTrue(eventId > 0);
        int auditAfterPromise = platform.audit(ADMIN).size();
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            sales.amendCustomerCommitment(ADMIN, 1, orderId, "SC-ROLLBACK-AMEND-" + suffix,
                    date.plusDays(1), fullPromiseLines());
            throw new IllegalStateException("rollback commitment amendment");
        }));
        assertEquals(1, eventCount(orderId));
        assertEquals(auditAfterPromise, platform.audit(ADMIN).size());
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            sales.recordCustomerCancellation(ADMIN, 1, orderId, "SC-ROLLBACK-CANCEL-" + suffix,
                    List.of(new SalesOrderCustomerCancellationLineRequest(1, BigDecimal.ONE)));
            throw new IllegalStateException("rollback customer cancellation");
        }));
        assertEquals(1, eventCount(orderId));
        assertEquals(auditAfterPromise, platform.audit(ADMIN).size());
        assertThrows(SecurityException.class, () -> sales.amendCustomerCommitment(VIEWER, 1, orderId,
                "SC-ROLLBACK-VIEWER-" + suffix, date.plusDays(1), fullPromiseLines()));
        String otherEntityCode = "SC-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other commitment entity " + suffix, "EUR");
        long otherEntity = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class,
                otherEntityCode);
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCommitment(ADMIN, otherEntity,
                orderId, "SC-ROLLBACK-CROSS-" + suffix, date));
        assertEquals(1, eventCount(orderId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_event "
                + "WHERE entity_id = ?", Integer.class, otherEntity));
    }

    /** Competing exact retries serialize to one event and one audit entry. */
    @Test
    void concurrentExactRetriesCreateOneCustomerCommitment() throws Exception {
        long orderId = approvedOpenOrder("SC-CONCURRENT-" + suffix);
        String requestKey = "SC-CONCURRENT-KEY-" + suffix;
        LocalDate date = promiseDate(5);
        int auditBefore = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfterRelease(ready, start, orderId, requestKey, date));
            var second = executor.submit(() -> recordAfterRelease(ready, start, orderId, requestKey, date));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
        assertEquals(1, eventCount(orderId));
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
    }

    private long recordAfterRelease(CountDownLatch ready, CountDownLatch start, long orderId,
                                    String requestKey, LocalDate date) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Commitment retry was not released.");
        }
        return sales.recordCustomerCommitment(ADMIN, 1, orderId, requestKey, date);
    }

    private long createSku(String code, String family, String category) {
        long skuId = catalog.createProduct(ADMIN, 1, code, "Commitment product " + code,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private long createOrder(String reference) {
        return sales.createOrder(ADMIN, 1, reference, accountId, priceBookId, ORDER_DATE, "DE",
                List.of(new SalesOrderLineRequest(firstSkuId, new BigDecimal("5"), null, null),
                        new SalesOrderLineRequest(secondSkuId, new BigDecimal("3"), null, null)));
    }

    private long approvedOpenOrder(String reference) {
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = createOrder(reference);
        sales.submitOrder(ADMIN, 1, orderId);
        assertEquals(SalesOrderStatus.OPEN, sales.order(ADMIN, 1, orderId).status());
        return orderId;
    }

    private List<SalesOrderPromiseLineRequest> fullPromiseLines() {
        return List.of(new SalesOrderPromiseLineRequest(1, new BigDecimal("5")),
                new SalesOrderPromiseLineRequest(2, new BigDecimal("3")));
    }

    private LocalDate promiseDate(long daysFromToday) {
        return clock.instant().atZone(PROMISE_ZONE).toLocalDate().plusDays(daysFromToday);
    }

    private int eventCount(long orderId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_event "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
    }

    private CommitmentEvent commitmentEvent(long eventId) {
        return jdbc.queryForObject("SELECT id, event_type, revision_number, previous_revision_id, "
                        + "customer_accepted_at, recorded_at, promised_date, entity_time_zone, effective "
                        + "FROM sales_order_commitment_event WHERE entity_id = 1 AND id = ?",
                (rs, row) -> new CommitmentEvent(rs.getLong("id"), rs.getString("event_type"),
                        nullableInt(rs, "revision_number"), nullableLong(rs, "previous_revision_id"),
                        rs.getTimestamp("customer_accepted_at").toInstant(),
                        rs.getTimestamp("recorded_at").toInstant(), rs.getDate("promised_date").toLocalDate(),
                        rs.getString("entity_time_zone"), rs.getBoolean("effective")), eventId);
    }

    private List<CommitmentLine> commitmentLines(long eventId) {
        return jdbc.query("SELECT line_number, promised_quantity, unit_code, base_quantity, base_unit_code "
                        + "FROM sales_order_commitment_line "
                        + "WHERE entity_id = 1 AND event_id = ? ORDER BY line_number",
                (rs, row) -> new CommitmentLine(rs.getInt("line_number"), rs.getBigDecimal("promised_quantity"),
                        rs.getString("unit_code"), rs.getBigDecimal("base_quantity"),
                        rs.getString("base_unit_code")), eventId);
    }

    private List<CancellationLine> cancellationLines(long eventId) {
        return jdbc.query("SELECT line_number, cancelled_quantity, unit_code, base_quantity, base_unit_code "
                        + "FROM sales_order_customer_cancellation_line "
                        + "WHERE entity_id = 1 AND event_id = ? ORDER BY line_number",
                (rs, row) -> new CancellationLine(rs.getInt("line_number"), rs.getBigDecimal("cancelled_quantity"),
                        rs.getString("unit_code"), rs.getBigDecimal("base_quantity"),
                        rs.getString("base_unit_code")), eventId);
    }

    private long currentEffectiveCommitmentId(long orderId) {
        return jdbc.queryForObject("SELECT id FROM sales_order_commitment_event WHERE entity_id = 1 "
                + "AND order_id = ? AND event_type IN ('PROMISE', 'AMENDMENT') AND effective = TRUE "
                + "ORDER BY revision_number DESC LIMIT 1", Long.class, orderId);
    }

    private static Integer nullableInt(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        int value = resultSet.getInt(column);
        return resultSet.wasNull() ? null : value;
    }

    private static Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private record CommitmentEvent(long id, String eventType, Integer revisionNumber, Long previousRevisionId,
                                   Instant customerAcceptedAt, Instant recordedAt,
                                   LocalDate promisedDate, String entityTimeZone, boolean effective) {}

    private record CommitmentLine(int lineNumber, BigDecimal promisedQuantity, String unitCode,
                                  BigDecimal baseQuantity, String baseUnitCode) {}

    private record CancellationLine(int lineNumber, BigDecimal cancelledQuantity, String unitCode,
                                    BigDecimal baseQuantity, String baseUnitCode) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class SalesClockConfiguration {
        @Bean(name = "salesClock")
        AdjustableClock salesClock() {
            return TEST_CLOCK;
        }
    }

    static class AdjustableClock extends Clock {
        private final AtomicReference<Instant> current = new AtomicReference<>(Instant.now());

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return current.get();
        }

        void set(Instant instant) {
            current.set(instant);
        }
    }
}