// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks that a Storefront checkout cannot reference another entity's customer. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_qa_customer_entity_isolation;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration",
        "spring.aop.proxy-target-class=false"
})
class StorefrontQaCrossEntityCustomerIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2028, 10, 15);

    @Autowired private StorefrontService storefront;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private PlatformService platform;

    /** A foreign CRM reference is rejected without checkout, audit, cart or stock effects. */
    @Test
    void checkoutRejectsForeignCustomerWithoutPersistingOrChangingCartAndStock() {
        long localEntityId = newEntity();
        long foreignEntityId = newEntity();
        long skuId = createPublishedSku(localEntityId);
        long priceBookId = createPriceBook(localEntityId, skuId);
        long customerId = crm.createAccount(ADMIN, foreignEntityId, reference("QA-SF-CUSTOMER"),
                "QA foreign Storefront customer", AccountType.ORGANIZATION, null,
                reference("QA-SF-CRM"), null);
        storefront.setCartQuantity(ADMIN, localEntityId, skuId, new BigDecimal("2.000"));
        int auditCountBefore = platform.audit(ADMIN).size();
        assertTrue(storefront.searchCheckouts(ADMIN, localEntityId, 0, 10).entries().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, localEntityId,
                "QA-SF-CROSS-ENTITY", customerId, priceBookId, "", "EUR", "DE", DATE,
                StorefrontPaymentOutcome.APPROVED));

        assertTrue(storefront.searchCheckouts(ADMIN, localEntityId, 0, 10).entries().isEmpty());
        assertEquals(new BigDecimal("2.000"), storefront.cart(ADMIN, localEntityId).lines().getFirst().quantity());
        assertEquals(new BigDecimal("3.000000"), storefront.product(ADMIN, localEntityId, skuId).available());
        assertEquals(auditCountBefore, platform.audit(ADMIN).size());
    }

    private long createPublishedSku(long entityId) {
        String suffix = reference("QA-SF");
        String family = suffix + "-FAMILY";
        String category = suffix + "-CATEGORY";
        String unit = "EA";
        catalog.createFamily(ADMIN, entityId, family, "QA Storefront family");
        catalog.createCategory(ADMIN, entityId, category, "QA Storefront category", null);
        catalog.createUnit(ADMIN, entityId, unit, "QA each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, suffix + "-SKU", "QA published product",
                family, category, unit, TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100"), "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, entityId, suffix + "-B2C",
                "QA B2C publication", CatalogChannel.B2C);
        catalog.includeSku(ADMIN, entityId, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, entityId, publicationId, PublicationStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, suffix + "-WH", "QA warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, suffix + "-BIN", "QA bin");
        long receiptId = inventory.createReceipt(ADMIN, entityId, suffix + "-R", binId, DATE,
                "QA Storefront stock", List.of(new StockItemRequest(skuId, new BigDecimal("3"), unit,
                        new BigDecimal("4.00"), null, null, List.of(), "QA available stock")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        return skuId;
    }

    private long createPriceBook(long entityId, long skuId) {
        String suffix = reference("QASFP");
        String tax = suffix + "-VAT";
        pricing.createTaxCategory(ADMIN, entityId, tax, "QA 20 percent VAT");
        pricing.createTaxRule(ADMIN, entityId, tax, new BigDecimal("20"), false,
                DATE.minusYears(1), DATE.plusYears(1));
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, suffix, "QA B2C price book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, priceBookId, skuId, new BigDecimal("25.00"), tax);
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "EUR",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, tax);
        return priceBookId;
    }

    private long newEntity() {
        String code = reference("QASF");
        platform.createLegalEntity(ADMIN, code, "QA Storefront isolation entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}