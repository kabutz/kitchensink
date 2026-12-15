// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises Storefront snapshots against the actual Flyway schema and neighboring public APIs. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class StorefrontServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    @Autowired private StorefrontService storefront;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private LocalDate asOf;
    private long binId;
    private long skuId;
    private long unpublishedSkuId;
    private long priceBookId;
    private long customerId;

    @BeforeEach
    void setUp() {
        asOf = LocalDate.now(Clock.systemUTC()).minusDays(1);
        catalog.createFamily(ADMIN, 1, "SF-FAMILY", "Storefront test products");
        catalog.createCategory(ADMIN, 1, "SF-CATEGORY", "Storefront test category", null);
        catalog.createUnit(ADMIN, 1, "SF-EA", "Storefront each", "COUNT", BigDecimal.ONE);

        skuId = createSku("SF-PUBLISHED");
        unpublishedSkuId = createSku("SF-UNPUBLISHED");
        long publicationId = catalog.createPublication(ADMIN, 1, "SF-B2C", "Storefront channel", CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, 1, publicationId, PublicationStatus.ACTIVE);

        pricing.createTaxCategory(ADMIN, 1, "SF-VAT", "Storefront test VAT");
        pricing.createTaxRule(ADMIN, 1, "SF-VAT", new BigDecimal("20"), false,
                asOf.minusDays(1), asOf.plusYears(1));
        priceBookId = pricing.createPriceBook(ADMIN, 1, "SF-BOOK", "Storefront test book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "SF-VAT");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "EUR",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, "SF-VAT");
        long couponId = pricing.createCoupon(ADMIN, 1, "SF-SAVE5", "Storefront five euro coupon",
                DiscountKind.FIXED, new BigDecimal("5.00"), asOf.minusDays(1), asOf.plusYears(1));
        pricing.changeCouponStatus(ADMIN, 1, couponId, PricingStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SF-WH", "Storefront warehouse", null);
        binId = inventory.createBin(ADMIN, 1, warehouseId, "SF-MAIN", "Storefront main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SF-STOCK", binId, asOf,
                "Storefront available stock",
                List.of(new StockItemRequest(skuId, new BigDecimal("3"), "SF-EA",
                        new BigDecimal("4.00"), null, null, List.of(), "Storefront fixture")));
        inventory.postReceipt(ADMIN, 1, receiptId);

        customerId = crm.createAccount(ADMIN, 1, "SF-CUSTOMER", "Storefront customer",
                AccountType.ORGANIZATION, null, "SF-CUSTOMER-ID", null);
        platform.createLocalPersona(ADMIN, "second-admin", "Second Administrator", Actor.Role.ADMIN);
    }

    /** SF-001/SF-002: channel visibility, quantity limits, persona scoping and wish-list retries. */
    @Test
    @Transactional
    void catalogCartWishlistAndQuantityBoundaries() {
        var products = storefront.searchProducts(ADMIN, 1, "SF-", 0, 10);
        assertEquals(1, products.entries().size());
        assertEquals(skuId, products.entries().getFirst().skuId());
        assertFalse(products.hasNext());
        assertEquals(new BigDecimal("3.000000"), products.entries().getFirst().available());
        var faceted = storefront.searchProducts(ADMIN, 1, "SF-PUBLISHED",
                "sf-family", "SF-CATEGORY", 0, 10);
        assertEquals(skuId, faceted.entries().getFirst().skuId());
        assertTrue(storefront.searchProducts(ADMIN, 1, "", "OTHER-FAMILY", "", 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> storefront.searchProducts(ADMIN, 1, "", ".", "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> storefront.product(ADMIN, 1, unpublishedSkuId));
        assertThrows(IllegalArgumentException.class, () -> storefront.searchProducts(ADMIN, 1, "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> storefront.searchProducts(ADMIN, 1, "", 0, 101));

        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("999.999"));
        assertEquals(new BigDecimal("999.999"), storefront.cart(ADMIN, 1).lines().getFirst().quantity());
        assertThrows(IllegalArgumentException.class,
                () -> storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("1000")));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("1.0001")));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.setCartQuantity(ADMIN, 1, skuId, BigDecimal.ZERO));
        assertEquals(new BigDecimal("999.999"), storefront.cart(ADMIN, 1).lines().getFirst().quantity());
        storefront.removeCartLine(ADMIN, 1, skuId);
        assertTrue(storefront.cart(ADMIN, 1).lines().isEmpty());

        storefront.addToWishlist(ADMIN, 1, skuId);
        storefront.addToWishlist(ADMIN, 1, skuId);
        assertEquals(1, storefront.wishlist(ADMIN, 1).size());
        storefront.removeFromWishlist(ADMIN, 1, skuId);
        assertTrue(storefront.wishlist(ADMIN, 1).isEmpty());
        Actor secondAdmin = platform.localActor("second-admin");
        assertTrue(storefront.cart(secondAdmin, 1).lines().isEmpty());
        assertTrue(storefront.wishlist(secondAdmin, 1).isEmpty());
        assertTrue(storefront.cart(VIEWER, 1).lines().isEmpty());
        assertTrue(storefront.searchCheckouts(VIEWER, 1, 0, 10).entries().isEmpty());
        assertThrows(SecurityException.class,
                () -> storefront.setCartQuantity(VIEWER, 1, skuId, BigDecimal.ONE));
        assertThrows(SecurityException.class, () -> storefront.addToWishlist(VIEWER, 1, skuId));
    }

    /** SF-003/SF-004/SF-005/SF-006: server quote, stale stock, retries and safe B2B basket rebuild. */
    @Test
    @Transactional
    void quoteCheckoutHistoryAndB2bRebuild() {
        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("4"));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                "SF-STALE", customerId, priceBookId, "SF-SAVE5", "EUR", "DE", asOf,
                StorefrontPaymentOutcome.APPROVED));
        assertTrue(storefront.searchCheckouts(ADMIN, 1, 0, 10).entries().isEmpty());

        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("2"));
        var quote = storefront.previewCart(ADMIN, 1, customerId, priceBookId, "SF-SAVE5",
                "EUR", "DE", asOf);
        assertEquals(new BigDecimal("45.00"), quote.targetMerchandiseNet());
        assertEquals(new BigDecimal("9.00"), quote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.40"), quote.targetShippingGross());
        assertEquals(new BigDecimal("56.40"), quote.targetTotal());
        assertThrows(IllegalArgumentException.class,
                () -> storefront.previewCart(ADMIN, 1, Long.MAX_VALUE, priceBookId, "", "EUR", "DE", asOf));
        pricing.setFxRate(ADMIN, 1, "EUR", "USD", asOf, new BigDecimal("1.10"));
        var usdQuote = storefront.previewCart(ADMIN, 1, customerId, priceBookId, "SF-SAVE5",
                "USD", "DE", asOf);
        assertEquals(new BigDecimal("49.50"), usdQuote.targetMerchandiseNet());
        assertEquals(new BigDecimal("9.90"), usdQuote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.64"), usdQuote.targetShippingGross());
        assertEquals(new BigDecimal("62.04"), usdQuote.targetTotal());
        assertThrows(SecurityException.class, () -> storefront.simulateCheckout(VIEWER, 1,
                "SF-VIEWER-DENIED", customerId, priceBookId, "", "EUR", "DE", asOf,
                StorefrontPaymentOutcome.APPROVED));

        var checkout = storefront.simulateCheckout(ADMIN, 1, "SF-CHECKOUT-1", customerId, priceBookId,
                "SF-SAVE5", "USD", "DE", asOf, StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, checkout.status());
        assertEquals(asOf, checkout.asOf());
        assertEquals(priceBookId, checkout.priceBookId());
        assertEquals("EUR", checkout.sourceCurrency());
        assertEquals("USD", checkout.currency());
        assertEquals(new BigDecimal("2.000"), checkout.lines().getFirst().quantity());
        assertEquals(new BigDecimal("5.00"), checkout.lines().getFirst().discount());
        assertEquals(new BigDecimal("62.04"), checkout.total());
        assertTrue(checkout.paymentMessage().contains("no payment was posted"));

        var retry = storefront.simulateCheckout(ADMIN, 1, "SF-CHECKOUT-1", customerId, priceBookId,
                "SF-SAVE5", "USD", "DE", asOf, StorefrontPaymentOutcome.APPROVED);
        assertEquals(checkout, retry);
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                "SF-CHECKOUT-1", customerId, priceBookId, "SF-SAVE5", "USD", "DE", asOf.plusDays(1),
                StorefrontPaymentOutcome.APPROVED));
        assertEquals(new BigDecimal("3.000000"), storefront.product(ADMIN, 1, skuId).available());

        storefront.setCartQuantity(ADMIN, 1, skuId, BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                "SF-CHECKOUT-1", customerId, priceBookId, "SF-SAVE5", "EUR", "DE", asOf,
                StorefrontPaymentOutcome.APPROVED));
        assertEquals(new BigDecimal("2.000"), storefront.searchCheckouts(ADMIN, 1, 0, 10)
                .entries().getFirst().lines().getFirst().quantity());
        storefront.rebuildCartFromCheckout(ADMIN, 1, checkout.id());
        assertEquals(new BigDecimal("2.000"), storefront.cart(ADMIN, 1).lines().getFirst().quantity());

        var declined = storefront.simulateCheckout(ADMIN, 1, "SF-CHECKOUT-DECLINED", customerId,
                priceBookId, "SF-SAVE5", "EUR", "DE", asOf, StorefrontPaymentOutcome.DECLINED);
        assertEquals(StorefrontCheckoutStatus.DECLINED, declined.status());
        assertTrue(declined.paymentMessage().contains("No Sales order"));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.rebuildCartFromCheckout(ADMIN, 1, declined.id()));
        assertTrue(storefront.searchCheckouts(ADMIN, 1, 0, 1).hasNext());
        assertEquals(1, storefront.searchCheckouts(ADMIN, 1, 1, 1).entries().size());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1",
                Integer.class));
    }

    /** SF-003: unchanged quote inputs use current promotion state in preview and checkout. */
    @Test
    @Transactional
    void unchangedQuoteInputsRefreshPricingBeforePreviewAndCheckout() {
        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("2"));
        var originalQuote = storefront.previewCart(ADMIN, 1, null, priceBookId, "", "EUR", "DE", asOf);
        assertEquals(new BigDecimal("50.00"), originalQuote.targetMerchandiseNet());
        assertEquals(new BigDecimal("10.00"), originalQuote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.40"), originalQuote.targetShippingGross());
        assertEquals(new BigDecimal("62.40"), originalQuote.targetTotal());

        long promotionId = pricing.createPromotion(ADMIN, 1, "SF-REFRESH-PROMO",
                "Storefront refresh promotion", skuId, DiscountKind.PERCENT, new BigDecimal("10"),
                10, false, asOf, asOf);
        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.ACTIVE);
        var refreshedQuote = storefront.previewCart(ADMIN, 1, null, priceBookId, "", "EUR", "DE", asOf);
        assertEquals(new BigDecimal("45.00"), refreshedQuote.targetMerchandiseNet());
        assertEquals(new BigDecimal("9.00"), refreshedQuote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.40"), refreshedQuote.targetShippingGross());
        assertEquals(new BigDecimal("56.40"), refreshedQuote.targetTotal());

        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.CLOSED);
        var checkout = storefront.simulateCheckout(ADMIN, 1, "SF-PRICE-REFRESH", null,
                priceBookId, "", "EUR", "DE", asOf, StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, checkout.status());
        assertEquals(priceBookId, checkout.priceBookId());
        assertEquals(new BigDecimal("50.00"), checkout.lines().getFirst().netAmount());
        assertEquals(new BigDecimal("10.00"), checkout.lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("60.00"), checkout.lines().getFirst().grossAmount());
        assertEquals(new BigDecimal("62.40"), checkout.total());
    }

    /** SF-003/SF-008: Refreshes current price and stock, rejecting stale checkout before recovery. */
    @Test
    @Transactional
    void authoritativeCartRefreshUsesCurrentPriceAndAvailability() {
        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("2"));
        var originalQuote = storefront.previewCart(ADMIN, 1, null, priceBookId, "", "EUR", "DE", asOf);
        assertEquals(new BigDecimal("50.00"), originalQuote.targetMerchandiseNet());
        assertEquals(new BigDecimal("10.00"), originalQuote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.40"), originalQuote.targetShippingGross());
        assertEquals(new BigDecimal("62.40"), originalQuote.targetTotal());

        long currentPriceBook = pricing.createPriceBook(ADMIN, 1, "SF-REFRESH-BOOK",
                "Storefront refreshed price book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, currentPriceBook, skuId, new BigDecimal("30.00"), "SF-VAT");
        pricing.changePriceBookStatus(ADMIN, 1, currentPriceBook, PricingStatus.ACTIVE);
        var repricedQuote = storefront.previewCart(ADMIN, 1, null, currentPriceBook, "", "EUR", "DE", asOf);
        assertEquals(new BigDecimal("60.00"), repricedQuote.targetMerchandiseNet());
        assertEquals(new BigDecimal("12.00"), repricedQuote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.40"), repricedQuote.targetShippingGross());
        assertEquals(new BigDecimal("74.40"), repricedQuote.targetTotal());

        inventory.issue(ADMIN, 1, "SF-REFRESH-ISSUE", binId, asOf, "External sale reduced stock",
                List.of(new StockItemRequest(skuId, new BigDecimal("2"), "SF-EA",
                        new BigDecimal("4.00"), null, null, List.of(), "Stale checkout scenario")));
        var cartAfterStockChange = storefront.cart(ADMIN, 1).lines().getFirst();
        assertEquals(new BigDecimal("2.000"), cartAfterStockChange.quantity());
        assertEquals(new BigDecimal("1.000000"), cartAfterStockChange.item().available());
        var quoteAfterStockChange = storefront.previewCart(ADMIN, 1, null, currentPriceBook, "", "EUR", "DE",
                asOf);
        assertEquals(new BigDecimal("60.00"), quoteAfterStockChange.targetMerchandiseNet());
        assertEquals(new BigDecimal("1.000000"), storefront.product(ADMIN, 1, skuId).available());

        int checkoutCount = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1",
                Integer.class);
        int auditCount = platform.audit(ADMIN).size();
        int movementCount = inventory.searchMovements(VIEWER, 1, "SF-REFRESH", 0, 100).entries().size();
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                "SF-REFRESH-CHECKOUT", null, currentPriceBook, "", "EUR", "DE", asOf,
                StorefrontPaymentOutcome.APPROVED));
        assertEquals(checkoutCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1", Integer.class));
        assertEquals(auditCount, platform.audit(ADMIN).size());

        storefront.setCartQuantity(ADMIN, 1, skuId, BigDecimal.ONE);
        var finalQuote = storefront.previewCart(ADMIN, 1, null, currentPriceBook, "", "EUR", "DE", asOf);
        assertEquals(new BigDecimal("30.00"), finalQuote.targetMerchandiseNet());
        assertEquals(new BigDecimal("6.00"), finalQuote.targetMerchandiseTax());
        assertEquals(new BigDecimal("2.40"), finalQuote.targetShippingGross());
        assertEquals(new BigDecimal("38.40"), finalQuote.targetTotal());
        var checkout = storefront.simulateCheckout(ADMIN, 1, "SF-REFRESH-CHECKOUT", null,
                currentPriceBook, "", "EUR", "DE", asOf, StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, checkout.status());
        assertEquals(currentPriceBook, checkout.priceBookId());
        assertEquals(new BigDecimal("30.00"), checkout.lines().getFirst().netAmount());
        assertEquals(new BigDecimal("6.00"), checkout.lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("36.00"), checkout.lines().getFirst().grossAmount());
        assertEquals(new BigDecimal("38.40"), checkout.total());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout "
                + "WHERE entity_id = 1 AND request_key = 'SF-REFRESH-CHECKOUT'", Integer.class));
        assertEquals(auditCount + 2, platform.audit(ADMIN).size());
        assertEquals(movementCount,
                inventory.searchMovements(VIEWER, 1, "SF-REFRESH", 0, 100).entries().size());
        assertEquals(new BigDecimal("1.000000"), storefront.product(ADMIN, 1, skuId).available());
    }

    /** SF-010: a failed caller transaction rolls cart data and its Platform audit back together. */
    @Test
    @Transactional
    void cartAndAuditRollBackTogether() {
        int auditCount = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        TransactionTemplate nested = new TransactionTemplate(transactionManager);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);

        assertThrows(IllegalStateException.class, () -> nested.executeWithoutResult(status -> {
            storefront.setCartQuantity(ADMIN, 1, skuId, BigDecimal.ONE);
            throw new IllegalStateException("Force transaction rollback.");
        }));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_cart_line "
                + "WHERE entity_id = 1 AND actor_id = 'admin' AND sku_id = ?", Integer.class, skuId));
        assertEquals(auditCount, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
    }

    private long createSku(String sku) {
        long skuId = catalog.createProduct(ADMIN, 1, sku, sku + " product", "SF-FAMILY",
                "SF-CATEGORY", "SF-EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("100"), "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }
}
