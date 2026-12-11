// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Checks concurrent exact order retries serialize to one Sales document. */
@SpringBootTest(classes = SalesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_concurrency;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration"
})
class SalesConcurrencyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired private SalesService sales;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;

    /** Serializes two concurrent identical reference/payload commands to one persisted order. */
    @Test
    void concurrentExactRetriesCreateOneOrder() throws Exception {
        long accountId = crm.createAccount(ADMIN, 1, "SA-CONCURRENT-CUSTOMER", "Sales Concurrency Customer",
                AccountType.ORGANIZATION, null, "SA-CONCURRENT-CUSTOMER-ID", null);
        catalog.createFamily(ADMIN, 1, "SA-CONCURRENT-FAMILY", "Sales Concurrency Family");
        catalog.createCategory(ADMIN, 1, "SA-CONCURRENT-CATEGORY", "Sales Concurrency Category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "SA-CONCURRENT-SKU", "Sales Concurrency Product",
                "SA-CONCURRENT-FAMILY", "SA-CONCURRENT-CATEGORY", "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SA-CONCURRENT-BOOK",
                "Sales Concurrency Book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        List<SalesOrderLineRequest> lines = List.of(
                new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfterRelease(ready, start,
                    accountId, priceBookId, lines));
            var second = executor.submit(() -> createAfterRelease(ready, start,
                    accountId, priceBookId, lines));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            long firstId = first.get(10, TimeUnit.SECONDS);
            long secondId = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstId, secondId);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order "
                    + "WHERE entity_id = 1 AND reference = 'SA-CONCURRENT-ORDER'", Integer.class));
            assertEquals(new BigDecimal("59.50"), sales.order(ADMIN, 1, firstId).grossAmount());
        }
    }

    private long createAfterRelease(CountDownLatch ready, CountDownLatch start,
                                    long accountId, long priceBookId, List<SalesOrderLineRequest> lines)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Sales retry was not released.");
        }
        return sales.createOrder(ADMIN, 1, "SA-CONCURRENT-ORDER", accountId, priceBookId,
                LocalDate.of(2030, 6, 15), "DE", lines);
    }
}
