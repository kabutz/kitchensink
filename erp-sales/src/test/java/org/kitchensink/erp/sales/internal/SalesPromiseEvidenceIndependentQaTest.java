// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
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
import org.kitchensink.erp.sales.api.SalesOrderCustomerCancellationLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderPromiseEvidence;
import org.kitchensink.erp.sales.api.SalesOrderPromiseEvidenceType;
import org.kitchensink.erp.sales.api.SalesOrderPromiseLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

/** Independently checks Sales promise evidence through published module APIs only. */
@SpringBootTest(classes = {SalesTestApplication.class,
        SalesPromiseEvidenceIndependentQaTest.SalesClockConfiguration.class},
        properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_promise_evidence_qa;DB_CLOSE_DELAY=-1",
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
class SalesPromiseEvidenceIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Instant TEST_START = Instant.parse("2035-02-01T10:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDate ORDER_DATE = LocalDate.of(2035, 2, 1);
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final String FLYWAY_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration";

    @Autowired private SalesService sales;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private AdjustableClock clock;

    private TestData data;
    private String previousTimeZone;

    @BeforeEach
    void setUp() {
        clock.set(TEST_START);
        previousTimeZone = platform.entityTimeZone(ADMIN, 1);
        data = createTestData(sales, platform, crm, catalog, pricing, "MEMORY-" + RUN.incrementAndGet());
    }

    @AfterEach
    void restoreEntityTimeZone() {
        if (previousTimeZone != null) {
            platform.setEntityTimeZone(ADMIN, 1, previousTimeZone);
        }
    }

    /** Exact retries retain one event, changed retries fail, and amendments obey the prior-date boundary. */
    @Test
    void promiseAmendmentAndCancellationHistoryIsObservableAndIdempotent() {
        long orderId = data.approvedOrder("QA-PROMISE-" + RUN.incrementAndGet(), new BigDecimal("5"));
        LocalDate promisedDate = LocalDate.of(2035, 2, 12);
        long promiseId = sales.recordCustomerCommitment(ADMIN, 1, orderId,
                "QA-PROMISE-KEY-" + RUN.get(), promisedDate);
        assertEquals(promiseId, sales.recordCustomerCommitment(ADMIN, 1, orderId,
                "QA-PROMISE-KEY-" + RUN.get(), promisedDate));
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCommitment(ADMIN, 1, orderId,
                "QA-PROMISE-KEY-" + RUN.get(), promisedDate.plusDays(1)));

        LocalDate amendedDate = promisedDate.plusDays(2);
        clock.set(promisedDate.atStartOfDay(ENTITY_ZONE).toInstant().minusSeconds(1));
        List<SalesOrderPromiseLineRequest> amendedLines = List.of(
                new SalesOrderPromiseLineRequest(1, new BigDecimal("4")));
        String amendmentKey = "QA-AMEND-KEY-" + RUN.get();
        long amendmentId = sales.amendCustomerCommitment(ADMIN, 1, orderId, amendmentKey,
                amendedDate, amendedLines);
        assertEquals(amendmentId, sales.amendCustomerCommitment(ADMIN, 1, orderId, amendmentKey,
                amendedDate, amendedLines));
        assertThrows(IllegalArgumentException.class, () -> sales.amendCustomerCommitment(ADMIN, 1, orderId,
                amendmentKey, amendedDate.plusDays(1), amendedLines));

        clock.set(amendedDate.atStartOfDay(ENTITY_ZONE).toInstant().minusSeconds(1));
        List<SalesOrderCustomerCancellationLineRequest> cancellationLines = List.of(
                new SalesOrderCustomerCancellationLineRequest(1, new BigDecimal("1.25")));
        String cancellationKey = "QA-CANCEL-KEY-" + RUN.get();
        long cancellationId = sales.recordCustomerCancellation(ADMIN, 1, orderId,
                cancellationKey, cancellationLines);
        assertEquals(cancellationId, sales.recordCustomerCancellation(ADMIN, 1, orderId,
                cancellationKey, cancellationLines));
        assertThrows(IllegalArgumentException.class, () -> sales.recordCustomerCancellation(ADMIN, 1, orderId,
                cancellationKey, List.of(new SalesOrderCustomerCancellationLineRequest(1,
                        new BigDecimal("1.5")))));

        clock.set(amendedDate.atStartOfDay(ENTITY_ZONE).toInstant());
        long lateAmendmentId = sales.amendCustomerCommitment(ADMIN, 1, orderId,
                "QA-LATE-AMEND-KEY-" + RUN.get(), amendedDate.plusDays(2),
                List.of(new SalesOrderPromiseLineRequest(1, new BigDecimal("2.75"))));

        List<SalesOrderPromiseEvidence> evidence = evidenceFor(orderId, clock.instant().plusSeconds(1));
        assertEquals(List.of(SalesOrderPromiseEvidenceType.PROMISE, SalesOrderPromiseEvidenceType.AMENDMENT,
                        SalesOrderPromiseEvidenceType.CUSTOMER_CANCELLATION,
                        SalesOrderPromiseEvidenceType.AMENDMENT),
                evidence.stream().map(SalesOrderPromiseEvidence::type).toList());
        assertEquals(List.of(promiseId, amendmentId, cancellationId, lateAmendmentId),
                evidence.stream().map(SalesOrderPromiseEvidence::eventId).toList());
        assertEquals(promiseId, evidence.get(1).previousRevisionId());
        assertEquals(amendmentId, evidence.get(2).previousRevisionId());
        assertEquals(amendmentId, evidence.get(3).previousRevisionId());
        assertEquals(new BigDecimal("5.000000"), evidence.getFirst().quantity());
        assertEquals(data.unitCode(), evidence.getFirst().unitCode());
        assertTrue(evidence.get(1).effective());
        assertTrue(evidence.get(2).effective());
        assertFalse(evidence.get(3).effective());
        assertEquals(promisedDate, evidence.getFirst().promisedDate());
        assertEquals(amendedDate, evidence.get(1).promisedDate());
        assertEquals(new BigDecimal("1.250000"), evidence.get(2).quantity());
    }

    /** Competing exact retries return one stable event through the public evidence read. */
    @Test
    void concurrentExactCommitmentRetriesCreateOneVisibleEvent() throws Exception {
        long orderId = data.approvedOrder("QA-CONCURRENT-" + RUN.incrementAndGet(), new BigDecimal("5"));
        LocalDate promisedDate = LocalDate.of(2035, 2, 12);
        String requestKey = "QA-CONCURRENT-KEY-" + RUN.get();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfterStart(ready, start, orderId, requestKey, promisedDate));
            var second = executor.submit(() -> recordAfterStart(ready, start, orderId, requestKey, promisedDate));
            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();
                assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
        }

        List<SalesOrderPromiseEvidence> evidence = evidenceFor(orderId, clock.instant().plusSeconds(1));
        assertEquals(1, evidence.size());
        assertEquals(SalesOrderPromiseEvidenceType.PROMISE, evidence.getFirst().type());
        assertEquals(promisedDate, evidence.getFirst().promisedDate());
    }

    /** Orders without customer acceptance are explicitly reported without fabricated promise fields. */
    @Test
    void orderWithoutCommitmentReturnsNoPromise() {
        long orderId = data.createOrder("QA-NO-PROMISE-" + RUN.incrementAndGet(), BigDecimal.ONE);

        List<SalesOrderPromiseEvidence> evidence = evidenceFor(orderId, clock.instant().plusSeconds(1));

        assertEquals(1, evidence.size());
        assertNoPromise(evidence.getFirst());
    }

    /** Promise and orders without commitment remain readable after a fresh context opens the same file DB. */
    @Test
    void promiseEvidenceSurvivesApplicationContextRestart() throws IOException {
        Path target = Path.of("target");
        Files.createDirectories(target);
        Path databaseDirectory = Files.createTempDirectory(target, "sales-promise-qa-");
        Path databaseFile = databaseDirectory.resolve("sales-promise");
        long promisedOrderId;
        long uncommittedOrderId;
        long promiseId;
        LocalDate promisedDate = LocalDate.of(2035, 2, 12);

        try {
            try (ConfigurableApplicationContext writer = openFileDatabase(databaseFile)) {
                AdjustableClock writerClock = writer.getBean(AdjustableClock.class);
                writerClock.set(TEST_START);
                TestData writerData = createTestData(writer.getBean(SalesService.class),
                        writer.getBean(PlatformService.class), writer.getBean(CrmService.class),
                        writer.getBean(CatalogService.class), writer.getBean(PricingService.class),
                        "RESTART-" + RUN.incrementAndGet());
                promisedOrderId = writerData.approvedOrder("QA-RESTART-PROMISE", new BigDecimal("5"));
                uncommittedOrderId = writerData.createOrder("QA-RESTART-NO-PROMISE", BigDecimal.ONE);
                promiseId = writerData.sales().recordCustomerCommitment(ADMIN, 1, promisedOrderId,
                        "QA-RESTART-KEY", promisedDate);
            }

            try (ConfigurableApplicationContext restarted = openFileDatabase(databaseFile)) {
                restarted.getBean(AdjustableClock.class).set(TEST_START.plus(Duration.ofDays(1)));
                SalesService restartedSales = restarted.getBean(SalesService.class);
                var page = restartedSales.searchOrderPromiseEvidence(ADMIN, 1,
                        TEST_START.plus(Duration.ofDays(30)), null, 0, 100);
                SalesOrderPromiseEvidence persistedPromise = page.entries().stream()
                        .filter(row -> row.orderId() == promisedOrderId).findFirst().orElseThrow();
                SalesOrderPromiseEvidence persistedUncommitted = page.entries().stream()
                        .filter(row -> row.orderId() == uncommittedOrderId).findFirst().orElseThrow();

                assertEquals(SalesOrderPromiseEvidenceType.PROMISE, persistedPromise.type());
                assertEquals(promiseId, persistedPromise.eventId());
                assertEquals(promisedDate, persistedPromise.promisedDate());
                assertNoPromise(persistedUncommitted);
            }
        } finally {
            deleteTree(databaseDirectory);
        }
    }

    private long recordAfterStart(CountDownLatch ready, CountDownLatch start, long orderId,
                                  String requestKey, LocalDate promisedDate) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent promise requests were not released.");
        }
        return sales.recordCustomerCommitment(ADMIN, 1, orderId, requestKey, promisedDate);
    }

    private List<SalesOrderPromiseEvidence> evidenceFor(long orderId, Instant asOf) {
        return sales.searchOrderPromiseEvidence(ADMIN, 1, asOf, null, 0, 100).entries().stream()
                .filter(row -> row.orderId() == orderId).toList();
    }

    private static void assertNoPromise(SalesOrderPromiseEvidence evidence) {
        assertEquals(SalesOrderPromiseEvidenceType.NO_PROMISE, evidence.type());
        assertNull(evidence.eventId());
        assertNull(evidence.revisionNumber());
        assertNull(evidence.previousRevisionId());
        assertNull(evidence.lineNumber());
        assertNull(evidence.skuId());
        assertNull(evidence.skuCode());
        assertNull(evidence.description());
        assertNull(evidence.customerAcceptedAt());
        assertNull(evidence.recordedAt());
        assertNull(evidence.promisedDate());
        assertNull(evidence.entityTimeZone());
        assertNull(evidence.effective());
        assertNull(evidence.quantity());
        assertNull(evidence.unitCode());
        assertNull(evidence.baseQuantity());
        assertNull(evidence.baseUnitCode());
    }

    private static TestData createTestData(SalesService sales, PlatformService platform, CrmService crm,
                                           CatalogService catalog, PricingService pricing, String suffix) {
        platform.setEntityTimeZone(ADMIN, 1, ENTITY_ZONE.getId());
        long accountId = crm.createAccount(ADMIN, 1, "QA-CUSTOMER-" + suffix,
                "QA Promise Customer " + suffix, AccountType.ORGANIZATION, null,
                "QA-CUSTOMER-ID-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);

        String family = "QA-FAMILY-" + suffix;
        String category = "QA-CATEGORY-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "QA Promise Family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "QA Promise Category " + suffix, null);
        String unitCode = "QA-UNIT-" + suffix;
        catalog.createUnit(ADMIN, 1, unitCode, "QA Each " + suffix, "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, 1, "QA-SKU-" + suffix,
                "QA Promise Product " + suffix, family, category, unitCode, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);

        long priceBookId = pricing.createPriceBook(ADMIN, 1, "QA-BOOK-" + suffix,
                "QA Promise Book " + suffix, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("10.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        return new TestData(sales, accountId, skuId, priceBookId, unitCode);
    }

    private static ConfigurableApplicationContext openFileDatabase(Path databaseFile) {
        String databaseUrl = "jdbc:h2:file:" + databaseFile.toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE";
        return new SpringApplicationBuilder(SalesTestApplication.class, SalesClockConfiguration.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.aop.proxy-target-class=false",
                        "--spring.main.allow-bean-definition-overriding=true",
                        "--spring.flyway.locations=" + FLYWAY_LOCATIONS);
    }

    private static void deleteTree(Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private record TestData(SalesService sales, long accountId, long skuId, long priceBookId, String unitCode) {
        long createOrder(String reference, BigDecimal quantity) {
            return sales.createOrder(ADMIN, 1, reference, accountId, priceBookId, ORDER_DATE, "DE",
                    List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        }

        long approvedOrder(String reference, BigDecimal quantity) {
            long orderId = createOrder(reference, quantity);
            sales.submitOrder(ADMIN, 1, orderId);
            return orderId;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SalesClockConfiguration {
        @Bean(name = "salesClock")
        AdjustableClock salesClock() {
            return new AdjustableClock();
        }
    }

    static class AdjustableClock extends Clock {
        private final AtomicReference<Instant> current = new AtomicReference<>(TEST_START);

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