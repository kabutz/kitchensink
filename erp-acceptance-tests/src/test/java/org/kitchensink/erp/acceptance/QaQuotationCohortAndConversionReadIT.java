// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Independently checks public quotation-cohort and Sales-conversion reads using their persisted event times. */
class QaQuotationCohortAndConversionReadIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final BigDecimal EUR_LOW_PRICE = new BigDecimal("10.00");
    private static final BigDecimal EUR_HIGH_PRICE = new BigDecimal("30.00");
    private static final BigDecimal USD_PRICE = new BigDecimal("15.00");
    private static final String UNIT = "EA";

    /** Exercises UTC cohort edges, partial/retried conversions, cancellation, currency, isolation and permissions. */
    @Test
    void acceptedCohortAndConversionReadsHonorPublicBoundariesWithoutSideEffects() throws ClassNotFoundException {
        addQuotationModuleRead();
        MutableTestClock clock = new MutableTestClock(Instant.now(), ZoneOffset.UTC);
        try (ConfigurableApplicationContext context = startApplication(clock)) {
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            CatalogService catalog = context.getBean(CatalogService.class);
            PricingService pricing = context.getBean(PricingService.class);
            QuotationService quotations = context.getBean(QuotationService.class);
            SalesService sales = context.getBean(SalesService.class);

            EntityFixture primary = createEntityFixture(platform, crm, catalog, pricing, "QA1246A");
            EntityFixture isolated = createEntityFixture(platform, crm, catalog, pricing, "QA1246B");
            platform.setViewerEntityAccess(ADMIN, primary.entityId(), true);
            platform.setViewerEntityAccess(ADMIN, isolated.entityId(), false);

            long startEuroId = acceptedQuote(quotations, clock, primary, "Q1246-A-EUR",
                    primary.eurLowBookId(), new BigDecimal("3"), true);
            long startUsdId = acceptedQuote(quotations, clock, primary, "Q1246-A-USD",
                    primary.usdBookId(), BigDecimal.ONE, false);
            long higherValueEuroId = acceptedQuote(quotations, clock, primary, "Q1246-A-EUR-HIGH",
                    primary.eurHighBookId(), new BigDecimal("2"), false);
            clock.setInstant(Instant.now());
            long cancelledDraftId = createDraftQuote(quotations, clock, primary, "Q1246-A-CANCELLED",
                    primary.eurLowBookId(), BigDecimal.ONE);
            quotations.cancelQuote(ADMIN, primary.entityId(), cancelledDraftId, "Cancelled before acceptance.");
            long otherEntityQuoteId = acceptedQuote(quotations, clock, isolated, "Q1246-B-EUR",
                    isolated.eurLowBookId(), BigDecimal.ONE, false);

            Instant startEuroEvent = acceptedEventAt(quotations, primary, startEuroId);
            Instant startUsdEvent = acceptedEventAt(quotations, primary, startUsdId);
            Instant higherValueEuroEvent = acceptedEventAt(quotations, primary, higherValueEuroId);
            Instant otherEntityEvent = acceptedEventAt(quotations, isolated, otherEntityQuoteId);
            List<Instant> primaryEvents = List.of(startEuroEvent, startUsdEvent, higherValueEuroEvent);
            Map<Long, Instant> acceptanceTimes = Map.of(startEuroId, startEuroEvent,
                    startUsdId, startUsdEvent, higherValueEuroId, higherValueEuroEvent);
            List<Long> expectedCohortOrder = acceptanceTimes.keySet().stream()
                    .sorted(Comparator.comparing((Long quoteId) -> acceptanceTimes.get(quoteId))
                            .thenComparingLong(Long::longValue))
                    .toList();
            Instant cohortFrom = primaryEvents.stream().min(Instant::compareTo).orElseThrow().minusSeconds(1);
            Instant cohortBefore = primaryEvents.stream().max(Instant::compareTo).orElseThrow().plusSeconds(1);
            var initialCohort = quotations.acceptedQuotes(ADMIN, primary.entityId(), cohortFrom, cohortBefore, 0, 10);
            assertEquals(3, initialCohort.total());
            AcceptedQuotation startEuro = acceptedRow(initialCohort.entries(), startEuroId);
            AcceptedQuotation startUsd = acceptedRow(initialCohort.entries(), startUsdId);
            AcceptedQuotation higherValueEuro = acceptedRow(initialCohort.entries(), higherValueEuroId);

            long firstPartialOrderId = createSalesOrder(sales, clock, primary, startEuroId,
                    "Q1246-A-ORDER-1", BigDecimal.ONE);
            assertEquals(firstPartialOrderId, createSalesOrder(sales, clock, primary, startEuroId,
                    "Q1246-A-ORDER-1", BigDecimal.ONE));
            long secondPartialOrderId = createSalesOrder(sales, clock, primary, startEuroId,
                    "Q1246-A-ORDER-2", new BigDecimal("2"));
            sales.submitOrder(ADMIN, primary.entityId(), firstPartialOrderId);
            sales.cancelRemaining(ADMIN, primary.entityId(), firstPartialOrderId, "Cancelled after conversion.");

            long usdOrderId = createSalesOrder(sales, clock, primary, startUsdId,
                    "Q1246-A-ORDER-USD", BigDecimal.ONE);
            long asOfOrderId = createSalesOrder(sales, clock, primary, higherValueEuroId,
                    "Q1246-A-ORDER-CUTOFF", BigDecimal.ONE);

            var firstPartialOrder = sales.order(ADMIN, primary.entityId(), firstPartialOrderId);
            var secondPartialOrder = sales.order(ADMIN, primary.entityId(), secondPartialOrderId);
            var usdOrder = sales.order(ADMIN, primary.entityId(), usdOrderId);
            var asOfOrder = sales.order(ADMIN, primary.entityId(), asOfOrderId);
            assertEquals(SalesOrderStatus.CANCELLED,
                    firstPartialOrder.status());
            assertEquals(SalesOrderStatus.DRAFT,
                    secondPartialOrder.status());
            assertMoney("12.00", firstPartialOrder.grossAmount());
            assertMoney("24.00", secondPartialOrder.grossAmount());
            assertMoney("18.00", usdOrder.grossAmount());
            assertMoney("36.00", asOfOrder.grossAmount());
            assertEquals("EUR", firstPartialOrder.currency());
            assertEquals("USD", usdOrder.currency());
            assertEquals("EUR", asOfOrder.currency());
            assertFalse(firstPartialOrder.createdAt().isBefore(startEuro.acceptedAt()));
            assertFalse(usdOrder.createdAt().isBefore(startUsd.acceptedAt()));
            assertTrue(usdOrder.createdAt().isBefore(startUsd.acceptedAt().plus(Duration.ofDays(30))));
            assertFalse(asOfOrder.createdAt().isBefore(higherValueEuro.acceptedAt()));
            assertTrue(asOfOrder.createdAt().isBefore(higherValueEuro.acceptedAt().plus(Duration.ofDays(30))));

            var startConversions = quotations.conversions(ADMIN, primary.entityId(), startEuroId);
            assertEquals(2, startConversions.size());
            assertMoney("3.000000", startConversions.stream().flatMap(conversion -> conversion.lines().stream())
                    .map(line -> line.quantity()).reduce(BigDecimal.ZERO, BigDecimal::add));
            assertEquals(1, quotations.conversions(ADMIN, primary.entityId(), startUsdId).size());
            assertEquals(1, quotations.conversions(ADMIN, primary.entityId(), higherValueEuroId).size());
            assertEquals(1, quotations.history(ADMIN, primary.entityId(), startEuroId).stream()
                    .filter(event -> event.status() == QuotationStatus.ACCEPTED).count());
            assertEquals(QuotationStatus.CANCELLED,
                    quotations.quote(ADMIN, primary.entityId(), cancelledDraftId).status());

            int auditCountBeforeReads = platform.audit(ADMIN).size();
            long orderCountBeforeReads = sales.searchOrders(ADMIN, primary.entityId(), "", null, 0, 100).total();
            int startEuroConversionsBeforeReads = quotations.conversions(ADMIN, primary.entityId(), startEuroId).size();
            int startUsdConversionsBeforeReads = quotations.conversions(ADMIN, primary.entityId(), startUsdId).size();
            int higherValueConversionsBeforeReads = quotations.conversions(
                    ADMIN, primary.entityId(), higherValueEuroId).size();
            assertEquals(4, orderCountBeforeReads);
            var firstCohortPage = quotations.acceptedQuotes(ADMIN, primary.entityId(),
                    cohortFrom, cohortBefore, 0, 2);
            var secondCohortPage = quotations.acceptedQuotes(ADMIN, primary.entityId(),
                    cohortFrom, cohortBefore, 1, 2);

            assertEquals(3, firstCohortPage.total());
            assertEquals(expectedCohortOrder.subList(0, 2), firstCohortPage.entries().stream()
                    .map(AcceptedQuotation::quoteId).toList());
            assertEquals(expectedCohortOrder.subList(2, 3), secondCohortPage.entries().stream()
                    .map(AcceptedQuotation::quoteId).toList());
            assertTrue(firstCohortPage.hasNext());
            assertFalse(secondCohortPage.hasNext());
            assertEquals(startEuroEvent, startEuro.acceptedAt());
            assertEquals("EUR", startEuro.currency());
            assertMoney("36.00", startEuro.acceptedTotal());
            assertEquals("USD", startUsd.currency());
            assertMoney("18.00", startUsd.acceptedTotal());
            assertEquals(higherValueEuroEvent, higherValueEuro.acceptedAt());
            assertEquals("EUR", higherValueEuro.currency());
            assertMoney("72.00", higherValueEuro.acceptedTotal());
            assertFalse(firstCohortPage.entries().stream().anyMatch(quote ->
                    quote.quoteId() == cancelledDraftId || quote.quoteId() == otherEntityQuoteId));

            List<AcceptedQuotation> cohort = List.of(firstCohortPage.entries().get(0),
                    firstCohortPage.entries().get(1), secondCohortPage.entries().getFirst());
            List<AcceptedQuotation> reversedCohort = List.of(cohort.get(2), cohort.get(1), cohort.get(0));
            Instant summaryAsOf = List.of(firstPartialOrder.createdAt(), secondPartialOrder.createdAt(),
                    usdOrder.createdAt(), asOfOrder.createdAt()).stream().max(Instant::compareTo).orElseThrow();
            var summaries = sales.quoteConversionSummary(ADMIN, primary.entityId(), reversedCohort, summaryAsOf);
            assertEquals(reversedCohort.stream().map(AcceptedQuotation::quoteId).toList(), summaries.stream()
                    .map(summary -> summary.quoteId()).toList());
            assertEquals(List.of(true, true, true), summaries.stream()
                    .map(summary -> summary.hasOrderWithin30Days()).toList());

            var firstPartialPage = sales.quoteConversionOrders(ADMIN, primary.entityId(), cohort.getFirst(),
                    summaryAsOf, 0, 1);
            var secondPartialPage = sales.quoteConversionOrders(ADMIN, primary.entityId(), cohort.getFirst(),
                    summaryAsOf, 1, 1);
            assertEquals(2, firstPartialPage.total());
            assertEquals(firstPartialOrderId, firstPartialPage.entries().getFirst().id());
            assertEquals(SalesOrderStatus.CANCELLED, firstPartialPage.entries().getFirst().status());
            assertTrue(firstPartialPage.hasNext());
            assertEquals(secondPartialOrderId, secondPartialPage.entries().getFirst().id());
            assertFalse(secondPartialPage.hasNext());
            var usdPage = sales.quoteConversionOrders(ADMIN, primary.entityId(), cohort.get(1),
                    summaryAsOf, 0, 10);
            assertEquals(1, usdPage.total());
            assertEquals(usdOrderId, usdPage.entries().getFirst().id());
            var cutoffPage = sales.quoteConversionOrders(ADMIN, primary.entityId(), higherValueEuro,
                    asOfOrder.createdAt(), 0, 10);
            assertEquals(1, cutoffPage.total());
            assertEquals(asOfOrderId, cutoffPage.entries().getFirst().id());
            assertEquals(asOfOrder.createdAt(), cutoffPage.entries().getFirst().createdAt());
            assertTrue(sales.quoteConversionSummary(ADMIN, primary.entityId(), List.of(cohort.get(2)),
                    asOfOrder.createdAt()).getFirst().hasOrderWithin30Days());
            var beforeCutoffPage = sales.quoteConversionOrders(ADMIN, primary.entityId(), higherValueEuro,
                    asOfOrder.createdAt().minusMillis(1), 0, 10);
            assertEquals(0, beforeCutoffPage.total());
            assertTrue(beforeCutoffPage.entries().isEmpty());
            assertFalse(sales.quoteConversionSummary(ADMIN, primary.entityId(), List.of(higherValueEuro),
                    asOfOrder.createdAt().minusMillis(1)).getFirst().hasOrderWithin30Days());

            var viewerCohort = quotations.acceptedQuotes(VIEWER, primary.entityId(),
                    cohortFrom, cohortBefore, 0, 10);
            assertEquals(3, viewerCohort.total());
            assertTrue(sales.quoteConversionSummary(VIEWER, primary.entityId(),
                    List.of(cohort.getFirst()), summaryAsOf).getFirst().hasOrderWithin30Days());
            var otherEntityCohort = quotations.acceptedQuotes(ADMIN, isolated.entityId(),
                    otherEntityEvent.minusSeconds(1), otherEntityEvent.plusSeconds(1), 0, 10);
            assertEquals(List.of(otherEntityQuoteId), otherEntityCohort.entries().stream()
                    .map(AcceptedQuotation::quoteId).toList());
            assertFalse(sales.quoteConversionSummary(ADMIN, isolated.entityId(),
                    List.of(cohort.getFirst()), summaryAsOf).getFirst().hasOrderWithin30Days());
            assertEquals(0, sales.quoteConversionOrders(ADMIN, isolated.entityId(),
                    cohort.getFirst(), summaryAsOf, 0, 10).total());
            assertThrows(SecurityException.class, () -> quotations.acceptedQuotes(VIEWER, isolated.entityId(),
                    otherEntityEvent.minusSeconds(1), otherEntityEvent.plusSeconds(1), 0, 10));
            assertThrows(SecurityException.class, () -> sales.quoteConversionSummary(VIEWER, isolated.entityId(),
                    List.of(cohort.getFirst()), summaryAsOf));
            assertThrows(SecurityException.class, () -> sales.quoteConversionOrders(VIEWER, isolated.entityId(),
                    cohort.getFirst(), summaryAsOf, 0, 10));

            var lowerInclusivePage = quotations.acceptedQuotes(ADMIN, isolated.entityId(),
                    otherEntityEvent, otherEntityEvent.plusMillis(1), 0, 10);
            assertEquals(List.of(otherEntityQuoteId), lowerInclusivePage.entries().stream()
                    .map(AcceptedQuotation::quoteId).toList());
            var upperExclusivePage = quotations.acceptedQuotes(ADMIN, isolated.entityId(),
                    otherEntityEvent.minusMillis(1), otherEntityEvent, 0, 10);
            assertTrue(upperExclusivePage.entries().isEmpty());
            assertEquals(0, upperExclusivePage.total());

            assertEquals(auditCountBeforeReads, platform.audit(ADMIN).size());
            assertEquals(orderCountBeforeReads, sales.searchOrders(ADMIN, primary.entityId(), "", null, 0, 100).total());
            assertEquals(startEuroConversionsBeforeReads,
                    quotations.conversions(ADMIN, primary.entityId(), startEuroId).size());
            assertEquals(startUsdConversionsBeforeReads,
                    quotations.conversions(ADMIN, primary.entityId(), startUsdId).size());
            assertEquals(higherValueConversionsBeforeReads,
                    quotations.conversions(ADMIN, primary.entityId(), higherValueEuroId).size());
        }
    }

    /** Creates an entity with a converted CRM customer, one SKU and deterministic EUR/USD price books. */
    private static EntityFixture createEntityFixture(PlatformService platform, CrmService crm,
                                                      CatalogService catalog, PricingService pricing, String prefix) {
        platform.createLegalEntity(ADMIN, prefix, "Fictional quotation cohort entity", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(prefix))
                .findFirst().orElseThrow().id();
        long customerId = crm.createAccount(ADMIN, entityId, prefix + "-CUSTOMER", "Fictional cohort customer",
                AccountType.ORGANIZATION, null, prefix + "-CUST-ID", null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, entityId, prefix + "-FAMILY", "Fictional cohort products");
        catalog.createCategory(ADMIN, entityId, prefix + "-CATEGORY", "Fictional cohort category", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Fictional each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, prefix + "-SKU", "Fictional cohort item",
                prefix + "-FAMILY", prefix + "-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        String taxCode = prefix + "-VAT";
        pricing.createTaxCategory(ADMIN, entityId, taxCode, "Fictional cohort VAT");
        pricing.createTaxRule(ADMIN, entityId, taxCode, new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        long eurLowBookId = createPriceBook(pricing, entityId, prefix + "-EUR-LOW", "EUR", taxCode,
                skuId, EUR_LOW_PRICE);
        long eurHighBookId = createPriceBook(pricing, entityId, prefix + "-EUR-HIGH", "EUR", taxCode,
                skuId, EUR_HIGH_PRICE);
        long usdBookId = createPriceBook(pricing, entityId, prefix + "-USD", "USD", taxCode,
                skuId, USD_PRICE);
        return new EntityFixture(entityId, customerId, skuId, eurLowBookId, eurHighBookId, usdBookId);
    }

    /** Creates and activates one currency-specific book and its local shipping rule. */
    private static long createPriceBook(PricingService pricing, long entityId, String code, String currency,
                                        String taxCode, long skuId, BigDecimal unitPrice) {
        long bookId = pricing.createPriceBook(ADMIN, entityId, code, "Fictional " + currency + " cohort book",
                PricingChannel.B2C, currency, null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, bookId, skuId, unitPrice, taxCode);
        pricing.changePriceBookStatus(ADMIN, entityId, bookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", currency,
                BigDecimal.ZERO, BigDecimal.ZERO, null, taxCode);
        return bookId;
    }

    /** Creates, accepts and optionally repeats one quotation using only public commands and the supplied clock. */
    private static long acceptedQuote(QuotationService quotations, MutableTestClock clock, EntityFixture fixture,
                                      String reference, long priceBookId, BigDecimal quantity,
                                      boolean repeatAcceptance) {
        clock.setInstant(Instant.now());
        long quoteId = createDraftQuote(quotations, clock, fixture, reference, priceBookId, quantity);
        quotations.submitRevision(ADMIN, fixture.entityId(), quoteId, 1);
        quotations.approveRevision(ADMIN, fixture.entityId(), quoteId, 1, "");
        quotations.acceptRevision(ADMIN, fixture.entityId(), quoteId, 1, "BASE", List.of());
        if (repeatAcceptance) {
            quotations.acceptRevision(ADMIN, fixture.entityId(), quoteId, 1, "BASE", List.of());
        }
        return quoteId;
    }

    /** Reads the accepted lifecycle timestamp through the public history contract. */
    private static Instant acceptedEventAt(QuotationService quotations, EntityFixture fixture, long quoteId) {
        return quotations.history(ADMIN, fixture.entityId(), quoteId).stream()
                .filter(event -> event.status() == QuotationStatus.ACCEPTED)
                .map(event -> event.changedAt())
                .findFirst()
                .orElseThrow();
    }

    /** Finds the public accepted-cohort row for one known quotation identifier. */
    private static AcceptedQuotation acceptedRow(List<AcceptedQuotation> acceptedQuotes, long quoteId) {
        return acceptedQuotes.stream().filter(quote -> quote.quoteId() == quoteId).findFirst().orElseThrow();
    }

    /** Creates one draft quote with an immutable single-line price and validity snapshot. */
    private static long createDraftQuote(QuotationService quotations, MutableTestClock clock, EntityFixture fixture,
                                         String reference, long priceBookId, BigDecimal quantity) {
        LocalDate validThrough = LocalDate.now(clock).plusDays(60);
        return quotations.createQuote(ADMIN, fixture.entityId(), reference, fixture.customerId(), validThrough,
                priceBookId, "DE", "BASE", List.of(new QuotationLineRequest("BASE", "Fictional cohort item",
                        fixture.skuId(), quantity, UNIT, false, 2, BigDecimal.ONE)));
    }

    /** Converts a selected accepted-quote quantity through the public Sales operation. */
    private static long createSalesOrder(SalesService sales, MutableTestClock clock, EntityFixture fixture,
                                         long quoteId, String reference, BigDecimal quantity) {
        return sales.createOrderFromQuote(ADMIN, fixture.entityId(), reference, quoteId, LocalDate.now(clock),
                List.of(new SalesQuoteLineRequest(1, quantity)));
    }

    /** Starts the application with an isolated in-memory H2 database and shared controllable business clocks. */
    private static ConfigurableApplicationContext startApplication(MutableTestClock clock)
            throws ClassNotFoundException {
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("quotationClock", clock);
                    beanFactory.registerSingleton("salesClock", clock);
                }))
                .run("--spring.datasource.url=jdbc:h2:mem:qa_quotation_cohort",
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    /** Adds the quotation module to this test module's runtime reads without changing its descriptor. */
    private static void addQuotationModuleRead() {
        Module testModule = QaQuotationCohortAndConversionReadIT.class.getModule();
        if (testModule.isNamed()) {
            Module quotationModule = ModuleLayer.boot().findModule("org.kitchensink.erp.quotations").orElseThrow();
            testModule.addReads(quotationModule);
        }
    }

    /** Compares monetary values without requiring a particular BigDecimal scale. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but was " + actual);
    }

    /** Identifiers for the public entity/customer/catalog/price-book fixture. */
    private record EntityFixture(long entityId, long customerId, long skuId,
                                 long eurLowBookId, long eurHighBookId, long usdBookId) {}

    /** Mutable UTC clock whose instants are advanced explicitly between business operations. */
    private static final class MutableTestClock extends Clock {
        private final ZoneId zone;
        private volatile Instant instant;

        private MutableTestClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableTestClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        /** Moves the test-owned clock to the instant required by the next business operation. */
        private void setInstant(Instant instant) {
            this.instant = instant;
        }
    }
}