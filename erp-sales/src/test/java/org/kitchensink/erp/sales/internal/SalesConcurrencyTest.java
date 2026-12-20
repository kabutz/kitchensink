// SPDX-License-Identifier: AGPL-3.0-or-later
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
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderRequest;
import org.kitchensink.erp.sales.api.SalesOrderAddressSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Checks concurrent order, reservation, return, fulfillment and billing behavior against real H2 transactions. */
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
    @Autowired private InventoryService inventory;
    @Autowired private PlatformService platform;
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

    /** Competing reservation keys cannot reserve more than the order's final unit of stock. */
    @Test
    void concurrentReservationsCannotExceedOrderOrAvailableStock() throws Exception {
        long accountId = crm.createAccount(ADMIN, 1, "SA-RESERVE-CUSTOMER", "Reservation Race Customer",
                AccountType.ORGANIZATION, null, "SA-RESERVE-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, 1, "SA-RESERVE-FAMILY", "Reservation Race Family");
        catalog.createCategory(ADMIN, 1, "SA-RESERVE-CATEGORY", "Reservation Race Category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "SA-RESERVE-SKU", "Reservation Race SKU",
                "SA-RESERVE-FAMILY", "SA-RESERVE-CATEGORY", "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SA-RESERVE-BOOK", "Reservation Race Book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SA-RESERVE-WH", "Reservation Race Warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SA-RESERVE-RCV", binId,
                LocalDate.of(2030, 6, 15), "One available unit",
                List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA", new BigDecimal("10.00"),
                        null, null, List.of(), "Race-test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long orderId = sales.createOrder(ADMIN, 1, "SA-RESERVE-ORDER", accountId, priceBookId,
                LocalDate.of(2030, 6, 15), "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> reserveAfterRelease(ready, start, orderId, "SA-RESERVE-KEY-A"));
            var second = executor.submit(() -> reserveAfterRelease(ready, start, orderId, "SA-RESERVE-KEY-B"));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int successful = (first.get(10, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(10, TimeUnit.SECONDS) ? 1 : 0);

            assertEquals(1, successful);
            assertEquals(1, sales.reservations(ADMIN, 1, orderId).size());
            assertEquals(new BigDecimal("1.000000"),
                    sales.order(ADMIN, 1, orderId).lines().getFirst().reservedQuantity());
        }
    }

    /** Competing return keys respect the shipped allowance; concurrent exact retries persist one authorization. */
    @Test
    void concurrentReturnRequestsRespectShippedLimitAndExactRetry() throws Exception {
        long accountId = crm.createAccount(ADMIN, 1, "SA-RETURN-RACE-CUSTOMER", "Return Race Customer",
                AccountType.ORGANIZATION, null, "SA-RETURN-RACE-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, 1, "SA-RETURN-RACE-FAMILY", "Return Race Family");
        catalog.createCategory(ADMIN, 1, "SA-RETURN-RACE-CATEGORY", "Return Race Category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "SA-RETURN-RACE-SKU", "Return Race Product",
                "SA-RETURN-RACE-FAMILY", "SA-RETURN-RACE-CATEGORY", "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SA-RETURN-RACE-BOOK", "Return Race Book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        LocalDate date = LocalDate.of(2030, 6, 15);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SA-RETURN-RACE-WH", "Return Race Warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SA-RET-RACE-RCV", binId, date,
                "One shipped unit", List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("10.00"), null, null, List.of(), "Return-race stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long orderId = sales.createOrder(ADMIN, 1, "SA-RETURN-RACE-ORDER", accountId, priceBookId,
                date, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-RETURN-RACE-RESERVATION",
                BigDecimal.ONE, date, null, null);
        sales.fulfillReservation(ADMIN, 1, reservationId, "SA-RETURN-RACE-FULFILLMENT");

        int authorizationCountBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_return_authorization "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int orderHistoryBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int auditBefore = platform.audit(ADMIN).size();
        String firstReference = "SA-RET-RACE-A";
        String firstKey = "SA-RET-RACE-KEY-A";
        String secondReference = "SA-RET-RACE-B";
        String secondKey = "SA-RET-RACE-KEY-B";
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ReturnAttempt firstAttempt;
        ReturnAttempt secondAttempt;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> requestReturnAfterRelease(ready, start, orderId,
                    firstReference, firstKey));
            var second = executor.submit(() -> requestReturnAfterRelease(ready, start, orderId,
                    secondReference, secondKey));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            firstAttempt = first.get(10, TimeUnit.SECONDS);
            secondAttempt = second.get(10, TimeUnit.SECONDS);
        }

        assertTrue((firstAttempt.returnId() > 0) ^ (secondAttempt.returnId() > 0));
        ReturnAttempt accepted = firstAttempt.returnId() > 0 ? firstAttempt : secondAttempt;
        ReturnAttempt rejected = firstAttempt.returnId() > 0 ? secondAttempt : firstAttempt;
        String acceptedReference = firstAttempt.returnId() > 0 ? firstReference : secondReference;
        String acceptedKey = firstAttempt.returnId() > 0 ? firstKey : secondKey;
        assertEquals("Return quantity exceeds delivered quantity less prior authorizations.",
                rejected.failureMessage());
        assertEquals(authorizationCountBefore + 1, jdbc.queryForObject("SELECT COUNT(*) "
                + "FROM sales_return_authorization WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(orderHistoryBefore + 1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        var authorization = sales.returnAuthorization(ADMIN, 1, accepted.returnId());
        assertEquals(acceptedReference, authorization.reference());
        assertEquals(acceptedKey, authorization.sourceKey());
        assertEquals(SalesReturnStatus.REQUESTED, authorization.status());
        assertEquals(new BigDecimal("1.000000"), authorization.lines().getFirst().authorizedQuantity());
        assertEquals(List.of(SalesReturnStatus.REQUESTED.name()), sales.returnHistory(ADMIN, 1,
                accepted.returnId()).stream().map(event -> event.toStatus()).toList());

        int orderHistoryAfterRace = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int returnHistoryAfterRace = sales.returnHistory(ADMIN, 1, accepted.returnId()).size();
        int auditAfterRace = platform.audit(ADMIN).size();
        CountDownLatch retryReady = new CountDownLatch(2);
        CountDownLatch retryStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstRetry = executor.submit(() -> requestReturnAfterRelease(retryReady, retryStart, orderId,
                    acceptedReference, acceptedKey));
            var secondRetry = executor.submit(() -> requestReturnAfterRelease(retryReady, retryStart, orderId,
                    acceptedReference, acceptedKey));
            assertTrue(retryReady.await(5, TimeUnit.SECONDS));
            retryStart.countDown();
            assertEquals(accepted.returnId(), firstRetry.get(10, TimeUnit.SECONDS).returnId());
            assertEquals(accepted.returnId(), secondRetry.get(10, TimeUnit.SECONDS).returnId());
        }
        assertEquals(authorizationCountBefore + 1, jdbc.queryForObject("SELECT COUNT(*) "
                + "FROM sales_return_authorization WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(orderHistoryAfterRace, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(returnHistoryAfterRace, sales.returnHistory(ADMIN, 1, accepted.returnId()).size());
        assertEquals(auditAfterRace, platform.audit(ADMIN).size());
        assertEquals(1, sales.searchReturns(ADMIN, 1, "SA-RETURN-RACE-ORDER", null, 0, 10).total());
    }

    /** Same immutable checkout source creates one Sales order and reservation under concurrent calls. */
    @Test
    void concurrentCheckoutRetriesCreateOneReservedOrder() throws Exception {
        long accountId = crm.createAccount(ADMIN, 1, "SA-CHECKOUT-RACE-CUSTOMER",
                "Checkout Race Customer", AccountType.ORGANIZATION, null, "SA-CHECKOUT-RACE-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, 1, "SA-CHECKOUT-RACE-FAMILY", "Checkout Race Family");
        catalog.createCategory(ADMIN, 1, "SA-CHECKOUT-RACE-CATEGORY", "Checkout Race Category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "SA-CHECKOUT-RACE-SKU", "Checkout Race Product",
                "SA-CHECKOUT-RACE-FAMILY", "SA-CHECKOUT-RACE-CATEGORY", "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SA-CHECKOUT-RACE-BOOK",
                "Checkout Race Book", PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("500.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SA-CHECKOUT-RACE-WH",
                "Checkout Race Warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Checkout Race bin");
        LocalDate pricedOn = LocalDate.of(2030, 6, 15);
        long receiptId = inventory.createReceipt(ADMIN, 1, "SA-CKR-RECEIPT", binId, pricedOn,
                "Checkout source stock", List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("20.00"), null, null, List.of(), "Checkout source stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long billToId = crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                "1 Checkout Race billing", "", "Berlin", "", "10115", "DE");
        long shipToId = crm.createAddress(ADMIN, 1, accountId, AddressType.SHIPPING,
                "2 Checkout Race shipping", "", "Berlin", "", "10117", "DE");
        var billTo = checkoutAddress(accountId, billToId);
        var shipTo = checkoutAddress(accountId, shipToId);
        var account = crm.account(ADMIN, 1, accountId);
        var taxRule = pricing.taxRule(ADMIN, 1, "STANDARD", pricedOn);
        var line = new SalesCheckoutOrderLineRequest(1, skuId, "SA-CHECKOUT-RACE-SKU",
                "Captured checkout race item", "EA", BigDecimal.ONE,
                new BigDecimal("100.00"), new BigDecimal("90.00"), new BigDecimal("100.00"),
                new BigDecimal("5.00"), new BigDecimal("5.00"), new BigDecimal("10.00"),
                new BigDecimal("90.00"), new BigDecimal("17.10"), new BigDecimal("107.10"),
                new BigDecimal("90.00"), new BigDecimal("81.00"), new BigDecimal("90.00"),
                new BigDecimal("9.00"), new BigDecimal("81.00"), new BigDecimal("15.39"),
                new BigDecimal("96.39"), "STANDARD", taxRule.id(), taxRule.ratePercent(), false,
                "SA-CHECKOUT-RACE-PROMO", "SA-CHECKOUT-RACE-COUPON");
        var shipping = new SalesShippingSnapshot("STANDARD_DELIVERY", "DELIVERY", "Standard delivery estimate",
                new BigDecimal("2.00"), new BigDecimal("0.38"), new BigDecimal("2.38"),
                new BigDecimal("1.80"), new BigDecimal("0.34"), new BigDecimal("2.14"),
                "STANDARD", taxRule.id(), taxRule.ratePercent(), false);
        long sourceCheckoutId = 990_001L;
        var request = new SalesCheckoutOrderRequest(sourceCheckoutId, "admin", 1, accountId,
                account.reference(), account.name(), priceBookId, pricedOn, "USD", "EUR", "EUR",
                new BigDecimal("0.90000000"), pricedOn.minusDays(1), billTo, shipTo, shipping, List.of(line),
                new BigDecimal("90.00"), new BigDecimal("17.10"), new BigDecimal("107.10"),
                new BigDecimal("109.48"), new BigDecimal("81.00"), new BigDecimal("15.39"),
                new BigDecimal("96.39"), new BigDecimal("98.53"));
        String reference = "SA-CHECKOUT-RACE-ORDER";
        int auditBefore = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        long orderId;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createCheckoutAfterRelease(ready, start, reference, request));
            var second = executor.submit(() -> createCheckoutAfterRelease(ready, start, reference, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            orderId = first.get(10, TimeUnit.SECONDS);
            assertEquals(orderId, second.get(10, TimeUnit.SECONDS));
        }

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE entity_id = 1 "
                + "AND reference = ?", Integer.class, reference));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND source_checkout_id = ?", Integer.class, sourceCheckoutId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_checkout_source_line "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_reservation "
                + "WHERE entity_id = 1 AND request_key = ?", Integer.class,
                "CHECKOUT-" + sourceCheckoutId + "-1"));
        var order = sales.order(ADMIN, 1, orderId);
        assertEquals(SalesOrderStatus.READY_TO_FULFILL, order.status());
        assertEquals(new BigDecimal("81.000000"), order.lines().getFirst().unitPrice());
        assertEquals(new BigDecimal("96.39"), order.lines().getFirst().grossAmount());
        var salesReservation = sales.reservations(ADMIN, 1, orderId).getFirst();
        assertEquals("ACTIVE", salesReservation.status());
        assertEquals("ACTIVE", inventory.reservation(ADMIN, 1,
                salesReservation.inventoryReservationId()).status());
        int auditAfterConcurrentCreation = platform.audit(ADMIN).size();
        assertTrue(auditAfterConcurrentCreation > auditBefore);
        assertEquals(orderId, sales.createOrderFromCheckout(ADMIN, 1, reference, request));
        assertEquals(auditAfterConcurrentCreation, platform.audit(ADMIN).size());
        assertEquals(1, sales.reservations(ADMIN, 1, orderId).size());
    }

    /** Same-key fulfillment and invoice retries create one set of effects under concurrent calls. */
    @Test
    void concurrentFulfillmentAndInvoiceRetriesPreserveQuantityLimits() throws Exception {
        long accountId = crm.createAccount(ADMIN, 1, "SA-BILL-RACE-CUSTOMER", "Billing Race Customer",
                AccountType.ORGANIZATION, null, "SA-BILL-RACE-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, 1, "SA-BILL-RACE-FAMILY", "Billing Race Family");
        catalog.createCategory(ADMIN, 1, "SA-BILL-RACE-CATEGORY", "Billing Race Category", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "SA-BILL-RACE-SKU", "Billing Race Product",
                "SA-BILL-RACE-FAMILY", "SA-BILL-RACE-CATEGORY", "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "SA-BILL-RACE-BOOK", "Billing Race Book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SA-BILL-RACE-WH", "Billing Race Warehouse", null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        LocalDate date = LocalDate.of(2030, 6, 15);
        long receiptId = inventory.createReceipt(ADMIN, 1, "SA-BILL-RACE-RECEIPT", binId, date,
                "One shipped unit", List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("10.00"), null, null, List.of(), "Race-test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long orderId = sales.createOrder(ADMIN, 1, "SA-BILL-RACE-ORDER", accountId, priceBookId,
                date, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-BILL-RACE-RESERVATION",
                BigDecimal.ONE, date, null, null);
        LocalDate shippedOn = date.plusDays(2);
        int fulfillmentHistoryBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int fulfillmentAuditBefore = platform.audit(ADMIN).size();
        CountDownLatch fulfillmentReady = new CountDownLatch(2);
        CountDownLatch fulfill = new CountDownLatch(1);
        long movementId;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> fulfillAfterRelease(fulfillmentReady, fulfill, reservationId,
                    "SA-BILL-RACE-FULFILLMENT", shippedOn));
            var second = executor.submit(() -> fulfillAfterRelease(fulfillmentReady, fulfill, reservationId,
                    "SA-BILL-RACE-FULFILLMENT", shippedOn));
            boolean bothReady = fulfillmentReady.await(5, TimeUnit.SECONDS);
            fulfill.countDown();
            assertTrue(bothReady);
            movementId = first.get(10, TimeUnit.SECONDS);
            assertEquals(movementId, second.get(10, TimeUnit.SECONDS));
        }
        assertEquals(shippedOn, inventory.movement(ADMIN, 1, movementId).movementDate());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement "
                + "WHERE entity_id = 1 AND source_type = 'RESERVATION' AND source_reference = ?",
                Integer.class, Long.toString(reservationId)));
        assertEquals(movementId, sales.reservations(ADMIN, 1, orderId).getFirst().inventoryMovementId());
        assertEquals(fulfillmentHistoryBefore + 1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(fulfillmentAuditBefore + 2, platform.audit(ADMIN).size());
        assertEquals(new BigDecimal("0.000000"),
                sales.order(ADMIN, 1, orderId).lines().getFirst().reservedQuantity());
        assertEquals(new BigDecimal("1.000000"),
                sales.order(ADMIN, 1, orderId).lines().getFirst().shippedQuantity());
        int auditBefore = platform.audit(ADMIN).size();
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        String exactRetryKey;

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> allocateAfterRelease(ready, start, orderId, "SA-BILL-RACE-KEY-A"));
            var second = executor.submit(() -> allocateAfterRelease(ready, start, orderId, "SA-BILL-RACE-KEY-B"));
            boolean bothReady = ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            assertTrue(bothReady);
            boolean firstAllocated = first.get(10, TimeUnit.SECONDS);
            boolean secondAllocated = second.get(10, TimeUnit.SECONDS);

            assertTrue(firstAllocated ^ secondAllocated);
            exactRetryKey = firstAllocated ? "SA-BILL-RACE-KEY-A" : "SA-BILL-RACE-KEY-B";
            assertEquals(new BigDecimal("0.750000"),
                    sales.order(ADMIN, 1, orderId).lines().getFirst().invoicedQuantity());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                    + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
            assertEquals(historyBefore + 1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                    + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
            assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
            var billing = sales.billingCandidates(ADMIN, 1, "SA-BILL-RACE-ORDER", 0, 10);
            assertEquals(1, billing.total());
            assertEquals(new BigDecimal("0.250000"), billing.entries().getFirst().billableQuantity());
        }
        int historyAfterAllocation = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int auditAfterAllocation = platform.audit(ADMIN).size();
        CountDownLatch retryReady = new CountDownLatch(2);
        CountDownLatch retryStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> allocateExactAfterRelease(retryReady, retryStart,
                    orderId, exactRetryKey));
            var second = executor.submit(() -> allocateExactAfterRelease(retryReady, retryStart,
                    orderId, exactRetryKey));
            boolean bothReady = retryReady.await(5, TimeUnit.SECONDS);
            retryStart.countDown();
            assertTrue(bothReady);
            assertTrue(first.get(10, TimeUnit.SECONDS));
            assertTrue(second.get(10, TimeUnit.SECONDS));
        }
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, exactRetryKey));
        assertEquals(historyAfterAllocation, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditAfterAllocation, platform.audit(ADMIN).size());
        assertEquals(new BigDecimal("0.750000"),
                sales.order(ADMIN, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(new BigDecimal("0.250000"),
                sales.billingCandidates(ADMIN, 1, "SA-BILL-RACE-ORDER", 0, 10)
                        .entries().getFirst().billableQuantity());
    }

    /**
     * Runs one fulfillment retry after both workers reach the start gate.
     * @param ready latch counting workers waiting to run
     * @param start latch releasing the workers
     * @param reservationId reservation to fulfill
     * @param fulfillmentKey idempotency key shared by both calls
     * @param shippedOn explicit physical shipment date shared by both calls
     * @return the Inventory movement identifier
     * @throws InterruptedException if waiting for the start gate is interrupted
     */
    private long fulfillAfterRelease(CountDownLatch ready, CountDownLatch start,
                                     long reservationId, String fulfillmentKey, LocalDate shippedOn)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Sales fulfillment retry was not released.");
        }
        return sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, shippedOn);
    }

    /**
     * Runs one exact billing retry after both workers reach the start gate.
     * @param ready latch counting workers waiting to run
     * @param start latch releasing the workers
     * @param orderId order whose shipped quantity is allocated
     * @param sourceKey idempotency key shared by both calls
     * @return true after the retry completes
     * @throws InterruptedException if waiting for the start gate is interrupted
     */
    private boolean allocateExactAfterRelease(CountDownLatch ready, CountDownLatch start,
                                              long orderId, String sourceKey) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Sales invoice retry was not released.");
        }
        sales.recordInvoicedQuantity(ADMIN, 1, sourceKey, orderId, 1, new BigDecimal("0.750000"));
        return true;
    }

    /** Attempts one allocation after both concurrent workers reach the start gate. */
    private boolean allocateAfterRelease(CountDownLatch ready, CountDownLatch start,
                                         long orderId, String sourceKey) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Sales billing allocation was not released.");
        }
        try {
            sales.recordInvoicedQuantity(ADMIN, 1, sourceKey, orderId, 1, new BigDecimal("0.750000"));
            return true;
        } catch (IllegalArgumentException expected) {
            return false;
        }
    }

    private boolean reserveAfterRelease(CountDownLatch ready, CountDownLatch start,
                                        long orderId, String requestKey) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Sales reservation was not released.");
        }
        try {
            sales.reserveLine(ADMIN, 1, orderId, 1, requestKey, BigDecimal.ONE,
                    LocalDate.of(2030, 6, 15), null, null);
            return true;
        } catch (IllegalArgumentException expected) {
            return false;
        }
    }

    /** Runs one return request after both workers reach the start gate. */
    private ReturnAttempt requestReturnAfterRelease(CountDownLatch ready, CountDownLatch start,
                                                    long orderId, String reference, String sourceKey)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Sales return request was not released.");
        }
        try {
            long returnId = sales.requestReturn(ADMIN, 1, orderId, reference, sourceKey,
                    "Concurrent return request.", List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
            return new ReturnAttempt(returnId, null);
        } catch (IllegalArgumentException expected) {
            return new ReturnAttempt(0, expected.getMessage());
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

    private SalesOrderAddressSnapshot checkoutAddress(long accountId, long addressId) {
        var address = crm.addresses(ADMIN, 1, accountId).stream()
                .filter(candidate -> candidate.id() == addressId).findFirst().orElseThrow();
        return new SalesOrderAddressSnapshot(address.id(), address.revision(), address.line1(), address.line2(),
                address.city(), address.region(), address.postalCode(), address.countryCode());
    }

    /** Runs one checkout-source order command after both workers reach the start gate. */
    private long createCheckoutAfterRelease(CountDownLatch ready, CountDownLatch start, String reference,
                                            SalesCheckoutOrderRequest request) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent checkout order retry was not released.");
        }
        return sales.createOrderFromCheckout(ADMIN, 1, reference, request);
    }

    private record ReturnAttempt(long returnId, String failureMessage) {
    }
}
