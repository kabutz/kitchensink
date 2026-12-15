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
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies that simultaneous exact checkout retries share one persisted result. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_concurrency;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration",
        "spring.aop.proxy-target-class=false"
})
class StorefrontConcurrencyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired private StorefrontService storefront;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private JdbcTemplate jdbc;

    private LocalDate asOf;
    private long skuId;
    private long priceBookId;

    @BeforeEach
    void setUp() {
        asOf = LocalDate.now(Clock.systemUTC()).minusDays(1);
        catalog.createFamily(ADMIN, 1, "SF-CONCURRENT", "Concurrent checkout family");
        catalog.createCategory(ADMIN, 1, "SF-CONCURRENT", "Concurrent checkout category", null);
        catalog.createUnit(ADMIN, 1, "EA", "Concurrent each", "COUNT", BigDecimal.ONE);
        skuId = catalog.createProduct(ADMIN, 1, "SF-CONCURRENT-1", "Concurrent checkout product",
                "SF-CONCURRENT", "SF-CONCURRENT", "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100"), "", java.util.Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, 1, "SF-CONCURRENT",
                "Concurrent checkout publication", CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, 1, publicationId, PublicationStatus.ACTIVE);

        pricing.createTaxCategory(ADMIN, 1, "SF-CONCURRENT", "Concurrent checkout tax");
        pricing.createTaxRule(ADMIN, 1, "SF-CONCURRENT", new BigDecimal("20"), false,
                asOf.minusDays(1), asOf.plusYears(1));
        priceBookId = pricing.createPriceBook(ADMIN, 1, "SF-CONCURRENT", "Concurrent checkout book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "SF-CONCURRENT");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "EUR",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, "SF-CONCURRENT");

        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SF-CONCURRENT", "Concurrent warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "SF-CONCURRENT", "Concurrent bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SF-CONCURRENT", binId, asOf,
                "Concurrent checkout stock",
                List.of(new StockItemRequest(skuId, new BigDecimal("3"), "EA",
                        new BigDecimal("4.00"), null, null, List.of(), "Concurrent test fixture")));
        inventory.postReceipt(ADMIN, 1, receiptId);
    }

    /** SF-005/SF-010: a cart lock serializes matching concurrent retries and their audit event. */
    @Test
    void simultaneousExactRetryCreatesOneCheckout() throws Exception {
        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("2"));
        String auditDescription = "Storefront checkout simulation APPROVED_PENDING_WORKFLOW for request "
                + "SF-CONCURRENT-RETRY";
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> simulateAfterBarrier(ready, start));
            var second = executor.submit(() -> simulateAfterBarrier(ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS), "Both retries should reach the start barrier.");
            start.countDown();
            var firstResult = first.get(10, TimeUnit.SECONDS);
            var secondResult = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
        }

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout "
                + "WHERE entity_id = 1 AND actor_id = 'admin' AND request_key = 'SF-CONCURRENT-RETRY'",
                Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_line "
                + "WHERE entity_id = 1", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit WHERE description = ?",
                Integer.class, auditDescription));
        assertEquals(new BigDecimal("3.000000"), storefront.product(ADMIN, 1, skuId).available());
    }

    private org.kitchensink.erp.storefront.api.StorefrontCheckout simulateAfterBarrier(
            CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent checkout start timed out.");
        }
        return storefront.simulateCheckout(ADMIN, 1, "SF-CONCURRENT-RETRY", null, priceBookId,
                "", "EUR", "DE", asOf, StorefrontPaymentOutcome.APPROVED);
    }
}
