// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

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
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontCheckout;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies that checkout history and rebuild operations remain scoped to the current entity and local persona. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_persona_checkout_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class StorefrontPersonaCheckoutHistoryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    @Autowired
    StorefrontService storefront;

    @Autowired
    CrmService crm;

    @Autowired
    CatalogService catalog;

    @Autowired
    PricingService pricing;

    @Autowired
    InventoryService inventory;

    @Autowired
    PlatformService platform;

    /** Checkout paging, idempotency, rebuild and non-posting behavior remain persona-scoped. */
    @Test
    void personaCheckoutSearchIsScopedPagedAndRebuildsOnlyItsOwner() {
        LocalDate asOf = LocalDate.now(Clock.systemUTC()).minusDays(1);
        platform.createLocalPersona(ADMIN, "second-admin", "Second Administrator", Actor.Role.ADMIN);
        Actor secondAdmin = platform.localActor("second-admin");
        long customerId = crm.createAccount(ADMIN, 1, "SF-PERSONA-CUSTOMER", "Persona checkout customer",
                AccountType.ORGANIZATION, null, "SF-PERSONA-CUSTOMER-ID", null);
        catalog.createFamily(ADMIN, 1, "SF-PERSONA-FAMILY", "Persona checkout family");
        catalog.createCategory(ADMIN, 1, "SF-PERSONA-CATEGORY", "Persona checkout category", null);
        catalog.createUnit(ADMIN, 1, "SF-PERS-EA", "Persona checkout each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, 1, "SF-PERSONA-SKU", "Persona checkout product",
                "SF-PERSONA-FAMILY", "SF-PERSONA-CATEGORY", "SF-PERS-EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"), null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, 1, "SF-PERSONA-B2C", "Persona checkout publication",
                CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, 1, publicationId, PublicationStatus.ACTIVE);
        pricing.createTaxCategory(ADMIN, 1, "SF-PERSONA-VAT", "Persona checkout VAT");
        pricing.createTaxRule(ADMIN, 1, "SF-PERSONA-VAT", new BigDecimal("20.0000"), false,
                asOf.minusDays(1), asOf.plusYears(1));
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SF-PERSONA-BOOK", "Persona checkout book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "SF-PERSONA-VAT");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "EUR",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, "SF-PERSONA-VAT");
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SF-PERSONA-WH", "Persona checkout warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Persona checkout main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SF-PERSONA-RCV", binId, asOf,
                "Non-posting checkout stock", List.of(new StockItemRequest(skuId, new BigDecimal("10.000000"),
                        "SF-PERS-EA", new BigDecimal("4.00"), null, null, List.of(), "Persona checkout fixture")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        BigDecimal availableBefore = storefront.product(ADMIN, 1, skuId).available();
        int movementsBefore = inventory.searchMovements(VIEWER, 1, "SF-PERSONA", 0, 100).entries().size();

        StorefrontCheckout adminFirst = checkout(ADMIN, skuId, customerId, priceBookId, asOf,
                "SF-PERSONA-SHARED", "1", StorefrontPaymentOutcome.APPROVED);
        int checkoutCountAfterFirst = storefront.searchCheckouts(ADMIN, 1, 0, 10).entries().size();
        int auditCountAfterFirst = platform.audit(ADMIN).size();
        assertEquals(adminFirst, storefront.simulateCheckout(ADMIN, 1, "SF-PERSONA-SHARED", customerId,
                priceBookId, "", "EUR", "DE", asOf, StorefrontPaymentOutcome.APPROVED));
        assertEquals(checkoutCountAfterFirst, storefront.searchCheckouts(ADMIN, 1, 0, 10).entries().size());
        assertEquals(auditCountAfterFirst, platform.audit(ADMIN).size());

        StorefrontCheckout adminSecond = checkout(ADMIN, skuId, customerId, priceBookId, asOf,
                "SF-PERSONA-ADMIN-2", "2", StorefrontPaymentOutcome.DECLINED);
        StorefrontCheckout adminThird = checkout(ADMIN, skuId, customerId, priceBookId, asOf,
                "SF-PERSONA-ADMIN-3", "3", StorefrontPaymentOutcome.APPROVED);
        StorefrontCheckout secondFirst = checkout(secondAdmin, skuId, customerId, priceBookId, asOf,
                "SF-PERSONA-SHARED", "2", StorefrontPaymentOutcome.APPROVED);
        StorefrontCheckout secondSecond = checkout(secondAdmin, skuId, customerId, priceBookId, asOf,
                "SF-PERSONA-SECOND-2", "1", StorefrontPaymentOutcome.DECLINED);
        assertNotEquals(adminFirst.id(), secondFirst.id());
        assertEquals(adminFirst.requestKey(), secondFirst.requestKey());
        assertEquals(new BigDecimal("1.000"), adminFirst.lines().getFirst().quantity());
        assertEquals(new BigDecimal("2.000"), secondFirst.lines().getFirst().quantity());
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, adminFirst.status());
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, adminThird.status());
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, secondFirst.status());
        assertEquals(StorefrontCheckoutStatus.DECLINED, adminSecond.status());
        assertEquals(StorefrontCheckoutStatus.DECLINED, secondSecond.status());
        assertTrue(adminFirst.paymentMessage().contains("no payment was posted"));
        assertTrue(adminThird.paymentMessage().contains("no payment was posted"));
        assertTrue(secondFirst.paymentMessage().contains("no payment was posted"));

        var adminPage0 = storefront.searchCheckouts(ADMIN, 1, 0, 2);
        assertEquals(List.of(adminThird.id(), adminSecond.id()),
                adminPage0.entries().stream().map(StorefrontCheckout::id).toList());
        assertTrue(adminPage0.hasNext());
        var adminPage1 = storefront.searchCheckouts(ADMIN, 1, 1, 2);
        assertEquals(List.of(adminFirst.id()), adminPage1.entries().stream().map(StorefrontCheckout::id).toList());
        assertFalse(adminPage1.hasNext());
        var adminPage2 = storefront.searchCheckouts(ADMIN, 1, 2, 2);
        assertTrue(adminPage2.entries().isEmpty());
        assertFalse(adminPage2.hasNext());

        var secondPage0 = storefront.searchCheckouts(secondAdmin, 1, 0, 1);
        assertEquals(List.of(secondSecond.id()), secondPage0.entries().stream().map(StorefrontCheckout::id).toList());
        assertTrue(secondPage0.hasNext());
        var secondPage1 = storefront.searchCheckouts(secondAdmin, 1, 1, 1);
        assertEquals(List.of(secondFirst.id()), secondPage1.entries().stream().map(StorefrontCheckout::id).toList());
        assertFalse(secondPage1.hasNext());
        assertTrue(storefront.searchCheckouts(VIEWER, 1, 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> storefront.searchCheckouts(ADMIN, 1, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> storefront.searchCheckouts(ADMIN, 1, 0, 101));

        platform.createLegalEntity(ADMIN, "SF-PERSONA-OTHER", "Other checkout entity", "EUR");
        long otherEntityId = platform.searchLegalEntities(ADMIN, "SF-PERSONA-OTHER", 0, 10)
                .entries().getFirst().id();
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertTrue(storefront.searchCheckouts(ADMIN, otherEntityId, 0, 10).entries().isEmpty());
        assertThrows(SecurityException.class, () -> storefront.searchCheckouts(VIEWER, otherEntityId, 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.searchCheckouts(ADMIN, Long.MAX_VALUE, 0, 1));

        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("3"));
        storefront.setCartQuantity(secondAdmin, 1, skuId, BigDecimal.ONE);
        int auditBeforeRejectedRebuilds = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> storefront.rebuildCartFromCheckout(ADMIN, 1, secondFirst.id()));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.rebuildCartFromCheckout(secondAdmin, 1, adminFirst.id()));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.rebuildCartFromCheckout(ADMIN, 1, adminSecond.id()));
        assertThrows(SecurityException.class,
                () -> storefront.rebuildCartFromCheckout(VIEWER, 1, adminFirst.id()));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.rebuildCartFromCheckout(ADMIN, otherEntityId, adminFirst.id()));
        assertEquals(new BigDecimal("3.000"), storefront.cart(ADMIN, 1).lines().getFirst().quantity());
        assertEquals(BigDecimal.ONE.setScale(3), storefront.cart(secondAdmin, 1).lines().getFirst().quantity());
        assertEquals(auditBeforeRejectedRebuilds, platform.audit(ADMIN).size());

        storefront.rebuildCartFromCheckout(ADMIN, 1, adminFirst.id());
        storefront.rebuildCartFromCheckout(secondAdmin, 1, secondFirst.id());
        assertEquals(new BigDecimal("1.000"), storefront.cart(ADMIN, 1).lines().getFirst().quantity());
        assertEquals(new BigDecimal("2.000"), storefront.cart(secondAdmin, 1).lines().getFirst().quantity());
        assertEquals(availableBefore, storefront.product(ADMIN, 1, skuId).available());
        assertEquals(movementsBefore, inventory.searchMovements(VIEWER, 1, "SF-PERSONA", 0, 100).entries().size());
        assertEquals(3, storefront.searchCheckouts(ADMIN, 1, 0, 10).entries().size());
        assertEquals(2, storefront.searchCheckouts(secondAdmin, 1, 0, 10).entries().size());
    }

    /** Creates a checkout from the current persona's cart. */
    private StorefrontCheckout checkout(Actor actor, long skuId, long customerId, long priceBookId,
                                        LocalDate asOf, String requestKey, String quantity,
                                        StorefrontPaymentOutcome outcome) {
        storefront.setCartQuantity(actor, 1, skuId, new BigDecimal(quantity));
        return storefront.simulateCheckout(actor, 1, requestKey, customerId, priceBookId,
                "", "EUR", "DE", asOf, outcome);
    }
}
