// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks immutable failed-payment retries and recovery across committed service calls. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_checkout_replay",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class StorefrontCheckoutReplayTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate AS_OF = LocalDate.of(2020, 10, 15);

    @Autowired private StorefrontService storefront;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** SF-005/006: Declines replay immutably; a new request key permits a later approved simulation. */
    @Test
    void declinedCheckoutReplayIsStableAndRecoveryUsesNewRequestKey() {
        catalog.createFamily(ADMIN, 1, "SF-REPLAY-FAMILY", "Checkout replay family");
        catalog.createCategory(ADMIN, 1, "SF-REPLAY-CATEGORY", "Checkout replay category", null);
        catalog.createUnit(ADMIN, 1, "SF-REPLAY-EA", "Checkout replay each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, 1, "SF-REPLAY-SKU", "Checkout replay product",
                "SF-REPLAY-FAMILY", "SF-REPLAY-CATEGORY", "SF-REPLAY-EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100"), "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, 1, "SF-REPLAY-B2C", "Checkout replay publication",
                CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, 1, publicationId, PublicationStatus.ACTIVE);

        pricing.createTaxCategory(ADMIN, 1, "SF-REPLAY-VAT", "Checkout replay VAT");
        pricing.createTaxRule(ADMIN, 1, "SF-REPLAY-VAT", new BigDecimal("20"), false,
                AS_OF.minusDays(1), AS_OF.plusYears(1));
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SF-REPLAY-BOOK", "Checkout replay book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "SF-REPLAY-VAT");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "EUR",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, "SF-REPLAY-VAT");

        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SF-REPLAY-WH", "Checkout replay warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "SF-REPLAY-BIN", "Checkout replay bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SF-REPLAY-RECEIPT", binId, AS_OF,
                "Checkout replay stock", List.of(new StockItemRequest(skuId, new BigDecimal("3"),
                        "SF-REPLAY-EA", new BigDecimal("4.00"), null, null, List.of(), "Replay test fixture")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("2"));

        platform.createLegalEntity(ADMIN, "SF-REPLAY-OTHER", "Other checkout entity", "EUR");
        long otherEntityId = platform.searchLegalEntities(ADMIN, "SF-REPLAY-OTHER", 0, 10)
                .entries().getFirst().id();
        assertTrue(storefront.searchCheckouts(ADMIN, otherEntityId, 0, 10).entries().isEmpty());
        assertTrue(storefront.searchCheckouts(VIEWER, 1, 0, 10).entries().isEmpty());
        assertEquals(new BigDecimal("3.000000"), storefront.product(ADMIN, 1, skuId).available());
        assertEquals(1, inventory.searchMovements(VIEWER, 1, "SF-REPLAY", 0, 10).entries().size());

        int checkoutCountBefore = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1",
                Integer.class);
        int auditCountBefore = platform.audit(ADMIN).size();
        assertThrows(SecurityException.class, () -> storefront.simulateCheckout(VIEWER, 1,
                "SF-REPLAY-VIEWER", null, priceBookId, "", "EUR", "DE", AS_OF,
                StorefrontPaymentOutcome.DECLINED));
        assertEquals(checkoutCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1", Integer.class));
        assertEquals(auditCountBefore, platform.audit(ADMIN).size());

        String declinedKey = "SF-REPLAY-DECLINED";
        var declined = storefront.simulateCheckout(ADMIN, 1, declinedKey, null, priceBookId, "", "EUR", "DE",
                AS_OF, StorefrontPaymentOutcome.DECLINED);
        assertEquals(StorefrontCheckoutStatus.DECLINED, declined.status());
        assertEquals(new BigDecimal("62.40"), declined.total());
        assertTrue(declined.paymentMessage().contains("No Sales order"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout "
                + "WHERE entity_id = 1 AND actor_id = 'admin' AND request_key = ?", Integer.class, declinedKey));
        assertEquals(auditCountBefore + 1, platform.audit(ADMIN).size());

        var declinedRetry = storefront.simulateCheckout(ADMIN, 1, declinedKey, null, priceBookId, "", "EUR", "DE",
                AS_OF, StorefrontPaymentOutcome.DECLINED);
        assertEquals(declined, declinedRetry);
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1, declinedKey,
                null, priceBookId, "", "EUR", "DE", AS_OF, StorefrontPaymentOutcome.APPROVED));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout "
                + "WHERE entity_id = 1 AND actor_id = 'admin' AND request_key = ?", Integer.class, declinedKey));
        assertEquals(auditCountBefore + 1, platform.audit(ADMIN).size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout "
                + "WHERE entity_id = ? AND request_key = ?", Integer.class, otherEntityId, declinedKey));
        assertThrows(IllegalArgumentException.class, () -> storefront.rebuildCartFromCheckout(ADMIN, 1, declined.id()));

        String recoveryKey = "SF-REPLAY-RECOVERY";
        var recovered = storefront.simulateCheckout(ADMIN, 1, recoveryKey, null, priceBookId, "", "EUR", "DE",
                AS_OF, StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, recovered.status());
        assertEquals(new BigDecimal("62.40"), recovered.total());
        assertTrue(recovered.paymentMessage().contains("no payment was posted"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1",
                Integer.class));
        assertEquals(auditCountBefore + 2, platform.audit(ADMIN).size());
        assertEquals(new BigDecimal("3.000000"), storefront.product(ADMIN, 1, skuId).available());
        assertEquals(1, inventory.searchMovements(VIEWER, 1, "SF-REPLAY", 0, 10).entries().size());

        var recoveredRetry = storefront.simulateCheckout(ADMIN, 1, recoveryKey, null, priceBookId, "", "EUR", "DE",
                AS_OF, StorefrontPaymentOutcome.APPROVED);
        assertEquals(recovered, recoveredRetry);
        var history = storefront.searchCheckouts(ADMIN, 1, 0, 10).entries();
        assertEquals(2, history.size());
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, history.getFirst().status());
        assertEquals(StorefrontCheckoutStatus.DECLINED, history.get(1).status());
        assertEquals(auditCountBefore + 2, platform.audit(ADMIN).size());
    }
}
