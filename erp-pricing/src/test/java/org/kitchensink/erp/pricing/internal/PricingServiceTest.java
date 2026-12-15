// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.RelationshipType;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises pricing public operations against the real Flyway, H2 and module APIs. */
@SpringBootTest(classes = PricingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:pricing_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration",
        "spring.aop.proxy-target-class=false"
})
class PricingServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2025, 6, 15);

    @Autowired PricingService pricing;
    @Autowired PlatformService platform;
    @Autowired CrmService crm;
    @Autowired CatalogService catalog;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    /** Checks price-book maintenance, quantity boundaries, status history, search and entity permissions. */
    @Test
    @Transactional
    void priceBooksTiersLifecycleAndSearch() {
        long sku = activeSku("BOOK");
        long book = pricing.createPriceBook(ADMIN, 1, "BOOK-01", "Channel book",
                PricingChannel.B2B, "EUR", null, new BigDecimal("5"));
        pricing.setBookItem(ADMIN, 1, book, sku, new BigDecimal("100"), "STANDARD");
        pricing.setVolumeTier(ADMIN, 1, book, sku, new BigDecimal("5"), new BigDecimal("80"));
        long emptyBook = pricing.createPriceBook(ADMIN, 1, "BOOK-02", "Second book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        assertEquals(1, pricing.bookItems(VIEWER, 1, book).size());
        assertEquals(new BigDecimal("5.000000"),
                pricing.bookItems(VIEWER, 1, book).getFirst().tiers().getFirst().minimumQuantity());
        assertEquals(book, pricing.priceBook(VIEWER, 1, book).id());
        assertTrue(pricing.searchPriceBooks(VIEWER, 1, "BOOK", null, null, 0, 1).hasNext());
        assertEquals(1, pricing.searchPriceBooks(VIEWER, 1, "BOOK-01", PricingChannel.B2B,
                PricingStatus.DRAFT, 0, 1).entries().size());

        assertThrows(IllegalArgumentException.class,
                () -> pricing.setBookItem(ADMIN, 1, book, sku, BigDecimal.TEN, "MISSING"));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setVolumeTier(ADMIN, 1, book, sku, BigDecimal.ZERO, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.changePriceBookStatus(ADMIN, 1, emptyBook, PricingStatus.ACTIVE));
        assertThrows(SecurityException.class,
                () -> pricing.createPriceBook(VIEWER, 1, "DENIED", "Denied",
                        PricingChannel.B2B, "EUR", null, BigDecimal.ZERO));

        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        assertEquals(PricingStatus.ACTIVE, pricing.priceBook(VIEWER, 1, book).status());
        assertEquals(2, pricing.priceBookHistory(VIEWER, 1, book).size());
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setVolumeTier(ADMIN, 1, book, sku, new BigDecimal("10"), BigDecimal.ONE));
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.CLOSED);
        assertThrows(IllegalArgumentException.class,
                () -> pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class, () -> pricing.priceBook(VIEWER, 1, 99999));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.searchPriceBooks(VIEWER, 1, null, null, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.searchPriceBooks(VIEWER, 1, "", null, null, 0, 101));

        platform.createLegalEntity(ADMIN, "PRICE-OTHER", "Pricing Other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("PRICE-OTHER")).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> pricing.priceBook(VIEWER, otherEntity, book));
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class,
                () -> pricing.searchPriceBooks(VIEWER, otherEntity, "", null, null, 0, 10));
    }

    /** Verifies precedence, exact decimal totals, tax, shipping threshold, trace and FX snapshot. */
    @Test
    @Transactional
    void quoteUsesTierPromotionCouponTaxShippingAndFxRules() {
        long sku = activeSku("QUOTE");
        long book = draftBook(sku, "QUOTE-BOOK", PricingChannel.B2C, new BigDecimal("10"),
                new BigDecimal("100"));
        pricing.setVolumeTier(ADMIN, 1, book, sku, new BigDecimal("5"), new BigDecimal("80"));
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        long promotion = pricing.createPromotion(ADMIN, 1, "SUMMER", "Summer sale", null,
                DiscountKind.PERCENT, new BigDecimal("10"), 50, true, DATE.minusDays(1), DATE.plusDays(1));
        pricing.changePromotionStatus(ADMIN, 1, promotion, PricingStatus.ACTIVE);
        long coupon = pricing.createCoupon(ADMIN, 1, "SAVE5", "Five off", DiscountKind.FIXED,
                new BigDecimal("5"), DATE.minusDays(1), DATE.plusDays(1));
        pricing.changeCouponStatus(ADMIN, 1, coupon, PricingStatus.ACTIVE);
        assertEquals(1, pricing.searchPromotions(VIEWER, 1, "SUMMER", PricingStatus.ACTIVE, 0, 10)
                .entries().size());
        assertEquals(1, pricing.searchCoupons(VIEWER, 1, "SAVE", PricingStatus.ACTIVE, 0, 10)
                .entries().size());

        int auditCountBeforeSimulation = platform.audit(ADMIN).size();
        var quote = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(sku, new BigDecimal("5"))),
                "SAVE5", "USD", "DE", DATE));
        var line = quote.lines().getFirst();
        assertEquals(new BigDecimal("80.0000"), line.baseUnitPrice());
        assertEquals(new BigDecimal("88.00"), line.effectiveUnitPrice());
        assertEquals(new BigDecimal("440.00"), line.subtotal());
        assertEquals(new BigDecimal("44.00"), line.promotionDiscount());
        assertEquals(new BigDecimal("5.00"), line.couponDiscount());
        assertEquals(new BigDecimal("49.00"), line.discount());
        assertEquals(new BigDecimal("391.00"), line.netAmount());
        assertEquals(new BigDecimal("74.29"), line.taxAmount());
        assertEquals(new BigDecimal("465.29"), line.grossAmount());
        assertEquals(new BigDecimal("0.00"), quote.shippingGross());
        assertEquals(new BigDecimal("465.29"), quote.total());
        assertEquals(new BigDecimal("502.51"), quote.targetTotal());
        assertTrue(line.trace().stream().anyMatch(step -> step.contains("Volume tier at quantity 5")));
        assertTrue(quote.trace().stream().anyMatch(step -> step.contains("allocated proportionally")));
        assertEquals(auditCountBeforeSimulation, platform.audit(ADMIN).size());
        assertEquals(1, pricing.searchTaxRules(VIEWER, 1, "STANDARD", 0, 1).entries().size());
        assertTrue(pricing.searchTaxRules(VIEWER, 1, "", 0, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> pricing.searchTaxRules(VIEWER, 1, "", -1, 10));
    }

    /** Checks contract precedence, a shipping fee below threshold, and the inclusive-tax formula. */
    @Test
    @Transactional
    void contractInclusiveTaxAndShippingCalculation() {
        long sku = activeSku("CONTRACT");
        long account = crm.createAccount(ADMIN, 1, "PRICE-CUSTOMER", "Pricing Customer",
                AccountType.ORGANIZATION, null, "PR-100", null);
        long book = draftBook(sku, "CONTRACT-BOOK", PricingChannel.B2C, new BigDecimal("25"),
                new BigDecimal("100"));
        pricing.setVolumeTier(ADMIN, 1, book, sku, BigDecimal.ONE, new BigDecimal("40"));
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        long contract = pricing.createContractPrice(ADMIN, 1, account, sku, new BigDecimal("50"),
                DATE.minusDays(1), DATE.plusDays(1));
        assertEquals(new BigDecimal("50.0000"), pricing.contractPrice(VIEWER, 1, account, sku, DATE));
        long futureContract = pricing.createContractPrice(ADMIN, 1, account, sku, new BigDecimal("55"),
                DATE.plusDays(2), DATE.plusDays(10));
        assertEquals(contract, pricing.contractPriceRecord(VIEWER, 1, contract).id());
        var firstContracts = pricing.searchContractPrices(VIEWER, 1, account, sku, 0, 1);
        assertEquals(account, firstContracts.entries().getFirst().accountId());
        assertEquals(futureContract, firstContracts.entries().getFirst().id());
        assertTrue(firstContracts.hasNext());
        assertEquals(contract, pricing.searchContractPrices(VIEWER, 1, account, sku, 1, 1)
                .entries().getFirst().id());
        assertThrows(IllegalArgumentException.class, () -> pricing.searchContractPrices(VIEWER, 1,
                account, sku, -1, 10));

        var contracted = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, account,
                List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE));
        assertEquals(new BigDecimal("50.00"), contracted.lines().getFirst().effectiveUnitPrice());
        assertTrue(contracted.lines().getFirst().trace().getFirst().contains("contract price overrides"));
        assertEquals(new BigDecimal("5.10"), contracted.shippingNet());
        assertEquals(new BigDecimal("0.97"), contracted.shippingTax());
        assertEquals(new BigDecimal("6.07"), contracted.shippingGross());

        pricing.createTaxCategory(ADMIN, 1, "INC20", "Inclusive 20 percent");
        pricing.createTaxRule(ADMIN, 1, "INC20", new BigDecimal("20"), true,
                DATE.minusDays(1), DATE.plusDays(1));
        assertEquals(new BigDecimal("20.0000"), pricing.taxRule(VIEWER, 1, "INC20", DATE).ratePercent());
        assertNull(pricing.taxRule(VIEWER, 1, "INC20", DATE.plusDays(2)));
        assertThrows(IllegalArgumentException.class, () -> pricing.createTaxRule(ADMIN, 1, "INC20",
                new BigDecimal("10"), false, DATE, DATE.plusDays(2)));
        long inclusiveBook = pricing.createPriceBook(ADMIN, 1, "INCLUSIVE-BOOK", "Inclusive book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, inclusiveBook, sku, new BigDecimal("120"), "INC20");
        pricing.changePriceBookStatus(ADMIN, 1, inclusiveBook, PricingStatus.ACTIVE);
        var inclusive = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(inclusiveBook, null,
                List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE));
        assertEquals(new BigDecimal("100.00"), inclusive.lines().getFirst().netAmount());
        assertEquals(new BigDecimal("20.00"), inclusive.lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("120.00"), inclusive.lines().getFirst().grossAmount());

        assertNotNull(pricing.searchFxRates(VIEWER, 1, "EUR", "USD", 0, 1));
        assertFalse(pricing.searchFxRates(VIEWER, 1, "EUR", "USD", 0, 1).hasNext());
        assertTrue(pricing.searchFxRates(VIEWER, 1, null, null, 0, 1).hasNext());
        pricing.setFxRate(ADMIN, 1, "USD", "GBP", DATE, new BigDecimal("0.78"));
        assertEquals(new BigDecimal("0.78000000"), pricing.searchFxRates(VIEWER, 1, "USD", "GBP", 0, 1)
                .entries().getFirst().rate());
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, 1, "USD", "GBP", DATE, new BigDecimal("0.79")));
        assertThrows(SecurityException.class,
                () -> pricing.setFxRate(VIEWER, 1, "USD", "EUR", DATE, BigDecimal.ONE));
        assertEquals(1, pricing.shippingRules(VIEWER, 1).size());
        assertNull(pricing.contractPrice(VIEWER, 1, account, sku, DATE.plusYears(1)));
        long noRateBook = pricing.createPriceBook(ADMIN, 1, "NO-RATE", "No FX rate",
                PricingChannel.B2C, "GBP", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, noRateBook, sku, BigDecimal.ONE, "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, noRateBook, PricingStatus.ACTIVE);
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(noRateBook, null,
                        List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "GBP", "DE", DATE)));
    }

    /** PR-006: exclusive tax at an exact half cent rounds up independently of shipping. */
    @Test
    @Transactional
    void exclusiveTaxRoundsHalfCentUp() {
        long sku = activeSku("HALF-CENT");
        long book = pricing.createPriceBook(ADMIN, 1, "HALF-CENT-BOOK", "Half-cent rounding",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.createTaxCategory(ADMIN, 1, "HALF-CENT-TAX", "Half-cent tax");
        pricing.createTaxRule(ADMIN, 1, "HALF-CENT-TAX", new BigDecimal("10"), false, DATE, DATE);
        pricing.setBookItem(ADMIN, 1, book, sku, new BigDecimal("0.05"), "HALF-CENT-TAX");
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");

        var quote = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE));

        assertEquals(new BigDecimal("0.05"), quote.lines().getFirst().netAmount());
        assertEquals(new BigDecimal("0.01"), quote.lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("0.06"), quote.lines().getFirst().grossAmount());
        assertEquals(new BigDecimal("0.06"), quote.total());
    }

    /** PR-004/PR-005: Promotion and coupon date ranges include both configured endpoints. */
    @Test
    @Transactional
    void promotionAndCouponDateRangesIncludeBothEndpoints() {
        long sku = activeSku("DATE-EDGE");
        long book = activeBook(sku, "DATE-EDGE-BOOK", PricingChannel.B2B, BigDecimal.ZERO,
                new BigDecimal("100"));
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2B, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");
        LocalDate startsOn = DATE.plusDays(1);
        LocalDate endsOn = DATE.plusDays(2);
        long promotion = pricing.createPromotion(ADMIN, 1, "ZZ-DATE-EDGE-PROMO", "Dated promotion", sku,
                DiscountKind.PERCENT, new BigDecimal("10"), 20, true, startsOn, endsOn);
        pricing.changePromotionStatus(ADMIN, 1, promotion, PricingStatus.ACTIVE);
        long lowerPriorityPromotion = pricing.createPromotion(ADMIN, 1, "AA-DATE-EDGE-PROMO",
                "Higher discount with lower priority", sku, DiscountKind.PERCENT,
                new BigDecimal("25"), 10, true, startsOn, endsOn);
        pricing.changePromotionStatus(ADMIN, 1, lowerPriorityPromotion, PricingStatus.ACTIVE);
        long coupon = pricing.createCoupon(ADMIN, 1, "DATE-EDGE-COUPON", "Dated coupon",
                DiscountKind.PERCENT, new BigDecimal("5"), startsOn, endsOn);
        pricing.changeCouponStatus(ADMIN, 1, coupon, PricingStatus.ACTIVE);

        var before = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE));
        assertNull(before.lines().getFirst().promotionCode());
        assertEquals(BigDecimal.ZERO.setScale(2), before.lines().getFirst().promotionDiscount());
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)),
                        "DATE-EDGE-COUPON", "EUR", "DE", startsOn.minusDays(1))));

        for (LocalDate boundary : List.of(startsOn, endsOn)) {
            var quote = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                    List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)),
                    "DATE-EDGE-COUPON", "EUR", "DE", boundary));
            var line = quote.lines().getFirst();
            assertEquals("ZZ-DATE-EDGE-PROMO", line.promotionCode());
            assertEquals(new BigDecimal("10.00"), line.promotionDiscount());
            assertEquals(new BigDecimal("4.50"), line.couponDiscount());
            assertEquals(new BigDecimal("14.50"), line.discount());
        }

        var after = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", endsOn.plusDays(1)));
        assertNull(after.lines().getFirst().promotionCode());
        assertEquals(BigDecimal.ZERO.setScale(2), after.lines().getFirst().promotionDiscount());
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)),
                        "DATE-EDGE-COUPON", "EUR", "DE", endsOn.plusDays(1))));
    }

    /** PR-005: Fixed-coupon remainder and a non-stackable tie are deterministic. */
    @Test
    @Transactional
    void fixedCouponRoundingAndNonStackableTieAreDeterministic() {
        long firstSku = activeSku("REMAINDER-FIRST");
        long secondSku = activeSku("REMAINDER-SECOND");
        long lastSku = activeSku("REMAINDER-LAST");
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2B, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");
        long allocationBook = pricing.createPriceBook(ADMIN, 1, "REMAINDER-BOOK", "Remainder allocation",
                PricingChannel.B2B, "EUR", null, BigDecimal.ZERO);
        for (long sku : List.of(firstSku, secondSku, lastSku)) {
            pricing.setBookItem(ADMIN, 1, allocationBook, sku, BigDecimal.ONE, "STANDARD");
        }
        pricing.changePriceBookStatus(ADMIN, 1, allocationBook, PricingStatus.ACTIVE);
        long fixedCoupon = pricing.createCoupon(ADMIN, 1, "REMAINDER-COUPON", "One euro coupon",
                DiscountKind.FIXED, BigDecimal.ONE, DATE, DATE);
        pricing.changeCouponStatus(ADMIN, 1, fixedCoupon, PricingStatus.ACTIVE);

        var allocation = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(allocationBook, null,
                List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE),
                        new PricingQuoteLineRequest(secondSku, BigDecimal.ONE),
                        new PricingQuoteLineRequest(lastSku, BigDecimal.ONE)),
                "REMAINDER-COUPON", "EUR", "DE", DATE));
        assertEquals(List.of(new BigDecimal("0.33"), new BigDecimal("0.33"), new BigDecimal("0.34")),
                allocation.lines().stream().map(line -> line.couponDiscount()).toList());
        assertEquals(new BigDecimal("1.00"), allocation.discount());

        long tieSku = activeSku("NONSTACK-TIE");
        long tieBook = activeBook(tieSku, "NONSTACK-TIE-BOOK", PricingChannel.B2B, BigDecimal.ZERO,
                new BigDecimal("10"));
        long promotion = pricing.createPromotion(ADMIN, 1, "NONSTACK-TIE-PROMO", "Two euro promotion", tieSku,
                DiscountKind.FIXED, new BigDecimal("2"), 10, false, DATE, DATE);
        pricing.changePromotionStatus(ADMIN, 1, promotion, PricingStatus.ACTIVE);
        long tieCoupon = pricing.createCoupon(ADMIN, 1, "NONSTACK-TIE-COUPON", "Two euro coupon",
                DiscountKind.FIXED, new BigDecimal("2"), DATE, DATE);
        pricing.changeCouponStatus(ADMIN, 1, tieCoupon, PricingStatus.ACTIVE);

        var tied = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(tieBook, null,
                List.of(new PricingQuoteLineRequest(tieSku, BigDecimal.ONE)),
                "NONSTACK-TIE-COUPON", "EUR", "DE", DATE)).lines().getFirst();
        assertEquals(new BigDecimal("2.00"), tied.promotionDiscount());
        assertEquals(BigDecimal.ZERO.setScale(2), tied.couponDiscount());
        assertEquals(new BigDecimal("2.00"), tied.discount());
        assertTrue(tied.trace().contains("Non-stackable promotion and coupon discounts tied; promotion wins."));
    }

    /** Covers coupons/promotions lifecycle, exclusions, expired codes and atomic rollback. */
    @Test
    void promotionCouponValidationAndRollback() {
        long sku = activeSku("PROMO");
        long book = activeBook(sku, "PROMO-BOOK", PricingChannel.B2B, BigDecimal.ZERO,
                new BigDecimal("100"));
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2B, "DE", "EUR", BigDecimal.ZERO,
                BigDecimal.ZERO, null, "STANDARD");
        long promoA = pricing.createPromotion(ADMIN, 1, "PROMO-A", "Priority A", sku,
                DiscountKind.PERCENT, new BigDecimal("10"), 10, false, DATE, DATE);
        long promoB = pricing.createPromotion(ADMIN, 1, "PROMO-B", "Priority B", sku,
                DiscountKind.PERCENT, new BigDecimal("20"), 10, false, DATE, DATE);
        pricing.changePromotionStatus(ADMIN, 1, promoA, PricingStatus.ACTIVE);
        pricing.changePromotionStatus(ADMIN, 1, promoB, PricingStatus.ACTIVE);
        long coupon = pricing.createCoupon(ADMIN, 1, "SMALL", "Small coupon", DiscountKind.FIXED,
                new BigDecimal("5"), DATE, DATE);
        pricing.changeCouponStatus(ADMIN, 1, coupon, PricingStatus.ACTIVE);
        pricing.createCoupon(ADMIN, 1, "PAGE-COUPON", "Pagination coupon",
                DiscountKind.FIXED, BigDecimal.ONE, DATE, DATE);
        assertTrue(pricing.searchPromotions(VIEWER, 1, "", null, 0, 1).hasNext());
        assertTrue(pricing.searchCoupons(VIEWER, 1, "", null, 0, 1).hasNext());
        var quote = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "SMALL", "EUR", "DE", DATE));
        assertEquals("PROMO-A", quote.lines().getFirst().promotionCode());
        assertEquals(new BigDecimal("10.00"), quote.lines().getFirst().promotionDiscount());
        assertEquals(BigDecimal.ZERO.setScale(2), quote.lines().getFirst().couponDiscount());
        assertTrue(quote.lines().getFirst().trace().stream().anyMatch(step -> step.contains("excluded the smaller coupon")));

        long expired = pricing.createCoupon(ADMIN, 1, "EXPIRED", "Expired", DiscountKind.PERCENT,
                new BigDecimal("10"), DATE.minusDays(10), DATE.minusDays(1));
        pricing.changeCouponStatus(ADMIN, 1, expired, PricingStatus.ACTIVE);
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)),
                        "EXPIRED", "EUR", "DE", DATE)));
        assertEquals(2, pricing.promotionHistory(VIEWER, 1, promoA).size());
        assertEquals(2, pricing.couponHistory(VIEWER, 1, coupon).size());
        assertThrows(IllegalArgumentException.class, () -> pricing.changeCouponStatus(ADMIN, 1, coupon, PricingStatus.DRAFT));
        assertThrows(SecurityException.class, () -> pricing.createCoupon(VIEWER, 1, "NOPE", "Nope",
                DiscountKind.PERCENT, BigDecimal.TEN, DATE, DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPromotion(ADMIN, 1, "BAD",
                "Bad date", null, DiscountKind.PERCENT, BigDecimal.TEN, 0, false, DATE, DATE.minusDays(1)));

        int bookCount = jdbc.queryForObject("SELECT COUNT(*) FROM pricing_price_book", Integer.class);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            pricing.createPriceBook(ADMIN, 1, "ROLLBACK-BOOK", "Rollback",
                    PricingChannel.B2B, "EUR", null, BigDecimal.ZERO);
            status.setRollbackOnly();
        });
        assertEquals(bookCount, jdbc.queryForObject("SELECT COUNT(*) FROM pricing_price_book", Integer.class));
        assertTrue(platform.audit(ADMIN).stream().noneMatch(event -> event.description().contains("ROLLBACK-BOOK")));
    }

    /** Prices a Catalog bundle as one explicitly configured commercial SKU. */
    @Test
    @Transactional
    void bundleUsesItsExplicitPriceBookPrice() {
        long component = activeSku("BUNDLE-COMPONENT");
        long bundle = activeSku("BUNDLE-PACK");
        catalog.addRelationship(ADMIN, 1, bundle, component, RelationshipType.BUNDLE_COMPONENT,
                new BigDecimal("2"), "Two components per pack");
        long book = pricing.createPriceBook(ADMIN, 1, "BUNDLE-BOOK", "Bundle prices",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, book, component, new BigDecimal("10"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, book, bundle, new BigDecimal("18"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);

        var quote = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(bundle, BigDecimal.ONE)), "", "EUR", "DE", DATE));
        assertEquals(new BigDecimal("18.00"), quote.lines().getFirst().subtotal());
        assertEquals("PRICE-BUNDLE-PACK", quote.lines().getFirst().sku());
    }

    /** Exercises public-operation validation boundaries and same-state lifecycle no-ops. */
    @Test
    @Transactional
    void configurationValidationBoundaries() {
        long sku = activeSku("BOUNDARY");
        long account = crm.createAccount(ADMIN, 1, "PRICE-BOUNDARY", "Boundary Customer",
                AccountType.ORGANIZATION, null, "PR-200", null);

        assertThrows(IllegalArgumentException.class, () -> pricing.createPriceBook(ADMIN, 1, null, "Book",
                PricingChannel.B2B, "EUR", null, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPriceBook(ADMIN, 1, "BAD-BOOK", " ",
                PricingChannel.B2B, "EUR", null, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPriceBook(ADMIN, 1, "BAD-BOOK", "Book",
                null, "EUR", null, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPriceBook(ADMIN, 1, "BAD-BOOK", "Book",
                PricingChannel.B2B, "CAD", null, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPriceBook(ADMIN, 1, "BAD-BOOK", "Book",
                PricingChannel.B2B, "EUR", null, new BigDecimal("500.0001")));

        long book = pricing.createPriceBook(ADMIN, 1, "BOUNDARY-BOOK", "Boundary book",
                PricingChannel.B2B, "EUR", account, BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,
                () -> pricing.createPriceBook(ADMIN, 1, "BOUNDARY-BOOK", "Duplicate",
                        PricingChannel.B2B, "EUR", null, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.changePriceBookStatus(ADMIN, 1, book, null));
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.DRAFT);
        assertThrows(IllegalArgumentException.class,
                () -> pricing.priceBookHistory(VIEWER, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setBookItem(ADMIN, 1, book, sku, BigDecimal.ONE, "bad category"));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setVolumeTier(ADMIN, 1, book, sku, BigDecimal.ONE, BigDecimal.ONE));

        long inactiveSku = activeSku("INACTIVE-BOUNDARY");
        catalog.changeLifecycle(ADMIN, 1, inactiveSku, CatalogLifecycle.INACTIVE);
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setBookItem(ADMIN, 1, book, inactiveSku, BigDecimal.ONE, "STANDARD"));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.createContractPrice(ADMIN, 1, account, inactiveSku, BigDecimal.ONE, DATE, DATE));

        assertThrows(IllegalArgumentException.class, () -> pricing.createPromotion(ADMIN, 1, "BAD-PROMO",
                "Bad promotion", null, null, BigDecimal.ONE, 0, false, DATE, DATE));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPromotion(ADMIN, 1, "BAD-PROMO",
                "Bad promotion", null, DiscountKind.PERCENT, new BigDecimal("100.01"), 0, false, DATE, DATE));
        assertThrows(IllegalArgumentException.class, () -> pricing.createPromotion(ADMIN, 1, "BAD-PROMO",
                "Bad promotion", null, DiscountKind.FIXED, BigDecimal.ONE, 1001, false, DATE, DATE));
        long promotion = pricing.createPromotion(ADMIN, 1, "BOUNDARY-PROMO", "Boundary promotion", null,
                DiscountKind.FIXED, BigDecimal.ONE, 0, false, DATE, DATE);
        assertThrows(IllegalArgumentException.class, () -> pricing.createPromotion(ADMIN, 1, "BOUNDARY-PROMO",
                "Duplicate", null, DiscountKind.FIXED, BigDecimal.ONE, 0, false, DATE, DATE));
        pricing.changePromotionStatus(ADMIN, 1, promotion, PricingStatus.DRAFT);
        assertEquals(1, pricing.promotionHistory(VIEWER, 1, promotion).size());
        assertThrows(IllegalArgumentException.class, () -> pricing.promotionHistory(VIEWER, 1, 0));

        assertThrows(IllegalArgumentException.class, () -> pricing.createCoupon(ADMIN, 1, "BAD-COUPON",
                "Bad coupon", DiscountKind.FIXED, BigDecimal.ONE, null, DATE));
        long coupon = pricing.createCoupon(ADMIN, 1, "BOUNDARY-COUPON", "Boundary coupon",
                DiscountKind.PERCENT, BigDecimal.ONE, DATE, DATE);
        assertThrows(IllegalArgumentException.class, () -> pricing.createCoupon(ADMIN, 1, "BOUNDARY-COUPON",
                "Duplicate", DiscountKind.PERCENT, BigDecimal.ONE, DATE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.changeCouponStatus(ADMIN, 1, 99999, PricingStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class, () -> pricing.couponHistory(VIEWER, 1, 0));

        assertThrows(IllegalArgumentException.class, () -> pricing.createContractPrice(ADMIN, 1, account, sku,
                BigDecimal.ONE, DATE.plusDays(2), DATE));
        long contract = pricing.createContractPrice(ADMIN, 1, account, sku, BigDecimal.ONE, DATE, DATE);
        assertThrows(IllegalArgumentException.class, () -> pricing.createContractPrice(ADMIN, 1, account, sku,
                BigDecimal.TEN, DATE, DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> pricing.contractPrice(VIEWER, 1, account, sku, null));
        assertThrows(IllegalArgumentException.class, () -> pricing.contractPriceRecord(VIEWER, 1, 0));
        assertEquals(contract, pricing.searchContractPrices(VIEWER, 1, null, null, 0, 10)
                .entries().getFirst().id());
        assertThrows(IllegalArgumentException.class,
                () -> pricing.searchContractPrices(VIEWER, 1, account, 999999L, 0, 10));

        long category = pricing.createTaxCategory(ADMIN, 1, "BOUNDARY-TAX", "Boundary tax");
        assertThrows(IllegalArgumentException.class,
                () -> pricing.createTaxCategory(ADMIN, 1, "BOUNDARY-TAX", "Duplicate"));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.createTaxRule(ADMIN, 1, "BOUNDARY-TAX", new BigDecimal("100.01"),
                        false, DATE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.createTaxRule(ADMIN, 1, "BOUNDARY-TAX", BigDecimal.ONE,
                        false, DATE.plusDays(1), DATE));
        pricing.createTaxRule(ADMIN, 1, "BOUNDARY-TAX", BigDecimal.ONE, false, DATE, DATE);
        pricing.setBookItem(ADMIN, 1, book, sku, BigDecimal.ONE, "BOUNDARY-TAX");
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, account,
                        List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE)));
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null,
                        List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, account,
                        List.of(new PricingQuoteLineRequest(sku, BigDecimal.ONE)), "", "EUR", "DE", DATE.plusDays(1))));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.createTaxRule(ADMIN, 1, "BOUNDARY-TAX", BigDecimal.ONE,
                        false, DATE, DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> pricing.taxRule(VIEWER, 1, "BOUNDARY-TAX", null));
        assertEquals(category, pricing.taxCategories(VIEWER, 1).stream()
                .filter(row -> row.code().equals("BOUNDARY-TAX")).findFirst().orElseThrow().id());
        assertThrows(IllegalArgumentException.class,
                () -> pricing.searchTaxRules(VIEWER, 1, "invalid code", 0, 10));

        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, 1, "EUR", "EUR", DATE, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, 1, "EUR", "USD", null, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, 1, "EUR", "USD", DATE, BigDecimal.ZERO));
        assertTrue(pricing.searchFxRates(VIEWER, 1, " ", null, 0, 100).entries().size() > 0);

        assertThrows(IllegalArgumentException.class,
                () -> pricing.setShippingRule(ADMIN, 1, null, "DE", "EUR",
                        BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD"));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setShippingRule(ADMIN, 1, PricingChannel.B2B, "ZZ", "EUR",
                        BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD"));
    }

    /** Covers fixed-coupon allocation, non-stackable replacement and empty post-promotion bases. */
    @Test
    @Transactional
    void couponAndQuoteBranches() {
        long firstSku = activeSku("COUPON-FIRST");
        long secondSku = activeSku("COUPON-SECOND");
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2B, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");
        long book = pricing.createPriceBook(ADMIN, 1, "COUPON-BOOK", "Coupon book",
                PricingChannel.B2B, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, book, firstSku, new BigDecimal("10"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, book, secondSku, new BigDecimal("20"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);

        long promotion = pricing.createPromotion(ADMIN, 1, "COUPON-PROMO", "Coupon promotion", firstSku,
                DiscountKind.FIXED, new BigDecimal("1"), 1, false, DATE, DATE);
        pricing.changePromotionStatus(ADMIN, 1, promotion, PricingStatus.ACTIVE);
        long fixedCoupon = pricing.createCoupon(ADMIN, 1, "LARGE-FIXED", "Larger fixed coupon",
                DiscountKind.FIXED, new BigDecimal("5"), DATE, DATE);
        pricing.changeCouponStatus(ADMIN, 1, fixedCoupon, PricingStatus.ACTIVE);
        var replaced = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE)),
                "LARGE-FIXED", "EUR", "DE", DATE));
        assertEquals(BigDecimal.ZERO.setScale(2), replaced.lines().getFirst().promotionDiscount());
        assertEquals(new BigDecimal("5.00"), replaced.lines().getFirst().couponDiscount());
        assertTrue(replaced.lines().getFirst().trace().stream()
                .anyMatch(step -> step.contains("Coupon replaced the smaller")));

        long percentCoupon = pricing.createCoupon(ADMIN, 1, "TEN-PERCENT", "Ten percent",
                DiscountKind.PERCENT, new BigDecimal("10"), DATE, DATE);
        pricing.changeCouponStatus(ADMIN, 1, percentCoupon, PricingStatus.ACTIVE);
        var percent = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(secondSku, BigDecimal.ONE)),
                "TEN-PERCENT", "EUR", "DE", DATE));
        assertEquals(new BigDecimal("2.00"), percent.lines().getFirst().couponDiscount());
        assertNull(percent.lines().getFirst().promotionCode());

        var allocated = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE),
                        new PricingQuoteLineRequest(secondSku, BigDecimal.ONE)),
                "LARGE-FIXED", "EUR", "DE", DATE));
        assertEquals(new BigDecimal("5.00"), allocated.lines().stream()
                .map(line -> line.couponDiscount()).reduce(BigDecimal.ZERO, BigDecimal::add));

        long fullDiscount = pricing.createPromotion(ADMIN, 1, "FULL-DISCOUNT", "Full discount", secondSku,
                DiscountKind.PERCENT, new BigDecimal("100"), 10, true, DATE, DATE);
        pricing.changePromotionStatus(ADMIN, 1, fullDiscount, PricingStatus.ACTIVE);
        var noEligibleLines = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(secondSku, BigDecimal.ONE)),
                "TEN-PERCENT", "EUR", "DE", DATE));
        assertEquals(BigDecimal.ZERO.setScale(2), noEligibleLines.lines().getFirst().couponDiscount());

        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1, null));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(), "", "EUR", "DE", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, java.util.Collections.nCopies(51,
                        new PricingQuoteLineRequest(firstSku, BigDecimal.ONE)), "", "EUR", "DE", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE)),
                        "", "EUR", "DE", null)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE)),
                        "", "EUR", "ZZ", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE),
                        new PricingQuoteLineRequest(firstSku, BigDecimal.ONE)), "", "EUR", "DE", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(0, BigDecimal.ONE)),
                        "", "EUR", "DE", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(secondSku, BigDecimal.ONE)),
                        "", "EUR", "FR", DATE)));
        long unpricedSku = activeSku("UNPRICED");
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(unpricedSku, BigDecimal.ONE)),
                        "", "EUR", "DE", DATE)));
        assertThrows(IllegalArgumentException.class, () -> pricing.searchPriceBooks(VIEWER, 1,
                "x".repeat(101), null, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> pricing.simulate(VIEWER, 1,
                new PricingQuoteRequest(book, null, List.of(new PricingQuoteLineRequest(firstSku, BigDecimal.ONE)),
                        "MISSING-COUPON", "EUR", "DE", DATE)));
    }

    /** Verifies entity serialization prevents concurrent overlapping contract-price records. */
    @Test
    void concurrentContractPriceRangesCannotOverlap() throws Exception {
        long sku = activeSku("CONCURRENT-CONTRACT");
        long account = crm.createAccount(ADMIN, 1, "PRICE-CONCURRENT", "Concurrent Pricing Customer",
                AccountType.ORGANIZATION, null, "PR-300", null);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var first = workers.submit(() -> addContractAfterGate(ready, start, account, sku, BigDecimal.ONE));
            var second = workers.submit(() -> addContractAfterGate(ready, start, account, sku, BigDecimal.TEN));
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            assertEquals(1, (first.get() ? 1 : 0) + (second.get() ? 1 : 0));
            assertEquals(1, pricing.searchContractPrices(VIEWER, 1, account, sku, 0, 10).entries().size());
        } finally {
            start.countDown();
            workers.shutdownNow();
        }
    }

    private boolean addContractAfterGate(CountDownLatch ready, CountDownLatch start,
                                         long account, long sku, BigDecimal price) throws Exception {
        ready.countDown();
        if (!start.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent contract-price test did not start.");
        }
        try {
            pricing.createContractPrice(ADMIN, 1, account, sku, price, DATE, DATE.plusDays(2));
            return true;
        } catch (IllegalArgumentException expectedOverlap) {
            return false;
        }
    }

    private long activeBook(long sku, String code, PricingChannel channel, BigDecimal markup, BigDecimal price) {
        long id = draftBook(sku, code, channel, markup, price);
        pricing.changePriceBookStatus(ADMIN, 1, id, PricingStatus.ACTIVE);
        return id;
    }

    private long draftBook(long sku, String code, PricingChannel channel, BigDecimal markup, BigDecimal price) {
        long id = pricing.createPriceBook(ADMIN, 1, code, code + " book", channel, "EUR", null, markup);
        pricing.setBookItem(ADMIN, 1, id, sku, price, "STANDARD");
        return id;
    }

    private long activeSku(String suffix) {
        String family = "PRICE-F-" + suffix;
        String category = "PRICE-C-" + suffix;
        catalog.createFamily(ADMIN, 1, family, family + " family");
        catalog.createCategory(ADMIN, 1, category, category + " category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long sku = catalog.createProduct(ADMIN, 1, "PRICE-" + suffix, "Pricing " + suffix, family, category,
                "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("100"), "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, sku, CatalogLifecycle.ACTIVE);
        return sku;
    }
}
