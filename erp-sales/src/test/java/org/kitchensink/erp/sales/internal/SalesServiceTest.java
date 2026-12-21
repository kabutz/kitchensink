// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.sales.api.SalesOrderDayCount;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderRequest;
import org.kitchensink.erp.sales.api.SalesOrderAddressSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesOrderSummary;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesQuoteConversionSummary;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Exercises Sales order, credit, conversion, stock, return and billing rules against H2/Flyway. */
@SpringBootTest(classes = SalesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_service;DB_CLOSE_DELAY=-1",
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
@Transactional
@Rollback
class SalesServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private SalesService sales;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private QuotationService quotations;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private String suffix;
    private long accountId;
    private long skuId;
    private long priceBookId;

    /** Creates an entity-one customer, active SKU and taxable active price book. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        accountId = crm.createAccount(ADMIN, 1, "SA-CUST-" + suffix, "Sales Customer " + suffix,
                AccountType.ORGANIZATION, null, "SA-CUSTOMER-" + suffix, null);
        String family = "SA-FAM-" + suffix;
        String category = "SA-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Sales family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Sales category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "SA-SKU-" + suffix, "Sales pump " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        priceBookId = pricing.createPriceBook(ADMIN, 1, "SA-BOOK-" + suffix, "Sales book " + suffix,
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
    }

    @Test
    void orderSearchUsesAllowlistedSortsAndRejectsUnknownSortParameters() {
        String firstReference = "SA-SORT-A-" + suffix;
        String middleReference = "SA-SORT-M-" + suffix;
        String lastReference = "SA-SORT-Z-" + suffix;
        sales.createOrder(ADMIN, 1, firstReference, accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.createOrder(ADMIN, 1, middleReference, accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        sales.createOrder(ADMIN, 1, lastReference, accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null)));

        var alphabetical = sales.searchOrders(VIEWER, 1, "SA-SORT-", null,
                "reference", "asc", 0, 10);
        assertEquals(List.of(firstReference, middleReference, lastReference),
                alphabetical.entries().stream().map(order -> order.reference()).toList());

        var largestTotal = sales.searchOrders(VIEWER, 1, "SA-SORT-", null,
                "total", "desc", 0, 10);
        assertEquals(List.of(lastReference, middleReference, firstReference),
                largestTotal.entries().stream().map(order -> order.reference()).toList());
        assertThrows(IllegalArgumentException.class, () -> sales.searchOrders(VIEWER, 1, "", null,
                "created_at DESC; SELECT 1", "asc", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> sales.searchOrders(VIEWER, 1, "", null,
                "date", "sideways", 0, 10));
    }

    /** Verifies open-status selection, per-currency totals, and entity-scoped read-only access. */
    @Test
    void orderSummaryIncludesOnlyOwnerDecidedOpenStatusesAndKeepsCurrencyAndEntityScope() {
        Map<String, SalesOrderSummary> expectedSummaries = summaryByCurrency(sales.openOrderSummary(VIEWER, 1));
        long baselineDailyCount = sales.orderCountByDay(VIEWER, 1, DATE, DATE).getFirst().orderCount();
        long bin = stockBin();
        receive(bin, "5");

        String secondSkuCode = "SA-METRIC-SKU-" + suffix;
        long secondSkuId = catalog.createProduct(ADMIN, 1, secondSkuCode, "Sales metric item " + suffix,
                "SA-FAM-" + suffix, "SA-CAT-" + suffix, "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, secondSkuId, CatalogLifecycle.ACTIVE);
        long euroPriceBook = pricing.createPriceBook(ADMIN, 1, "SA-METRIC-EUR-" + suffix,
                "Sales metric EUR book " + suffix, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, euroPriceBook, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, euroPriceBook, secondSkuId, new BigDecimal("50.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, euroPriceBook, PricingStatus.ACTIVE);

        long heldOrder = sales.createOrder(ADMIN, 1, "SA-METRIC-HOLD-" + suffix, accountId, euroPriceBook,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, heldOrder);
        assertEquals(SalesOrderStatus.ON_HOLD, sales.order(VIEWER, 1, heldOrder).status());

        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long openOrder = sales.createOrder(ADMIN, 1, "SA-METRIC-OPEN-" + suffix, accountId, euroPriceBook,
                DATE, "DE", List.of(
                        new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null),
                        new SalesOrderLineRequest(secondSkuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, openOrder);
        assertEquals(SalesOrderStatus.OPEN, sales.order(VIEWER, 1, openOrder).status());
        long partiallyReservedOrder = submittedOrder("SA-METRIC-PARTIAL-RESERVED-" + suffix,
                2, DATE, euroPriceBook);
        reserveOrderLine(partiallyReservedOrder, 1, "SA-METRIC-RESERVE-PARTIAL-" + suffix);
        assertEquals(SalesOrderStatus.PARTIALLY_RESERVED,
                sales.order(VIEWER, 1, partiallyReservedOrder).status());

        long readyOrder = submittedOrder("SA-METRIC-READY-" + suffix, 1, DATE, euroPriceBook);
        reserveOrderLine(readyOrder, 1, "SA-METRIC-RESERVE-READY-" + suffix);
        assertEquals(SalesOrderStatus.READY_TO_FULFILL, sales.order(VIEWER, 1, readyOrder).status());

        long usdPriceBook = pricing.createPriceBook(ADMIN, 1, "SA-METRIC-USD-" + suffix,
                "Sales metric USD book " + suffix, PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, usdPriceBook, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, usdPriceBook, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "USD",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");
        long partiallyFulfilledOrder = submittedOrder("SA-METRIC-PARTIAL-FULFILLED-" + suffix,
                2, DATE, usdPriceBook);
        long partialFulfillment = reserveOrderLine(partiallyFulfilledOrder, 1,
                "SA-METRIC-RESERVE-PARTIAL-FULFILLED-" + suffix);
        fulfillSalesReservation(partialFulfillment, "SA-METRIC-FULFILL-PARTIAL-" + suffix);
        assertEquals(SalesOrderStatus.PARTIALLY_FULFILLED,
                sales.order(VIEWER, 1, partiallyFulfilledOrder).status());

        long partiallyCancelledOrder = submittedOrder("SA-METRIC-PARTIAL-CANCELLED-" + suffix,
                2, DATE, euroPriceBook);
        long partialCancellation = reserveOrderLine(partiallyCancelledOrder, 1,
                "SA-METRIC-RESERVE-PARTIAL-CANCELLED-" + suffix);
        fulfillSalesReservation(partialCancellation, "SA-METRIC-FULFILL-PARTIAL-CANCELLED-" + suffix);
        sales.cancelRemaining(ADMIN, 1, partiallyCancelledOrder, "The remaining unit was cancelled.");
        assertEquals(SalesOrderStatus.PARTIALLY_CANCELLED,
                sales.order(VIEWER, 1, partiallyCancelledOrder).status());

        long fulfilledOrder = submittedOrder("SA-METRIC-FULFILLED-" + suffix, 1, DATE, usdPriceBook);
        long fulfillment = reserveOrderLine(fulfilledOrder, 1, "SA-METRIC-RESERVE-FULFILLED-" + suffix);
        fulfillSalesReservation(fulfillment, "SA-METRIC-FULFILL-COMPLETE-" + suffix);
        assertEquals(SalesOrderStatus.FULFILLED, sales.order(VIEWER, 1, fulfilledOrder).status());

        long cancelledOrder = submittedOrder("SA-METRIC-CANCELLED-" + suffix, 1, DATE, euroPriceBook);
        sales.cancelRemaining(ADMIN, 1, cancelledOrder, "The order was cancelled.");
        assertEquals(SalesOrderStatus.CANCELLED, sales.order(VIEWER, 1, cancelledOrder).status());
        long draftOrder = sales.createOrder(ADMIN, 1, "SA-METRIC-DRAFT-" + suffix, accountId, euroPriceBook,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        assertEquals(SalesOrderStatus.DRAFT, sales.order(VIEWER, 1, draftOrder).status());

        addSummary(expectedSummaries, "EUR", 4, new BigDecimal("650.00"));
        addSummary(expectedSummaries, "USD", 1, new BigDecimal("200.00"));
        int auditCountBeforeReads = platform.audit(ADMIN).size();
        assertEquals(expectedSummaries, summaryByCurrency(sales.openOrderSummary(VIEWER, 1)));
        assertEquals(baselineDailyCount + 7,
                sales.orderCountByDay(VIEWER, 1, DATE, DATE).getFirst().orderCount());
        assertEquals(auditCountBeforeReads, platform.audit(ADMIN).size());

        String otherEntityCode = "SA-METRIC-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Sales metric isolation " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertTrue(sales.openOrderSummary(ADMIN, otherEntityId).isEmpty());
        assertEquals(List.of(new SalesOrderDayCount(DATE, 0)),
                sales.orderCountByDay(ADMIN, otherEntityId, DATE, DATE));
        assertThrows(SecurityException.class, () -> sales.openOrderSummary(VIEWER, otherEntityId));
        assertThrows(SecurityException.class,
                () -> sales.orderCountByDay(VIEWER, otherEntityId, DATE, DATE));
    }

    /** Verifies inclusive daily boundaries, zero-filled days, and bounded date-range validation. */
    @Test
    void orderCountByDayIncludesBoundariesZeroDaysAndRejectsInvalidRanges() {
        LocalDate from = DATE.plusDays(100);
        LocalDate to = from.plusDays(2);
        long heldOrder = sales.createOrder(ADMIN, 1, "SA-DAY-HOLD-" + suffix, accountId, priceBookId,
                from, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, heldOrder);
        sales.createOrder(ADMIN, 1, "SA-DAY-DRAFT-" + suffix, accountId, priceBookId,
                from, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        submittedOrder("SA-DAY-START-" + suffix, 1, from, priceBookId);
        submittedOrder("SA-DAY-END-" + suffix, 1, to, priceBookId);
        long cancelledOrder = submittedOrder("SA-DAY-CANCELLED-" + suffix, 1, to, priceBookId);
        sales.cancelRemaining(ADMIN, 1, cancelledOrder, "The order was cancelled.");
        submittedOrder("SA-DAY-BEFORE-" + suffix, 1, from.minusDays(1), priceBookId);
        submittedOrder("SA-DAY-AFTER-" + suffix, 1, to.plusDays(1), priceBookId);

        assertEquals(List.of(
                new SalesOrderDayCount(from, 2),
                new SalesOrderDayCount(from.plusDays(1), 0),
                new SalesOrderDayCount(to, 1)),
                sales.orderCountByDay(VIEWER, 1, from, to));
        assertEquals(366, sales.orderCountByDay(VIEWER, 1, from, from.plusDays(365)).size());
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderCountByDay(VIEWER, 1, from, from.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderCountByDay(VIEWER, 1, from, from.plusDays(366)));
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderCountByDay(VIEWER, 1, null, to));
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderCountByDay(VIEWER, 1, from, null));
    }

    /** Checks pricing snapshots, idempotent reference, credit hold release, role scope and search bounds. */
    @Test
    void directOrderPricingCreditHoldAndSearch() {
        var request = new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null);
        long id = sales.createOrder(ADMIN, 1, "SA-DIRECT-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(request));
        assertEquals(id, sales.createOrder(ADMIN, 1, "SA-DIRECT-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2.000000"), null, null))));
        assertThrows(IllegalArgumentException.class, () -> sales.createOrder(ADMIN, 1,
                "SA-DIRECT-" + suffix, accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null))));
        var draft = sales.order(VIEWER, 1, id);
        assertEquals(SalesOrderStatus.DRAFT, draft.status());
        assertEquals(new BigDecimal("200.00"), draft.netAmount());
        assertEquals(new BigDecimal("38.00"), draft.taxAmount());
        assertEquals(new BigDecimal("238.00"), draft.grossAmount());
        assertEquals(new BigDecimal("10.00"), draft.commissionEstimate());
        assertEquals("PRICING", draft.lines().getFirst().priceSource());
        sales.submitOrder(ADMIN, 1, id);
        assertEquals(SalesOrderStatus.ON_HOLD, sales.order(ADMIN, 1, id).status());
        assertEquals(id, sales.holdQueue(VIEWER, 1, "SA-DIRECT", 0, 10).entries().getFirst().id());
        assertEquals(1, sales.holdQueue(VIEWER, 1, "SA-DIRECT", 0, 1).total());
        assertThrows(IllegalArgumentException.class, () -> sales.reserveLine(ADMIN, 1, id, 1, "HOLD-RSV",
                BigDecimal.ONE, DATE, null, null));
        var heldHistory = sales.history(VIEWER, 1, id);
        int auditBeforeRejectedRelease = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> sales.releaseCreditHold(ADMIN, 1, id, "CRM approval is still pending."));
        assertEquals(SalesOrderStatus.ON_HOLD, sales.order(ADMIN, 1, id).status());
        assertEquals(heldHistory, sales.history(VIEWER, 1, id));
        assertEquals(auditBeforeRejectedRelease, platform.audit(ADMIN).size());
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        sales.releaseCreditHold(ADMIN, 1, id, "CRM approved the customer.");
        assertEquals(SalesOrderStatus.OPEN, sales.order(ADMIN, 1, id).status());
        assertTrue(sales.searchOrders(VIEWER, 1, "sa-direct", null, 0, 10).total() > 0);
        assertEquals(0, sales.searchOrders(VIEWER, 1, "%", null, 0, 10).total());
        assertEquals(1, sales.backlog(VIEWER, 1, "SA-DIRECT", 0, 10).total());
        assertEquals(new BigDecimal("200.00"), sales.commissions(VIEWER, 1, "SA-DIRECT", 0, 10)
                .entries().getFirst().netAmount());
        assertThrows(IllegalArgumentException.class, () -> sales.searchOrders(ADMIN, 1, "", null, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> sales.order(VIEWER, 99999, id));
        assertThrows(SecurityException.class, () -> sales.createOrder(VIEWER, 1, "SA-DENIED",
                accountId, priceBookId, DATE, "DE", List.of(request)));
        assertEquals(new BigDecimal("5.000"), sales.commissionRate(VIEWER, 1));
        sales.configureCommissionRate(ADMIN, 1, new BigDecimal("3.125"));
        assertEquals(new BigDecimal("3.125"), sales.commissionRate(ADMIN, 1));
        assertThrows(IllegalArgumentException.class,
                () -> sales.configureCommissionRate(ADMIN, 1, new BigDecimal("30.001")));
        assertThrows(SecurityException.class, () -> sales.configureCommissionRate(VIEWER, 1, BigDecimal.ONE));
        assertNotEquals(0, sales.history(VIEWER, 1, id).size());
    }

    /** Checks multiple direct lines retain individual Pricing snapshots and exact aggregate totals. */
    @Test
    void directOrderSnapshotsMultipleLines() {
        String secondSku = "SA-SKU-2-" + suffix;
        long secondSkuId = catalog.createProduct(ADMIN, 1, secondSku, "Sales valve " + suffix,
                "SA-FAM-" + suffix, "SA-CAT-" + suffix, "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, secondSkuId, CatalogLifecycle.ACTIVE);
        long multiLineBook = pricing.createPriceBook(ADMIN, 1, "SA-MULTI-BOOK-" + suffix,
                "Sales multi-line book " + suffix, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, multiLineBook, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, multiLineBook, secondSkuId, new BigDecimal("50.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, multiLineBook, PricingStatus.ACTIVE);
        List<SalesOrderLineRequest> lines = List.of(
                new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null),
                new SalesOrderLineRequest(secondSkuId, BigDecimal.ONE, null, null));
        long orderId = sales.createOrder(ADMIN, 1, "SA-MULTI-" + suffix, accountId, multiLineBook,
                DATE, "DE", lines);
        assertEquals(orderId, sales.createOrder(ADMIN, 1, "SA-MULTI-" + suffix, accountId, multiLineBook,
                DATE, "DE", lines));
        var order = sales.order(VIEWER, 1, orderId);
        assertEquals(2, order.lines().size());
        assertEquals("SA-SKU-" + suffix, order.lines().get(0).skuCode());
        assertEquals(secondSku, order.lines().get(1).skuCode());
        assertEquals(new BigDecimal("250.00"), order.netAmount());
        assertEquals(new BigDecimal("47.50"), order.taxAmount());
        assertEquals(new BigDecimal("297.50"), order.grossAmount());
        assertEquals(new BigDecimal("12.50"), order.commissionEstimate());
        assertThrows(IllegalArgumentException.class, () -> sales.createOrder(ADMIN, 1,
                "SA-MULTI-" + suffix, accountId, multiLineBook, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null))));
    }

    /** Checks accepted-quote conversion, exact price snapshot, retry and cumulative eligible limits. */
    @Test
    void quoteConversionIsBoundedAndIdempotent() {
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long quoteId = quotations.createQuote(ADMIN, 1, "SA-QUOTE-" + suffix, accountId, DATE,
                priceBookId, "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Standard", skuId, new BigDecimal("3"),
                        "EA", false, 1, new BigDecimal("30"))));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());
        var requested = List.of(new SalesQuoteLineRequest(1, BigDecimal.ONE));
        long first = sales.createOrderFromQuote(ADMIN, 1, "SA-QUOTE-ORDER-" + suffix,
                quoteId, DATE, requested);
        assertEquals(first, sales.createOrderFromQuote(ADMIN, 1, "SA-QUOTE-ORDER-" + suffix,
                quoteId, DATE, requested));
        var firstOrder = sales.order(ADMIN, 1, first);
        assertEquals(quoteId, firstOrder.quotationId());
        assertEquals(new BigDecimal("119.00"), firstOrder.grossAmount());
        assertEquals("QUOTE", firstOrder.lines().getFirst().priceSource());
        int amendmentsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, first);
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, first);
        int auditBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> sales.amendLine(ADMIN, 1, first, 1,
                new BigDecimal("3.000001"), null, "Cannot exceed accepted quote quantity."));
        assertThrows(IllegalArgumentException.class, () -> sales.amendLine(ADMIN, 1, first, 1,
                BigDecimal.ONE, new BigDecimal("100.01"), "Cannot change quote price."));
        assertEquals(amendmentsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, first));
        assertEquals(historyBefore, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, first));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, first)
                .lines().getFirst().orderedQuantity());
        sales.createOrderFromQuote(ADMIN, 1, "SA-QUOTE-ORDER-2-" + suffix,
                quoteId, DATE, List.of(new SalesQuoteLineRequest(1, new BigDecimal("2"))));
        assertThrows(IllegalArgumentException.class, () -> sales.createOrderFromQuote(ADMIN, 1,
                "SA-QUOTE-ORDER-3-" + suffix, quoteId, DATE, requested));
        assertEquals(2, quotations.conversions(ADMIN, 1, quoteId).size());
        assertThrows(IllegalArgumentException.class, () -> sales.createOrderFromQuote(ADMIN, 1,
                "SA-QUOTE-ORDER-" + suffix, quoteId, DATE,
                List.of(new SalesQuoteLineRequest(1, new BigDecimal("2")))));
        assertEquals(2, sales.searchOrders(VIEWER, 1, "SA-QUOTE-ORDER", null, 0, 10).total());
        assertTrue(sales.searchOrders(VIEWER, 1, "SA-QUOTE-ORDER", null, 0, 1).hasNext());
    }

    /** Verifies Sales conversion summaries and pages use creation instants, revision links and the exact cutoff. */
    @Test
    void quoteConversionSummaryAndOrderPagesUseCreationWindowAndCutoff() {
        Instant acceptedAt = Instant.parse("2030-06-15T00:00:00Z");
        Instant asOf = acceptedAt.plus(Duration.ofDays(20));
        Instant boundaryAcceptedAt = acceptedAt.minus(Duration.ofDays(14));
        long partialQuoteId = acceptedQuote("SA-COHORT-PARTIAL-" + suffix);
        long boundaryQuoteId = acceptedQuote("SA-COHORT-BOUNDARY-" + suffix);
        long afterCutoffQuoteId = acceptedQuote("SA-COHORT-AFTER-CUTOFF-" + suffix);
        long eligibilityOnlyQuoteId = acceptedQuote("SA-COHORT-ELIGIBILITY-" + suffix);
        long cutoffQuoteId = acceptedQuote("SA-COHORT-CUTOFF-" + suffix);
        long differentRevisionQuoteId = acceptedQuote("SA-COHORT-REVISION-" + suffix);
        for (long quoteId : List.of(partialQuoteId, afterCutoffQuoteId, eligibilityOnlyQuoteId,
                cutoffQuoteId, differentRevisionQuoteId)) {
            setAcceptedAt(quoteId, acceptedAt);
        }
        setAcceptedAt(boundaryQuoteId, boundaryAcceptedAt);

        long cancelledOrderId = quotedOrder(partialQuoteId, "SA-COHORT-START-" + suffix);
        setOrderCreatedAt(cancelledOrderId, acceptedAt);
        sales.submitOrder(ADMIN, 1, cancelledOrderId);
        sales.cancelRemaining(ADMIN, 1, cancelledOrderId, "Cancelled after quote conversion.");
        long secondPartialOrderId = quotedOrder(partialQuoteId, "SA-COHORT-SECOND-" + suffix);
        setOrderCreatedAt(secondPartialOrderId, acceptedAt.plusSeconds(60));

        long boundaryOrderId = quotedOrder(boundaryQuoteId, "SA-COHORT-END-" + suffix);
        setOrderCreatedAt(boundaryOrderId, boundaryAcceptedAt.plus(Duration.ofDays(30)));
        long afterCutoffOrderId = quotedOrder(afterCutoffQuoteId, "SA-COHORT-LATE-" + suffix);
        setOrderCreatedAt(afterCutoffOrderId, asOf.plusSeconds(1));
        quotations.recordConversion(ADMIN, 1, eligibilityOnlyQuoteId, "SA-COHORT-ELIG-" + suffix,
                List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE)));
        long cutoffOrderId = quotedOrder(cutoffQuoteId, "SA-COHORT-CUTOFF-ORDER-" + suffix);
        setOrderCreatedAt(cutoffOrderId, asOf);
        long differentRevisionOrderId = quotedOrder(differentRevisionQuoteId, "SA-COHORT-REVISION-ORDER-" + suffix);
        setOrderCreatedAt(differentRevisionOrderId, asOf.minusSeconds(1));

        AcceptedQuotation partialQuote = acceptedQuotation(partialQuoteId);
        AcceptedQuotation boundaryQuote = acceptedQuotation(boundaryQuoteId);
        AcceptedQuotation afterCutoffQuote = acceptedQuotation(afterCutoffQuoteId);
        AcceptedQuotation eligibilityOnlyQuote = acceptedQuotation(eligibilityOnlyQuoteId);
        AcceptedQuotation cutoffQuote = acceptedQuotation(cutoffQuoteId);
        AcceptedQuotation differentRevisionQuote = acceptedQuotation(differentRevisionQuoteId);
        AcceptedQuotation wrongRevision = new AcceptedQuotation(differentRevisionQuote.quoteId(),
                differentRevisionQuote.reference(), differentRevisionQuote.revisionNumber() + 1,
                differentRevisionQuote.acceptedAt(), differentRevisionQuote.currency(),
                differentRevisionQuote.acceptedTotal());
        List<AcceptedQuotation> inputs = List.of(eligibilityOnlyQuote, partialQuote, afterCutoffQuote,
                boundaryQuote, cutoffQuote, wrongRevision);

        List<SalesQuoteConversionSummary> summaries = sales.quoteConversionSummary(ADMIN, 1, inputs, asOf);

        assertEquals(inputs.size(), summaries.size());
        assertEquals(inputs.stream().map(AcceptedQuotation::quoteId).toList(),
                summaries.stream().map(SalesQuoteConversionSummary::quoteId).toList());
        assertEquals(List.of(false, true, false, false, true, false),
                summaries.stream().map(SalesQuoteConversionSummary::hasOrderWithin30Days).toList());
        assertEquals(acceptedAt, summaries.get(1).acceptedAt());
        assertEquals(SalesOrderStatus.CANCELLED, sales.order(VIEWER, 1, cancelledOrderId).status());

        var firstPage = sales.quoteConversionOrders(VIEWER, 1, partialQuote, asOf, 0, 1);
        var secondPage = sales.quoteConversionOrders(VIEWER, 1, partialQuote, asOf, 1, 1);
        var emptyPage = sales.quoteConversionOrders(VIEWER, 1, partialQuote, asOf, 2, 1);
        assertEquals(2, firstPage.total());
        assertEquals(cancelledOrderId, firstPage.entries().getFirst().id());
        assertEquals(SalesOrderStatus.CANCELLED, firstPage.entries().getFirst().status());
        assertTrue(firstPage.hasNext());
        assertEquals(secondPartialOrderId, secondPage.entries().getFirst().id());
        assertFalse(secondPage.hasNext());
        assertTrue(emptyPage.entries().isEmpty());
        assertEquals(2, emptyPage.total());
        assertFalse(emptyPage.hasNext());
        assertTrue(sales.quoteConversionOrders(ADMIN, 1, boundaryQuote, asOf, 0, 10).entries().isEmpty());
        assertTrue(sales.quoteConversionOrders(ADMIN, 1, wrongRevision, asOf, 0, 10).entries().isEmpty());

        String otherEntityCode = "SA-CQ-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other quote cohort", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class,
                () -> sales.quoteConversionSummary(VIEWER, otherEntity, List.of(partialQuote), asOf));
        assertThrows(SecurityException.class,
                () -> sales.quoteConversionOrders(VIEWER, otherEntity, partialQuote, asOf, 0, 10));
        assertFalse(sales.quoteConversionSummary(ADMIN, otherEntity, List.of(partialQuote), asOf)
                .getFirst().hasOrderWithin30Days());
        assertEquals(0, sales.quoteConversionOrders(ADMIN, otherEntity, partialQuote, asOf, 0, 10).total());
    }

    /** Invalid, duplicate and oversized conversion-read inputs are rejected before querying Sales data. */
    @Test
    void quoteConversionReadsValidateBoundedInputs() {
        long quoteId = acceptedQuote("SA-COHORT-VALIDATION-" + suffix);
        AcceptedQuotation acceptedQuote = acceptedQuotation(quoteId);
        Instant asOf = acceptedQuote.acceptedAt().plus(Duration.ofDays(30));

        assertTrue(sales.quoteConversionSummary(ADMIN, 1, List.of(), asOf).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionSummary(ADMIN, 1, null, asOf));
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionSummary(ADMIN, 1, List.of(acceptedQuote, acceptedQuote), asOf));
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionSummary(ADMIN, 1, List.of(acceptedQuote), null));
        List<AcceptedQuotation> maximumBatch = java.util.stream.LongStream.rangeClosed(1, 100)
                .mapToObj(id -> new AcceptedQuotation(Long.MAX_VALUE - id, "MAX-BATCH-" + id, 1,
                        acceptedQuote.acceptedAt(), "EUR", BigDecimal.ZERO))
                .toList();
        List<SalesQuoteConversionSummary> maximumResults =
                sales.quoteConversionSummary(ADMIN, 1, maximumBatch, asOf);
        assertEquals(100, maximumResults.size());
        assertTrue(maximumResults.stream().noneMatch(SalesQuoteConversionSummary::hasOrderWithin30Days));
        List<AcceptedQuotation> oversized = java.util.stream.LongStream.rangeClosed(1, 101)
                .mapToObj(id -> new AcceptedQuotation(id, "UNKNOWN-" + id, 1, acceptedQuote.acceptedAt(),
                        "EUR", BigDecimal.ZERO))
                .toList();
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionSummary(ADMIN, 1, oversized, asOf));
        AcceptedQuotation overflowingWindow = new AcceptedQuotation(1, "UNKNOWN", 1, Instant.MAX,
                "EUR", BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionSummary(ADMIN, 1, List.of(overflowingWindow), Instant.MAX));
        AcceptedQuotation missingAcceptedAt = new AcceptedQuotation(quoteId, acceptedQuote.reference(), 1,
                null, "EUR", BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionSummary(ADMIN, 1, List.of(missingAcceptedAt), asOf));
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionOrders(ADMIN, 1, acceptedQuote, asOf, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionOrders(ADMIN, 1, acceptedQuote, asOf, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> sales.quoteConversionOrders(ADMIN, 1, acceptedQuote, null, 0, 10));
    }

    /** SA-012: the checkout source is preserved without re-pricing and exact retries create no duplicate effects. */
    @Test
    void checkoutOrderPreservesSnapshotAndExactSourceRetry() {
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long bin = stockBin();
        receive(bin, "1");
        long checkoutBookId = checkoutPriceBook();
        List<SalesOrderAddressSnapshot> addresses = checkoutAddresses();
        SalesCheckoutOrderRequest request = checkoutRequest(900_000L + Long.parseLong(suffix), checkoutBookId,
                addresses.get(0), addresses.get(1), 1);
        crm.updateAddress(ADMIN, 1, accountId, addresses.get(0).sourceCrmAddressId(), AddressType.BILLING,
                "Changed billing after quote", "", "Berlin", "", "10115", "DE");
        crm.updateAddress(ADMIN, 1, accountId, addresses.get(1).sourceCrmAddressId(), AddressType.SHIPPING,
                "Changed shipping after quote", "", "Berlin", "", "10117", "DE");
        String reference = "SA-CHECKOUT-" + suffix;
        int auditBefore = platform.audit(ADMIN).size();

        long orderId = sales.createOrderFromCheckout(ADMIN, 1, reference, request);

        var order = sales.order(VIEWER, 1, orderId);
        assertEquals(SalesOrderStatus.READY_TO_FULFILL, order.status());
        assertEquals("EUR", order.currency());
        assertEquals(request.accountName(), order.accountName());
        assertEquals(checkoutBookId, order.priceBookId());
        assertEquals(new BigDecimal("97.20"), order.grossAmount());
        assertEquals(new BigDecimal("4.05"), order.commissionEstimate());
        var orderLine = order.lines().getFirst();
        assertEquals("Captured source description " + suffix, orderLine.description());
        assertEquals("SA-SKU-" + suffix, orderLine.skuCode());
        assertEquals("EA", orderLine.unitCode());
        assertEquals(new BigDecimal("81.000000"), orderLine.unitPrice());
        assertEquals(new BigDecimal("90.00"), orderLine.subtotal());
        assertEquals(new BigDecimal("9.00"), orderLine.discount());
        assertEquals(new BigDecimal("81.00"), orderLine.netAmount());
        assertEquals(new BigDecimal("16.20"), orderLine.taxAmount());
        assertEquals(new BigDecimal("97.20"), orderLine.grossAmount());
        assertEquals("PRICING", orderLine.priceSource());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND source_checkout_id = ?", Integer.class, request.sourceCheckoutId()));
        assertEquals("USD", jdbc.queryForObject("SELECT source_currency FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND order_id = ?", String.class, orderId));
        assertEquals("EUR", jdbc.queryForObject("SELECT functional_currency FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND order_id = ?", String.class, orderId));
        assertEquals(request.fxRate(), jdbc.queryForObject("SELECT fx_rate FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND order_id = ?", BigDecimal.class, orderId));
        assertEquals(addresses.get(0).line1(), jdbc.queryForObject("SELECT bill_to_line1 "
                + "FROM sales_order_checkout_source WHERE entity_id = 1 AND order_id = ?", String.class, orderId));
        assertEquals(addresses.get(1).line1(), jdbc.queryForObject("SELECT ship_to_line1 "
                + "FROM sales_order_checkout_source WHERE entity_id = 1 AND order_id = ?", String.class, orderId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_checkout_source_line "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(new BigDecimal("5.00"), jdbc.queryForObject("SELECT source_promotion_discount "
                + "FROM sales_order_checkout_source_line WHERE entity_id = 1 AND order_id = ? AND line_number = 1",
                BigDecimal.class, orderId));
        assertEquals(new BigDecimal("5.00"), jdbc.queryForObject("SELECT source_coupon_discount "
                + "FROM sales_order_checkout_source_line WHERE entity_id = 1 AND order_id = ? AND line_number = 1",
                BigDecimal.class, orderId));
        var salesReservation = sales.reservations(VIEWER, 1, orderId).getFirst();
        assertEquals("ACTIVE", salesReservation.status());
        assertEquals(new BigDecimal("1.000000"), salesReservation.quantity());
        assertEquals("ACTIVE", inventory.reservation(VIEWER, 1, salesReservation.inventoryReservationId()).status());
        assertEquals("CHECKOUT", jdbc.queryForObject("SELECT source_type FROM sales_order "
                + "WHERE entity_id = 1 AND id = ?", String.class, orderId));
        int historyAfterCreate = sales.history(VIEWER, 1, orderId).size();
        int auditAfterCreate = platform.audit(ADMIN).size();
        assertTrue(auditAfterCreate > auditBefore);

        assertEquals(orderId, sales.createOrderFromCheckout(ADMIN, 1, reference, request));
        assertThrows(IllegalArgumentException.class, () -> sales.createOrderFromCheckout(ADMIN, 1,
                reference, copyCheckoutRequest(request, "admin", 1, "EUR", "EUR",
                        request.total().add(new BigDecimal("0.01")))));
        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(ADMIN, 1, reference + "-OTHER", request));
        String otherAdminId = "sa-checkout-admin-" + suffix;
        platform.createLocalPersona(ADMIN, otherAdminId, "Other checkout administrator " + suffix, Actor.Role.ADMIN);
        Actor otherAdmin = platform.localActor(otherAdminId);
        int auditAfterPersona = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(otherAdmin, 1, reference, request));
        assertEquals(orderId, sales.createOrderFromCheckout(ADMIN, 1, reference, request));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND source_checkout_id = ?", Integer.class, request.sourceCheckoutId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE entity_id = 1 "
                + "AND reference = ?", Integer.class, reference));
        assertEquals(1, sales.reservations(VIEWER, 1, orderId).size());
        assertEquals(historyAfterCreate, sales.history(VIEWER, 1, orderId).size());
        assertEquals(auditAfterPersona, platform.audit(ADMIN).size());
    }

    /** SA-013: invalid authority, credit/stock failures and caller rollback leave no order or source reservation. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void checkoutOrderRejectsInvalidSourceAndRollsBackCreditStockAndCallerFailure() {
        long bin = stockBin();
        receive(bin, "2");
        long checkoutBookId = checkoutPriceBook();
        List<SalesOrderAddressSnapshot> addresses = checkoutAddresses();
        long sourceCheckoutId = 910_000L + Long.parseLong(suffix);
        SalesCheckoutOrderRequest request = checkoutRequest(sourceCheckoutId, checkoutBookId,
                addresses.get(0), addresses.get(1), 3);
        String reference = "SA-CHECKOUT-ROLLBACK-" + suffix;
        int initialAudit = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(ADMIN, 1, reference,
                        copyCheckoutRequest(request, "admin", 1, "USD", "EUR", request.total())));
        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(ADMIN, 1, reference,
                        copyCheckoutRequest(request, "viewer", 1, "EUR", "EUR", request.total())));
        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(ADMIN, 1, reference,
                        copyCheckoutRequest(request, "admin", 2, "EUR", "EUR", request.total())));
        assertNoCheckoutOrder(sourceCheckoutId, reference, initialAudit);

        assertNotEquals(CreditStatus.APPROVED, crm.account(ADMIN, 1, accountId).creditStatus());
        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(ADMIN, 1, reference, request));
        assertNoCheckoutOrder(sourceCheckoutId, reference, initialAudit);

        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        int auditAfterCreditApproval = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> sales.createOrderFromCheckout(ADMIN, 1, reference, request));
        assertNoCheckoutOrder(sourceCheckoutId, reference, auditAfterCreditApproval);

        receive(bin, "1", "SA-RCV-EXTRA-" + suffix);
        int auditAfterRestock = platform.audit(ADMIN).size();
        var transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            sales.createOrderFromCheckout(ADMIN, 1, reference, request);
            throw new IllegalStateException("Abort the enclosing checkout order transaction.");
        }));
        assertNoCheckoutOrder(sourceCheckoutId, reference, auditAfterRestock);

        long orderId = sales.createOrderFromCheckout(ADMIN, 1, reference, request);
        assertEquals(SalesOrderStatus.READY_TO_FULFILL, sales.order(VIEWER, 1, orderId).status());
        assertEquals(1, sales.reservations(VIEWER, 1, orderId).size());
        assertEquals(orderId, sales.createOrderFromCheckout(ADMIN, 1, reference, request));
    }

    /** SA-REC-056: dated Sales fulfillment preserves shipment evidence and exact retry identity. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void datedReservationFulfillmentUsesPhysicalDateAndRejectsConflictingRetries() {
        long bin = stockBin();
        receive(bin, "5");
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = sales.createOrder(ADMIN, 1, "SA-DATED-ORDER-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-DATED-RSV-" + suffix,
                new BigDecimal("1.25"), DATE, null, null);
        var reservation = sales.reservations(VIEWER, 1, orderId).getFirst();
        var inventoryReservation = inventory.reservation(VIEWER, 1, reservation.inventoryReservationId());
        String otherEntityCode = "SA-DATED-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Sales dated other " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst().orElseThrow().id();
        String fulfillmentKey = "SA-DATED-FUL-" + suffix;
        LocalDate shippedOn = DATE.plusDays(4);
        int auditBefore = platform.audit(ADMIN).size();

        assertThrows(SecurityException.class,
                () -> sales.fulfillReservation(VIEWER, 1, reservationId, fulfillmentKey, shippedOn));
        assertThrows(IllegalArgumentException.class,
                () -> sales.fulfillReservation(ADMIN, otherEntityId, reservationId, fulfillmentKey, shippedOn));
        assertThrows(IllegalArgumentException.class,
                () -> sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, null));
        assertEquals("ACTIVE", sales.reservations(VIEWER, 1, orderId).getFirst().status());
        assertEquals("ACTIVE", inventory.reservation(VIEWER, 1, reservation.inventoryReservationId()).status());
        assertTrue(inventory.searchMovements(VIEWER, 1, inventoryReservation.reference(), 0, 10)
                .entries().isEmpty());
        assertEquals(new BigDecimal("0.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        long movementId = sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, shippedOn);
        assertTrue(movementId > 0);
        assertEquals(movementId, sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, shippedOn));
        assertThrows(IllegalArgumentException.class, () -> sales.fulfillReservation(ADMIN, 1, reservationId,
                fulfillmentKey, shippedOn.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> sales.fulfillReservation(ADMIN, 1, reservationId,
                fulfillmentKey + "-OTHER", shippedOn));

        var movement = inventory.movement(VIEWER, 1, movementId);
        assertEquals(shippedOn, movement.movementDate());
        assertEquals(1, movement.lines().size());
        assertEquals(new BigDecimal("1.250000"), movement.lines().getFirst().quantity());
        var fulfilledOrder = sales.order(VIEWER, 1, orderId);
        assertEquals(new BigDecimal("1.250000"), fulfilledOrder.lines().getFirst().shippedQuantity());
        assertEquals(new BigDecimal("0.000000"), fulfilledOrder.lines().getFirst().reservedQuantity());
        var fulfilledReservation = sales.reservations(VIEWER, 1, orderId).getFirst();
        assertEquals("FULFILLED", fulfilledReservation.status());
        assertEquals(movementId, fulfilledReservation.inventoryMovementId());
        int historyAfterFulfillment = sales.history(VIEWER, 1, orderId).size();
        int auditAfterFulfillment = platform.audit(ADMIN).size();
        assertEquals(1, inventory.searchMovements(VIEWER, 1, inventoryReservation.reference(), 0, 10)
                .entries().size());
        assertEquals(movementId, sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, shippedOn));
        assertThrows(IllegalArgumentException.class, () -> sales.fulfillReservation(ADMIN, 1, reservationId,
                fulfillmentKey, shippedOn.plusDays(1)));
        assertEquals(historyAfterFulfillment, sales.history(VIEWER, 1, orderId).size());
        assertEquals(auditAfterFulfillment, platform.audit(ADMIN).size());
    }

    /** SA-REC-056: Sales and Inventory fulfillment writes join and roll back with the caller transaction. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void datedReservationFulfillmentRollsBackWithCallerTransaction() {
        long bin = stockBin();
        receive(bin, "2");
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = sales.createOrder(ADMIN, 1, "SA-DATED-ROLLBACK-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-DATED-ROLLBACK-RSV-" + suffix,
                BigDecimal.ONE, DATE, null, null);
        var salesReservation = sales.reservations(VIEWER, 1, orderId).getFirst();
        var inventoryReservation = inventory.reservation(VIEWER, 1, salesReservation.inventoryReservationId());
        String fulfillmentKey = "SA-DATED-ROLLBACK-FUL-" + suffix;
        LocalDate shippedOn = DATE.plusDays(2);
        int historyBefore = sales.history(VIEWER, 1, orderId).size();
        int auditBefore = platform.audit(ADMIN).size();

        var transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, shippedOn);
            throw new IllegalStateException("Abort the enclosing shipment transaction.");
        }));

        assertEquals(new BigDecimal("0.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().reservedQuantity());
        assertEquals("ACTIVE", sales.reservations(VIEWER, 1, orderId).getFirst().status());
        assertEquals("ACTIVE", inventory.reservation(VIEWER, 1, inventoryReservation.id()).status());
        assertTrue(inventory.searchMovements(VIEWER, 1, inventoryReservation.reference(), 0, 10)
                .entries().isEmpty());
        assertEquals(historyBefore, sales.history(VIEWER, 1, orderId).size());
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        long movementId = sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey, shippedOn);
        assertEquals(shippedOn, inventory.movement(VIEWER, 1, movementId).movementDate());
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().shippedQuantity());
    }

    /** Checks split reservations and committed billing retries through shipped/cancelled reconciliation. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void reservationFulfillmentBillingAndCancellationReconcile() {
        long bin = stockBin();
        receive(bin, "5");
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = sales.createOrder(ADMIN, 1, "SA-STOCK-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("4"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long firstReservation = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-RSV-1-" + suffix,
                new BigDecimal("2"), DATE, null, null);
        assertEquals(firstReservation, sales.reserveLine(ADMIN, 1, orderId, 1, "SA-RSV-1-" + suffix,
                new BigDecimal("2.000000"), DATE, null, null));
        assertEquals(1, sales.reservations(VIEWER, 1, orderId).size());
        assertThrows(IllegalArgumentException.class, () -> sales.reserveLine(ADMIN, 1, orderId, 1,
                "SA-RSV-1-" + suffix, new BigDecimal("3"), DATE, null, null));
        assertThrows(IllegalArgumentException.class, () -> sales.reserveLine(ADMIN, 1, orderId, 1,
                "SA-RSV-1-" + suffix, new BigDecimal("2"), DATE.plusDays(1), null, null));
        long secondReservation = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-RSV-2-" + suffix,
                new BigDecimal("2"), DATE, null, null);
        assertEquals(SalesOrderStatus.READY_TO_FULFILL, sales.order(ADMIN, 1, orderId).status());
        long movement = sales.fulfillReservation(ADMIN, 1, firstReservation, "SA-FUL-1-" + suffix);
        assertTrue(movement > 0);
        assertEquals(movement, sales.fulfillReservation(ADMIN, 1, firstReservation, "SA-FUL-1-" + suffix));
        var partial = sales.order(ADMIN, 1, orderId);
        assertEquals(SalesOrderStatus.PARTIALLY_FULFILLED, partial.status());
        assertEquals(new BigDecimal("2.000000"), partial.lines().getFirst().shippedQuantity());
        assertEquals(new BigDecimal("2.000000"), partial.lines().getFirst().reservedQuantity());
        assertThrows(IllegalArgumentException.class, () -> sales.amendLine(ADMIN, 1, orderId, 1,
                new BigDecimal("4"), new BigDecimal("120"), "Cannot change shipped price."));
        assertThrows(IllegalArgumentException.class, () -> sales.amendLine(ADMIN, 1, orderId, 1,
                new BigDecimal("1"), null, "Cannot remove shipped units."));
        assertEquals(new BigDecimal("2.000000"), sales.billingCandidates(VIEWER, 1, "SA-STOCK-" + suffix, 0, 10)
                .entries().getFirst().billableQuantity());
        sales.recordInvoicedQuantity(ADMIN, 1, "SA-INVOICE-1-" + suffix, orderId, 1, BigDecimal.ONE);
        sales.recordInvoicedQuantity(ADMIN, 1, "SA-INVOICE-1-" + suffix, orderId, 1,
                new BigDecimal("1.000000"));
        assertThrows(IllegalArgumentException.class, () -> sales.recordInvoicedQuantity(ADMIN, 1,
                "SA-INVOICE-1-" + suffix, orderId, 1, new BigDecimal("2")));
        assertEquals(new BigDecimal("1.000000"), sales.billingCandidates(VIEWER, 1, "SA-STOCK-" + suffix, 0, 10)
                .entries().getFirst().billableQuantity());
        var recoveryKey = "SA-INVOICE-OVER-" + suffix;
        var historyBeforeRecovery = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        var auditBeforeRecovery = platform.audit(ADMIN).size();
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, recoveryKey));

        assertThrows(IllegalArgumentException.class, () -> sales.recordInvoicedQuantity(ADMIN, 1,
                recoveryKey, orderId, 1, new BigDecimal("2")));
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().invoicedQuantity());
        assertEquals(historyBeforeRecovery, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditBeforeRecovery, platform.audit(ADMIN).size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, recoveryKey));

        sales.recordInvoicedQuantity(ADMIN, 1, recoveryKey, orderId, 1, BigDecimal.ONE);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, recoveryKey));
        assertEquals(new BigDecimal("1.000000"), jdbc.queryForObject("SELECT quantity FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND source_key = ?", BigDecimal.class, recoveryKey));
        assertEquals(new BigDecimal("2.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().invoicedQuantity());
        var historyAfterRecovery = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        var auditAfterRecovery = platform.audit(ADMIN).size();
        assertEquals(historyBeforeRecovery + 1, historyAfterRecovery);
        assertEquals(auditBeforeRecovery + 1, auditAfterRecovery);

        sales.recordInvoicedQuantity(ADMIN, 1, recoveryKey, orderId, 1, new BigDecimal("1.000000"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND source_key = ?", Integer.class, recoveryKey));
        assertEquals(new BigDecimal("2.000000"), sales.order(VIEWER, 1, orderId)
                .lines().getFirst().invoicedQuantity());
        assertEquals(historyAfterRecovery, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditAfterRecovery, platform.audit(ADMIN).size());
        assertEquals(0, sales.billingCandidates(VIEWER, 1, "SA-STOCK-" + suffix, 0, 10).total());
        sales.releaseReservation(ADMIN, 1, secondReservation, "Customer deferred the balance.");
        sales.cancelRemaining(ADMIN, 1, orderId, "Customer cancelled remaining units.");
        var closed = sales.order(ADMIN, 1, orderId);
        assertEquals(SalesOrderStatus.PARTIALLY_CANCELLED, closed.status());
        assertEquals(new BigDecimal("2.000000"), closed.lines().getFirst().shippedQuantity());
        assertEquals(new BigDecimal("2.000000"), closed.lines().getFirst().cancelledQuantity());
        assertEquals(new BigDecimal("0.000000"), closed.lines().getFirst().reservedQuantity());
        assertEquals(new BigDecimal("10.00"), closed.commissionEstimate());
        assertThrows(IllegalArgumentException.class, () -> sales.cancelRemaining(ADMIN, 1, orderId, "Again"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        var fulfilledSalesReservation = sales.reservations(VIEWER, 1, orderId).stream()
                .filter(row -> row.id() == firstReservation).findFirst().orElseThrow();
        var fulfilledInventoryReservation = inventory.reservation(VIEWER, 1,
                fulfilledSalesReservation.inventoryReservationId());
        assertEquals(1, inventory.searchMovements(VIEWER, 1, fulfilledInventoryReservation.reference(), 0, 10)
                .entries().size());
    }

    /** SA-004/SA-010: Exact quantity floor and shipped billing remainder preserve atomic retry semantics. */
    @Test
    void amendmentAndBillingBoundariesReconcile() {
        long bin = stockBin();
        receive(bin, "1");
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        String reference = "SA-EDGE-" + suffix;
        long orderId = sales.createOrder(ADMIN, 1, reference, accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long shippedReservation = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-EDGE-SHIP-" + suffix,
                new BigDecimal("0.5"), DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, shippedReservation, "SA-EDGE-FUL-" + suffix);
        sales.reserveLine(ADMIN, 1, orderId, 1, "SA-EDGE-RESERVE-" + suffix,
                new BigDecimal("0.25"), DATE, null, null);
        platform.createLegalEntity(ADMIN, "SA-EDGE-OTHER-" + suffix, "Sales edge entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("SA-EDGE-OTHER-" + suffix))
                .findFirst().orElseThrow().id();
        int amendmentsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int historyBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int auditBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class, () -> sales.amendLine(ADMIN, 1, orderId, 1,
                new BigDecimal("0.749999"), null, "Below reserved and shipped quantity."));
        assertThrows(IllegalArgumentException.class,
                () -> sales.amendLine(ADMIN, 1, orderId, 1, BigDecimal.ZERO, null, "Zero is invalid."));
        assertThrows(SecurityException.class, () -> sales.amendLine(VIEWER, 1, orderId, 1,
                new BigDecimal("0.750000"), null, "Viewer cannot amend."));
        assertThrows(IllegalArgumentException.class, () -> sales.order(VIEWER, otherEntityId, orderId));
        assertTrue(sales.billingCandidates(VIEWER, otherEntityId, reference, 0, 10).entries().isEmpty());
        assertEquals(amendmentsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(historyBefore, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        var unchanged = sales.order(ADMIN, 1, orderId);
        assertEquals(new BigDecimal("2.000000"), unchanged.lines().getFirst().orderedQuantity());
        assertEquals(new BigDecimal("0.500000"), unchanged.lines().getFirst().shippedQuantity());
        assertEquals(new BigDecimal("0.250000"), unchanged.lines().getFirst().reservedQuantity());
        assertEquals(new BigDecimal("238.00"), unchanged.grossAmount());

        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("0.750000"), null,
                "Reduce to reserved plus shipped quantity.");
        var amended = sales.order(ADMIN, 1, orderId);
        assertEquals(SalesOrderStatus.PARTIALLY_FULFILLED, amended.status());
        assertEquals(new BigDecimal("0.750000"), amended.lines().getFirst().orderedQuantity());
        assertEquals(new BigDecimal("75.00"), amended.netAmount());
        assertEquals(new BigDecimal("14.25"), amended.taxAmount());
        assertEquals(new BigDecimal("89.25"), amended.grossAmount());
        assertEquals(new BigDecimal("3.75"), amended.commissionEstimate());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(historyBefore + 1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        int auditAfterAmendment = platform.audit(ADMIN).size();
        assertEquals(auditBefore + 1, auditAfterAmendment);
        assertEquals(new BigDecimal("0.500000"), sales.billingCandidates(VIEWER, 1, reference, 0, 10)
                .entries().getFirst().billableQuantity());

        int historyBeforeBilling = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        assertThrows(SecurityException.class, () -> sales.recordInvoicedQuantity(VIEWER, 1,
                "SA-EDGE-INVOICE-" + suffix, orderId, 1, new BigDecimal("0.5")));
        assertThrows(IllegalArgumentException.class, () -> sales.recordInvoicedQuantity(ADMIN, 1,
                "SA-EDGE-OVER-" + suffix, orderId, 1, new BigDecimal("0.500001")));
        assertEquals(historyBeforeBilling, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditAfterAmendment, platform.audit(ADMIN).size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(new BigDecimal("0.500000"), sales.billingCandidates(VIEWER, 1, reference, 0, 10)
                .entries().getFirst().billableQuantity());

        String sourceKey = "SA-EDGE-INVOICE-" + suffix;
        sales.recordInvoicedQuantity(ADMIN, 1, sourceKey, orderId, 1, new BigDecimal("0.500000"));
        var invoiced = sales.order(VIEWER, 1, orderId);
        assertEquals(new BigDecimal("0.500000"), invoiced.lines().getFirst().invoicedQuantity());
        assertTrue(sales.billingCandidates(VIEWER, 1, reference, 0, 10).entries().isEmpty());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        int historyAfterBilling = jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId);
        int auditAfterBilling = platform.audit(ADMIN).size();
        assertEquals(historyBeforeBilling + 1, historyAfterBilling);
        assertEquals(auditAfterAmendment + 1, auditAfterBilling);

        sales.recordInvoicedQuantity(ADMIN, 1, sourceKey, orderId, 1, new BigDecimal("0.5"));
        assertThrows(IllegalArgumentException.class, () -> sales.recordInvoicedQuantity(ADMIN, 1,
                sourceKey, orderId, 1, new BigDecimal("0.499999")));
        assertEquals(historyAfterBilling, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_history "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(auditAfterBilling, platform.audit(ADMIN).size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        assertEquals(new BigDecimal("89.25"), sales.order(VIEWER, 1, orderId).grossAmount());
    }

    /** Checks return-quantity caps, request retries and approval lifecycle. */
    @Test
    void returnsCannotExceedDeliveredLessPendingOrApprovedRequests() {
        long bin = stockBin();
        receive(bin, "2");
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = sales.createOrder(ADMIN, 1, "SA-RETURN-ORDER-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservation = sales.reserveLine(ADMIN, 1, orderId, 1, "SA-RETURN-RSV-" + suffix,
                new BigDecimal("2"), DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, reservation, "SA-RETURN-FUL-" + suffix);
        List<SalesReturnLineRequest> one = List.of(new SalesReturnLineRequest(1, BigDecimal.ONE));
        long first = sales.requestReturn(ADMIN, 1, orderId, "SA-RET-1-" + suffix,
                "SA-RET-KEY-1-" + suffix, "Damaged packaging.", one);
        assertEquals(first, sales.requestReturn(ADMIN, 1, orderId, "SA-RET-1-" + suffix,
                "SA-RET-KEY-1-" + suffix, "Damaged packaging.", one));
        assertThrows(IllegalArgumentException.class, () -> sales.requestReturn(ADMIN, 1, orderId,
                "SA-RET-DIFFERENT-" + suffix, "SA-RET-KEY-1-" + suffix, "Damaged packaging.", one));
        assertThrows(IllegalArgumentException.class, () -> sales.requestReturn(ADMIN, 1, orderId,
                "SA-RET-CHANGED-" + suffix, "SA-RET-KEY-1-" + suffix, "Changed", one));
        assertThrows(IllegalArgumentException.class, () -> sales.requestReturn(ADMIN, 1, orderId,
                "SA-RET-TOO-MANY-" + suffix, "SA-RET-KEY-2-" + suffix, "Too many",
                List.of(new SalesReturnLineRequest(1, new BigDecimal("2")))));
        sales.decideReturn(ADMIN, 1, first, true, "Return approved for inspection.");
        assertEquals(SalesReturnStatus.APPROVED, sales.returnAuthorization(VIEWER, 1, first).status());
        assertEquals(List.of(SalesReturnStatus.REQUESTED.name(), SalesReturnStatus.APPROVED.name()),
                sales.returnHistory(VIEWER, 1, first).stream().map(event -> event.toStatus()).toList());
        assertThrows(IllegalArgumentException.class, () -> sales.returnHistory(VIEWER, 99999, first));
        assertEquals(new BigDecimal("0.000000"), sales.returnAuthorization(VIEWER, 1, first)
                .lines().getFirst().previouslyAuthorizedQuantity());
        String otherEntityCode = "SA-RET-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Return isolation " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        var firstAuthorization = sales.returnAuthorization(VIEWER, 1, first);
        var firstHistory = sales.returnHistory(VIEWER, 1, first);
        int auditBeforeCrossEntityAttempts = platform.audit(ADMIN).size();
        assertThrows(SecurityException.class, () -> sales.returnAuthorization(VIEWER, otherEntityId, first));
        assertThrows(SecurityException.class, () -> sales.returnHistory(VIEWER, otherEntityId, first));
        assertThrows(IllegalArgumentException.class, () -> sales.returnAuthorization(ADMIN, otherEntityId, first));
        assertThrows(IllegalArgumentException.class,
                () -> sales.decideReturn(ADMIN, otherEntityId, first, false, "Wrong entity."));
        assertThrows(IllegalArgumentException.class, () -> sales.requestReturn(ADMIN, otherEntityId, orderId,
                "SA-RET-CROSS-" + suffix, "SA-RET-CROSS-KEY-" + suffix, "Wrong entity.", one));
        assertEquals(firstAuthorization, sales.returnAuthorization(VIEWER, 1, first));
        assertEquals(firstHistory, sales.returnHistory(VIEWER, 1, first));
        assertEquals(auditBeforeCrossEntityAttempts, platform.audit(ADMIN).size());
        long second = sales.requestReturn(ADMIN, 1, orderId, "SA-RET-2-" + suffix,
                "SA-RET-KEY-3-" + suffix, "Remaining unit.", one);
        sales.decideReturn(ADMIN, 1, second, false, "Customer withdrew the request.");
        assertEquals(1, sales.searchReturns(VIEWER, 1, "SA-RETURN-ORDER", SalesReturnStatus.APPROVED, 0, 10)
                .total());
        assertEquals(2, sales.searchReturns(VIEWER, 1, "SA-RET", null, 0, 10).total());
        assertTrue(sales.searchReturns(VIEWER, 1, "SA-RET", null, 0, 1).hasNext());
        long third = sales.requestReturn(ADMIN, 1, orderId, "SA-RET-3-" + suffix,
                "SA-RET-KEY-4-" + suffix, "Replacement request.", one);
        assertEquals(new BigDecimal("1.000000"), sales.returnAuthorization(VIEWER, 1, third)
                .lines().getFirst().previouslyAuthorizedQuantity());
        assertThrows(IllegalArgumentException.class,
                () -> sales.decideReturn(ADMIN, 1, first, false, "Conflicting decision."));
    }

    /** Checks negotiated-price rounding, amendment snapshots and cancellation rollback on invalid states. */
    @Test
    void negotiatedPriceAmendmentCommissionAndValidation() {
        long orderId = sales.createOrder(ADMIN, 1, "SA-AMEND-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"),
                        new BigDecimal("80.123"), "Contract concession.")));
        assertEquals(new BigDecimal("190.70"), sales.order(ADMIN, 1, orderId).grossAmount());
        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("3"), null, "Customer increased quantity.");
        var amended = sales.order(ADMIN, 1, orderId);
        assertEquals(new BigDecimal("3.000000"), amended.lines().getFirst().orderedQuantity());
        assertEquals(new BigDecimal("240.37"), amended.netAmount());
        assertEquals(new BigDecimal("45.67"), amended.taxAmount());
        assertEquals(new BigDecimal("286.04"), amended.grossAmount());
        assertEquals(new BigDecimal("12.02"), amended.commissionEstimate());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));
        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("2"), null, "Customer reduced quantity.");
        var reduced = sales.order(ADMIN, 1, orderId);
        assertEquals(new BigDecimal("2.000000"), reduced.lines().getFirst().orderedQuantity());
        assertEquals(new BigDecimal("160.25"), reduced.netAmount());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_amendment "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, orderId));

        long halfCentCommissionOrder = sales.createOrder(ADMIN, 1, "SA-COMMISSION-ROUND-" + suffix,
                accountId, priceBookId, DATE, "DE", List.of(new SalesOrderLineRequest(skuId,
                        new BigDecimal("2"), new BigDecimal("0.05"), "Half-cent commission boundary.")));
        var halfCentOrder = sales.order(VIEWER, 1, halfCentCommissionOrder);
        assertEquals(new BigDecimal("0.10"), halfCentOrder.netAmount());
        assertEquals(new BigDecimal("0.02"), halfCentOrder.taxAmount());
        assertEquals(new BigDecimal("0.12"), halfCentOrder.grossAmount());
        assertEquals(new BigDecimal("0.01"), halfCentOrder.commissionEstimate());

        assertThrows(IllegalArgumentException.class, () -> sales.amendLine(ADMIN, 1, orderId,
                1, BigDecimal.ZERO, null, "Quantity must stay positive."));
        assertThrows(IllegalArgumentException.class, () -> sales.createOrder(ADMIN, 1, "SA-NEG-INVALID",
                accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, BigDecimal.TEN, ""))));
    }

    /** Creates and accepts a quote for a Sales conversion-read fixture.
     * @param reference unique quote reference
     * @return accepted quote identifier
     */
    private long acceptedQuote(String reference) {
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long quoteId = quotations.createQuote(ADMIN, 1, reference, accountId, DATE, priceBookId, "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Cohort quote", skuId, new BigDecimal("3"),
                        "EA", false, 1, new BigDecimal("30"))));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());
        return quoteId;
    }

    /** Reads one accepted quote from the public cohort query.
     * @param quoteId accepted quotation identifier
     * @return matching accepted quotation
     */
    private AcceptedQuotation acceptedQuotation(long quoteId) {
        return quotations.acceptedQuotes(ADMIN, 1, Instant.parse("2000-01-01T00:00:00Z"),
                        Instant.parse("2100-01-01T00:00:00Z"), 0, 100).entries().stream()
                .filter(acceptedQuote -> acceptedQuote.quoteId() == quoteId)
                .findFirst()
                .orElseThrow();
    }

    /** Creates a one-line Sales order from an accepted quotation.
     * @param quoteId accepted quotation identifier
     * @param reference unique Sales order reference
     * @return created Sales order identifier
     */
    private long quotedOrder(long quoteId, String reference) {
        return sales.createOrderFromQuote(ADMIN, 1, reference, quoteId, DATE,
                List.of(new SalesQuoteLineRequest(1, BigDecimal.ONE)));
    }

    /** Sets the persisted acceptance event instant for deterministic Sales cohort tests.
     * @param quoteId accepted quotation identifier
     * @param acceptedAt event instant
     */
    private void setAcceptedAt(long quoteId, Instant acceptedAt) {
        jdbc.update("UPDATE quotation_history SET changed_at = ? WHERE entity_id = 1 AND quote_id = ? "
                        + "AND status = 'ACCEPTED'", acceptedAt.atOffset(ZoneOffset.UTC), quoteId);
    }

    /** Sets the persisted order creation event instant for window-boundary assertions.
     * @param orderId Sales order identifier
     * @param createdAt event instant
     */
    private void setOrderCreatedAt(long orderId, Instant createdAt) {
        jdbc.update("UPDATE sales_order SET created_at = ? WHERE entity_id = 1 AND id = ?",
                createdAt.atOffset(ZoneOffset.UTC), orderId);
    }

    /** Creates and submits an order using the selected price book. */
    private long submittedOrder(String reference, int quantity, LocalDate orderDate, long orderPriceBookId) {
        long orderId = sales.createOrder(ADMIN, 1, reference, accountId, orderPriceBookId, orderDate, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.valueOf(quantity), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        return orderId;
    }

    /** Reserves the requested quantity on an order's first line. */
    private long reserveOrderLine(long orderId, int quantity, String requestKey) {
        return sales.reserveLine(ADMIN, 1, orderId, 1, requestKey, BigDecimal.valueOf(quantity), DATE, null, null);
    }

    /** Fulfills a test reservation with a stable key. */
    private void fulfillSalesReservation(long reservationId, String fulfillmentKey) {
        sales.fulfillReservation(ADMIN, 1, reservationId, fulfillmentKey);
    }

    /** Indexes summary records by their currency code for an exact fixture comparison. */
    private Map<String, SalesOrderSummary> summaryByCurrency(List<SalesOrderSummary> summaries) {
        Map<String, SalesOrderSummary> byCurrency = new HashMap<>();
        for (SalesOrderSummary summary : summaries) {
            byCurrency.put(summary.currency(), summary);
        }
        return byCurrency;
    }

    /** Adds the new fixture's order count and net amount to the pre-existing currency total. */
    private void addSummary(Map<String, SalesOrderSummary> summaries, String currency, long addedCount,
                            BigDecimal addedAmount) {
        SalesOrderSummary existing = summaries.get(currency);
        long count = existing == null ? 0 : existing.orderCount();
        BigDecimal amount = existing == null ? new BigDecimal("0.00") : existing.netAmount();
        summaries.put(currency, new SalesOrderSummary(currency, count + addedCount, amount.add(addedAmount)));
    }

    private long stockBin() {
        long warehouse = inventory.createWarehouse(ADMIN, 1, "SA-WH-" + suffix,
                "Sales test warehouse " + suffix, null);
        return inventory.createBin(ADMIN, 1, warehouse, "MAIN", "Main bin");
    }

    private long checkoutPriceBook() {
        long bookId = pricing.createPriceBook(ADMIN, 1, "SA-CHECKOUT-BOOK-" + suffix,
                "Checkout source book " + suffix, PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, bookId, skuId, new BigDecimal("500.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, bookId, PricingStatus.ACTIVE);
        return bookId;
    }

    private List<SalesOrderAddressSnapshot> checkoutAddresses() {
        long billToId = crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                "1 Checkout billing " + suffix, "", "Berlin", "", "10115", "DE");
        long shipToId = crm.createAddress(ADMIN, 1, accountId, AddressType.SHIPPING,
                "2 Checkout shipping " + suffix, "", "Berlin", "", "10117", "DE");
        return List.of(checkoutAddress(billToId), checkoutAddress(shipToId));
    }

    private SalesOrderAddressSnapshot checkoutAddress(long addressId) {
        var address = crm.addresses(ADMIN, 1, accountId).stream()
                .filter(candidate -> candidate.id() == addressId).findFirst().orElseThrow();
        return new SalesOrderAddressSnapshot(address.id(), address.revision(), address.line1(), address.line2(),
                address.city(), address.region(), address.postalCode(), address.countryCode());
    }

    private SalesCheckoutOrderRequest checkoutRequest(long sourceCheckoutId, long checkoutPriceBookId,
                                                      SalesOrderAddressSnapshot billTo,
                                                      SalesOrderAddressSnapshot shipTo, int quantity) {
        BigDecimal quantityValue = BigDecimal.valueOf(quantity).setScale(3);
        BigDecimal quantityFactor = BigDecimal.valueOf(quantity);
        BigDecimal sourceSubtotal = new BigDecimal("100.00").multiply(quantityFactor);
        BigDecimal sourcePromotionDiscount = new BigDecimal("5.00").multiply(quantityFactor);
        BigDecimal sourceCouponDiscount = new BigDecimal("5.00").multiply(quantityFactor);
        BigDecimal sourceDiscount = new BigDecimal("10.00").multiply(quantityFactor);
        BigDecimal sourceNet = new BigDecimal("90.00").multiply(quantityFactor);
        BigDecimal sourceTax = new BigDecimal("18.00").multiply(quantityFactor);
        BigDecimal sourceGross = new BigDecimal("108.00").multiply(quantityFactor);
        BigDecimal targetSubtotal = new BigDecimal("90.00").multiply(quantityFactor);
        BigDecimal targetDiscount = new BigDecimal("9.00").multiply(quantityFactor);
        BigDecimal targetNet = new BigDecimal("81.00").multiply(quantityFactor);
        BigDecimal targetTax = new BigDecimal("16.20").multiply(quantityFactor);
        BigDecimal targetGross = new BigDecimal("97.20").multiply(quantityFactor);
        var taxRule = pricing.taxRule(ADMIN, 1, "STANDARD", DATE);
        var account = crm.account(ADMIN, 1, accountId);
        var line = new SalesCheckoutOrderLineRequest(1, skuId, "SA-SKU-" + suffix,
                "Captured source description " + suffix, "EA", quantityValue,
                new BigDecimal("100.00"), new BigDecimal("90.00"), sourceSubtotal,
                sourcePromotionDiscount, sourceCouponDiscount, sourceDiscount, sourceNet, sourceTax, sourceGross,
                new BigDecimal("90.00"), new BigDecimal("81.00"), targetSubtotal, targetDiscount,
                targetNet, targetTax, targetGross, "STANDARD", taxRule.id(), taxRule.ratePercent(), false,
                "SA-PROMO-" + suffix, "SA-COUPON-" + suffix);
        var shipping = new SalesShippingSnapshot("STANDARD_DELIVERY", "DELIVERY", "Standard delivery estimate",
                new BigDecimal("2.00"), new BigDecimal("0.40"), new BigDecimal("2.40"),
                new BigDecimal("1.80"), new BigDecimal("0.36"), new BigDecimal("2.16"),
                "STANDARD", taxRule.id(), taxRule.ratePercent(), false);
        return new SalesCheckoutOrderRequest(sourceCheckoutId, "admin", 1, accountId,
                account.reference(), account.name(), checkoutPriceBookId, DATE, "USD", "EUR", "EUR",
                new BigDecimal("0.90000000"), DATE.minusDays(1), billTo, shipTo, shipping, List.of(line),
                sourceNet, sourceTax, sourceGross, sourceGross.add(shipping.sourceGross()),
                targetNet, targetTax, targetGross, targetGross.add(shipping.grossAmount()));
    }

    private SalesCheckoutOrderRequest copyCheckoutRequest(SalesCheckoutOrderRequest request, String sourceActorId,
                                                          int sourceSnapshotVersion, String currency,
                                                          String functionalCurrency, BigDecimal total) {
        return new SalesCheckoutOrderRequest(request.sourceCheckoutId(), sourceActorId, sourceSnapshotVersion,
                request.accountId(), request.accountReference(), request.accountName(), request.priceBookId(),
                request.pricedOn(), request.sourceCurrency(), currency, functionalCurrency, request.fxRate(),
                request.fxAsOf(), request.billTo(), request.shipTo(), request.shipping(), request.lines(),
                request.sourceMerchandiseNet(), request.sourceMerchandiseTax(), request.sourceMerchandiseGross(),
                request.sourceTotal(), request.merchandiseNet(), request.merchandiseTax(),
                request.merchandiseGross(), total);
    }

    private void assertNoCheckoutOrder(long sourceCheckoutId, String reference, int auditCount) {
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order "
                + "WHERE entity_id = 1 AND reference = ?", Integer.class, reference));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_checkout_source "
                + "WHERE entity_id = 1 AND source_checkout_id = ?", Integer.class, sourceCheckoutId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_reservation "
                + "WHERE entity_id = 1 AND request_key LIKE ?", Integer.class,
                "CHECKOUT-" + sourceCheckoutId + "-%"));
        assertEquals(auditCount, platform.audit(ADMIN).size());
    }

    private void receive(long binId, String quantity) {
        receive(binId, quantity, "SA-RCV-" + suffix);
    }

    private void receive(long binId, String quantity, String reference) {
        long receipt = inventory.createReceipt(ADMIN, 1, reference, binId, DATE,
                "Sales test stock", List.of(new StockItemRequest(skuId, new BigDecimal(quantity),
                        "EA", new BigDecimal("20.00"), null, null, List.of(), "Sales test stock")));
        inventory.postReceipt(ADMIN, 1, receipt);
    }
}
