// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivableSalesInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesShippingCharge;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutRequest;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Independently verifies captured checkout invoicing through public module APIs only. */
@SpringBootTest(classes = CheckoutWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
        "spring.datasource.url=jdbc:h2:mem:checkout_captured_invoice_independent_qa;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration,"
                + "classpath:META-INF/kitchensink/service/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
                + "classpath:META-INF/kitchensink/workflow/db/migration",
        "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=true",
        "spring.aop.proxy-target-class=false"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CheckoutCapturedInvoiceIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.now(Clock.systemUTC()).minusDays(7);
    private static final String FISCAL_PERIOD = "FY" + Integer.toString(DATE.getYear()).substring(2);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private AccountingService accounting;
    @Autowired private CatalogService catalog;
    @Autowired private CheckoutWorkflowService checkoutWorkflow;
    @Autowired private CrmService crm;
    @Autowired private FulfillmentService fulfillment;
    @Autowired private InventoryService inventory;
    @Autowired private PlatformService platform;
    @Autowired private PricingService pricing;
    @Autowired private ReceivablesService receivables;
    @Autowired private SalesService sales;
    @Autowired private StorefrontService storefront;

    private Fixture fixture;

    /** Public fixture identifiers for one checkout-to-invoice scenario. */
    private record Fixture(String suffix, long accountId, long skuId, long priceBookId, String taxCategory,
                           String couponCode, long billToAddressId, long shipToAddressId) {}

    /** A consumed checkout order together with its confirmed fulfillment shipment. */
    private record FulfilledOrder(long orderId, long shipmentId) {}

    /** Installs one class-wide source-to-functional-currency observation for all checkout fixtures. */
    @BeforeAll
    void setUpFxRate() {
        pricing.setFxRate(ADMIN, ENTITY_ID, "USD", "EUR", DATE.minusDays(2), new BigDecimal("0.90000000"));
    }

    /** Creates deterministic public-API fixtures and clears the per-persona cart before each scenario. */
    @BeforeEach
    void setUp() {
        String suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .noneMatch(period -> period.name().equals(FISCAL_PERIOD))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, FISCAL_PERIOD, LocalDate.of(DATE.getYear(), 1, 1),
                    LocalDate.of(DATE.getYear(), 12, 31));
        }
        for (var line : storefront.cart(ADMIN, ENTITY_ID).lines()) {
            storefront.removeCartLine(ADMIN, ENTITY_ID, line.item().skuId());
        }

        String customerCode = "QA-CAP-CUSTOMER-" + suffix;
        long accountId = crm.createAccount(ADMIN, ENTITY_ID, customerCode, "Captured invoice customer " + suffix,
                AccountType.ORGANIZATION, null, customerCode + "-ID", null);
        crm.setCreditStatus(ADMIN, ENTITY_ID, accountId, CreditStatus.APPROVED);
        long billToAddressId = crm.createAddress(ADMIN, ENTITY_ID, accountId, AddressType.BILLING,
                "1 Billing Street " + suffix, "", "Berlin", "", "10115", "DE");
        long shipToAddressId = crm.createAddress(ADMIN, ENTITY_ID, accountId, AddressType.SHIPPING,
                "2 Shipping Street " + suffix, "", "Berlin", "", "10117", "DE");

        String family = "QA-CAP-FAMILY-" + suffix;
        String category = "QA-CAP-CATEGORY-" + suffix;
        String unitCode = "Q" + suffix;
        String skuCode = "QA-CAP-SKU-" + suffix;
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Captured invoice family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Captured invoice category " + suffix, null);
        catalog.createUnit(ADMIN, ENTITY_ID, unitCode, "Captured invoice each " + suffix, "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, skuCode, "Captured invoice product " + suffix,
                family, category, unitCode, TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, ENTITY_ID, "QA-CAP-PUB-" + suffix,
                "Captured invoice publication " + suffix, CatalogChannel.B2C);
        catalog.includeSku(ADMIN, ENTITY_ID, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, ENTITY_ID, publicationId, PublicationStatus.ACTIVE);

        String taxCategory = "QA-CAP-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Captured invoice VAT " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20.0000"), false,
                DATE.minusDays(1), DATE.plusYears(1));
        long priceBookId = pricing.createPriceBook(ADMIN, ENTITY_ID, "QA-CAP-BOOK-" + suffix,
                "Captured invoice price book " + suffix, PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, ENTITY_ID, priceBookId, skuId, new BigDecimal("25.00"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, ENTITY_ID, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, ENTITY_ID, PricingChannel.B2C, "DE", "USD",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, taxCategory);
        long promotionId = pricing.createPromotion(ADMIN, ENTITY_ID, "QA-CAP-PROMO-" + suffix,
                "Captured invoice promotion " + suffix, skuId, DiscountKind.PERCENT,
                new BigDecimal("10.00"), 10, true, DATE, DATE);
        pricing.changePromotionStatus(ADMIN, ENTITY_ID, promotionId, PricingStatus.ACTIVE);
        String couponCode = "QA-CAP-COUPON-" + suffix;
        long couponId = pricing.createCoupon(ADMIN, ENTITY_ID, couponCode, "Captured invoice coupon " + suffix,
                DiscountKind.FIXED, new BigDecimal("5.00"), DATE, DATE);
        pricing.changeCouponStatus(ADMIN, ENTITY_ID, couponId, PricingStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, "QA-CAP-WH-" + suffix,
                "Captured invoice warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "MAIN", "Captured invoice main bin");
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, "QA-CAP-RCPT-" + suffix, binId, DATE,
                "Captured invoice stock fixture", List.of(new StockItemRequest(skuId, new BigDecimal("10.000000"),
                        unitCode, new BigDecimal("4.00"), null, null, List.of(), "Captured invoice test stock")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);
        fixture = new Fixture(suffix, accountId, skuId, priceBookId, taxCategory, couponCode,
                billToAddressId, shipToAddressId);
    }


    /** Promotions, coupon, FX and shipping in the immutable checkout are retained through invoice and ledger. */
    @Test
    void capturedCheckoutDiscountFxAndShippingMatchInvoiceAndLedger() {
        StorefrontCheckoutSource source = approvedCheckout("MAIN", fixture.priceBookId(), fixture.couponCode(),
                new BigDecimal("2"));
        var sourceLine = source.lines().getFirst();
        assertEquals("USD", source.sourceCurrency());
        assertEquals("EUR", source.currency());
        assertEquals("EUR", source.functionalCurrency());
        assertEquals(new BigDecimal("0.90000000"), source.fxRate());
        assertEquals(new BigDecimal("5.00"), sourceLine.sourcePromotionDiscount());
        assertEquals(new BigDecimal("5.00"), sourceLine.sourceCouponDiscount());
        assertEquals(new BigDecimal("40.00"), sourceLine.sourceNetAmount());
        assertEquals(new BigDecimal("8.00"), sourceLine.sourceTaxAmount());
        assertEquals(new BigDecimal("36.00"), sourceLine.netAmount());
        assertEquals(new BigDecimal("7.20"), sourceLine.taxAmount());
        assertEquals(new BigDecimal("43.20"), sourceLine.grossAmount());
        assertEquals(new BigDecimal("1.80"), source.shipping().netAmount());
        assertEquals(new BigDecimal("0.36"), source.shipping().taxAmount());
        assertEquals(new BigDecimal("2.16"), source.shipping().grossAmount());
        assertEquals(new BigDecimal("45.36"), source.total());

        assertEquals(source, storefront.checkoutSource(ADMIN, ENTITY_ID, source.checkoutId()));
        FulfilledOrder order = consumeAndShip(source, "MAIN");
        var salesLine = sales.order(VIEWER, ENTITY_ID, order.orderId()).lines().getFirst();
        assertEquals(sourceLine.netAmount(), salesLine.netAmount());
        assertEquals(sourceLine.taxAmount(), salesLine.taxAmount());
        assertEquals(sourceLine.grossAmount(), salesLine.grossAmount());

        var capturedLine = capturedLine(source, order.shipmentId(), sourceLine.quantity(), sourceLine.netAmount(),
                sourceLine.taxAmount(), sourceLine.grossAmount());
        String invoiceReference = "QA-CAP-INVOICE-" + fixture.suffix();
        String sourceKey = "QA-CAP-INVOICE-KEY-" + fixture.suffix();
        long invoiceId = receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, ENTITY_ID, invoiceReference,
                sourceKey, order.orderId(), DATE, List.of(capturedLine), shipping(source));
        assertEquals(invoiceId, receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, ENTITY_ID,
                invoiceReference, sourceKey, order.orderId(), DATE, List.of(capturedLine), shipping(source)));

        var draft = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertEquals(new BigDecimal("37.80"), draft.netAmount());
        assertEquals(new BigDecimal("7.56"), draft.taxAmount());
        assertEquals(source.total(), draft.grossAmount());
        assertEquals(sourceLine.netAmount(), draft.lines().getFirst().netAmount());
        assertEquals(sourceLine.taxAmount(), draft.lines().getFirst().taxAmount());
        assertEquals(sourceLine.grossAmount(), draft.lines().getFirst().grossAmount());
        assertEquals(source.shipping().netAmount(), draft.lines().getLast().netAmount());
        assertEquals(source.shipping().taxAmount(), draft.lines().getLast().taxAmount());
        assertEquals(source.shipping().grossAmount(), draft.lines().getLast().grossAmount());

        var beforePosting = accounting.trialBalance(VIEWER, ENTITY_ID, DATE);
        receivables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        var posted = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertNotNull(posted.journalId());
        assertEquals(source.total(), posted.openBalance());
        assertLedgerDelta(beforePosting, accounting.trialBalance(VIEWER, ENTITY_ID, DATE), source.total(),
                new BigDecimal("37.80"), new BigDecimal("7.56"));
    }

    /** Partial invoices allocate the final cent once and reject retries, excess quantity and foreign entities. */
    @Test
    void partialCapturedInvoicesPreserveRoundingResidueAndRejectOverbilling() {
        String partialCouponCode = "QA-CAP-COUPON-RESIDUE-" + fixture.suffix();
        long partialCouponId = pricing.createCoupon(ADMIN, ENTITY_ID, partialCouponCode,
                "Captured invoice rounding coupon " + fixture.suffix(), DiscountKind.FIXED,
                new BigDecimal("4.99"), DATE, DATE);
        pricing.changeCouponStatus(ADMIN, ENTITY_ID, partialCouponId, PricingStatus.ACTIVE);
        StorefrontCheckoutSource source = approvedCheckout("PARTIAL", fixture.priceBookId(), partialCouponCode,
                new BigDecimal("2"));
        var sourceLine = source.lines().getFirst();
        assertEquals(new BigDecimal("4.99"), sourceLine.sourceCouponDiscount());
        assertEquals(new BigDecimal("40.01"), sourceLine.sourceNetAmount());
        assertEquals(new BigDecimal("36.01"), sourceLine.netAmount());
        assertEquals(new BigDecimal("7.20"), sourceLine.taxAmount());
        assertEquals(new BigDecimal("45.37"), source.total());

        FulfilledOrder order = consumeAndShip(source, "PARTIAL");
        ReceivableSalesShippingCharge shippingPart = new ReceivableSalesShippingCharge(source.currency(),
                new BigDecimal("0.90"), new BigDecimal("0.18"), new BigDecimal("1.08"),
                source.shipping().taxCategory(), source.shipping().taxRuleId(),
                source.shipping().taxRatePercent(), source.shipping().taxInclusive());
        var firstLine = capturedLine(source, order.shipmentId(), BigDecimal.ONE,
                new BigDecimal("18.01"), new BigDecimal("3.60"), new BigDecimal("21.61"));
        var secondLine = capturedLine(source, order.shipmentId(), BigDecimal.ONE,
                new BigDecimal("18.00"), new BigDecimal("3.60"), new BigDecimal("21.60"));
        String firstReference = "QA-CAP-PART-1-" + fixture.suffix();
        String firstKey = "QA-CAP-PART-1-KEY-" + fixture.suffix();
        long firstInvoiceId = receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, ENTITY_ID,
                firstReference, firstKey, order.orderId(), DATE, List.of(firstLine), shippingPart);
        assertEquals(firstInvoiceId, receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, ENTITY_ID,
                firstReference, firstKey, order.orderId(), DATE, List.of(firstLine), shippingPart));
        var changedLine = capturedLine(source, order.shipmentId(), BigDecimal.ONE,
                new BigDecimal("18.02"), new BigDecimal("3.60"), new BigDecimal("21.62"));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, ENTITY_ID, firstReference, firstKey, order.orderId(), DATE,
                List.of(changedLine), shippingPart));

        var beforePosting = accounting.trialBalance(VIEWER, ENTITY_ID, DATE);
        receivables.postInvoice(ADMIN, ENTITY_ID, firstInvoiceId);
        String secondReference = "QA-CAP-PART-2-" + fixture.suffix();
        long secondInvoiceId = receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, ENTITY_ID,
                secondReference, secondReference + "-KEY", order.orderId(), DATE,
                List.of(secondLine), shippingPart);
        receivables.postInvoice(ADMIN, ENTITY_ID, secondInvoiceId);

        var firstInvoice = receivables.invoice(VIEWER, ENTITY_ID, firstInvoiceId);
        var secondInvoice = receivables.invoice(VIEWER, ENTITY_ID, secondInvoiceId);
        assertEquals(new BigDecimal("22.69"), firstInvoice.grossAmount());
        assertEquals(new BigDecimal("22.68"), secondInvoice.grossAmount());
        assertEquals(source.total(), firstInvoice.grossAmount().add(secondInvoice.grossAmount()));
        assertEquals(new BigDecimal("2.000000"), sales.order(VIEWER, ENTITY_ID, order.orderId())
                .lines().getFirst().invoicedQuantity());
        assertLedgerDelta(beforePosting, accounting.trialBalance(VIEWER, ENTITY_ID, DATE), source.total(),
                new BigDecimal("37.81"), new BigDecimal("7.56"));

        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, ENTITY_ID, "QA-CAP-OVER-" + fixture.suffix(), "QA-CAP-OVER-KEY-" + fixture.suffix(),
                order.orderId(), DATE, List.of(firstLine), shippingPart));
        String otherEntityCode = "QA-OTHER-" + fixture.suffix();
        platform.createLegalEntity(ADMIN, otherEntityCode, "Captured invoice foreign entity", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> receivables.invoice(ADMIN, otherEntityId, firstInvoiceId));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, otherEntityId, "QA-CAP-FOREIGN-" + fixture.suffix(),
                "QA-CAP-FOREIGN-KEY-" + fixture.suffix(), order.orderId(), DATE,
                List.of(firstLine), shippingPart));
    }

    /** The ordinary Sales invoice API continues to use its own Sales order price and tax snapshots. */
    @Test
    void ordinarySalesInvoiceStillUsesSalesOrderSnapshots() {
        long euroBookId = pricing.createPriceBook(ADMIN, ENTITY_ID, "QA-CAP-EUR-BOOK-" + fixture.suffix(),
                "Ordinary invoice control book " + fixture.suffix(), PricingChannel.B2C, "EUR", null,
                BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, ENTITY_ID, euroBookId, fixture.skuId(), new BigDecimal("70.00"),
                fixture.taxCategory());
        pricing.changePriceBookStatus(ADMIN, ENTITY_ID, euroBookId, PricingStatus.ACTIVE);
        long orderId = sales.createOrder(ADMIN, ENTITY_ID, "QA-CAP-ORD-SO-" + fixture.suffix(),
                fixture.accountId(), euroBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(fixture.skuId(), BigDecimal.ONE,
                        new BigDecimal("70.00"), "Ordinary Sales invoice control")));
        sales.submitOrder(ADMIN, ENTITY_ID, orderId);
        long reservationId = sales.reserveLine(ADMIN, ENTITY_ID, orderId, 1,
                "QA-CAP-ORD-RES-" + fixture.suffix(), BigDecimal.ONE, DATE, null, null);
        long shipmentId = ship(orderId, reservationId, BigDecimal.ONE, "ORDINARY");
        var orderLine = sales.order(VIEWER, ENTITY_ID, orderId).lines().getFirst();
        long invoiceId = receivables.createSalesInvoice(ADMIN, ENTITY_ID,
                "QA-CAP-ORD-INV-" + fixture.suffix(), "QA-CAP-ORD-KEY-" + fixture.suffix(), orderId,
                DATE, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, shipmentId)));
        var invoice = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        assertEquals(orderLine.netAmount(), invoice.netAmount());
        assertEquals(orderLine.taxAmount(), invoice.taxAmount());
        assertEquals(orderLine.grossAmount(), invoice.grossAmount());
        assertEquals(ReceivableInvoiceStatus.DRAFT, invoice.status());
        receivables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, ENTITY_ID, invoiceId).status());
    }

    /** Creates an approved immutable Storefront checkout using only its public command. */
    private StorefrontCheckoutSource approvedCheckout(String key, long priceBookId, String couponCode,
                                                       BigDecimal quantity) {
        storefront.setCartQuantity(ADMIN, ENTITY_ID, fixture.skuId(), quantity);
        StorefrontCheckoutRequest request = new StorefrontCheckoutRequest(fixture.accountId(), priceBookId,
                couponCode, "EUR", DATE, fixture.billToAddressId(), 1, fixture.shipToAddressId(), 1,
                "STANDARD_DELIVERY");
        return storefront.simulateCheckout(ADMIN, ENTITY_ID,
                "QA-CAP-CHECKOUT-" + fixture.suffix() + "-" + key, request, StorefrontPaymentOutcome.APPROVED);
    }

    /** Consumes the source through Workflow and ships its reserved Sales quantity through Fulfillment. */
    private FulfilledOrder consumeAndShip(StorefrontCheckoutSource source, String key) {
        long orderId = checkoutWorkflow.consumeApprovedCheckout(ADMIN, ENTITY_ID, source.checkoutId(),
                "QA-CAP-SO-" + fixture.suffix() + "-" + key).salesOrderId();
        long reservationId = sales.reservations(ADMIN, ENTITY_ID, orderId).getFirst().id();
        long shipmentId = ship(orderId, reservationId, source.lines().getFirst().quantity(), key);
        return new FulfilledOrder(orderId, shipmentId);
    }

    /** Picks, packs and confirms one reservation using public Fulfillment operations. */
    private long ship(long orderId, long reservationId, BigDecimal quantity, String key) {
        long waveId = fulfillment.createPickWave(ADMIN, ENTITY_ID, "QA-CAP-WAVE-" + fixture.suffix() + "-" + key,
                orderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, ENTITY_ID, waveId);
        fulfillment.recordPick(ADMIN, ENTITY_ID, waveId, 1, quantity);
        long shipmentId = fulfillment.createShipment(ADMIN, ENTITY_ID,
                "QA-CAP-SHIP-" + fixture.suffix() + "-" + key, waveId,
                "Captured invoice customer", "1 Example Street", "Berlin", "10115", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, ENTITY_ID, shipmentId,
                "QA-CAP-PARCEL-" + fixture.suffix() + "-" + key, "Carton", BigDecimal.ONE,
                new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, ENTITY_ID, shipmentId, parcelId, 1, quantity);
        long rateId = fulfillment.simulateRates(ADMIN, ENTITY_ID, shipmentId,
                "QA-CAP-RATE-" + fixture.suffix() + "-" + key).getFirst().id();
        fulfillment.selectRate(ADMIN, ENTITY_ID, shipmentId, rateId);
        fulfillment.markPacked(ADMIN, ENTITY_ID, shipmentId);
        fulfillment.confirmShipment(ADMIN, ENTITY_ID, shipmentId, DATE);
        return shipmentId;
    }

    /** Maps immutable checkout line evidence to one captured Sales invoice line request. */
    private static ReceivableSalesInvoiceLine capturedLine(StorefrontCheckoutSource source, long shipmentId,
                                                           BigDecimal quantity, BigDecimal net, BigDecimal tax,
                                                           BigDecimal gross) {
        return new ReceivableSalesInvoiceLine(source.lines().getFirst().lineNumber(), quantity, shipmentId,
                net, tax, gross);
    }

    /** Maps the checkout's immutable shipping amounts and tax evidence to Receivables. */
    private static ReceivableSalesShippingCharge shipping(StorefrontCheckoutSource source) {
        var snapshot = source.shipping();
        return new ReceivableSalesShippingCharge(source.currency(), snapshot.netAmount(), snapshot.taxAmount(),
                snapshot.grossAmount(), snapshot.taxCategory(), snapshot.taxRuleId(), snapshot.taxRatePercent(),
                snapshot.taxInclusive());
    }

    /** Asserts the invoice journal's exact net ledger deltas for receivables, revenue and output tax. */
    private void assertLedgerDelta(List<TrialBalanceRow> before, List<TrialBalanceRow> after,
                                   BigDecimal gross, BigDecimal net, BigDecimal tax) {
        long receivableId = accounting.requireMappedAccount(VIEWER, ENTITY_ID,
                AccountRole.ACCOUNTS_RECEIVABLE).id();
        long revenueId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, AccountRole.REVENUE).id();
        long taxId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, AccountRole.OUTPUT_VAT).id();
        assertEquals(gross, balance(after, receivableId, true).subtract(balance(before, receivableId, true)));
        assertEquals(net, balance(after, revenueId, false).subtract(balance(before, revenueId, false)));
        assertEquals(tax, balance(after, taxId, false).subtract(balance(before, taxId, false)));
    }

    /** Reads one account's debit- or credit-normal balance from a public trial-balance snapshot. */
    private static BigDecimal balance(List<TrialBalanceRow> rows, long accountId, boolean debit) {
        return rows.stream().filter(row -> row.accountId() == accountId)
                .map(row -> debit ? row.debitBalance() : row.creditBalance()).findFirst().orElse(BigDecimal.ZERO);
    }
}