// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderPage;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderRow;
import org.kitchensink.erp.reporting.api.QuoteConversionRow;
import org.kitchensink.erp.reporting.api.QuoteConversionRateStatus;
import org.kitchensink.erp.reporting.api.QuoteConversionReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.internal.QuoteConversionCsv;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002-R8: accepted-quote conversion reads compose the owner APIs without changing their records. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_quote_conversion;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ReportingQuoteConversionTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant START = Instant.parse("2032-01-01T00:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2032, 1, 1);
    private static final String UNIT = "EA";
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private QuotationService quotations;
    @Autowired private SalesService sales;
    @Autowired private ReportingService reporting;
    @Autowired @Qualifier("reportingTestClock") private ReportingTestClock clock;
    @Autowired private ReportingTestSupportConfiguration.SnapshotGate snapshotGate;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mockMvc;

    private Fixture fixture;

    @BeforeEach
    void setUp() {
        clock.setInstant(START);
        fixture = createFixture("QCR" + NEXT_FIXTURE.incrementAndGet());
    }

    /** Whole-cohort counts cross the owner page boundary and count one quote despite partial/cancelled orders. */
    @Test
    void wholeCohortPagesAndCountsQuoteConversionsOnceWithoutCombiningCurrencies() {
        long convertedQuoteId = 0;
        long eligibilityOnlyQuoteId = 0;
        long lastQuoteId = 0;
        for (int index = 1; index <= 101; index++) {
            String currency = index % 2 == 0 ? "USD" : "EUR";
            BigDecimal quantity = index == 1 ? new BigDecimal("3") : BigDecimal.ONE;
            long quoteId = index == 101
                    ? createRevisedAcceptedQuote(fixture, index, currency, quantity, START)
                    : createAcceptedQuote(fixture, index, currency, quantity, START);
            if (index == 1) convertedQuoteId = quoteId;
            if (index == 2) eligibilityOnlyQuoteId = quoteId;
            if (index == 101) lastQuoteId = quoteId;
        }
        quotations.recordConversion(ADMIN, fixture.entityId(), eligibilityOnlyQuoteId,
                fixture.prefix() + "-ELIG-ONLY", List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE)));

        clock.setInstant(START);
        long cancelledOrderId = createSalesOrder(fixture, convertedQuoteId, "PARTIAL-CANCELLED", BigDecimal.ONE);
        sales.submitOrder(ADMIN, fixture.entityId(), cancelledOrderId);
        sales.cancelRemaining(ADMIN, fixture.entityId(), cancelledOrderId, "Cancelled after quote conversion.");
        clock.setInstant(START.plus(Duration.ofDays(2)));
        long remainderOrderId = createSalesOrder(fixture, convertedQuoteId, "PARTIAL-REMAINDER",
                new BigDecimal("2"));
        assertEquals(remainderOrderId, createSalesOrder(fixture, convertedQuoteId, "PARTIAL-REMAINDER",
                new BigDecimal("2")), "an exact order retry returns the existing linked order");

        Instant asOf = START.plus(Duration.ofDays(30));
        int auditBefore = platform.audit(ADMIN).size();
        long ordersBefore = sales.searchOrders(ADMIN, fixture.entityId(), "", null, 0, 100).total();
        QuoteConversionReport first = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 0, 25);
        QuoteConversionReport second = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 1, 25);
        QuoteConversionReport last = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 4, 25);
        QuoteConversionReport maximumPage = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 0, 100);
        QuoteConversionReport maximumPageLast = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 1, 100);

        assertEquals(101, first.acceptedQuoteCount());
        assertEquals(101, first.maturedQuoteCount());
        assertEquals(1, first.convertedQuoteCount());
        assertEquals(0, first.immatureQuoteCount());
        assertEquals(new BigDecimal("0.99"), first.conversionRatePercent());
        assertEquals(QuoteConversionRateStatus.CALCULATED, first.status());
        assertEquals(25, first.rows().size());
        assertTrue(first.hasNext());
        assertEquals(first.acceptedQuoteCount(), second.acceptedQuoteCount());
        assertEquals(first.maturedQuoteCount(), second.maturedQuoteCount());
        assertEquals(first.convertedQuoteCount(), second.convertedQuoteCount());
        assertEquals(first.conversionRatePercent(), second.conversionRatePercent());
        assertTrue(second.hasNext());
        assertEquals(first.maturedQuoteCount(), last.maturedQuoteCount());
        assertEquals(first.convertedQuoteCount(), last.convertedQuoteCount());
        assertEquals(1, last.rows().size());
        assertFalse(last.hasNext());
        assertEquals(100, maximumPage.rows().size());
        assertTrue(maximumPage.hasNext());
        assertEquals(1, maximumPageLast.rows().size());
        assertFalse(maximumPageLast.hasNext());
        assertEquals(eligibilityOnlyQuoteId, first.rows().get(1).quoteId());
        assertFalse(first.rows().get(1).hasOrderWithin30Days(),
                "eligibility without a linked Sales order does not increment the numerator");
        assertEquals(convertedQuoteId, first.rows().getFirst().quoteId(), "equal event times are ordered by quote ID");
        assertEquals(lastQuoteId, last.rows().getFirst().quoteId());
        assertEquals(2, last.rows().getFirst().revisionNumber(), "the superseded revision is not a cohort member");
        assertEquals(2, first.rows().stream().map(row -> row.currency()).distinct().count());
        assertTrue(first.rows().stream().allMatch(row -> row.acceptedAt().equals(START) && row.matured()));
        assertEquals(START.plus(Duration.ofDays(30)), first.asOf());
        assertEquals(clock.instant(), first.generatedAt());
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(ordersBefore, sales.searchOrders(ADMIN, fixture.entityId(), "", null, 0, 100).total());

        QuoteConversionOrderPage orderPage = reporting.quoteConversionOrders(
                ADMIN, fixture.entityId(), convertedQuoteId, asOf, 0, 1);
        assertEquals(2, orderPage.totalOrders());
        assertEquals(1, orderPage.orders().size());
        assertEquals(START, orderPage.orders().getFirst().createdAt());
        assertEquals(DATE, orderPage.orders().getFirst().orderDate());
        assertEquals("CANCELLED", orderPage.orders().getFirst().currentStatus());
        assertEquals(asOf, orderPage.asOf());
        assertEquals(clock.instant(), orderPage.generatedAt());
        assertTrue(orderPage.hasNext());
        var finalOrderPage = reporting.quoteConversionOrders(ADMIN, fixture.entityId(), convertedQuoteId, asOf, 1, 1);
        assertEquals(2, finalOrderPage.totalOrders());
        assertFalse(finalOrderPage.hasNext());
        assertEquals(1, finalOrderPage.orders().size());
        assertEquals(START.plus(Duration.ofDays(2)), finalOrderPage.orders().getFirst().createdAt());
        var maximumOrderPage = reporting.quoteConversionOrders(ADMIN, fixture.entityId(), convertedQuoteId,
                asOf, 0, 100);
        assertEquals(2, maximumOrderPage.orders().size());
        assertFalse(maximumOrderPage.hasNext());
        var emptyOrderPage = reporting.quoteConversionOrders(ADMIN, fixture.entityId(), convertedQuoteId,
                asOf, 2, 1);
        assertTrue(emptyOrderPage.orders().isEmpty());
        assertFalse(emptyOrderPage.hasNext());
    }

    /** UTC date ends and the 30-day cutoff are inclusive/exclusive at their documented instants. */
    @Test
    void inclusiveUtcCohortAndCutoffSeparateMatureAndImmatureQuotes() {
        long atStart = createAcceptedQuote(fixture, 1, "EUR", BigDecimal.ONE, START);
        Instant lateAcceptedAt = START.plus(Duration.ofHours(23)).plusSeconds(59);
        long lateOnStartDate = createAcceptedQuote(fixture, 2, "EUR", BigDecimal.ONE, lateAcceptedAt);
        createAcceptedQuote(fixture, 3, "USD", BigDecimal.ONE, START.plus(Duration.ofDays(1)));
        Instant beforeAcceptanceAt = START.plus(Duration.ofDays(10));
        long beforeAcceptanceQuote = createAcceptedQuote(fixture, 6, "EUR", BigDecimal.ONE,
                beforeAcceptanceAt);
        long afterAsOfQuote = createAcceptedQuote(fixture, 7, "USD", BigDecimal.ONE,
                START.plus(Duration.ofDays(15)));
        long immatureQuote = createAcceptedQuote(fixture, 4, "EUR", BigDecimal.ONE, START.plus(Duration.ofDays(20)));
        createAcceptedQuote(fixture, 5, "EUR", BigDecimal.ONE, START.plus(Duration.ofDays(21)));

        clock.setInstant(START.plus(Duration.ofDays(30)));
        createSalesOrder(fixture, atStart, "AT-30-DAY-CUTOFF", BigDecimal.ONE);
        clock.setInstant(lateAcceptedAt.plus(Duration.ofDays(30)).minusSeconds(1));
        long justBeforeCutoffOrderId = createSalesOrder(fixture, lateOnStartDate, "PRE-CUTOFF",
                BigDecimal.ONE);
        clock.setInstant(beforeAcceptanceAt.minusSeconds(1));
        createSalesOrder(fixture, beforeAcceptanceQuote, "PRE-ACCEPT", BigDecimal.ONE);
        Instant asOf = START.plus(Duration.ofDays(31));
        clock.setInstant(asOf.plusSeconds(1));
        createSalesOrder(fixture, afterAsOfQuote, "AFTER-ASOF", BigDecimal.ONE);
        clock.setInstant(asOf);
        long asOfOrderId = createSalesOrder(fixture, immatureQuote, "AT-ASOF-CUTOFF", BigDecimal.ONE);

        QuoteConversionReport report = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE,
                DATE.plusDays(20), asOf, 0, 20);
        assertEquals(6, report.acceptedQuoteCount());
        assertEquals(3, report.maturedQuoteCount());
        assertEquals(1, report.convertedQuoteCount());
        assertEquals(3, report.immatureQuoteCount());
        assertEquals(new BigDecimal("33.33"), report.conversionRatePercent());
        assertFalse(report.rows().getFirst().hasOrderWithin30Days(),
                "an order exactly at the exclusive 30-day endpoint is not a conversion");
        var justBeforeCutoffRow = report.rows().stream().filter(row -> row.quoteId() == lateOnStartDate)
                .findFirst().orElseThrow();
        assertTrue(justBeforeCutoffRow.hasOrderWithin30Days(), "an order before the cutoff is a conversion");
        var beforeAcceptanceRow = report.rows().stream().filter(row -> row.quoteId() == beforeAcceptanceQuote)
                .findFirst().orElseThrow();
        assertFalse(beforeAcceptanceRow.hasOrderWithin30Days(), "an order created before acceptance is not a conversion");
        var afterAsOfRow = report.rows().stream().filter(row -> row.quoteId() == afterAsOfQuote)
                .findFirst().orElseThrow();
        assertFalse(afterAsOfRow.hasOrderWithin30Days(), "an order created after asOf is excluded");
        var immatureRow = report.rows().stream().filter(row -> row.quoteId() == immatureQuote).findFirst().orElseThrow();
        assertFalse(immatureRow.matured());
        assertTrue(immatureRow.hasOrderWithin30Days(), "an immature quote's order is visible but excluded from rate");

        QuoteConversionReport firstDay = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 0, 20);
        assertEquals(2, firstDay.acceptedQuoteCount());
        QuoteConversionReport inclusiveEndDay = reporting.quoteConversionReport(ADMIN, fixture.entityId(),
                DATE.plusDays(20), DATE.plusDays(20), asOf, 0, 20);
        assertEquals(1, inclusiveEndDay.acceptedQuoteCount());
        QuoteConversionReport nextDay = reporting.quoteConversionReport(ADMIN, fixture.entityId(),
                DATE.plusDays(21), DATE.plusDays(21), asOf, 0, 20);
        assertEquals(1, nextDay.acceptedQuoteCount());

        QuoteConversionOrderPage asOfOrder = reporting.quoteConversionOrders(ADMIN, fixture.entityId(),
                immatureQuote, asOf, 0, 10);
        assertEquals(1, asOfOrder.totalOrders());
        assertEquals(asOf, asOfOrder.orders().getFirst().createdAt());
        assertEquals(asOfOrderId, asOfOrder.orders().getFirst().orderId());
        assertEquals(0, reporting.quoteConversionOrders(ADMIN, fixture.entityId(), atStart, asOf, 0, 10).totalOrders());
        var justBeforeCutoffPage = reporting.quoteConversionOrders(ADMIN, fixture.entityId(), lateOnStartDate,
                asOf, 0, 10);
        assertEquals(1, justBeforeCutoffPage.totalOrders());
        assertEquals(justBeforeCutoffOrderId, justBeforeCutoffPage.orders().getFirst().orderId());
        assertEquals(0, reporting.quoteConversionOrders(ADMIN, fixture.entityId(), beforeAcceptanceQuote,
                asOf, 0, 10).totalOrders());
        assertEquals(0, reporting.quoteConversionOrders(ADMIN, fixture.entityId(), afterAsOfQuote,
                asOf, 0, 10).totalOrders());
        assertEquals(lateOnStartDate, firstDay.rows().getLast().quoteId());
    }

    /** UTC cohort membership is stable across JVM/entity zones at the Berlin spring DST transition. */
    @Test
    void utcDateBoundsIgnoreDisplayZoneAndJvmDefaultAcrossDst() {
        LocalDate transitionDate = LocalDate.of(2032, 3, 28);
        long beforeTransition = createAcceptedQuote(fixture, 1, "EUR", BigDecimal.ONE,
                Instant.parse("2032-03-28T00:30:00Z"));
        long afterTransition = createAcceptedQuote(fixture, 2, "USD", BigDecimal.ONE,
                Instant.parse("2032-03-29T00:30:00Z"));
        String originalEntityZone = platform.entityTimeZone(ADMIN, fixture.entityId());
        TimeZone originalJvmZone = TimeZone.getDefault();
        Instant asOf = Instant.parse("2032-05-01T00:00:00Z");
        clock.setInstant(asOf);
        try {
            platform.setEntityTimeZone(ADMIN, fixture.entityId(), "Europe/Berlin");
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            QuoteConversionReport transitionDay = reporting.quoteConversionReport(ADMIN, fixture.entityId(),
                    transitionDate, transitionDate, asOf, 0, 10);
            QuoteConversionReport followingDay = reporting.quoteConversionReport(ADMIN, fixture.entityId(),
                    transitionDate.plusDays(1), transitionDate.plusDays(1), asOf, 0, 10);

            assertEquals(1, transitionDay.acceptedQuoteCount());
            assertEquals(beforeTransition, transitionDay.rows().getFirst().quoteId());
            assertEquals(1, followingDay.acceptedQuoteCount());
            assertEquals(afterTransition, followingDay.rows().getFirst().quoteId());
        } finally {
            TimeZone.setDefault(originalJvmZone);
            platform.setEntityTimeZone(ADMIN, fixture.entityId(), originalEntityZone);
        }
    }

    /** A zero matured denominator has an explicit no-data state and never divides by zero. */
    @Test
    void immatureCohortReturnsNoDataAndNullRate() {
        long quoteId = createAcceptedQuote(fixture, 1, "EUR", BigDecimal.ONE, START);
        Instant asOf = START.plus(Duration.ofDays(29));

        QuoteConversionReport report = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                asOf, 0, 10);

        assertEquals(1, report.acceptedQuoteCount());
        assertEquals(0, report.maturedQuoteCount());
        assertEquals(0, report.convertedQuoteCount());
        assertEquals(1, report.immatureQuoteCount());
        assertEquals(QuoteConversionRateStatus.NO_DATA, report.status());
        assertNull(report.conversionRatePercent());
        QuoteConversionReport emptyCohort = reporting.quoteConversionReport(ADMIN, fixture.entityId(),
                DATE.plusDays(100), DATE.plusDays(101), START.plus(Duration.ofDays(200)), 0, 10);
        assertEquals(0, emptyCohort.acceptedQuoteCount());
        assertEquals(QuoteConversionRateStatus.NO_DATA, emptyCohort.status());
        assertNull(emptyCohort.conversionRatePercent());
        assertTrue(reporting.quoteConversionOrders(ADMIN, fixture.entityId(), quoteId, asOf, 0, 10)
                .orders().isEmpty());
    }

    /** Entity authorization and invalid report bounds fail before any report-side effects. */
    @Test
    void reportValidatesScopeAndBounds() {
        createAcceptedQuote(fixture, 1, "EUR", BigDecimal.ONE, START);
        Fixture otherEntity = createFixture(fixture.prefix() + "OTHER");
        long otherQuote = createAcceptedQuote(otherEntity, 1, "USD", BigDecimal.ONE, START);
        clock.setInstant(START.plus(Duration.ofDays(1)));
        createSalesOrder(otherEntity, otherQuote, "OTHER-ENTITY", BigDecimal.ONE);
        var ownEntityReport = reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE, DATE,
                START.plus(Duration.ofDays(30)), 0, 10);
        var otherEntityReport = reporting.quoteConversionReport(ADMIN, otherEntity.entityId(), DATE, DATE,
                START.plus(Duration.ofDays(30)), 0, 10);
        assertEquals(1, ownEntityReport.acceptedQuoteCount());
        assertEquals(0, ownEntityReport.convertedQuoteCount());
        assertEquals(1, otherEntityReport.acceptedQuoteCount());
        assertEquals(1, otherEntityReport.convertedQuoteCount());
        assertThrows(IllegalArgumentException.class, () -> reporting.quoteConversionOrders(ADMIN,
                fixture.entityId(), otherQuote, START.plus(Duration.ofDays(30)), 0, 10));
        platform.setViewerEntityAccess(ADMIN, fixture.entityId(), false);
        assertThrows(SecurityException.class, () -> reporting.quoteConversionReport(VIEWER, fixture.entityId(),
                DATE, DATE, START.plus(Duration.ofDays(30)), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> reporting.quoteConversionReport(ADMIN,
                fixture.entityId(), DATE.plusDays(1), DATE, START, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> reporting.quoteConversionReport(ADMIN,
                fixture.entityId(), DATE, DATE, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> reporting.quoteConversionReport(ADMIN,
                fixture.entityId(), DATE, DATE, START, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> reporting.quoteConversionOrders(ADMIN,
                fixture.entityId(), 1, START, 0, 101));
    }

    /** A concurrent Sales conversion after the first owner read is invisible to the report's RR snapshot. */
    @Test
    void conversionEvidenceUsesOneReadOnlyRepeatableReadSnapshot() throws Exception {
        long quoteId = createAcceptedQuote(fixture, 1, "EUR", BigDecimal.ONE, START);
        Instant asOf = START.plus(Duration.ofDays(30));
        snapshotGate.arm();
        QuoteConversionReport beforeConcurrentOrder;
        try (var executor = Executors.newSingleThreadExecutor()) {
            var report = executor.submit(() -> reporting.quoteConversionReport(ADMIN, fixture.entityId(), DATE,
                    DATE, asOf, 0, 10));
            assertTrue(snapshotGate.awaitReportRead(), "the quote cohort read should start the report snapshot");
            clock.setInstant(START.plus(Duration.ofDays(2)));
            createSalesOrder(fixture, quoteId, "CONCURRENT-ORDER", BigDecimal.ONE);
            snapshotGate.releaseAfterPosting();
            beforeConcurrentOrder = report.get(30, TimeUnit.SECONDS);
        } finally {
            snapshotGate.releaseAfterPosting();
        }

        assertTrue(snapshotGate.readOnly());
        assertEquals(snapshotGate.repeatableReadIsolation(), snapshotGate.isolation());
        assertEquals(0, beforeConcurrentOrder.convertedQuoteCount());
        assertEquals(BigDecimal.ZERO.setScale(2), beforeConcurrentOrder.conversionRatePercent());
        QuoteConversionReport afterConcurrentOrder = reporting.quoteConversionReport(ADMIN, fixture.entityId(),
                DATE, DATE, asOf, 0, 10);
        assertEquals(1, afterConcurrentOrder.convertedQuoteCount());
        assertEquals(new BigDecimal("100.00"), afterConcurrentOrder.conversionRatePercent());
    }

    /** Real page, drilldown, print and CSV routes preserve UTC filters and distinguish matured from immature quotes. */
    @Test
    void quoteConversionRoutesPreserveTheCohortAndCutoffAcrossFormats() throws Exception {
        long maturedQuoteId = createAcceptedQuote(fixture, 1, "EUR", BigDecimal.ONE, START);
        createAcceptedQuote(fixture, 2, "USD", BigDecimal.ONE, START.plus(Duration.ofHours(23)));
        clock.setInstant(START.plus(Duration.ofDays(3)));
        long salesOrderId = createSalesOrder(fixture, maturedQuoteId, "ROUTE", BigDecimal.ONE);
        LocalDateTime asOf = LocalDateTime.of(2032, 1, 31, 12, 0);

        MockHttpSession session = session(fixture.entityId());
        String html = mockMvc.perform(get("/reporting/quote-conversion").session(session)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("100.00%"), html);
        assertTrue(html.contains("QCR"), html);
        assertTrue(html.contains("Matured denominator"), html);
        assertTrue(html.contains("Next page"), html);

        String secondPage = mockMvc.perform(get("/reporting/quote-conversion").session(session)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()).param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(secondPage.contains("IMMATURE — excluded from denominator"), secondPage);

        String csv = mockMvc.perform(get("/reporting/quote-conversion.csv").session(session)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()).param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(26, csv.split("\r\n")[0].split(",", -1).length);
        assertTrue(csv.contains("CALCULATED"), csv);
        assertTrue(csv.contains("100.00"), csv);
        assertTrue(csv.contains("USD"), csv);

        String print = mockMvc.perform(get("/reporting/quote-conversion/print").session(session)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(print.contains("Accepted quote details"), print);
        assertTrue(print.contains("100.00%"), print);

        String orders = mockMvc.perform(get("/reporting/quote-conversion/orders").session(session)
                        .param("quoteId", Long.toString(maturedQuoteId))
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(orders.contains("Sales orders for accepted quote"), orders);
        assertTrue(orders.contains("ROUTE"), orders);
        assertTrue(orders.contains(sales.order(ADMIN, fixture.entityId(), salesOrderId).status().name()), orders);

        String orderCsv = mockMvc.perform(get("/reporting/quote-conversion/orders.csv").session(session)
                        .param("quoteId", Long.toString(maturedQuoteId))
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(20, orderCsv.split("\r\n")[0].split(",", -1).length);
        assertTrue(orderCsv.contains("ROUTE"), orderCsv);
        assertTrue(orderCsv.contains("EUR"), orderCsv);

        String noData = mockMvc.perform(get("/reporting/quote-conversion").session(session)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", LocalDateTime.of(2032, 1, 3, 0, 0).toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(noData.contains("NO_DATA"), noData);
        assertTrue(noData.contains("Not available"), noData);
        assertTrue(noData.contains("IMMATURE — excluded from denominator"), noData);

        MockHttpSession viewer = session("viewer", fixture.entityId());
        mockMvc.perform(get("/reporting/quote-conversion").session(viewer)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/quote-conversion/print").session(viewer)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/quote-conversion.csv").session(viewer)
                        .param("acceptedFrom", DATE.toString()).param("acceptedThrough", DATE.toString())
                        .param("asOf", asOf.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/quote-conversion/orders").session(viewer)
                        .param("quoteId", Long.toString(maturedQuoteId)).param("asOf", asOf.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/quote-conversion/orders.csv").session(viewer)
                        .param("quoteId", Long.toString(maturedQuoteId)).param("asOf", asOf.toString()))
                .andExpect(status().isForbidden());
    }

    /** Text cells in both report exports remain safe when caller-provided entity and order references are formulas. */
    @Test
    void quoteConversionCsvGuardsFormulaTextInBothReportPages() {
        LegalEntity entity = new LegalEntity(9, "=1+1", "=2+2", "EUR");
        QuoteConversionRow quote = new QuoteConversionRow(1, "=SUM(1,1)", 1, START,
                START.plus(Duration.ofDays(30)), "EUR", new BigDecimal("25.00"), true, true);
        QuoteConversionReport report = new QuoteConversionReport(entity, DATE, DATE,
                START.plus(Duration.ofDays(30)), START, 1, 1, 1, 0, new BigDecimal("100.00"),
                QuoteConversionRateStatus.CALCULATED, 0, 10, false, List.of(quote));
        QuoteConversionOrderRow order = new QuoteConversionOrderRow(1, "=CMD()", START, DATE,
                "OPEN", 1L, "EUR", new BigDecimal("25.00"));
        QuoteConversionOrderPage orderPage = new QuoteConversionOrderPage(9, 1, "=SUM(1,1)", 1,
                START, START.plus(Duration.ofDays(30)), START, 0, 10, 1, false, List.of(order));

        String reportCsv = QuoteConversionCsv.render(report);
        String orderCsv = QuoteConversionCsv.renderOrders(orderPage);

        assertTrue(reportCsv.contains("\"'=1+1\""), reportCsv);
        assertTrue(reportCsv.contains("\"'=2+2\""), reportCsv);
        assertTrue(reportCsv.contains("\"'=SUM(1,1)\""), reportCsv);
        assertTrue(orderCsv.contains("\"'=CMD()\""), orderCsv);
        assertTrue(orderCsv.contains("\"'=SUM(1,1)\""), orderCsv);
    }

    private static MockHttpSession session(long entityId) {
        return session("admin", entityId);
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private Fixture createFixture(String prefix) {
        platform.createLegalEntity(ADMIN, prefix, "Fictional quote-conversion reporting entity", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(prefix))
                .findFirst().orElseThrow().id();
        long customerId = crm.createAccount(ADMIN, entityId, prefix + "-CUSTOMER", "Fictional quote customer",
                AccountType.ORGANIZATION, null, prefix + "-CUST", null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, entityId, prefix + "-FAMILY", "Fictional quote products");
        catalog.createCategory(ADMIN, entityId, prefix + "-CATEGORY", "Fictional quote category", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Fictional each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, prefix + "-SKU", "Fictional quote item",
                prefix + "-FAMILY", prefix + "-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        String taxCategory = prefix + "-VAT";
        pricing.createTaxCategory(ADMIN, entityId, taxCategory, "Fictional quote VAT");
        pricing.createTaxRule(ADMIN, entityId, taxCategory, new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        long eurBook = createPriceBook(prefix + "-EUR", entityId, skuId, taxCategory, "EUR");
        long usdBook = createPriceBook(prefix + "-USD", entityId, skuId, taxCategory, "USD");
        return new Fixture(prefix, entityId, customerId, skuId, eurBook, usdBook);
    }

    private long createPriceBook(String code, long entityId, long skuId, String taxCategory, String currency) {
        long bookId = pricing.createPriceBook(ADMIN, entityId, code, "Fictional " + currency + " quote book",
                PricingChannel.B2C, currency, null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, bookId, skuId, new BigDecimal("25.00"), taxCategory);
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", currency,
                new BigDecimal("2.00"), BigDecimal.ZERO, null, taxCategory);
        pricing.changePriceBookStatus(ADMIN, entityId, bookId, PricingStatus.ACTIVE);
        return bookId;
    }

    private long createAcceptedQuote(Fixture quoteFixture, int index, String currency,
                                     BigDecimal quantity, Instant acceptedAt) {
        clock.setInstant(acceptedAt);
        String reference = quoteFixture.prefix() + "-QUOTE-" + index;
        long priceBookId = currency.equals("USD") ? quoteFixture.usdBookId() : quoteFixture.eurBookId();
        long quoteId = quotations.createQuote(ADMIN, quoteFixture.entityId(), reference, quoteFixture.customerId(),
                LocalDate.ofInstant(acceptedAt, ZoneOffset.UTC).plusDays(60), priceBookId, "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Fictional quote item", quoteFixture.skuId(),
                        quantity, UNIT, false, 2, BigDecimal.ONE)));
        quotations.submitRevision(ADMIN, quoteFixture.entityId(), quoteId, 1);
        quotations.approveRevision(ADMIN, quoteFixture.entityId(), quoteId, 1, "");
        quotations.acceptRevision(ADMIN, quoteFixture.entityId(), quoteId, 1, "BASE", List.of());
        int acceptedEventsUpdated = jdbc.update("UPDATE quotation_history SET changed_at = ? "
                        + "WHERE entity_id = ? AND quote_id = ? AND revision_number = 1 AND status = 'ACCEPTED'",
                Timestamp.from(acceptedAt), quoteFixture.entityId(), quoteId);
        assertEquals(1, acceptedEventsUpdated, "each accepted quote has one controlled lifecycle timestamp");
        return quoteId;
    }

    private long createRevisedAcceptedQuote(Fixture quoteFixture, int index, String currency,
                                            BigDecimal quantity, Instant acceptedAt) {
        clock.setInstant(acceptedAt);
        String reference = quoteFixture.prefix() + "-QUOTE-" + index;
        long priceBookId = currency.equals("USD") ? quoteFixture.usdBookId() : quoteFixture.eurBookId();
        List<QuotationLineRequest> lines = List.of(new QuotationLineRequest("BASE", "Fictional quote item",
                quoteFixture.skuId(), quantity, UNIT, false, 2, BigDecimal.ONE));
        long quoteId = quotations.createQuote(ADMIN, quoteFixture.entityId(), reference, quoteFixture.customerId(),
                LocalDate.ofInstant(acceptedAt, ZoneOffset.UTC).plusDays(60), priceBookId, "DE", "BASE", lines);
        quotations.submitRevision(ADMIN, quoteFixture.entityId(), quoteId, 1);
        quotations.approveRevision(ADMIN, quoteFixture.entityId(), quoteId, 1, "");
        int acceptedRevision = quotations.reviseQuote(ADMIN, quoteFixture.entityId(), quoteId,
                LocalDate.ofInstant(acceptedAt, ZoneOffset.UTC).plusDays(60), priceBookId, "DE", "BASE", lines);
        assertEquals(2, acceptedRevision);
        quotations.submitRevision(ADMIN, quoteFixture.entityId(), quoteId, acceptedRevision);
        quotations.approveRevision(ADMIN, quoteFixture.entityId(), quoteId, acceptedRevision, "");
        quotations.acceptRevision(ADMIN, quoteFixture.entityId(), quoteId, acceptedRevision, "BASE", List.of());
        int acceptedEventsUpdated = jdbc.update("UPDATE quotation_history SET changed_at = ? "
                        + "WHERE entity_id = ? AND quote_id = ? AND revision_number = ? AND status = 'ACCEPTED'",
                Timestamp.from(acceptedAt), quoteFixture.entityId(), quoteId, acceptedRevision);
        assertEquals(1, acceptedEventsUpdated, "the latest accepted revision has one controlled event time");
        return quoteId;
    }

    private long createSalesOrder(Fixture orderFixture, long quoteId, String suffix, BigDecimal quantity) {
        long orderId = sales.createOrderFromQuote(ADMIN, orderFixture.entityId(),
                orderFixture.prefix() + "-ORDER-" + suffix,
                quoteId, LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC),
                List.of(new SalesQuoteLineRequest(1, quantity)));
        int timestampUpdated = jdbc.update("UPDATE sales_order SET created_at = ? WHERE entity_id = ? AND id = ?",
                Timestamp.from(clock.instant()), orderFixture.entityId(), orderId);
        assertEquals(1, timestampUpdated, "each fixture order has one controlled creation timestamp");
        return orderId;
    }

    private record Fixture(String prefix, long entityId, long customerId, long skuId,
                           long eurBookId, long usdBookId) {}
}