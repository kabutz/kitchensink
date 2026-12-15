// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks volume-price behavior immediately below and at successive quantity thresholds. */
@SpringBootTest(classes = PricingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:pricing_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration",
        "spring.aop.proxy-target-class=false"
})
class PricingQaVolumeTierBoundaryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2025, 6, 15);

    @Autowired PricingService pricing;
    @Autowired CatalogService catalog;
    @Autowired JdbcTemplate jdbc;

    @Test
    @Transactional
    void volumePriceChangesAtEachInclusiveMinimumQuantity() {
        long sku = activeSku();
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2B, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");
        long book = pricing.createPriceBook(ADMIN, 1, "QA-TIER-BOOK", "QA tier boundary book",
                PricingChannel.B2B, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, book, sku, new BigDecimal("100"), "STANDARD");
        pricing.setVolumeTier(ADMIN, 1, book, sku, new BigDecimal("5"), new BigDecimal("80"));
        pricing.setVolumeTier(ADMIN, 1, book, sku, new BigDecimal("10"), new BigDecimal("60"));
        pricing.changePriceBookStatus(ADMIN, 1, book, PricingStatus.ACTIVE);

        assertEquals(new BigDecimal("100.0000"), unitPrice(book, sku, "4.999999"));
        assertEquals(new BigDecimal("80.0000"), unitPrice(book, sku, "5"));
        assertEquals(new BigDecimal("80.0000"), unitPrice(book, sku, "9.999999"));
        assertEquals(new BigDecimal("60.0000"), unitPrice(book, sku, "10"));
    }

    private BigDecimal unitPrice(long book, long sku, String quantity) {
        var quote = pricing.simulate(VIEWER, 1, new PricingQuoteRequest(book, null,
                List.of(new PricingQuoteLineRequest(sku, new BigDecimal(quantity))), "", "EUR", "DE", DATE));
        return quote.lines().getFirst().baseUnitPrice();
    }

    private long activeSku() {
        catalog.createFamily(ADMIN, 1, "QA-TIER-FAMILY", "QA tier family");
        catalog.createCategory(ADMIN, 1, "QA-TIER-CATEGORY", "QA tier category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long sku = catalog.createProduct(ADMIN, 1, "QA-TIER-SKU", "QA tier boundary SKU",
                "QA-TIER-FAMILY", "QA-TIER-CATEGORY", "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100"), "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, sku, CatalogLifecycle.ACTIVE);
        return sku;
    }
}
