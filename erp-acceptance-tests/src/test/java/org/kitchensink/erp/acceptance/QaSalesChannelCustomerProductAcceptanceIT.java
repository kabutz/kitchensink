// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableDebitLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReport;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReportRequest;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeDimension;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeGroup;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeReport;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeStatus;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceDimension;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceGroup;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceReport;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceStatus;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnDimension;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnGroup;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnStatus;
import org.kitchensink.erp.reporting.api.SalesReportRatioStatus;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutRequest;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Independently reconciles Sales report measures through integrated public owner-module APIs. */
class QaSalesChannelCustomerProductAcceptanceIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final ZoneId PRIMARY_ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDate BASE_DATE = LocalDate.now(PRIMARY_ZONE);
    private static final LocalDate FISCAL_START = BASE_DATE.minusDays(20);
    private static final LocalDate FISCAL_END = BASE_DATE.plusDays(30);
    private static final LocalDate RANGE_START = BASE_DATE.minusDays(15);
    private static final LocalDate SUBMISSION_DATE = BASE_DATE.minusDays(10);
    private static final LocalDate SHIPMENT_DATE = BASE_DATE.minusDays(9);
    private static final LocalDate INVOICE_DATE = BASE_DATE.minusDays(8);
    private static final LocalDate RETURN_DATE = BASE_DATE;
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final String UNIT = "KS1421-EA";
    private static final String TAX_CATEGORY = "KS1421-VAT20";

    @Test
    void reconcilesWorkedExampleAndKeepsSourceDatesCurrenciesEntitiesAndPagesSeparate(@TempDir Path temporary)
            throws ClassNotFoundException {
        addReportingModuleRead();
        MutableTestClock clock = new MutableTestClock(instant(SUBMISSION_DATE, 9), ZoneOffset.UTC);
        try (ConfigurableApplicationContext context = startDatabase(temporary.resolve("sales-channel-customer-product"),
                clock)) {
            PlatformService platform = context.getBean(PlatformService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            CatalogService catalog = context.getBean(CatalogService.class);
            CrmService crm = context.getBean(CrmService.class);
            FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
            InventoryService inventory = context.getBean(InventoryService.class);
            PricingService pricing = context.getBean(PricingService.class);
            ReceivablesService receivables = context.getBean(ReceivablesService.class);
            ReportingService reporting = context.getBean(ReportingService.class);
            SalesService sales = context.getBean(SalesService.class);
            StorefrontService storefront = context.getBean(StorefrontService.class);
            CheckoutWorkflowService checkoutWorkflow = context.getBean(CheckoutWorkflowService.class);

            PrimaryFixture primary = createPrimaryFixture(platform, accounting, catalog, crm, inventory, pricing,
                    storefront, checkoutWorkflow, sales, clock);
            SecondaryFixture secondary = createSecondaryFixture(platform, catalog, crm, pricing, sales, clock);

            clock.setInstant(instant(SHIPMENT_DATE, 10));
            long storefrontShipmentId = shipOrder(fulfillment, sales, primary.entityId(), primary.storeOrderId(),
                    TWO, "KS1421-STORE", SHIPMENT_DATE);
            clock.setInstant(instant(INVOICE_DATE, 9));
            long storefrontInvoiceId = postInvoice(receivables, primary.entityId(), "KS1421-INV-STORE",
                    "KS1421-SOURCE-STORE", primary.storeOrderId(), storefrontShipmentId, TWO);

            clock.setInstant(instant(SUBMISSION_DATE, 10));
            long directOrderId = sales.createOrder(ADMIN, primary.entityId(), "KS1421-SO-DIRECT",
                    primary.directCustomerId(), primary.eurPriceBookId(), SUBMISSION_DATE, "DE",
                    List.of(new SalesOrderLineRequest(primary.blueSkuId(), new BigDecimal("8"), null, null)));
            sales.submitOrder(ADMIN, primary.entityId(), directOrderId);
            clock.setInstant(instant(SHIPMENT_DATE, 11));
            long directReservationId = sales.reserveLine(ADMIN, primary.entityId(), directOrderId, 1,
                    "KS1421-DIRECT-RESERVATION", new BigDecimal("8"), SHIPMENT_DATE, null, null);
            long directShipmentId = createPackedShipment(fulfillment, primary.entityId(), directOrderId,
                    directReservationId, new BigDecimal("8"), "KS1421-DIRECT-WAVE",
                    "KS1421-DIRECT-SHIPMENT", "KS1421-DIRECT-PARCEL");
            fulfillment.confirmShipment(ADMIN, primary.entityId(), directShipmentId, SHIPMENT_DATE);
            clock.setInstant(instant(INVOICE_DATE, 10));
            long directInvoiceId = postInvoice(receivables, primary.entityId(), "KS1421-INV-DIRECT",
                    "KS1421-SOURCE-DIRECT", directOrderId, directShipmentId, new BigDecimal("8"));

            clock.setInstant(instant(SUBMISSION_DATE, 12));
            long usdOrderId = sales.createOrder(ADMIN, primary.entityId(), "KS1421-SO-USD",
                    primary.storeCustomerId(), primary.usdPriceBookId(), SUBMISSION_DATE, "DE",
                    List.of(new SalesOrderLineRequest(primary.redSkuId(), ONE, null, null)));
            sales.submitOrder(ADMIN, primary.entityId(), usdOrderId);

            clock.setInstant(instant(RETURN_DATE, 10));
            long returnAuthorizationId = sales.requestReturn(ADMIN, primary.entityId(), primary.storeOrderId(),
                    "KS1421-RETURN-ONE", "KS1421-RETURN-KEY-ONE", "One physically received red item",
                    List.of(new SalesReturnLineRequest(1, ONE)));
            sales.decideReturn(ADMIN, primary.entityId(), returnAuthorizationId, true, "Approved for receipt");
            long receiptId = fulfillment.receiveReturn(ADMIN, primary.entityId(), "KS1421-RECEIPT-ONE",
                    returnAuthorizationId, List.of(new ReturnLineRequest(1, ONE)));
            assertTrue(receiptId > 0);
            LocalDate returnDate = fulfillment.returnDocument(ADMIN, primary.entityId(), receiptId)
                    .receivedAt().atZone(PRIMARY_ZONE).toLocalDate();
            LocalDate creditDate = returnDate.plusDays(1);
            LocalDate debitDate = returnDate.plusDays(3);
            LocalDate reversalDate = returnDate.plusDays(5);
            LocalDate emptyDate = returnDate.plusDays(6);
            LocalDate reportDate = returnDate.plusDays(7);
            Instant reportAsOf = instant(reportDate, 12);

            clock.setInstant(instant(creditDate, 10));
            long creditId = receivables.createCreditNote(ADMIN, primary.entityId(), "KS1421-CREDIT-RED",
                    "KS1421-CREDIT-KEY", storefrontInvoiceId, creditDate,
                    List.of(new ReceivableCreditLineRequest(1, ONE)));
            receivables.postCreditNote(ADMIN, primary.entityId(), creditId);

            clock.setInstant(instant(debitDate, 10));
            long debitId = receivables.createDebitNote(ADMIN, primary.entityId(), "KS1421-DEBIT-BLUE",
                    "KS1421-DEBIT-KEY", directInvoiceId, debitDate,
                    List.of(new ReceivableDebitLineRequest(1, ONE)));
            receivables.postDebitNote(ADMIN, primary.entityId(), debitId);

            clock.setInstant(instant(reversalDate, 10));
            var debitNote = receivables.debitNote(ADMIN, primary.entityId(), debitId);
            assertNotNull(debitNote.journalId());
            accounting.reverseJournal(ADMIN, primary.entityId(), debitNote.journalId(), "KS1421-REV-DEBIT",
                    reversalDate, "Reverse the posted debit in its own reporting period");

            clock.setInstant(reportAsOf);
            SalesChannelCustomerProductReport workedExample = report(reporting, primary.entityId(), RANGE_START,
                    debitDate, 0, 100);
            assertEquals(reportAsOf, workedExample.generatedAt());
            assertWorkedExample(workedExample, primary, debitDate);

            SalesPostedInvoiceReport invoiceDay = report(reporting, primary.entityId(), INVOICE_DATE,
                    INVOICE_DATE, 0, 100).postedInvoiceSales();
            assertEquals(SalesPostedInvoiceStatus.CALCULATED, invoiceDay.status());
            assertMoney("180.00", postedCurrency(invoiceDay, "EUR").metrics().postedNetSales());
            assertEquals(2, postedCurrency(invoiceDay, "EUR").postedInvoiceCount());

            SalesChannelCustomerProductReport returnDay = report(reporting, primary.entityId(), returnDate,
                    returnDate, 0, 100);
            assertEquals(SalesPostedInvoiceStatus.NO_ACTIVITY, returnDay.postedInvoiceSales().status());
            assertEquals(SalesReceivedReturnStatus.CALCULATED, returnDay.receivedReturns().status());
            assertEquals(1, returnDay.receivedReturns().receivedReturnCount());
            assertMoney("1.00", receivedGroup(returnDay, SalesReceivedReturnDimension.PRODUCT,
                    Long.toString(primary.redSkuId())).receivedQuantity());

            SalesPostedInvoiceReport creditDay = report(reporting, primary.entityId(), creditDate,
                    creditDate, 0, 100).postedInvoiceSales();
            assertEquals(0, postedCurrency(creditDay, "EUR").postedInvoiceCount());
            assertMoney("50.00", postedCurrency(creditDay, "EUR").metrics().postedCreditNetAmount());
            assertMoney("-50.00", postedCurrency(creditDay, "EUR").metrics().postedNetSales());

            SalesPostedInvoiceReport debitDay = report(reporting, primary.entityId(), debitDate,
                    debitDate, 0, 100).postedInvoiceSales();
            assertMoney("10.00", postedCurrency(debitDay, "EUR").metrics().postedDebitNetAmount());
            assertMoney("10.00", postedCurrency(debitDay, "EUR").metrics().postedNetSales());

            SalesPostedInvoiceReport reversalDay = report(reporting, primary.entityId(), reversalDate,
                    reversalDate, 0, 100).postedInvoiceSales();
            assertEquals(SalesPostedInvoiceStatus.CALCULATED, reversalDay.status());
            assertEquals(0, postedCurrency(reversalDay, "EUR").postedInvoiceCount());
            assertMoney("-10.00", postedCurrency(reversalDay, "EUR").metrics().reversalNetAmountEffect());
            assertMoney("-10.00", postedCurrency(reversalDay, "EUR").metrics().postedNetSales());

            SalesChannelCustomerProductReport emptyDay = report(reporting, primary.entityId(), emptyDate,
                    emptyDate, 0, 100);
            assertEquals(SalesOrderIntakeStatus.NO_ACTIVITY, emptyDay.orderIntake().status());
            assertEquals(0, emptyDay.orderIntake().submittedOrderCount());
            assertTrue(emptyDay.orderIntake().currencyTotals().isEmpty());
            assertEquals(SalesPostedInvoiceStatus.NO_ACTIVITY, emptyDay.postedInvoiceSales().status());
            assertTrue(emptyDay.postedInvoiceSales().currencyTotals().isEmpty());
            assertEquals(SalesReceivedReturnStatus.NO_ACTIVITY, emptyDay.receivedReturns().status());
            assertEquals(0, emptyDay.receivedReturns().receivedReturnCount());

            SalesChannelCustomerProductReport secondaryReport = report(reporting, secondary.entityId(), RANGE_START,
                    debitDate, 0, 100);
            assertEquals(1, secondaryReport.orderIntake().submittedOrderCount());
            assertMoney("27.00", intakeCurrency(secondaryReport.orderIntake(), "USD")
                    .metrics().submittedOrderNetAmount());
            assertEquals(SalesPostedInvoiceStatus.NO_ACTIVITY, secondaryReport.postedInvoiceSales().status());
            assertFalse(workedExample.orderIntake().groups().stream()
                    .anyMatch(group -> group.dimension() == SalesOrderIntakeDimension.CUSTOMER
                            && group.dimensionId().equals(Long.toString(secondary.customerId()))));
            assertFalse(workedExample.orderIntake().groups().stream()
                    .anyMatch(group -> group.dimension() == SalesOrderIntakeDimension.PRODUCT
                            && group.dimensionId().equals(Long.toString(secondary.skuId()))));

            SalesChannelCustomerProductReport firstPage = report(reporting, primary.entityId(), RANGE_START,
                    reportDate, 0, 1);
            assertTrue(firstPage.orderIntake().hasNext());
            assertTrue(firstPage.postedInvoiceSales().hasNext());
            assertEquals(3, firstPage.orderIntake().submittedOrderCount());
            assertEquals(1, firstPage.receivedReturns().receivedReturnCount());

            clock.setInstant(reportAsOf.plusSeconds(30));
            long lateCustomerId = createCustomer(crm, primary.entityId(), "KS1421-LATE-CUSTOMER",
                    "KS1421-LATE-ACCOUNT-ID", "Late customer excluded by the source cutoff");
            long lateOrderId = sales.createOrder(ADMIN, primary.entityId(), "KS1421-SO-LATE", lateCustomerId,
                    primary.usdPriceBookId(), reportDate, "DE",
                    List.of(new SalesOrderLineRequest(primary.redSkuId(), ONE, null, null)));
            sales.submitOrder(ADMIN, primary.entityId(), lateOrderId);

            long lateReturnAuthorizationId = sales.requestReturn(ADMIN, primary.entityId(), primary.storeOrderId(),
                    "KS1421-RETURN-LATE", "KS1421-RETURN-KEY-LATE", "Receipt after the report cutoff",
                    List.of(new SalesReturnLineRequest(1, ONE)));
            sales.decideReturn(ADMIN, primary.entityId(), lateReturnAuthorizationId, true,
                    "Approved after the report cutoff");
            fulfillment.receiveReturn(ADMIN, primary.entityId(), "KS1421-RECEIPT-LATE", lateReturnAuthorizationId,
                    List.of(new ReturnLineRequest(1, ONE)));

            SalesChannelCustomerProductReport secondPage = reporting.salesChannelCustomerProductReport(ADMIN,
                    primary.entityId(), continuation(firstPage, 1, 1));
            assertEquals(firstPage.generatedAt(), secondPage.generatedAt());
            assertEquals(firstPage.orderIntake().submittedOrderCount(), secondPage.orderIntake().submittedOrderCount());
            assertEquals(firstPage.orderIntake().currencyTotals(), secondPage.orderIntake().currencyTotals());
            assertEquals(firstPage.orderIntake().groupCount(), secondPage.orderIntake().groupCount());
            assertEquals(firstPage.postedInvoiceSales().currencyTotals(), secondPage.postedInvoiceSales().currencyTotals());
            assertEquals(firstPage.postedInvoiceSales().groupCount(), secondPage.postedInvoiceSales().groupCount());
            assertEquals(1, secondPage.receivedReturns().receivedReturnCount());
            assertEquals(firstPage.receivedReturns().groupCount(), secondPage.receivedReturns().groupCount());
            assertFalse(secondPage.orderIntake().groups().stream()
                    .anyMatch(group -> group.reference().equals("KS1421-LATE-CUSTOMER")));
        }
    }

    private static PrimaryFixture createPrimaryFixture(PlatformService platform, AccountingService accounting,
            CatalogService catalog, CrmService crm, InventoryService inventory, PricingService pricing,
            StorefrontService storefront, CheckoutWorkflowService checkoutWorkflow, SalesService sales,
            MutableTestClock clock) {
        long entityId = createEntity(platform, "KS1421-PRIMARY", "Sales report acceptance", "EUR", PRIMARY_ZONE);
        mapAccount(accounting, entityId, AccountRole.ACCOUNTS_RECEIVABLE, "AR", "Sales receivables",
                AccountType.ASSET);
        mapAccount(accounting, entityId, AccountRole.REVENUE, "REV", "Sales revenue", AccountType.REVENUE);
        mapAccount(accounting, entityId, AccountRole.OUTPUT_VAT, "VAT", "Output VAT", AccountType.LIABILITY);

        long storeCustomerId = createCustomer(crm, entityId, "KS1421-STORE-CUSTOMER", "KS1421-STORE-ID",
                "Storefront report customer");
        long directCustomerId = createCustomer(crm, entityId, "KS1421-DIRECT-CUSTOMER", "KS1421-DIRECT-ID",
                "Direct report customer");
        long billToId = crm.createAddress(ADMIN, entityId, storeCustomerId, AddressType.BILLING,
                "1 Example Road", "", "Berlin", "", "10115", "DE");
        long shipToId = crm.createAddress(ADMIN, entityId, storeCustomerId, AddressType.SHIPPING,
                "2 Example Road", "", "Berlin", "", "10117", "DE");

        catalog.createFamily(ADMIN, entityId, "KS1421-FAMILY", "Report products");
        catalog.createCategory(ADMIN, entityId, "KS1421-CATEGORY", "Report goods", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Acceptance each", "COUNT", ONE);
        long redSkuId = createProduct(catalog, entityId, "KS1421-FAMILY", "KS1421-CATEGORY",
                "KS1421-SKU-RED", "Red report item");
        long blueSkuId = createProduct(catalog, entityId, "KS1421-FAMILY", "KS1421-CATEGORY",
                "KS1421-SKU-BLUE", "Blue report item");
        long publicationId = catalog.createPublication(ADMIN, entityId, "KS1421-B2C", "Report storefront",
                CatalogChannel.B2C);
        catalog.includeSku(ADMIN, entityId, publicationId, redSkuId);
        catalog.changePublicationStatus(ADMIN, entityId, publicationId, PublicationStatus.ACTIVE);

        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive acceptance VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, new BigDecimal("20.00"), false,
                FISCAL_START, FISCAL_END);
        long eurPriceBookId = createPriceBook(pricing, entityId, "KS1421-EUR-BOOK", "EUR", TAX_CATEGORY,
                Map.of(redSkuId, new BigDecimal("50.00"), blueSkuId, new BigDecimal("10.00")));
        long usdPriceBookId = createPriceBook(pricing, entityId, "KS1421-USD-BOOK", "USD", TAX_CATEGORY,
                Map.of(redSkuId, new BigDecimal("15.00")));
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, TAX_CATEGORY);
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "USD",
                BigDecimal.ZERO, BigDecimal.ZERO, null, TAX_CATEGORY);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "KS1421-WH", "Report warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "KS1421-BIN", "Report stock");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "KS1421-OPENING", binId, FISCAL_START,
                "Opening report stock", List.of(
                        new StockItemRequest(redSkuId, new BigDecimal("5"), UNIT, new BigDecimal("20.00"),
                                null, null, List.of(), "Opening red stock"),
                        new StockItemRequest(blueSkuId, new BigDecimal("10"), UNIT, new BigDecimal("10.00"),
                                null, null, List.of(), "Opening blue stock")));
        inventory.postReceipt(ADMIN, entityId, receiptId);

        storefront.setCartQuantity(ADMIN, entityId, redSkuId, TWO);
        clock.setInstant(instant(SUBMISSION_DATE, 9));
        StorefrontCheckoutSource checkout = storefront.simulateCheckout(ADMIN, entityId, "KS1421-CHECKOUT-KEY",
                new StorefrontCheckoutRequest(storeCustomerId, eurPriceBookId, "", "EUR", SUBMISSION_DATE,
                        billToId, 1, shipToId, 1, "STANDARD_DELIVERY"), StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, checkout.status());
        var consumed = checkoutWorkflow.consumeApprovedCheckout(ADMIN, entityId, checkout.checkoutId(),
                "KS1421-SO-STORE");
        assertEquals(checkout.checkoutId(), consumed.checkoutId());
        assertEquals("KS1421-SO-STORE", consumed.salesOrderReference());
        return new PrimaryFixture(entityId, storeCustomerId, directCustomerId, redSkuId, blueSkuId,
                eurPriceBookId, usdPriceBookId, warehouseId, binId, consumed.salesOrderId());
    }

    private static SecondaryFixture createSecondaryFixture(PlatformService platform, CatalogService catalog,
            CrmService crm, PricingService pricing, SalesService sales, MutableTestClock clock) {
        long entityId = createEntity(platform, "KS1421-SECONDARY", "Isolated report entity", "USD",
                ZoneId.of("America/New_York"));
        long customerId = createCustomer(crm, entityId, "KS1421-OTHER-CUSTOMER", "KS1421-OTHER-ID",
                "Other entity customer");
        catalog.createFamily(ADMIN, entityId, "KS1421-OTHER-FAMILY", "Other entity products");
        catalog.createCategory(ADMIN, entityId, "KS1421-OTHER-CATEGORY", "Other entity goods", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Acceptance each", "COUNT", ONE);
        long skuId = createProduct(catalog, entityId, "KS1421-OTHER-FAMILY", "KS1421-OTHER-CATEGORY",
                "KS1421-OTHER-SKU", "Other entity item");
        String taxCategory = "KS1421-OTHER-VAT";
        pricing.createTaxCategory(ADMIN, entityId, taxCategory, "Other entity VAT");
        pricing.createTaxRule(ADMIN, entityId, taxCategory, new BigDecimal("20.00"), false,
                FISCAL_START, FISCAL_END);
        long priceBookId = createPriceBook(pricing, entityId, "KS1421-OTHER-BOOK", "USD", taxCategory,
                Map.of(skuId, new BigDecimal("27.00")));
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "US", "USD",
                BigDecimal.ZERO, BigDecimal.ZERO, null, taxCategory);
        clock.setInstant(instant(SUBMISSION_DATE, 13));
        long orderId = sales.createOrder(ADMIN, entityId, "KS1421-OTHER-ORDER", customerId, priceBookId,
                SUBMISSION_DATE, "US", List.of(new SalesOrderLineRequest(skuId, ONE, null, null)));
        sales.submitOrder(ADMIN, entityId, orderId);
        return new SecondaryFixture(entityId, customerId, skuId);
    }

    private static long shipOrder(FulfillmentService fulfillment, SalesService sales, long entityId, long orderId,
                                  BigDecimal quantity, String prefix, LocalDate shippedOn) {
        var reservations = sales.reservations(ADMIN, entityId, orderId);
        assertEquals(1, reservations.size());
        long shipmentId = createPackedShipment(fulfillment, entityId, orderId, reservations.getFirst().id(), quantity,
                prefix + "-WAVE", prefix + "-SHIPMENT", prefix + "-PARCEL");
        fulfillment.confirmShipment(ADMIN, entityId, shipmentId, shippedOn);
        return shipmentId;
    }

    private static long createPackedShipment(FulfillmentService fulfillment, long entityId, long orderId,
            long reservationId, BigDecimal quantity, String waveReference, String shipmentReference,
            String parcelReference) {
        long waveId = fulfillment.createPickWave(ADMIN, entityId, waveReference, orderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, entityId, waveId);
        fulfillment.recordPick(ADMIN, entityId, waveId, 1, quantity);
        long shipmentId = fulfillment.createShipment(ADMIN, entityId, shipmentReference, waveId,
                "Fictional report recipient", "1 Example Road", "Berlin", "10115", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, entityId, shipmentId, parcelReference, "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, entityId, shipmentId, parcelId, 1, quantity);
        var rates = fulfillment.simulateRates(ADMIN, entityId, shipmentId, shipmentReference + "-RATE");
        fulfillment.selectRate(ADMIN, entityId, shipmentId, rates.getFirst().id());
        fulfillment.markPacked(ADMIN, entityId, shipmentId);
        return shipmentId;
    }

    private static long postInvoice(ReceivablesService receivables, long entityId, String reference,
                                    String sourceKey, long orderId, long shipmentId, BigDecimal quantity) {
        long invoiceId = receivables.createSalesInvoice(ADMIN, entityId, reference, sourceKey, orderId,
                INVOICE_DATE, List.of(new ReceivableInvoiceLineRequest(1, quantity, shipmentId)));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        return invoiceId;
    }


    private static void assertWorkedExample(SalesChannelCustomerProductReport report, PrimaryFixture fixture,
                                           LocalDate endsOn) {
        assertEquals(fixture.entityId(), report.entityId());
        assertEquals("KS1421-PRIMARY", report.entityCode());
        assertEquals(PRIMARY_ZONE, report.timeZone());
        assertEquals(RANGE_START, report.startsOn());
        assertEquals(endsOn, report.endsOn());

        SalesOrderIntakeReport intake = report.orderIntake();
        assertEquals(SalesOrderIntakeStatus.CALCULATED, intake.status());
        assertEquals(3, intake.submittedOrderCount());
        assertEquals(0, intake.unclassifiedSubmittedOrderCount());
        assertEquals(2, intake.currencyTotals().size());
        SalesOrderIntakeCurrencyTotal eurOrders = intakeCurrency(intake, "EUR");
        assertEquals(2, eurOrders.metrics().submittedOrderCount());
        assertMoney("180.00", eurOrders.metrics().submittedOrderNetAmount());
        assertEquals(SalesReportRatioStatus.CALCULATED, eurOrders.averageSubmittedOrderNet().status());
        assertMoney("90.00", eurOrders.averageSubmittedOrderNet().value());
        SalesOrderIntakeCurrencyTotal usdOrders = intakeCurrency(intake, "USD");
        assertEquals(1, usdOrders.metrics().submittedOrderCount());
        assertMoney("15.00", usdOrders.metrics().submittedOrderNetAmount());
        assertMoney("100.00", intakeGroup(intake, SalesOrderIntakeDimension.CHANNEL,
                "STOREFRONT_CHECKOUT", "EUR").metrics().submittedOrderNetAmount());
        assertMoney("80.00", intakeGroup(intake, SalesOrderIntakeDimension.CHANNEL,
                "DIRECT", "EUR").metrics().submittedOrderNetAmount());
        assertMoney("15.00", intakeGroup(intake, SalesOrderIntakeDimension.CHANNEL,
                "DIRECT", "USD").metrics().submittedOrderNetAmount());
        assertMoney("100.00", intakeGroup(intake, SalesOrderIntakeDimension.CUSTOMER,
                Long.toString(fixture.storeCustomerId()), "EUR").metrics().submittedOrderNetAmount());
        assertMoney("80.00", intakeGroup(intake, SalesOrderIntakeDimension.CUSTOMER,
                Long.toString(fixture.directCustomerId()), "EUR").metrics().submittedOrderNetAmount());
        assertMoney("100.00", intakeGroup(intake, SalesOrderIntakeDimension.PRODUCT,
                Long.toString(fixture.redSkuId()), "EUR").metrics().submittedOrderNetAmount());
        assertMoney("80.00", intakeGroup(intake, SalesOrderIntakeDimension.PRODUCT,
                Long.toString(fixture.blueSkuId()), "EUR").metrics().submittedOrderNetAmount());

        SalesPostedInvoiceReport invoices = report.postedInvoiceSales();
        assertEquals(SalesPostedInvoiceStatus.CALCULATED, invoices.status());
        assertEquals(1, invoices.currencyTotals().size());
        SalesPostedInvoiceCurrencyTotal eurSales = postedCurrency(invoices, "EUR");
        assertEquals(2, eurSales.postedInvoiceCount());
        assertMoney("180.00", eurSales.metrics().postedInvoiceNetAmount());
        assertMoney("50.00", eurSales.metrics().postedCreditNetAmount());
        assertMoney("10.00", eurSales.metrics().postedDebitNetAmount());
        assertMoney("0.00", eurSales.metrics().reversalNetAmountEffect());
        assertMoney("140.00", eurSales.metrics().postedNetSales());
        assertMoney("90.00", eurSales.averagePostedInvoiceNet().value());
        assertMoney("50.00", postedGroup(invoices, SalesPostedInvoiceDimension.CHANNEL,
                "STOREFRONT_CHECKOUT").metrics().postedNetSales());
        assertMoney("90.00", postedGroup(invoices, SalesPostedInvoiceDimension.CHANNEL,
                "DIRECT").metrics().postedNetSales());
        assertMoney("50.00", postedGroup(invoices, SalesPostedInvoiceDimension.CUSTOMER,
                Long.toString(fixture.storeCustomerId())).metrics().postedNetSales());
        assertMoney("90.00", postedGroup(invoices, SalesPostedInvoiceDimension.CUSTOMER,
                Long.toString(fixture.directCustomerId())).metrics().postedNetSales());
        assertMoney("50.00", postedGroup(invoices, SalesPostedInvoiceDimension.PRODUCT,
                Long.toString(fixture.redSkuId())).metrics().postedNetSales());
        assertMoney("90.00", postedGroup(invoices, SalesPostedInvoiceDimension.PRODUCT,
                Long.toString(fixture.blueSkuId())).metrics().postedNetSales());
        assertMoney("35.71", postedGroup(invoices, SalesPostedInvoiceDimension.PRODUCT,
                Long.toString(fixture.redSkuId())).dimensionSharePercent().value());
        assertMoney("64.29", postedGroup(invoices, SalesPostedInvoiceDimension.PRODUCT,
                Long.toString(fixture.blueSkuId())).dimensionSharePercent().value());

        assertEquals(SalesReceivedReturnStatus.CALCULATED, report.receivedReturns().status());
        assertEquals(1, report.receivedReturns().receivedReturnCount());
        SalesReceivedReturnGroup returnedRed = receivedGroup(report, SalesReceivedReturnDimension.PRODUCT,
                Long.toString(fixture.redSkuId()));
        assertEquals(1, returnedRed.receivedReturnCount());
        assertEquals(UNIT, returnedRed.unitCode());
        assertMoney("1.00", returnedRed.receivedQuantity());
    }

    private static SalesChannelCustomerProductReport report(ReportingService reporting, long entityId,
            LocalDate startsOn, LocalDate endsOn, int page, int size) {
        return reporting.salesChannelCustomerProductReport(ADMIN, entityId,
                new SalesChannelCustomerProductReportRequest(startsOn, endsOn, page, size,
                        null, null, null, null));
    }

    private static SalesChannelCustomerProductReportRequest continuation(
            SalesChannelCustomerProductReport previous, int page, int size) {
        return new SalesChannelCustomerProductReportRequest(previous.startsOn(), previous.endsOn(), page, size,
                previous.generatedAt(), previous.orderIntake().cohortSnapshotToken(),
                previous.orderIntake().adjustmentSnapshotToken(), previous.receivedReturns().snapshotToken());
    }

    private static SalesOrderIntakeCurrencyTotal intakeCurrency(SalesOrderIntakeReport report, String currency) {
        return report.currencyTotals().stream().filter(total -> total.currency().equals(currency))
                .findFirst().orElseThrow();
    }

    private static SalesPostedInvoiceCurrencyTotal postedCurrency(SalesPostedInvoiceReport report, String currency) {
        return report.currencyTotals().stream().filter(total -> total.currency().equals(currency))
                .findFirst().orElseThrow();
    }

    private static SalesOrderIntakeGroup intakeGroup(SalesOrderIntakeReport report,
            SalesOrderIntakeDimension dimension, String id, String currency) {
        return report.groups().stream().filter(group -> group.dimension() == dimension
                        && group.dimensionId().equals(id) && group.currency().equals(currency))
                .findFirst().orElseThrow();
    }

    private static SalesPostedInvoiceGroup postedGroup(SalesPostedInvoiceReport report,
            SalesPostedInvoiceDimension dimension, String id) {
        return report.groups().stream().filter(group -> group.dimension() == dimension
                        && group.dimensionId().equals(id))
                .findFirst().orElseThrow();
    }

    private static SalesReceivedReturnGroup receivedGroup(SalesChannelCustomerProductReport report,
            SalesReceivedReturnDimension dimension, String id) {
        return report.receivedReturns().groups().stream().filter(group -> group.dimension() == dimension
                        && group.dimensionId().equals(id))
                .findFirst().orElseThrow();
    }

    private static long createEntity(PlatformService platform, String code, String name, String currency,
                                     ZoneId zone) {
        platform.createLegalEntity(ADMIN, code, name, currency);
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
        platform.setEntityTimeZone(ADMIN, entityId, zone.getId());
        platform.createFiscalPeriod(ADMIN, entityId, code + "-FY" + BASE_DATE.getYear(), FISCAL_START, FISCAL_END);
        return entityId;
    }

    private static long createCustomer(CrmService crm, long entityId, String reference, String externalReference,
                                       String name) {
        long customerId = crm.createAccount(ADMIN, entityId, reference, name,
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, externalReference, null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        return customerId;
    }

    private static long createProduct(CatalogService catalog, long entityId, String familyCode, String categoryCode,
                                      String skuCode, String description) {
        long skuId = catalog.createProduct(ADMIN, entityId, skuCode, description,
                familyCode, categoryCode, UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private static long createPriceBook(PricingService pricing, long entityId, String code, String currency,
            String taxCategory, Map<Long, BigDecimal> prices) {
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, code, "Sales report " + currency + " book",
                PricingChannel.B2C, currency, null, BigDecimal.ZERO);
        prices.forEach((skuId, price) -> pricing.setBookItem(ADMIN, entityId, priceBookId,
                skuId, price, taxCategory));
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
        return priceBookId;
    }

    private static void mapAccount(AccountingService accounting, long entityId, AccountRole role,
                                   String suffix, String name, AccountType type) {
        long accountId = accounting.createAccount(ADMIN, entityId, "KS1421-" + suffix, name, type, null);
        accounting.mapAccount(ADMIN, entityId, role, accountId);
    }

    private static Instant instant(LocalDate date, int hour) {
        return date.atTime(hour, 0).atZone(ZoneOffset.UTC).toInstant();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "Expected " + expected + " but was " + actual);
    }

    private static ConfigurableApplicationContext startDatabase(Path database, MutableTestClock clock)
            throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database.toAbsolutePath().normalize() + ";DB_CLOSE_ON_EXIT=FALSE";
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("reportingClock", clock);
                    beanFactory.registerSingleton("salesClock", clock);
                    beanFactory.registerSingleton("storefrontClock", clock);
                    beanFactory.registerSingleton("fulfillmentClock", clock);
                    beanFactory.registerSingleton("receivablesClock", clock);
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private static void addReportingModuleRead() {
        Module testModule = QaSalesChannelCustomerProductAcceptanceIT.class.getModule();
        if (testModule.isNamed()) {
            Module reportingModule = ModuleLayer.boot().findModule("org.kitchensink.erp.reporting").orElseThrow();
            testModule.addReads(reportingModule);
        }
    }

    private record PrimaryFixture(long entityId, long storeCustomerId, long directCustomerId,
                                  long redSkuId, long blueSkuId, long eurPriceBookId,
                                  long usdPriceBookId, long warehouseId, long binId, long storeOrderId) {}

    private record SecondaryFixture(long entityId, long customerId, long skuId) {}

    private static final class MutableTestClock extends Clock {
        private final ZoneId zone;
        private volatile Instant instant;

        private MutableTestClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableTestClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }
    }
}