// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.QuotationHistory;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.quotations.loader.QuotationLoaderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Tests quote pricing, revision lifecycle, credit review and partial conversion eligibility. */
@SpringBootTest(classes = {QuotationTestApplication.class, QuotationServiceTest.FixedClockConfiguration.class},
        properties = {
        "spring.datasource.url=jdbc:h2:mem:quotations;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.main.allow-bean-definition-overriding=true",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration"
})
@Transactional
@Rollback
class QuotationServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate TODAY = LocalDate.of(2025, 6, 15);
    private static final MutableTestClock TEST_CLOCK = new MutableTestClock();

    @Autowired private QuotationService quotations;
    @Autowired private QuotationLoaderService quotationLoader;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CrmWorkflowService crmWorkflows;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private RequestMappingHandlerMapping handlerMapping;

    private long customerId;
    private long firstSku;
    private long secondSku;
    private long priceBookId;

    /** Creates active customer, product and price-book snapshots in the test transaction. */
    @BeforeEach
    void setUp() {
        TEST_CLOCK.setDate(TODAY);
        customerId = crm.createAccount(ADMIN, 1, "QUOTE-CUSTOMER", "Quotation Customer",
                AccountType.ORGANIZATION, null, "QUOTE-CUSTOMER-1", null);
        catalog.createFamily(ADMIN, 1, "QUOTE-FAMILY", "Quotation products");
        catalog.createCategory(ADMIN, 1, "QUOTE-CATEGORY", "Quotation category", null);
        catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        firstSku = activeSku("QUOTE-SKU-1");
        secondSku = activeSku("QUOTE-SKU-2");
        priceBookId = pricing.createPriceBook(ADMIN, 1, "QUOTE-BOOK", "Quotation test book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, firstSku, new BigDecimal("100.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, priceBookId, secondSku, new BigDecimal("50.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
    }

    /** Loader operations remain outside both the public service proxy and quotation HTTP mappings. */
    @Test
    void loaderApiIsNotExposedThroughPublicQuotationRoutes() {
        assertFalse(quotations instanceof QuotationLoaderService);
        var descriptor = QuotationLoaderService.class.getModule().getDescriptor();
        assertNotNull(descriptor);
        var loaderExport = descriptor.exports().stream()
                .filter(exported -> exported.source().equals("org.kitchensink.erp.quotations.loader"))
                .findFirst().orElseThrow();
        assertTrue(loaderExport.isQualified());
        assertEquals(Set.of("org.kitchensink.erp.demodata"), loaderExport.targets());
        assertTrue(handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .noneMatch(path -> path.toLowerCase(java.util.Locale.ROOT).contains("as-of")
                        || path.toLowerCase(java.util.Locale.ROOT).contains("asof")));
    }

    /** Historical quotation inputs select dated contract prices and tax rules without backdating real timestamps. */
    @Test
    void loaderUsesHistoricalPricingAndKeepsActualAuditTimes() {
        LocalDate businessDate = TODAY.minusMonths(5);
        LocalDate effectiveFrom = businessDate.minusDays(10);
        LocalDate effectiveThrough = businessDate.plusDays(10);
        String taxCode = "QUOTE-HISTORICAL-TAX";
        pricing.createTaxCategory(ADMIN, 1, taxCode, "Quotation historical tax");
        pricing.createTaxRule(ADMIN, 1, taxCode, new BigDecimal("8.00"), false,
                effectiveFrom, effectiveThrough);
        pricing.createTaxRule(ADMIN, 1, taxCode, new BigDecimal("20.00"), false,
                effectiveThrough.plusDays(1), TODAY);
        long historicalBookId = pricing.createPriceBook(ADMIN, 1, "QUOTE-HISTORICAL-BOOK",
                "Quotation historical test book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, historicalBookId, firstSku, new BigDecimal("100.00"), taxCode);
        pricing.createContractPrice(ADMIN, 1, customerId, firstSku, new BigDecimal("70.00"),
                effectiveFrom, effectiveThrough);
        pricing.changePriceBookStatus(ADMIN, 1, historicalBookId, PricingStatus.ACTIVE);

        Instant startedAt = Instant.now();
        long historicalQuoteId = quotationLoader.createQuoteAsOf(ADMIN, 1, "QT-HISTORICAL", customerId,
                businessDate, TODAY.plusDays(20), historicalBookId, "DE", "BASE",
                List.of(line("BASE", "Historical", firstSku, "1", false, "30")));
        long currentQuoteId = quotations.createQuote(ADMIN, 1, "QT-CURRENT", customerId, TODAY,
                historicalBookId, "DE", "BASE", List.of(line("BASE", "Current", firstSku, "1", false, "30")));
        Instant finishedAt = Instant.now();

        var historicalQuote = quotations.quote(ADMIN, 1, historicalQuoteId);
        assertEquals(businessDate, historicalQuote.createdOn());
        assertEquals(TODAY.plusDays(20), quotations.revision(ADMIN, 1, historicalQuoteId, 1).validThrough());
        assertBetween(historicalQuote.createdAt(), startedAt, finishedAt);
        var historicalLine = quotations.lines(ADMIN, 1, historicalQuoteId, 1).getFirst();
        assertEquals(new BigDecimal("70.00"), historicalLine.subtotal());
        assertEquals(new BigDecimal("5.60"), historicalLine.taxAmount());
        assertEquals(new BigDecimal("75.60"), historicalLine.grossAmount());
        assertEquals(businessDate, quotations.history(ADMIN, 1, historicalQuoteId).getFirst().businessDate());
        assertBetween(quotations.history(ADMIN, 1, historicalQuoteId).getFirst().changedAt(), startedAt, finishedAt);
        assertEquals(new BigDecimal("20.00"), quotations.lines(ADMIN, 1, currentQuoteId, 1).getFirst().taxAmount());
        assertBetween(platform.audit(ADMIN).getLast().occurredAt(), startedAt, finishedAt);
        assertFalse(historicalQuote.createdAt().equals(TEST_CLOCK.instant()));
    }

    /** Dated loader operations preserve history order, validate boundaries and keep ordinary authorization. */
    @Test
    void loaderRecordsOrderedBusinessDatesAcrossQuoteLifecycle() {
        LocalDate createdOn = TODAY.minusDays(20);
        LocalDate validThrough = TODAY;
        Instant startedAt = Instant.now();
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(SecurityException.class, () -> quotationLoader.createQuoteAsOf(VIEWER, 1,
                "QT-HISTORICAL-DENIED", customerId, createdOn, validThrough, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Denied", firstSku, "1", false, "30"))));
        assertThrows(IllegalArgumentException.class, () -> quotationLoader.createQuoteAsOf(ADMIN, 1,
                "QT-HISTORICAL-FUTURE", customerId, TODAY.plusDays(1), validThrough, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Future", firstSku, "1", false, "30"))));
        assertThrows(IllegalArgumentException.class, () -> quotationLoader.createQuoteAsOf(ADMIN, 1,
                "QT-HISTORICAL-INVALID", customerId, createdOn, createdOn.minusDays(1), priceBookId, "DE", "BASE",
                List.of(line("BASE", "Invalid", firstSku, "1", false, "30"))));
        assertEquals(0, quotations.searchQuotes(ADMIN, 1, "QT-HISTORICAL-DENIED", null, 0, 10).total());
        assertEquals(0, quotations.searchQuotes(ADMIN, 1, "QT-HISTORICAL-FUTURE", null, 0, 10).total());
        assertEquals(0, quotations.searchQuotes(ADMIN, 1, "QT-HISTORICAL-INVALID", null, 0, 10).total());
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        long quoteId = quotationLoader.createQuoteAsOf(ADMIN, 1, "QT-HISTORICAL-LIFECYCLE", customerId,
                createdOn, validThrough, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Historical lifecycle", firstSku, "1", false, "30")));
        List<QuotationHistory> initialHistory = quotations.history(ADMIN, 1, quoteId);
        int auditAfterCreate = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> quotationLoader.submitRevisionAsOf(ADMIN, 1, quoteId, 1, createdOn.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> quotationLoader.submitRevisionAsOf(ADMIN, 1, quoteId, 1, TODAY.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> quotationLoader.submitRevisionAsOf(ADMIN, 999_999, quoteId, 1, createdOn));
        assertEquals(initialHistory, quotations.history(ADMIN, 1, quoteId));
        assertEquals(auditAfterCreate, platform.audit(ADMIN).size());

        quotationLoader.submitRevisionAsOf(ADMIN, 1, quoteId, 1, createdOn.plusDays(1));
        assertThrows(IllegalArgumentException.class,
                () -> quotationLoader.rejectRevisionAsOf(ADMIN, 1, quoteId, 1, createdOn, "Out of order"));
        quotationLoader.rejectRevisionAsOf(ADMIN, 1, quoteId, 1, createdOn.plusDays(2), "Customer requested changes.");
        assertThrows(IllegalArgumentException.class, () -> quotationLoader.reviseQuoteAsOf(ADMIN, 1, quoteId,
                createdOn.plusDays(1), validThrough, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Out of order", firstSku, "1", false, "30"))));
        quotationLoader.reviseQuoteAsOf(ADMIN, 1, quoteId, createdOn.plusDays(3), validThrough, priceBookId,
                "DE", "BASE", List.of(line("BASE", "Revised historical", firstSku, "1", false, "30")));
        quotationLoader.submitRevisionAsOf(ADMIN, 1, quoteId, 2, createdOn.plusDays(4));
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        quotationLoader.approveRevisionAsOf(ADMIN, 1, quoteId, 2, createdOn.plusDays(5), "");
        quotationLoader.acceptRevisionAsOf(ADMIN, 1, quoteId, 2, validThrough, "BASE", List.of());

        List<QuotationHistory> history = quotations.history(ADMIN, 1, quoteId);
        Instant finishedAt = Instant.now();
        assertEquals(List.of(QuotationStatus.DRAFT, QuotationStatus.SUBMITTED, QuotationStatus.REJECTED,
                        QuotationStatus.SUPERSEDED, QuotationStatus.DRAFT, QuotationStatus.SUBMITTED,
                        QuotationStatus.APPROVED, QuotationStatus.ACCEPTED),
                history.stream().map(QuotationHistory::status).toList());
        assertEquals(List.of(createdOn, createdOn.plusDays(1), createdOn.plusDays(2), createdOn.plusDays(3),
                        createdOn.plusDays(3), createdOn.plusDays(4), createdOn.plusDays(5), TODAY),
                history.stream().map(QuotationHistory::businessDate).toList());
        assertTrue(history.stream().allMatch(event -> !event.businessDate().isAfter(TODAY)));
        assertEquals(createdOn, quotations.quote(ADMIN, 1, quoteId).createdOn());
        history.forEach(event -> assertBetween(event.changedAt(), startedAt, finishedAt));
        assertBetween(quotations.revision(ADMIN, 1, quoteId, 2).changedAt(), startedAt, finishedAt);
        assertBetween(platform.audit(ADMIN).getLast().occurredAt(), startedAt, finishedAt);
    }

    /** A converted lead becomes eligible for quotations through the public CRM and Quotations APIs. */
    @Test
    void convertedLeadCanCreateQuotationThroughPublicServices() {
        long leadId = crmWorkflows.createLead(ADMIN, 1, "QUOTE-LEAD-ELIGIBLE", "Quotable Lead",
                "Quotable Company", AccountType.ORGANIZATION, "quote-lead@example.invalid", "", "Trade show");
        crmWorkflows.qualifyLead(ADMIN, 1, leadId, true);
        long accountId = crmWorkflows.convertLead(ADMIN, 1, leadId);

        long quoteId = assertDoesNotThrow(() -> quotations.createQuote(ADMIN, 1, "QT-LEAD-ELIGIBLE",
                accountId, TODAY, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Lead customer", firstSku, "1", false, "30"))));

        assertNotNull(crm.account(VIEWER, 1, accountId).customerIdentifier());
        assertEquals(accountId, quotations.quote(VIEWER, 1, quoteId).accountId());
    }

    /** Checks alternative pricing, optional acceptance, revision preservation and idempotent partial conversion. */
    @Test
    void acceptedRevisionSnapshotsSelectedConfigurationAndPartialConversion() {
        List<QuotationLineRequest> requested = List.of(
                line("BASE", "Standard", firstSku, "2", false, "30"),
                line("BASE", "Standard", secondSku, "1", true, "20"),
                line("PLUS", "Expanded", secondSku, "3", false, "20"));
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-001", customerId, TODAY,
                priceBookId, "DE", "BASE", requested);
        var revision = quotations.revision(ADMIN, 1, quoteId, 1);
        assertEquals(QuotationStatus.DRAFT, revision.status());
        assertEquals(new BigDecimal("238.00"), revision.requiredTotal());
        assertEquals(new BigDecimal("70.00"), revision.marginPercent());
        assertEquals(3, quotations.lines(ADMIN, 1, quoteId, 1).size());
        assertEquals(2, quotations.alternatives(ADMIN, 1, quoteId, 1).size());
        assertEquals(new BigDecimal("178.50"), quotations.alternatives(ADMIN, 1, quoteId, 1).get(1).requiredTotal());
        quotations.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("70.00"));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        assertThrows(IllegalArgumentException.class,
                () -> quotations.approveRevision(ADMIN, 1, quoteId, 1, ""));
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        assertEquals(QuotationStatus.APPROVED, quotations.revision(ADMIN, 1, quoteId, 1).status());
        assertEquals("APPROVED", quotations.revision(ADMIN, 1, quoteId, 1).creditStatus());

        assertThrows(IllegalArgumentException.class,
                () -> quotations.expireRevision(ADMIN, 1, quoteId, 1, TODAY));
        int nextRevision = quotations.reviseQuote(ADMIN, 1, quoteId, TODAY.plusDays(3), priceBookId,
                "DE", "BASE", List.of(line("BASE", "Standard", firstSku, "1", false, "30")));
        assertEquals(2, nextRevision);
        assertEquals(QuotationStatus.SUPERSEDED, quotations.revision(ADMIN, 1, quoteId, 1).status());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of()));
        quotations.submitRevision(ADMIN, 1, quoteId, 2);
        quotations.approveRevision(ADMIN, 1, quoteId, 2, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of());
        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(1)));
        assertEquals(QuotationStatus.ACCEPTED, quotations.quote(ADMIN, 1, quoteId).status());
        assertEquals(1, quotations.acceptedLines(ADMIN, 1, quoteId).size());
        var firstConversion = quotations.recordConversion(ADMIN, 1, quoteId, "CONV-001",
                List.of(new QuotationConversionLineRequest(1, new BigDecimal("0.5"))));
        assertEquals(new BigDecimal("0.500000"), firstConversion.lines().getFirst().quantity());
        assertEquals(firstConversion.id(), quotations.recordConversion(ADMIN, 1, quoteId, "CONV-001",
                List.of(new QuotationConversionLineRequest(1, new BigDecimal("0.500000")))).id());
        assertThrows(IllegalArgumentException.class, () -> quotations.recordConversion(ADMIN, 1, quoteId,
                "CONV-001", List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> quotations.recordConversion(ADMIN, 1, quoteId,
                "CONV-002", List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE))));
        assertEquals(1, quotations.conversions(ADMIN, 1, quoteId).size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance_line "
                + "WHERE entity_id = 1 AND quote_id = ?", Integer.class, quoteId));
        assertEquals(new BigDecimal("119.00"), jdbc.queryForObject("SELECT accepted_total FROM quotation_acceptance "
                + "WHERE entity_id = 1 AND quote_id = ?", BigDecimal.class, quoteId));
        assertEquals(1, quotations.history(ADMIN, 1, quoteId).stream()
                .filter(event -> event.status() == QuotationStatus.ACCEPTED).count());
    }

    /** QT-009/010: each one-third conversion allocation rounds the accepted gross independently. */
    @Test
    void partialConversionGrossAmountsRoundHalfUpPerConversion() {
        long roundingBook = activeBookWithPrice("QUOTE-ROUNDING-BOOK", firstSku, new BigDecimal("0.28"));
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-ROUNDING", customerId, TODAY.plusDays(30),
                roundingBook, "DE", "BASE",
                List.of(line("BASE", "Rounding", firstSku, "3", false, "0.10")));
        var revision = quotations.revision(ADMIN, 1, quoteId, 1);
        assertEquals(new BigDecimal("0.84"), revision.netAmount());
        assertEquals(new BigDecimal("0.16"), revision.taxAmount());
        assertEquals(new BigDecimal("1.00"), revision.requiredTotal());

        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());

        var first = quotations.recordConversion(ADMIN, 1, quoteId, "ROUND-1",
                List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE)));
        var second = quotations.recordConversion(ADMIN, 1, quoteId, "ROUND-2",
                List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE)));
        var third = quotations.recordConversion(ADMIN, 1, quoteId, "ROUND-3",
                List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE)));

        assertEquals(new BigDecimal("0.33"), first.lines().getFirst().grossAmount());
        assertEquals(new BigDecimal("0.33"), second.lines().getFirst().grossAmount());
        assertEquals(new BigDecimal("0.33"), third.lines().getFirst().grossAmount());
    }

    /** Checks discount/margin overrides, validity-date boundary and immutable rejected revisions. */
    @Test
    void discountMarginApprovalExpiryAndRevisionBoundaries() {
        long promotionId = pricing.createPromotion(ADMIN, 1, "QUOTE-PROMO", "Quote discount", firstSku,
                DiscountKind.PERCENT, new BigDecimal("20.00"), 10, true,
                TODAY.minusDays(1), TODAY.plusDays(10));
        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.ACTIVE);
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-002", customerId, TODAY,
                priceBookId, "DE", "BASE",
                List.of(line("BASE", "Standard", firstSku, "1", false, "30")));
        quotations.configure(ADMIN, 1, new BigDecimal("10.00"), new BigDecimal("70.00"));
        int revision = 1;
        assertTrue(quotations.revision(ADMIN, 1, quoteId, revision).discountPercent()
                .compareTo(new BigDecimal("10.00")) > 0);
        quotations.submitRevision(ADMIN, 1, quoteId, revision);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        assertThrows(IllegalArgumentException.class, () ->
                quotations.approveRevision(ADMIN, 1, quoteId, revision, ""));
        quotations.approveRevision(ADMIN, 1, quoteId, revision, "Discount and margin reviewed.");
        assertThrows(IllegalArgumentException.class,
                () -> quotations.expireRevision(ADMIN, 1, quoteId, revision, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.expireRevision(ADMIN, 1, quoteId, revision, TODAY.plusDays(1)));
        TEST_CLOCK.setDate(TODAY.plusDays(1));
        quotations.expireRevision(ADMIN, 1, quoteId, revision, TODAY.plusDays(1));
        assertEquals(QuotationStatus.EXPIRED, quotations.quote(ADMIN, 1, quoteId).status());
        assertEquals(TODAY.plusDays(1), quotations.history(ADMIN, 1, quoteId).getLast().businessDate());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, revision, "BASE", List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.reviseQuote(ADMIN, 1, quoteId, TODAY.minusDays(1), priceBookId,
                        "DE", "BASE", List.of(line("BASE", "Standard", firstSku, "1", false, "30"))));
        assertThrows(SecurityException.class,
                () -> quotations.configure(VIEWER, 1, BigDecimal.TEN, BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> quotations.quote(ADMIN, 99999, quoteId));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.searchQuotes(ADMIN, 1, "", null, 0, 101));
    }

    /** Checks quote search, entity isolation, customer constraints and invalid line payloads. */
    @Test
    void quoteSearchAndValidationBoundaries() {
        assertEquals(new BigDecimal("10.00"), quotations.policy(ADMIN, 1).discountApprovalPercent());
        assertEquals(new BigDecimal("15.00"), quotations.policy(ADMIN, 1).minimumMarginPercent());
        quotations.configure(ADMIN, 1, new BigDecimal("12.50"), new BigDecimal("20.00"));
        assertEquals(new BigDecimal("12.50"), quotations.policy(ADMIN, 1).discountApprovalPercent());
        assertEquals(new BigDecimal("20.00"), quotations.policy(VIEWER, 1).minimumMarginPercent());
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-SEARCH", customerId, TODAY,
                priceBookId, "DE", "BASE",
                List.of(line("BASE", "Standard", firstSku, "1", false, "30")));
        var page = quotations.searchQuotes(ADMIN, 1, "qt-search", QuotationStatus.DRAFT, 0, 1);
        assertEquals(1, page.total());
        assertEquals(quoteId, page.entries().getFirst().id());
        quotations.createQuote(ADMIN, 1, "QT-SEARCH-2", customerId, TODAY,
                priceBookId, "DE", "BASE",
                List.of(line("BASE", "Standard", secondSku, "1", false, "10")));
        var firstPage = quotations.searchQuotes(ADMIN, 1, "QT-SEARCH", null, 0, 1);
        assertEquals(2, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(1, quotations.searchQuotes(ADMIN, 1, "QT-SEARCH", null, 1, 1).entries().size());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.searchQuotes(ADMIN, 1, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> quotations.createQuote(ADMIN, 1, "QT-BAD",
                customerId, TODAY, priceBookId, "DE", "MISSING",
                List.of(line("BASE", "Standard", firstSku, "1", false, "30"))));
        assertThrows(IllegalArgumentException.class, () -> quotations.createQuote(ADMIN, 1, "QT-UNIT",
                customerId, TODAY, priceBookId, "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Standard", firstSku, BigDecimal.ONE,
                        "PACK", false, 1, BigDecimal.TEN))));
        long unassessed = quotations.createQuote(ADMIN, 1, "QT-UNASSESSED", customerId, TODAY,
                priceBookId, "DE", "BASE", List.of(line("BASE", "Standard", firstSku, "1", false, "30")));
        quotations.submitRevision(ADMIN, 1, unassessed, 1);
        assertThrows(IllegalArgumentException.class,
                () -> quotations.approveRevision(ADMIN, 1, unassessed, 1, ""));
    }

    /** QT-004: zero-valued alternatives have zero discount percent and a defined negative margin. */
    @Test
    void zeroNetAlternativeUsesDefinedPercentageBoundaries() {
        long zeroValueBook = activeBookWithPrice("QUOTE-ZERO-BOOK", firstSku, BigDecimal.ZERO);
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-ZERO", customerId, TODAY,
                zeroValueBook, "DE", "BASE",
                List.of(line("BASE", "Zero value", firstSku, "1", false, "1.00")));

        var revision = quotations.revision(ADMIN, 1, quoteId, 1);
        assertEquals(new BigDecimal("0.00"), revision.subtotal());
        assertEquals(new BigDecimal("0.00"), revision.discountPercent());
        assertEquals(new BigDecimal("0.00"), revision.netAmount());
        assertEquals(new BigDecimal("0.00"), revision.requiredTotal());
        assertEquals(new BigDecimal("-100.00"), revision.marginPercent());
    }

    /** Checks optional-line selection in the immutable acceptance and changed retry rejection. */
    @Test
    void acceptanceSnapshotsSelectedOptionalLinesOnce() {
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-OPTIONAL", customerId, TODAY,
                priceBookId, "DE", "BASE", List.of(
                        line("BASE", "Standard", firstSku, "1", false, "30"),
                        line("BASE", "Standard", secondSku, "1", true, "10")));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of(2));
        assertEquals(List.of(1, 2), quotations.acceptedLines(ADMIN, 1, quoteId).stream()
                .map(line -> line.lineNumber()).toList());
        assertEquals(new BigDecimal("178.50"), jdbc.queryForObject("SELECT accepted_total FROM quotation_acceptance "
                + "WHERE entity_id = 1 AND quote_id = ?", BigDecimal.class, quoteId));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of()));
    }

    /** Checks rejection reasons, forbidden transitions and the next immutable revision. */
    @Test
    void rejectedRevisionCanOnlyBeAmendedThroughANewRevision() {
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-REJECT", customerId, TODAY,
                priceBookId, "DE", "BASE",
                List.of(line("BASE", "Standard", firstSku, "1", false, "30")));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.rejectRevision(ADMIN, 1, quoteId, 1, "No"));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        assertThrows(IllegalArgumentException.class,
                () -> quotations.rejectRevision(ADMIN, 1, quoteId, 1, " "));
        quotations.rejectRevision(ADMIN, 1, quoteId, 1, "Customer requested changes.");
        assertEquals(QuotationStatus.REJECTED, quotations.quote(ADMIN, 1, quoteId).status());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of()));
        assertEquals(2, quotations.reviseQuote(ADMIN, 1, quoteId, TODAY.plusDays(2), priceBookId,
                "DE", "BASE", List.of(line("BASE", "Standard", secondSku, "2", false, "15"))));
        assertEquals(QuotationStatus.SUPERSEDED, quotations.revision(ADMIN, 1, quoteId, 1).status());
        assertEquals("QT-REJECT", quotations.searchQuotes(ADMIN, 1, "QT-REJECT",
                QuotationStatus.DRAFT, 0, 10).entries().getFirst().reference());
    }

    /** QT-012: Cancels every eligible current state, with exact retries and failures leaving one event. */
    @Test
    void cancellationWithdrawsEveryEligibleCurrentStateAndExactRetryIsAtomic() {
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        for (QuotationStatus initialStatus : List.of(QuotationStatus.DRAFT, QuotationStatus.SUBMITTED,
                QuotationStatus.APPROVED, QuotationStatus.REJECTED, QuotationStatus.EXPIRED)) {
            TEST_CLOCK.setDate(TODAY);
            long quoteId = quotations.createQuote(ADMIN, 1, "QT-CANCEL-" + initialStatus, customerId,
                    TODAY, priceBookId, "DE", "BASE",
                    List.of(line("BASE", "Cancellation", firstSku, "1", false, "30")));
            if (initialStatus != QuotationStatus.DRAFT) {
                quotations.submitRevision(ADMIN, 1, quoteId, 1);
            }
            if (initialStatus == QuotationStatus.APPROVED || initialStatus == QuotationStatus.EXPIRED) {
                quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
            } else if (initialStatus == QuotationStatus.REJECTED) {
                quotations.rejectRevision(ADMIN, 1, quoteId, 1, "Customer requested changes.");
            }
            if (initialStatus == QuotationStatus.EXPIRED) {
                TEST_CLOCK.setDate(TODAY.plusDays(1));
                quotations.expireRevision(ADMIN, 1, quoteId, 1, TODAY.plusDays(1));
            }

            String reason = "Customer withdrawal from " + initialStatus;
            int historyBefore = quotations.history(ADMIN, 1, quoteId).size();
            int auditBefore = platform.audit(ADMIN).size();
            if (initialStatus == QuotationStatus.DRAFT) {
                assertThrows(SecurityException.class,
                        () -> quotations.cancelQuote(VIEWER, 1, quoteId, reason));
                assertThrows(IllegalArgumentException.class,
                        () -> quotations.cancelQuote(ADMIN, 999_999, quoteId, reason));
            }

            quotations.cancelQuote(ADMIN, 1, quoteId, reason);

            assertEquals(QuotationStatus.CANCELLED, quotations.quote(ADMIN, 1, quoteId).status());
            assertEquals(QuotationStatus.CANCELLED, quotations.revision(ADMIN, 1, quoteId, 1).status());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_cancellation "
                    + "WHERE entity_id = 1 AND quote_id = ?", Integer.class, quoteId));
            LocalDate expectedCancellationDate = initialStatus == QuotationStatus.EXPIRED
                    ? TODAY.plusDays(1) : TODAY;
            assertEquals(expectedCancellationDate, jdbc.queryForObject("SELECT cancelled_on FROM quotation_cancellation "
                    + "WHERE entity_id = 1 AND quote_id = ?", LocalDate.class, quoteId));
            assertEquals(historyBefore + 1, quotations.history(ADMIN, 1, quoteId).size());
            assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
            var unfiltered = quotations.searchQuotes(VIEWER, 1, "QT-CANCEL-" + initialStatus,
                    null, 0, 10);
            var cancelled = quotations.searchQuotes(VIEWER, 1, "QT-CANCEL-" + initialStatus,
                    QuotationStatus.CANCELLED, 0, 10);
            assertEquals(QuotationStatus.CANCELLED, unfiltered.entries().getFirst().status());
            assertEquals(1, cancelled.total());
            assertEquals(QuotationStatus.CANCELLED, cancelled.entries().getFirst().status());
            assertThrows(IllegalArgumentException.class, () -> quotations.reviseQuote(ADMIN, 1, quoteId,
                    TODAY.plusDays(2), priceBookId, "DE", "BASE",
                    List.of(line("BASE", "Cancellation", firstSku, "1", false, "30"))));

            quotations.cancelQuote(ADMIN, 1, quoteId, reason);
            assertThrows(IllegalArgumentException.class,
                    () -> quotations.cancelQuote(ADMIN, 1, quoteId, reason + " changed"));
            assertEquals(historyBefore + 1, quotations.history(ADMIN, 1, quoteId).size());
            assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        }
    }

    /** Cancellation on the inclusive validity boundary prevents later acceptance without side effects. */
    @Test
    void cancellationOnValidThroughDateWinsBeforeAcceptance() {
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-CANCEL-BOUNDARY", customerId, TODAY,
                priceBookId, "DE", "BASE",
                List.of(line("BASE", "Boundary cancellation", firstSku, "5", false, "30")));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        int historyAfterCancellation = quotations.history(ADMIN, 1, quoteId).size() + 1;
        int auditAfterCancellation = platform.audit(ADMIN).size() + 1;

        quotations.cancelQuote(ADMIN, 1, quoteId, "Withdrawn before acceptance");

        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of()));
        assertEquals(QuotationStatus.CANCELLED, quotations.quote(ADMIN, 1, quoteId).status());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance "
                + "WHERE entity_id = 1 AND quote_id = ?", Integer.class, quoteId));
        assertEquals(historyAfterCancellation, quotations.history(ADMIN, 1, quoteId).size());
        assertEquals(auditAfterCancellation, platform.audit(ADMIN).size());
    }

    /** QT-012: Acceptance remains immutable and cancellation never changes conversion eligibility. */
    @Test
    void acceptedQuotesCannotBeCancelledBeforeOrAfterConversions() {
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        for (int convertedQuantity : List.of(0, 2, 5)) {
            long quoteId = quotations.createQuote(ADMIN, 1, "QT-CANCEL-ACCEPTED-" + convertedQuantity,
                    customerId, TODAY, priceBookId, "DE", "BASE",
                    List.of(line("BASE", "Accepted cancellation", firstSku, "5", false, "30")));
            quotations.submitRevision(ADMIN, 1, quoteId, 1);
            quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
            quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());
            if (convertedQuantity > 0) {
                quotations.recordConversion(ADMIN, 1, quoteId, "QT-CANCEL-CONVERSION-" + convertedQuantity,
                        List.of(new QuotationConversionLineRequest(1, BigDecimal.valueOf(convertedQuantity))));
            }
            var acceptedLines = quotations.acceptedLines(ADMIN, 1, quoteId);
            var conversions = quotations.conversions(ADMIN, 1, quoteId);
            var history = quotations.history(ADMIN, 1, quoteId);
            int auditCount = platform.audit(ADMIN).size();

            assertThrows(IllegalArgumentException.class,
                    () -> quotations.cancelQuote(ADMIN, 1, quoteId, "Withdraw accepted quote"));

            assertEquals(QuotationStatus.ACCEPTED, quotations.quote(ADMIN, 1, quoteId).status());
            assertEquals(acceptedLines, quotations.acceptedLines(ADMIN, 1, quoteId));
            assertEquals(conversions, quotations.conversions(ADMIN, 1, quoteId));
            assertEquals(history, quotations.history(ADMIN, 1, quoteId));
            assertEquals(auditCount, platform.audit(ADMIN).size());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_cancellation "
                    + "WHERE entity_id = 1 AND quote_id = ?", Integer.class, quoteId));
            assertEquals(0, jdbc.queryForObject("SELECT COALESCE(SUM(l.quantity), 0) "
                    + "FROM quotation_conversion_line l JOIN quotation_conversion c "
                    + "ON c.entity_id = l.entity_id AND c.id = l.conversion_id "
                    + "WHERE c.entity_id = 1 AND c.quote_id = ?", BigDecimal.class, quoteId)
                    .compareTo(BigDecimal.valueOf(convertedQuantity)));
        }
    }

    /** An approved but expired revision must pass through EXPIRED before cancellation. */
    @Test
    void staleApprovedRevisionMustExpireBeforeCancellation() {
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-CANCEL-STALE-APPROVED", customerId,
                TODAY, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Stale approved", firstSku, "1", false, "30")));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        int historyBefore = quotations.history(ADMIN, 1, quoteId).size();
        int auditBefore = platform.audit(ADMIN).size();
        TEST_CLOCK.setDate(TODAY.plusDays(1));

        assertThrows(IllegalArgumentException.class,
                () -> quotations.cancelQuote(ADMIN, 1, quoteId, "Expire before withdrawal"));

        assertEquals(QuotationStatus.APPROVED, quotations.quote(ADMIN, 1, quoteId).status());
        assertEquals(historyBefore, quotations.history(ADMIN, 1, quoteId).size());
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        quotations.expireRevision(ADMIN, 1, quoteId, 1, TODAY.plusDays(1));
        quotations.cancelQuote(ADMIN, 1, quoteId, "Expire before withdrawal");
        assertEquals(QuotationStatus.CANCELLED, quotations.quote(ADMIN, 1, quoteId).status());
        int historyAfterCancellation = quotations.history(ADMIN, 1, quoteId).size();
        int auditAfterCancellation = platform.audit(ADMIN).size();

        TEST_CLOCK.setDate(TODAY.plusDays(2));
        quotations.cancelQuote(ADMIN, 1, quoteId, "Expire before withdrawal");

        assertEquals(historyAfterCancellation, quotations.history(ADMIN, 1, quoteId).size());
        assertEquals(auditAfterCancellation, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.cancelQuote(ADMIN, 1, quoteId, "Changed reason"));
    }

    /** Verifies accepted-history event boundaries, deterministic cohort ordering and bounded page behavior. */
    @Test
    void acceptedQuoteCohortUsesHistoryEventAndPagesDeterministically() {
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        Instant from = Instant.parse("2030-01-01T00:00:00Z");
        Instant before = Instant.parse("2030-02-01T00:00:00Z");
        long first = acceptedQuote("QT-COHORT-START");
        long second = acceptedQuote("QT-COHORT-START-2");
        long last = acceptedQuote("QT-COHORT-LAST");
        long upperBound = acceptedQuote("QT-COHORT-UPPER");
        long lowerBound = acceptedQuote("QT-COHORT-LOWER");
        long draft = quotations.createQuote(ADMIN, 1, "QT-COHORT-DRAFT", customerId, TODAY,
                priceBookId, "DE", "BASE", List.of(line("BASE", "Draft", firstSku, "1", false, "30")));
        setAcceptanceTimes(first, from, from.minusSeconds(86_400));
        setAcceptanceTimes(second, from, from);
        setAcceptanceTimes(last, before.minusSeconds(1), before.minusSeconds(1));
        setAcceptanceTimes(upperBound, before, before);
        setAcceptanceTimes(lowerBound, from.minusSeconds(1), from.minusSeconds(1));

        var firstPage = quotations.acceptedQuotes(ADMIN, 1, from, before, 0, 2);
        var secondPage = quotations.acceptedQuotes(VIEWER, 1, from, before, 1, 2);

        assertEquals(3, firstPage.total());
        assertEquals(List.of(first, second), firstPage.entries().stream()
                .map(AcceptedQuotation::quoteId).toList());
        assertEquals(from, firstPage.entries().getFirst().acceptedAt());
        assertEquals("QT-COHORT-START", firstPage.entries().getFirst().reference());
        assertEquals("EUR", firstPage.entries().getFirst().currency());
        assertEquals(new BigDecimal("119.00"), firstPage.entries().getFirst().acceptedTotal());
        assertTrue(firstPage.hasNext());
        assertEquals(List.of(last), secondPage.entries().stream().map(AcceptedQuotation::quoteId).toList());
        assertEquals(3, secondPage.total());
        assertFalse(secondPage.hasNext());
        assertEquals(QuotationStatus.DRAFT, quotations.quote(ADMIN, 1, draft).status());

        var empty = quotations.acceptedQuotes(ADMIN, 1, Instant.parse("2040-01-01T00:00:00Z"),
                Instant.parse("2041-01-01T00:00:00Z"), 0, 100);
        assertTrue(empty.entries().isEmpty());
        assertEquals(0, empty.total());
        assertFalse(empty.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptedQuotes(ADMIN, 1, before, from, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptedQuotes(ADMIN, 1, from, before, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptedQuotes(ADMIN, 1, from, before, 0, 101));

        String otherEntityCode = "QT-COHORT-OTHER";
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other quotation entity", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class,
                () -> quotations.acceptedQuotes(VIEWER, otherEntity, from, before, 0, 10));
    }

    /** Creates and accepts one approved quote for cohort paging assertions.
     * @param reference unique quote reference
     * @return the accepted quote identifier
     */
    private long acceptedQuote(String reference) {
        long quoteId = quotations.createQuote(ADMIN, 1, reference, customerId, TODAY, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Accepted cohort", firstSku, "1", false, "30")));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());
        return quoteId;
    }

    /** Sets event and snapshot times independently to verify the cohort uses the ACCEPTED history event.
     * @param quoteId accepted quotation identifier
     * @param historyAt ACCEPTED history event instant
     * @param acceptedAt acceptance snapshot instant
     */
    private void setAcceptanceTimes(long quoteId, Instant historyAt, Instant acceptedAt) {
        jdbc.update("UPDATE quotation_history SET changed_at = ? WHERE entity_id = 1 AND quote_id = ? "
                        + "AND status = 'ACCEPTED'", historyAt.atOffset(ZoneOffset.UTC), quoteId);
        jdbc.update("UPDATE quotation_acceptance SET accepted_at = ? WHERE entity_id = 1 AND quote_id = ?",
                acceptedAt.atOffset(ZoneOffset.UTC), quoteId);
    }

    private long activeSku(String code) {
        long id = catalog.createProduct(ADMIN, 1, code, code + " product", "QUOTE-FAMILY",
                "QUOTE-CATEGORY", "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, 1, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    private static void assertBetween(Instant value, Instant startInclusive, Instant endInclusive) {
        assertFalse(value.isBefore(startInclusive.minusSeconds(5)), "timestamp precedes the real-time operation window");
        assertFalse(value.isAfter(endInclusive.plusSeconds(5)), "timestamp follows the real-time operation window");
    }

    /** Creates an active isolated book for a deterministic price-boundary scenario. */
    private long activeBookWithPrice(String code, long sku, BigDecimal price) {
        long book = pricing.createPriceBook(ADMIN, 1, code, code + " book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, book, sku, price, "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        return book;
    }

    private static QuotationLineRequest line(String alternative, String name, long sku, String quantity,
                                             boolean optional, String cost) {
        return new QuotationLineRequest(alternative, name, sku, new BigDecimal(quantity), "EA", optional,
                14, new BigDecimal(cost));
    }

    /** Replaces the system clock with a stable business date for lifecycle tests. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        /** Provides the controllable quotation clock under the production bean name. */
        @Bean
        @Primary
        public Clock quotationClock() {
            return TEST_CLOCK;
        }
    }

    private static final class MutableTestClock extends Clock {
        private volatile Instant instant = Instant.parse("2025-06-15T12:00:00Z");

        private void setDate(LocalDate date) {
            instant = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
