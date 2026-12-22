// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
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
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesCheckoutOrderRequest;
import org.kitchensink.erp.sales.api.SalesOrderAddressSnapshot;
import org.kitchensink.erp.sales.api.SalesOrderChannelOrigin;
import org.kitchensink.erp.sales.api.SalesOrderCustomerCancellationLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesShippingSnapshot;
import org.kitchensink.erp.sales.api.SalesSubmittedOrderAdjustmentType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies the bounded Sales-owned first-submission cohort and its immutable source evidence. */
@SpringBootTest(classes = {SalesTestApplication.class,
        SalesSubmittedOrderCohortTest.SalesClockConfiguration.class}, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_submitted_order_cohort;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.main.allow-bean-definition-overriding=true",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration"
})
class SalesSubmittedOrderCohortTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant TEST_START = Instant.parse("2035-01-01T10:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final AdjustableClock TEST_CLOCK = new AdjustableClock();

    @Autowired private SalesService sales;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private PricingService pricing;
    @Autowired private QuotationService quotations;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdjustableClock clock;

    private String suffix;
    private long accountId;
    private long skuId;
    private long priceBookId;

    @BeforeEach
    void setUp() {
        int run = RUN.incrementAndGet();
        suffix = Integer.toString(run);
        clock.set(TEST_START.plus(Duration.ofDays(run)));
        clock.tickOnRead(false);
        platform.setEntityTimeZone(ADMIN, 1, ENTITY_ZONE.getId());
        accountId = crm.createAccount(ADMIN, 1, "SOC-CUSTOMER-" + suffix,
                "Submitted cohort customer " + suffix, AccountType.ORGANIZATION,
                null, "SOC-CUSTOMER-ID-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.ON_HOLD);
        String family = "SOC-FAMILY-" + suffix;
        String category = "SOC-CATEGORY-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Submitted cohort family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Submitted cohort category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "SOC-SKU-" + suffix, "Submitted cohort item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        priceBookId = createPriceBook("EUR", "EURO");
    }

    /** Draft orders are absent, while a credit-held submission is visible with its initial line amount. */
    @Test
    void submittedCohortIncludesOnHoldButExcludesDraftAndPreservesFirstAmounts() {
        LocalDate day = entityDay();
        createOrder("SOC-DRAFT-" + suffix, BigDecimal.ONE);
        long orderId = createOrder("SOC-EVIDENCE-" + suffix, new BigDecimal("2"));
        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("3"), null, "Draft quantity correction.");
        BigDecimal submittedNet = sales.order(ADMIN, 1, orderId).netAmount();
        Instant submittedAt = clock.instant();
        sales.submitOrder(ADMIN, 1, orderId);

        var heldPage = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, submittedAt, null, 0, 10);
        assertEquals(1, heldPage.total());
        assertEquals(SalesOrderStatus.ON_HOLD, heldPage.entries().getFirst().status());
        assertEquals(new BigDecimal("3.000000"), heldPage.entries().getFirst().lines().getFirst().quantity());
        assertEquals(submittedNet, heldPage.entries().getFirst().lines().getFirst().netAmount());

        clock.set(submittedAt.plusSeconds(1));
        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("4"), new BigDecimal("120.00"),
                "Customer quantity and price change.");
        BigDecimal amendedNet = sales.order(ADMIN, 1, orderId).netAmount();
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        clock.set(submittedAt.plusSeconds(2));
        sales.recordCustomerCommitment(ADMIN, 1, orderId, "SOC-PROMISE-" + suffix, day.plusDays(10));
        clock.set(submittedAt.plusSeconds(3));
        sales.recordCustomerCancellation(ADMIN, 1, orderId, "SOC-CUSTOMER-CANCEL-" + suffix,
                List.of(new SalesOrderCustomerCancellationLineRequest(1, BigDecimal.ONE)));
        clock.set(submittedAt.plusSeconds(4));
        sales.releaseCreditHold(ADMIN, 1, orderId, "Credit approved.");
        clock.set(submittedAt.plusSeconds(5));
        sales.cancelRemaining(ADMIN, 1, orderId, "Customer cancelled the remaining order.");

        Instant generatedAt = clock.instant();
        var page = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt, null, 0, 10);

        assertEquals(1, page.total());
        var entry = page.entries().getFirst();
        assertEquals(orderId, entry.orderId());
        assertEquals(submittedAt, entry.firstSubmittedAt());
        assertEquals(SalesOrderChannelOrigin.DIRECT, entry.channelOrigin());
        assertEquals(SalesOrderStatus.CANCELLED, entry.status());
        assertEquals(1, entry.lines().size());
        assertEquals(new BigDecimal("3.000000"), entry.lines().getFirst().quantity());
        assertEquals(submittedNet, entry.lines().getFirst().netAmount());
        assertEquals(List.of(SalesSubmittedOrderAdjustmentType.AMENDMENT,
                        SalesSubmittedOrderAdjustmentType.CUSTOMER_CANCELLATION,
                        SalesSubmittedOrderAdjustmentType.ORDER_CANCELLATION),
                entry.adjustments().stream().map(adjustment -> adjustment.type()).toList());
        assertEquals(submittedAt.plusSeconds(1), entry.adjustments().getFirst().occurredAt());
        assertEquals(submittedAt.plusSeconds(3), entry.adjustments().get(1).occurredAt());
        assertEquals(submittedAt.plusSeconds(5), entry.adjustments().get(2).occurredAt());
        assertEquals(new BigDecimal("1.000000"), entry.adjustments().getFirst().quantityDelta());
        assertEquals(amendedNet.subtract(submittedNet), entry.adjustments().getFirst().netAmountDelta());
        assertEquals(new BigDecimal("-1.000000"), entry.adjustments().get(1).quantityDelta());
        assertEquals(new BigDecimal("-120.00"), entry.adjustments().get(1).netAmountDelta());
        assertEquals(new BigDecimal("-4.000000"), entry.adjustments().get(2).quantityDelta());
        assertEquals(amendedNet.negate(), entry.adjustments().get(2).netAmountDelta());
    }

    /** The same public cohort reports accepted-quotation and Storefront-checkout origins. */
    @Test
    void cohortReportsQuotationAndCheckoutCreationOrigins() {
        LocalDate day = entityDay();
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long quoteId = quotations.createQuote(ADMIN, 1, "SOC-QUOTE-" + suffix, accountId, day,
                priceBookId, "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Standard", skuId, new BigDecimal("2"),
                        "EA", false, 1, new BigDecimal("100.00"))));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "Approved for the submitted-cohort test.");
        quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());
        long quotedOrderId = sales.createOrderFromQuote(ADMIN, 1, "SOC-QUOTE-ORDER-" + suffix,
                quoteId, day, List.of(new SalesQuoteLineRequest(1, BigDecimal.ONE)));
        sales.submitOrder(ADMIN, 1, quotedOrderId);
        long checkoutOrderId = createCheckoutOrder("SOC-CHECKOUT-ORDER-" + suffix, day);

        var page = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, clock.instant(), null, 0, 10);

        assertEquals(2, page.total());
        assertEquals(SalesOrderChannelOrigin.QUOTATION, page.entries().stream()
                .filter(entry -> entry.orderId() == quotedOrderId).findFirst().orElseThrow().channelOrigin());
        assertEquals(SalesOrderChannelOrigin.STOREFRONT_CHECKOUT, page.entries().stream()
                .filter(entry -> entry.orderId() == checkoutOrderId).findFirst().orElseThrow().channelOrigin());
    }

    /** A cancellation between pages cannot alter the status or events visible through the original token. */
    @Test
    void cohortPagesRemainStableAcrossLaterOrderStatusAndCancellationWrites() {
        LocalDate day = entityDay();
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long firstOrderId = createOrder("SOC-PAGE-FIRST-" + suffix, BigDecimal.ONE);
        long secondOrderId = createOrder("SOC-PAGE-SECOND-" + suffix, BigDecimal.ONE);
        sales.submitOrder(ADMIN, 1, firstOrderId);
        sales.submitOrder(ADMIN, 1, secondOrderId);
        Instant generatedAt = clock.instant();

        var firstPage = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt, null, 0, 1);
        assertEquals(firstOrderId, firstPage.entries().getFirst().orderId());
        assertTrue(firstPage.hasNext());
        clock.set(generatedAt.plusSeconds(1));
        sales.cancelRemaining(ADMIN, 1, secondOrderId, "Cancellation after first page.");

        var stableSecondPage = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt,
                firstPage.snapshotToken(), 1, 1);
        assertEquals(secondOrderId, stableSecondPage.entries().getFirst().orderId());
        assertEquals(SalesOrderStatus.OPEN, stableSecondPage.entries().getFirst().status());
        assertTrue(stableSecondPage.entries().getFirst().adjustments().isEmpty());
        assertEquals(firstPage.snapshotWatermark(), stableSecondPage.snapshotWatermark());
        assertFalse(stableSecondPage.hasNext());

        var refreshedFirstPage = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, clock.instant(), null, 0, 1);
        var refreshedSecondPage = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, clock.instant(),
                refreshedFirstPage.snapshotToken(), 1, 1);
        assertEquals(SalesOrderStatus.CANCELLED, refreshedSecondPage.entries().getFirst().status());
        assertEquals(SalesSubmittedOrderAdjustmentType.ORDER_CANCELLATION,
                refreshedSecondPage.entries().getFirst().adjustments().getFirst().type());
    }

    /** Event-date pages include older orders, local-date boundaries and only evidence at the captured watermark. */
    @Test
    void adjustmentEventPagesUseEventDatesForEarlierOrdersAndPreserveSnapshotBoundaries() {
        LocalDate submittedOn = LocalDate.of(2035, 1, 20);
        LocalDate eventDay = LocalDate.of(2035, 2, 1);
        Instant submittedAt = submittedOn.atStartOfDay(ENTITY_ZONE).toInstant();
        clock.set(submittedAt);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long usdBookId = createPriceBook("USD", "EVENT");
        long orderId = sales.createOrder(ADMIN, 1, "SOC-EVENT-OLDER-" + suffix, accountId, usdBookId,
                submittedOn, "DE", List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        long boundaryOrderId = sales.createOrder(ADMIN, 1, "SOC-EVENT-BOUNDARY-" + suffix, accountId, usdBookId,
                submittedOn, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        sales.submitOrder(ADMIN, 1, boundaryOrderId);
        clock.set(submittedAt.plusSeconds(1));
        sales.recordCustomerCommitment(ADMIN, 1, orderId, "SOC-EVENT-COMMIT-" + suffix, eventDay.plusDays(10));

        Instant startsAt = eventDay.atStartOfDay(ENTITY_ZONE).toInstant();
        clock.set(startsAt.minusNanos(1));
        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("3"), null, "Before event-date window.");
        clock.set(startsAt);
        sales.amendLine(ADMIN, 1, orderId, 1, new BigDecimal("4"), null, "At event-date start.");
        clock.set(startsAt.plus(Duration.ofHours(12)));
        sales.recordCustomerCancellation(ADMIN, 1, orderId, "SOC-EVENT-CANCEL-" + suffix,
                List.of(new SalesOrderCustomerCancellationLineRequest(1, BigDecimal.ONE)));

        Instant endsAtExclusive = eventDay.plusDays(1).atStartOfDay(ENTITY_ZONE).toInstant();
        Instant endsAtInclusive = endsAtExclusive.minusNanos(1);
        clock.set(endsAtInclusive);
        var firstPage = sales.searchSubmittedOrderAdjustmentEvents(ADMIN, 1, eventDay, eventDay,
                endsAtInclusive, null, 0, 1);
        assertEquals(2, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(ENTITY_ZONE.getId(), firstPage.entityTimeZone());
        var firstEvent = firstPage.entries().getFirst();
        assertEquals(orderId, firstEvent.orderId());
        assertEquals("SOC-EVENT-OLDER-" + suffix, firstEvent.orderReference());
        assertEquals(accountId, firstEvent.accountId());
        assertEquals(crm.account(ADMIN, 1, accountId).name(), firstEvent.accountName());
        assertEquals("USD", firstEvent.currency());
        assertEquals(SalesOrderChannelOrigin.DIRECT, firstEvent.channelOrigin());
        assertEquals(skuId, firstEvent.skuId());
        assertEquals("SOC-SKU-" + suffix, firstEvent.skuCode());
        assertEquals("EA", firstEvent.unitCode());
        assertEquals(SalesSubmittedOrderAdjustmentType.AMENDMENT, firstEvent.adjustment().type());
        assertEquals(startsAt, firstEvent.adjustment().occurredAt());
        assertEquals(new BigDecimal("1.000000"), firstEvent.adjustment().quantityDelta());
        assertEquals(new BigDecimal("100.00"), firstEvent.adjustment().netAmountDelta());

        sales.cancelRemaining(ADMIN, 1, orderId, "At the inclusive event-date end.");
        var stableSecondPage = sales.searchSubmittedOrderAdjustmentEvents(ADMIN, 1, eventDay, eventDay,
                endsAtInclusive, firstPage.snapshotToken(), 1, 1);
        assertEquals(firstPage.snapshotWatermark(), stableSecondPage.snapshotWatermark());
        assertEquals(2, stableSecondPage.total());
        assertFalse(stableSecondPage.hasNext());
        assertEquals(SalesSubmittedOrderAdjustmentType.CUSTOMER_CANCELLATION,
                stableSecondPage.entries().getFirst().adjustment().type());
        assertEquals(new BigDecimal("-100.00"), stableSecondPage.entries().getFirst().adjustment().netAmountDelta());

        var refreshed = sales.searchSubmittedOrderAdjustmentEvents(ADMIN, 1, eventDay, eventDay,
                endsAtInclusive, null, 0, 10);
        assertEquals(3, refreshed.total());
        assertEquals(List.of(SalesSubmittedOrderAdjustmentType.AMENDMENT,
                        SalesSubmittedOrderAdjustmentType.CUSTOMER_CANCELLATION,
                        SalesSubmittedOrderAdjustmentType.ORDER_CANCELLATION),
                refreshed.entries().stream().map(event -> event.adjustment().type()).toList());
        assertEquals(endsAtInclusive, refreshed.entries().getLast().adjustment().occurredAt());
        assertEquals(new BigDecimal("-400.00"), refreshed.entries().getLast().adjustment().netAmountDelta());

        clock.set(endsAtExclusive);
        sales.amendLine(ADMIN, 1, boundaryOrderId, 1, new BigDecimal("2"), null,
                "At the next entity-local date boundary.");
        var afterEndBoundary = sales.searchSubmittedOrderAdjustmentEvents(ADMIN, 1, eventDay, eventDay,
                endsAtExclusive, null, 0, 10);
        assertEquals(3, afterEndBoundary.total());
        assertFalse(afterEndBoundary.entries().stream().anyMatch(event -> event.orderId() == boundaryOrderId));

        String otherEntityCode = "SOC-EVENT-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Adjustment event other entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        platform.setEntityTimeZone(ADMIN, otherEntityId, ENTITY_ZONE.getId());
        var otherEntityPage = sales.searchSubmittedOrderAdjustmentEvents(ADMIN, otherEntityId, eventDay, eventDay,
                endsAtExclusive, null, 0, 10);
        assertEquals(0, otherEntityPage.total());
        assertThrows(SecurityException.class, () -> sales.searchSubmittedOrderAdjustmentEvents(
                VIEWER, 1, eventDay, eventDay, endsAtExclusive, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> sales.searchSubmittedOrderAdjustmentEvents(
                ADMIN, 1, eventDay, eventDay, endsAtExclusive, null, 0, 101));

        var unchangedCohort = sales.searchSubmittedOrderCohort(ADMIN, 1, submittedOn, submittedOn,
                endsAtExclusive, null, 0, 10);
        var earlierOrder = unchangedCohort.entries().stream().filter(entry -> entry.orderId() == orderId)
                .findFirst().orElseThrow();
        assertEquals(4, earlierOrder.adjustments().size());
    }

    /** Submission status history shares the exact first-submission instant for as-of reads. */
    @Test
    void statusAtSubmissionCutoffIsNotShiftedByLaterClockReads() {
        LocalDate day = entityDay();
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long orderId = createOrder("SOC-CUTOFF-STATUS-" + suffix, BigDecimal.ONE);
        clock.tickOnRead(true);
        sales.submitOrder(ADMIN, 1, orderId);
        clock.tickOnRead(false);
        Instant submittedAt = jdbc.queryForObject("SELECT first_submitted_at FROM sales_order "
                + "WHERE entity_id = 1 AND id = ?", java.sql.Timestamp.class, orderId).toInstant();

        clock.set(submittedAt.plusSeconds(2));
        sales.cancelRemaining(ADMIN, 1, orderId, "Cancellation after submission cutoff.");
        var page = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, submittedAt, null, 0, 10);

        assertEquals(1, page.total());
        assertEquals(submittedAt, page.entries().getFirst().firstSubmittedAt());
        assertEquals(SalesOrderStatus.OPEN, page.entries().getFirst().status());
        assertTrue(page.entries().getFirst().adjustments().isEmpty());
    }

    /** The typed instant is converted through the entity zone; distinct currencies and entity scope remain intact. */
    @Test
    void cohortUsesEntityLocalDatesAndPreservesCurrencyAndEntityBoundaries() {
        Instant submittedAt = Instant.parse("2035-02-01T23:30:00Z");
        clock.set(submittedAt);
        LocalDate localDay = entityDay();
        LocalDate utcDay = submittedAt.atZone(ZoneOffset.UTC).toLocalDate();
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        long eurOrderId = createOrder("SOC-EUR-" + suffix, BigDecimal.ONE);
        long usdBookId = createPriceBook("USD", "DOLLAR");
        long usdOrderId = sales.createOrder(ADMIN, 1, "SOC-USD-" + suffix, accountId, usdBookId, localDay, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, eurOrderId);
        sales.submitOrder(ADMIN, 1, usdOrderId);

        var localPage = sales.searchSubmittedOrderCohort(ADMIN, 1, localDay, localDay, submittedAt, null, 0, 10);
        assertEquals(2, localPage.total());
        assertEquals(List.of("EUR", "USD"), localPage.entries().stream().map(entry -> entry.currency()).toList());
        var utcPage = sales.searchSubmittedOrderCohort(ADMIN, 1, utcDay, utcDay, submittedAt, null, 0, 10);
        assertEquals(0, utcPage.total());

        String otherEntityCode = "SOC-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Submitted cohort other entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        platform.setEntityTimeZone(ADMIN, otherEntityId, ENTITY_ZONE.getId());
        var otherEntityPage = sales.searchSubmittedOrderCohort(ADMIN, otherEntityId, localDay, localDay,
                submittedAt, null, 0, 10);
        assertEquals(0, otherEntityPage.total());
    }

    /** Data access is admin-only and every continuation token is bound to the exact request and expiry. */
    @Test
    void cohortAccessAndTokenInputsAreBounded() {
        LocalDate day = entityDay();
        Instant generatedAt = clock.instant();
        assertThrows(SecurityException.class,
                () -> sales.searchSubmittedOrderCohort(VIEWER, 1, day, day, generatedAt, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt, null, 1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> sales.searchSubmittedOrderCohort(ADMIN, 1, day.minusDays(366), day, generatedAt,
                        null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> sales.searchSubmittedOrderCohort(ADMIN, 1, day, day.plusDays(1), generatedAt,
                        null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt.plusSeconds(1),
                        null, 0, 10));

        var firstPage = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt, null, 0, 10);
        assertThrows(IllegalArgumentException.class,
                () -> sales.searchSubmittedOrderCohort(ADMIN, 1, day.minusDays(1), day, generatedAt,
                        firstPage.snapshotToken(), 0, 10));
        clock.set(generatedAt.plus(Duration.ofMinutes(31)));
        assertThrows(IllegalArgumentException.class,
                () -> sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, generatedAt,
                        firstPage.snapshotToken(), 0, 10));
    }

    /** Reads immutable origins in stable ID order without changing existing order or cohort reads. */
    @Test
    void orderOriginSnapshotsReturnStableOriginAndSubmissionEvidence() {
        LocalDate day = entityDay();
        long firstOrderId = createOrder("SOC-ORIGIN-FIRST-" + suffix, BigDecimal.ONE);
        sales.submitOrder(ADMIN, 1, firstOrderId);
        Instant firstSubmittedAt = clock.instant();
        clock.set(firstSubmittedAt.plusSeconds(5));
        long secondOrderId = createOrder("SOC-ORIGIN-SECOND-" + suffix, BigDecimal.ONE);
        sales.submitOrder(ADMIN, 1, secondOrderId);
        Instant secondSubmittedAt = clock.instant();
        long draftOrderId = createOrder("SOC-ORIGIN-DRAFT-" + suffix, BigDecimal.ONE);
        jdbc.update("UPDATE sales_order SET channel_origin = 'UNCLASSIFIED' WHERE entity_id = 1 AND id = ?",
                secondOrderId);

        var snapshots = sales.orderOriginSnapshots(VIEWER, 1,
                List.of(draftOrderId, secondOrderId, firstOrderId));

        assertEquals(List.of(firstOrderId, secondOrderId, draftOrderId),
                snapshots.stream().map(snapshot -> snapshot.orderId()).toList());
        assertEquals(SalesOrderChannelOrigin.DIRECT, snapshots.getFirst().channelOrigin());
        assertEquals(firstSubmittedAt, snapshots.getFirst().firstSubmittedAt());
        assertEquals(SalesOrderChannelOrigin.UNCLASSIFIED, snapshots.get(1).channelOrigin());
        assertEquals(secondSubmittedAt, snapshots.get(1).firstSubmittedAt());
        assertNull(snapshots.getLast().firstSubmittedAt());
        assertTrue(sales.orderOriginSnapshots(VIEWER, 1, List.of()).isEmpty());
        assertEquals("SOC-ORIGIN-FIRST-" + suffix, sales.order(VIEWER, 1, firstOrderId).reference());

        var existingCohort = sales.searchSubmittedOrderCohort(ADMIN, 1, day, day, clock.instant(), null, 0, 10);
        assertEquals(List.of(SalesOrderChannelOrigin.DIRECT, SalesOrderChannelOrigin.UNCLASSIFIED),
                existingCohort.entries().stream().map(entry -> entry.channelOrigin()).toList());
        assertEquals(firstSubmittedAt, existingCohort.entries().getFirst().firstSubmittedAt());
        assertEquals(secondSubmittedAt, existingCohort.entries().getLast().firstSubmittedAt());
    }

    /** Omits unknown and other-entity IDs so their existence cannot be inferred from this read. */
    @Test
    void orderOriginSnapshotsAreEntityScopedAndOmitUnknownIds() {
        long orderId = createOrder("SOC-ORIGIN-SCOPE-" + suffix, BigDecimal.ONE);
        String otherEntityCode = "SOC-ORIGIN-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Origin other entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();

        assertEquals(List.of(orderId), sales.orderOriginSnapshots(VIEWER, 1,
                List.of(Long.MAX_VALUE, orderId)).stream().map(snapshot -> snapshot.orderId()).toList());
        assertTrue(sales.orderOriginSnapshots(VIEWER, 1, List.of(Long.MAX_VALUE)).isEmpty());
        assertTrue(sales.orderOriginSnapshots(VIEWER, otherEntityId, List.of(orderId)).isEmpty());
    }

    /** Accepts 100 unique IDs and rejects invalid or over-cap batches before querying. */
    @Test
    void orderOriginSnapshotsValidateTheBatchLimitAndIdentifiers() {
        List<Long> maximumBatch = LongStream.range(1_000_000, 1_000_100).boxed().toList();
        assertTrue(sales.orderOriginSnapshots(VIEWER, 1, maximumBatch).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderOriginSnapshots(VIEWER, 1, LongStream.range(1_000_000, 1_000_101)
                        .boxed().toList()));
        assertThrows(IllegalArgumentException.class, () -> sales.orderOriginSnapshots(VIEWER, 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderOriginSnapshots(VIEWER, 1, java.util.Arrays.asList(1L, null)));
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderOriginSnapshots(VIEWER, 1, List.of(1L, 1L)));
        assertThrows(IllegalArgumentException.class,
                () -> sales.orderOriginSnapshots(VIEWER, 1, List.of(0L)));
    }

    private long createOrder(String reference, BigDecimal quantity) {
        return sales.createOrder(ADMIN, 1, reference, accountId, priceBookId, entityDay(), "DE",
                List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
    }

    private long createPriceBook(String currency, String codeSuffix) {
        long bookId = pricing.createPriceBook(ADMIN, 1, "SOC-BOOK-" + codeSuffix + "-" + suffix,
                "Submitted cohort " + currency + " book " + suffix, PricingChannel.B2C, currency, null,
                BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, bookId, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, bookId, PricingStatus.ACTIVE);
        if (currency.equals("USD")) {
            pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", currency,
                    BigDecimal.ZERO, BigDecimal.ZERO, null, "STANDARD");
        }
        return bookId;
    }

    private long createCheckoutOrder(String reference, LocalDate day) {
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SOC-WH-" + suffix,
                "Submitted cohort warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "SOC-RECEIPT-" + suffix, binId, day,
                "Submitted cohort checkout stock", List.of(new StockItemRequest(skuId, new BigDecimal("2"),
                        "EA", new BigDecimal("20.00"), null, null, List.of(), "Checkout stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long billingAddressId = crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                "1 Cohort billing " + suffix, "", "Berlin", "", "10115", "DE");
        long shippingAddressId = crm.createAddress(ADMIN, 1, accountId, AddressType.SHIPPING,
                "2 Cohort shipping " + suffix, "", "Berlin", "", "10117", "DE");
        SalesOrderAddressSnapshot billTo = addressSnapshot(billingAddressId);
        SalesOrderAddressSnapshot shipTo = addressSnapshot(shippingAddressId);
        var taxRule = pricing.taxRule(ADMIN, 1, "STANDARD", day);
        BigDecimal zero = new BigDecimal("0.00");
        var line = new SalesCheckoutOrderLineRequest(1, skuId, "SOC-SKU-" + suffix,
                "Submitted cohort checkout item " + suffix, "EA", new BigDecimal("1.000"),
                new BigDecimal("100.00"), new BigDecimal("100.00"), new BigDecimal("100.00"), zero, zero, zero,
                new BigDecimal("100.00"), new BigDecimal("20.00"), new BigDecimal("120.00"),
                new BigDecimal("100.00"), new BigDecimal("100.00"), new BigDecimal("100.00"), zero,
                new BigDecimal("100.00"), new BigDecimal("20.00"), new BigDecimal("120.00"),
                "STANDARD", taxRule.id(), taxRule.ratePercent(), false, "", "");
        var shipping = new SalesShippingSnapshot("STANDARD_DELIVERY", "DELIVERY", "No shipping charge",
                zero, zero, zero, zero, zero, zero, "STANDARD", taxRule.id(), taxRule.ratePercent(), false);
        var account = crm.account(ADMIN, 1, accountId);
        var request = new SalesCheckoutOrderRequest(700_000L + Long.parseLong(suffix), "admin", 1, accountId,
                account.reference(), account.name(), priceBookId, day, "EUR", "EUR", "EUR",
                new BigDecimal("1.00000000"), null, billTo, shipTo, shipping, List.of(line),
                new BigDecimal("100.00"), new BigDecimal("20.00"), new BigDecimal("120.00"),
                new BigDecimal("120.00"), new BigDecimal("100.00"), new BigDecimal("20.00"),
                new BigDecimal("120.00"), new BigDecimal("120.00"));
        return sales.createOrderFromCheckout(ADMIN, 1, reference, request);
    }

    private SalesOrderAddressSnapshot addressSnapshot(long addressId) {
        var address = crm.addresses(ADMIN, 1, accountId).stream()
                .filter(candidate -> candidate.id() == addressId).findFirst().orElseThrow();
        return new SalesOrderAddressSnapshot(address.id(), address.revision(), address.line1(), address.line2(),
                address.city(), address.region(), address.postalCode(), address.countryCode());
    }

    private LocalDate entityDay() {
        return clock.instant().atZone(ENTITY_ZONE).toLocalDate();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SalesClockConfiguration {
        @Bean(name = "salesClock")
        AdjustableClock salesClock() {
            return TEST_CLOCK;
        }
    }

    static class AdjustableClock extends Clock {
        private final AtomicReference<Instant> current = new AtomicReference<>(TEST_START);
        private final AtomicBoolean tickOnRead = new AtomicBoolean();

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return tickOnRead.get() ? current.getAndUpdate(instant -> instant.plusNanos(1)) : current.get();
        }

        void set(Instant instant) {
            current.set(instant);
        }

        void tickOnRead(boolean enabled) {
            tickOnRead.set(enabled);
        }
    }
}