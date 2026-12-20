// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies Sales pages render through the HTTP and Thymeleaf stack. */
@SpringBootTest(classes = SalesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_mvc;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SalesControllerTest {
    @LocalServerPort private int port;
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private PricingService pricing;
    @Autowired private SalesService sales;
    @Autowired private JdbcTemplate jdbc;

    /** Renders the operator pages and rejects invalid sorting, paging and missing details. */
    @Test
    void rendersSalesQueuesAndValidatesRequests() throws Exception {
        HttpURLConnection response = connection("/sales");
        assertEquals(200, response.getResponseCode());
        String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains("Sales orders"));
        assertTrue(page.contains("Sales order pipeline"));
        assertTrue(page.contains("New order"));
        HttpURLConnection newOrder = connection("/sales/new");
        assertEquals(200, newOrder.getResponseCode());
        String entryPage = new String(newOrder.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(entryPage.contains("Direct order draft"));
        assertTrue(entryPage.contains("Accepted quotation conversion"));
        assertEquals(200, connection("/sales/holds").getResponseCode());
        assertEquals(200, connection("/sales/backlog").getResponseCode());
        assertEquals(200, connection("/sales/returns").getResponseCode());
        assertEquals(200, connection("/sales/commissions").getResponseCode());
        assertEquals(200, connection("/sales/billing").getResponseCode());
        assertEquals(400, connection("/sales?page=-1").getResponseCode());
        assertEquals(400, connection("/sales?size=20").getResponseCode());
        assertEquals(400, connection("/sales?sort=created_at%20DESC").getResponseCode());
        assertEquals(404, connection("/sales/orders/999999").getResponseCode());
        assertEquals(404, connection("/sales/returns/999999").getResponseCode());
    }

    /** Verifies a real order renders workflow, totals, customer context and audit history. */
    @Test
    void rendersAnExistingOrderWithItsWorkflowSummaryAndTimeline() throws Exception {
        String suffix = Long.toUnsignedString(System.nanoTime(), 36).toUpperCase(Locale.ROOT);
        long accountId = crm.createAccount(ADMIN, 1, "UI-CUST-" + suffix, "UI Customer " + suffix,
                AccountType.ORGANIZATION, null, "UI-ID-" + suffix, null);
        String family = "UI-FAM-" + suffix;
        String category = "UI-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "UI family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "UI category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "UI-SKU-" + suffix, "UI pump " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "UI-BOOK-" + suffix,
                "UI price book " + suffix, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        String reference = "UI-ORDER-" + suffix;
        long orderId = sales.createOrder(ADMIN, 1, reference, accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));

        HttpURLConnection response = connection("/sales/orders/" + orderId);
        assertEquals(200, response.getResponseCode());
        String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains(reference));
        assertTrue(page.contains("UI Customer " + suffix));
        assertTrue(page.contains("Sales order workflow"));
        assertTrue(page.contains("Quoted"));
        assertTrue(page.contains("Confirmed"));
        assertTrue(page.contains("Fulfilment"));
        assertTrue(page.contains("Invoiced"));
        assertTrue(page.contains("Paid"));
        assertTrue(page.contains("Order totals"));
        assertTrue(page.contains("Sales order history"));

        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "UI-WH-" + suffix,
                "UI test warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "UI-RCV-" + suffix, binId, DATE,
                "Sales UI test stock", List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("20.00"), null, null, List.of(), "Sales UI test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "UI-RES-" + suffix,
                BigDecimal.ONE, DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, reservationId, "UI-FUL-" + suffix);
        String returnReference = "UI-RET-" + suffix;
        long returnId = sales.requestReturn(ADMIN, 1, orderId, returnReference, returnReference,
                "Sales UI return test", List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));

        HttpURLConnection returnResponse = connection("/sales/returns/" + returnId);
        assertEquals(200, returnResponse.getResponseCode());
        String returnPage = new String(returnResponse.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(returnPage.contains(returnReference));
        assertTrue(returnPage.contains(reference));
        assertTrue(returnPage.contains("UI Customer " + suffix));
        assertTrue(returnPage.contains("Return decision"));
        assertTrue(returnPage.contains("Lifecycle history"));
    }

    private HttpURLConnection connection(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
