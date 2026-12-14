// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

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

    @Autowired private QuotationService quotations;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;

    private long customerId;
    private long firstSku;
    private long secondSku;
    private long priceBookId;

    /** Creates active customer, product and price-book snapshots in the test transaction. */
    @BeforeEach
    void setUp() {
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
        quotations.expireRevision(ADMIN, 1, quoteId, revision, TODAY.plusDays(1));
        assertEquals(QuotationStatus.EXPIRED, quotations.quote(ADMIN, 1, quoteId).status());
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

    private long activeSku(String code) {
        long id = catalog.createProduct(ADMIN, 1, code, code + " product", "QUOTE-FAMILY",
                "QUOTE-CATEGORY", "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, 1, id, CatalogLifecycle.ACTIVE);
        return id;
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

    /** Supplies a fixed business date to keep approval and expiration tests repeatable. */
    /** Replaces the system clock with a stable business date for lifecycle tests. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        /** Provides the fixed quotation clock under the production bean name. */
        @Bean
        @Primary
        public Clock quotationClock() {
            return Clock.fixed(Instant.parse("2025-06-15T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}
