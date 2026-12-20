// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Exercises commercial sales and purchasing journeys through the real public module APIs. */
class CommercialJourneysAcceptanceIT {
    private static final long ENTITY_ID = 1;
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final String UNIT = "QA234EA";
    private static final String TAX_CATEGORY = "QA234-VAT20";
    private static final String CUSTOMER_REFERENCE = "QA234-CUSTOMER";
    private static final String SUPPLIER_REFERENCE = "QA234-SUPPLIER";
    private static final String AR_INVOICE_REFERENCE = "QA234-AR-INVOICE";
    private static final String AR_INVOICE_KEY = "QA234-AR-INVOICE-KEY";
    private static final String AR_PAYMENT_REFERENCE = "QA234-AR-PAYMENT";
    private static final String AR_PAYMENT_KEY = "QA234-AR-PAYMENT-KEY";
    private static final String PO_REFERENCE = "QA234-PO";
    private static final String RECEIPT_REFERENCE = "QA234-RECEIPT";
    private static final String RECEIPT_KEY = "QA234-RECEIPT-KEY";
    private static final String AP_INVOICE_REFERENCE = "QA234-AP-INVOICE";
    private static final String AP_INVOICE_KEY = "QA234-AP-INVOICE-KEY";
    private static final String AP_PAYMENT_REFERENCE = "QA234-AP-PAYMENT";
    private static final String AP_PAYMENT_KEY = "QA234-AP-PAYMENT-KEY";

    /** Verifies partial fulfillment, matching, settlement, retry, access and file persistence boundaries. */
    @Test
    void partialCommercialJourneysRetainExactBalancesAcrossRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        ScenarioIds ids;
        Path database = temporary.resolve("commercial-journeys").toAbsolutePath();
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            PlatformService platform = context.getBean(PlatformService.class);
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
            CrmService crm = context.getBean(CrmService.class);
            CatalogService catalog = context.getBean(CatalogService.class);
            PricingService pricing = context.getBean(PricingService.class);
            InventoryService inventory = context.getBean(InventoryService.class);
            SalesService sales = context.getBean(SalesService.class);
            FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
            ReceivablesService receivables = context.getBean(ReceivablesService.class);
            ProcurementService procurement = context.getBean(ProcurementService.class);
            PayablesService payables = context.getBean(PayablesService.class);
            AccountingService accounting = context.getBean(AccountingService.class);

            if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("FY30"))) {
                platform.createFiscalPeriod(ADMIN, ENTITY_ID, "FY30", LocalDate.of(2030, 1, 1),
                        LocalDate.of(2030, 12, 31));
            }
            platform.createLegalEntity(ADMIN, "QA234-OTHER", "Acceptance isolation entity", "EUR");
            long otherEntityId = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("QA234-OTHER"))
                    .findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(ADMIN, otherEntityId, false);

            long customerId = crm.createAccount(ADMIN, ENTITY_ID, CUSTOMER_REFERENCE,
                    "Acceptance customer", AccountType.ORGANIZATION, null, "QA234-CUSTOMER-ID", null);
            crm.setCreditStatus(ADMIN, ENTITY_ID, customerId, CreditStatus.APPROVED);
            catalog.createFamily(ADMIN, ENTITY_ID, "QA234-FAMILY", "Acceptance parts");
            catalog.createCategory(ADMIN, ENTITY_ID, "QA234-CATEGORY", "Acceptance parts", null);
            catalog.createUnit(ADMIN, ENTITY_ID, UNIT, "Acceptance each", "COUNT", BigDecimal.ONE);
            long skuId = catalog.createProduct(ADMIN, ENTITY_ID, "QA234-SKU", "Acceptance pump",
                    "QA234-FAMILY", "QA234-CATEGORY", UNIT, TrackingPolicy.BULK,
                    null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
            pricing.createTaxCategory(ADMIN, ENTITY_ID, TAX_CATEGORY, "Exclusive 20 percent VAT");
            pricing.createTaxRule(ADMIN, ENTITY_ID, TAX_CATEGORY, new BigDecimal("20"), false,
                    LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
            long priceBookId = pricing.createPriceBook(ADMIN, ENTITY_ID, "QA234-BOOK", "Acceptance sales book",
                    PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
            pricing.setBookItem(ADMIN, ENTITY_ID, priceBookId, skuId, new BigDecimal("70.00"), TAX_CATEGORY);
            pricing.changePriceBookStatus(ADMIN, ENTITY_ID, priceBookId, PricingStatus.ACTIVE);

            long warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, "QA234-WAREHOUSE",
                    "Acceptance warehouse", null);
            long binId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "QA234-BIN", "Acceptance stock");
            long stockReceiptId = inventory.createReceipt(ADMIN, ENTITY_ID, "QA234-STOCK-RECEIPT", binId, DATE,
                    "Opening test stock", List.of(new StockItemRequest(skuId, new BigDecimal("8"), UNIT,
                            new BigDecimal("20.00"), null, null, List.of(), "Acceptance stock")));
            inventory.postReceipt(ADMIN, ENTITY_ID, stockReceiptId);

            List<SalesOrderLineRequest> salesLines = List.of(
                    new SalesOrderLineRequest(skuId, new BigDecimal("5"), null, null));
            assertThrows(SecurityException.class, () -> sales.createOrder(VIEWER, ENTITY_ID, "QA234-DENIED-SO",
                    customerId, priceBookId, DATE, "DE", salesLines));
            long salesOrderId = sales.createOrder(ADMIN, ENTITY_ID, "QA234-SALES-ORDER", customerId, priceBookId,
                    DATE, "DE", salesLines);
            sales.submitOrder(ADMIN, ENTITY_ID, salesOrderId);
            long reservationId = sales.reserveLine(ADMIN, ENTITY_ID, salesOrderId, 1, "QA234-RESERVATION",
                    new BigDecimal("3"), DATE, null, null);
            long waveId = fulfillment.createPickWave(ADMIN, ENTITY_ID, "QA234-WAVE", salesOrderId,
                    List.of(reservationId));
            fulfillment.releasePickWave(ADMIN, ENTITY_ID, waveId);
            fulfillment.recordPick(ADMIN, ENTITY_ID, waveId, 1, new BigDecimal("3"));
            long shipmentId = fulfillment.createShipment(ADMIN, ENTITY_ID, "QA234-SHIPMENT", waveId,
                    "Acceptance recipient", "1 Example Street", "Bonn", "53111", "DE");
            long parcelId = fulfillment.createParcel(ADMIN, ENTITY_ID, shipmentId, "QA234-PARCEL", "Carton",
                    BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
            fulfillment.addParcelLine(ADMIN, ENTITY_ID, shipmentId, parcelId, 1, new BigDecimal("3"));
            var rates = fulfillment.simulateRates(ADMIN, ENTITY_ID, shipmentId, "QA234-RATE-REQUEST");
            assertEquals(rates, fulfillment.simulateRates(ADMIN, ENTITY_ID, shipmentId, "QA234-RATE-REQUEST"));
            fulfillment.selectRate(ADMIN, ENTITY_ID, shipmentId, rates.getFirst().id());
            fulfillment.markPacked(ADMIN, ENTITY_ID, shipmentId);
            assertThrows(SecurityException.class, () -> fulfillment.confirmShipment(VIEWER, ENTITY_ID, shipmentId));
            assertEquals("PACKED", fulfillment.shipment(VIEWER, ENTITY_ID, shipmentId).status());
            fulfillment.confirmShipment(ADMIN, ENTITY_ID, shipmentId);
            fulfillment.confirmShipment(ADMIN, ENTITY_ID, shipmentId);
            assertEquals("CONFIRMED", fulfillment.shipment(VIEWER, ENTITY_ID, shipmentId).status());
            assertEquals(new BigDecimal("3.000000"), sales.order(VIEWER, ENTITY_ID, salesOrderId)
                    .lines().getFirst().shippedQuantity());

            assertThrows(SecurityException.class, () -> receivables.createSalesInvoice(VIEWER, ENTITY_ID,
                    AR_INVOICE_REFERENCE, AR_INVOICE_KEY, salesOrderId, DATE,
                    List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), shipmentId))));
            assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, ENTITY_ID,
                    "QA234-AR-OVERBILL", "QA234-AR-OVERBILL-KEY", salesOrderId, DATE,
                    List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("4"), shipmentId))));
            assertEquals(0, receivables.searchInvoices(ADMIN, ENTITY_ID, "QA234-AR-OVERBILL", null, 0, 10).total());
            List<ReceivableInvoiceLineRequest> arLines = List.of(
                    new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), shipmentId));
            long arInvoiceId = receivables.createSalesInvoice(ADMIN, ENTITY_ID, AR_INVOICE_REFERENCE,
                    AR_INVOICE_KEY, salesOrderId, DATE, arLines);
            assertEquals(arInvoiceId, receivables.createSalesInvoice(ADMIN, ENTITY_ID, AR_INVOICE_REFERENCE,
                    AR_INVOICE_KEY, salesOrderId, DATE, arLines));
            var arDraft = receivables.invoice(VIEWER, ENTITY_ID, arInvoiceId);
            assertEquals(new BigDecimal("210.00"), arDraft.netAmount());
            assertEquals(new BigDecimal("42.00"), arDraft.taxAmount());
            assertEquals(new BigDecimal("252.00"), arDraft.grossAmount());
            receivables.postInvoice(ADMIN, ENTITY_ID, arInvoiceId);
            assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, ENTITY_ID, arInvoiceId).status());
            assertEquals(new BigDecimal("252.00"), receivables.invoice(VIEWER, ENTITY_ID, arInvoiceId).openBalance());
            assertThrows(SecurityException.class, () -> receivables.recordPayment(VIEWER, ENTITY_ID,
                    AR_PAYMENT_REFERENCE, AR_PAYMENT_KEY, customerId, new BigDecimal("100.00"), "EUR", DATE));
            long arPaymentId = receivables.recordPayment(ADMIN, ENTITY_ID, AR_PAYMENT_REFERENCE, AR_PAYMENT_KEY,
                    customerId, new BigDecimal("100.00"), "EUR", DATE);
            assertEquals(arPaymentId, receivables.recordPayment(ADMIN, ENTITY_ID, AR_PAYMENT_REFERENCE,
                    AR_PAYMENT_KEY, customerId, new BigDecimal("100.00"), "EUR", DATE));
            assertThrows(SecurityException.class, () -> receivables.allocatePayment(VIEWER, ENTITY_ID,
                    arPaymentId, arInvoiceId, new BigDecimal("100.00")));
            receivables.allocatePayment(ADMIN, ENTITY_ID, arPaymentId, arInvoiceId, new BigDecimal("100.00"));
            assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, ENTITY_ID, arInvoiceId).openBalance());
            assertEquals(new BigDecimal("152.00"), receivables.customerOpenBalance(VIEWER, ENTITY_ID, customerId));
            assertAccountBalance(accounting, AccountRole.ACCOUNTS_RECEIVABLE,
                    new BigDecimal("152.00"), new BigDecimal("0.00"));

            long supplierId = crm.createAccount(ADMIN, ENTITY_ID, SUPPLIER_REFERENCE,
                    "Acceptance supplier", AccountType.ORGANIZATION, null, null, "QA234-SUPPLIER-ID");
            procurement.configure(ADMIN, ENTITY_ID, new BigDecimal("10000.00"), BigDecimal.ZERO);
            payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
            List<PurchaseOrderLineRequest> poLines = List.of(new PurchaseOrderLineRequest(skuId,
                    new BigDecimal("10"), UNIT, new BigDecimal("40.00"), "Acceptance part"));
            assertThrows(SecurityException.class, () -> procurement.createPurchaseOrder(VIEWER, ENTITY_ID,
                    "QA234-DENIED-PO", supplierId, "EUR", DATE, poLines));
            long purchaseOrderId = procurement.createPurchaseOrder(ADMIN, ENTITY_ID, PO_REFERENCE, supplierId,
                    "EUR", DATE, poLines);
            procurement.submitPurchaseOrder(ADMIN, ENTITY_ID, purchaseOrderId);
            procurement.approvePurchaseOrder(APPROVER, ENTITY_ID, purchaseOrderId, "Within approval limit");
            procurement.acknowledgePurchaseOrder(ADMIN, ENTITY_ID, purchaseOrderId, "QA234-ACK", DATE);
            List<PurchaseReceiptLineRequest> receiptLines = List.of(
                    new PurchaseReceiptLineRequest(1, new BigDecimal("6"), UNIT, null, null));
            assertThrows(SecurityException.class, () -> procurement.recordReceipt(VIEWER, ENTITY_ID,
                    purchaseOrderId, "QA234-DENIED-RECEIPT-KEY", "QA234-DENIED-RECEIPT", DATE, receiptLines));
            long receiptId = procurement.recordReceipt(ADMIN, ENTITY_ID, purchaseOrderId, RECEIPT_KEY,
                    RECEIPT_REFERENCE, DATE, receiptLines);
            assertEquals(receiptId, procurement.recordReceipt(ADMIN, ENTITY_ID, purchaseOrderId, RECEIPT_KEY,
                    RECEIPT_REFERENCE, DATE, receiptLines));
            assertEquals(new BigDecimal("6.000000"), procurement.purchaseOrder(VIEWER, ENTITY_ID, purchaseOrderId)
                    .lines().getFirst().receivedQuantity());

            List<PayableInvoiceLineRequest> apLines = List.of(new PayableInvoiceLineRequest(1,
                    new BigDecimal("6"), new BigDecimal("40.00"), TAX_CATEGORY, receiptId, 1));
            assertThrows(SecurityException.class, () -> payables.createSupplierInvoice(VIEWER, ENTITY_ID,
                    AP_INVOICE_REFERENCE, AP_INVOICE_KEY, supplierId, purchaseOrderId, DATE,
                    "QA234-SUPPLIER-INVOICE", apLines));
            long apInvoiceId = payables.createSupplierInvoice(ADMIN, ENTITY_ID, AP_INVOICE_REFERENCE,
                    AP_INVOICE_KEY, supplierId, purchaseOrderId, DATE, "QA234-SUPPLIER-INVOICE", apLines);
            assertEquals(apInvoiceId, payables.createSupplierInvoice(ADMIN, ENTITY_ID, AP_INVOICE_REFERENCE,
                    AP_INVOICE_KEY, supplierId, purchaseOrderId, DATE, "QA234-SUPPLIER-INVOICE", apLines));
            var apDraft = payables.invoice(VIEWER, ENTITY_ID, apInvoiceId);
            assertEquals(new BigDecimal("240.00"), apDraft.netAmount());
            assertEquals(new BigDecimal("48.00"), apDraft.taxAmount());
            assertEquals(new BigDecimal("288.00"), apDraft.grossAmount());
            payables.matchInvoice(ADMIN, ENTITY_ID, apInvoiceId);
            assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(VIEWER, ENTITY_ID, apInvoiceId).status());
            payables.postInvoice(ADMIN, ENTITY_ID, apInvoiceId);
            assertEquals(new BigDecimal("288.00"), payables.invoice(VIEWER, ENTITY_ID, apInvoiceId).openBalance());
            assertThrows(SecurityException.class, () -> payables.recordPayment(VIEWER, ENTITY_ID,
                    AP_PAYMENT_REFERENCE, AP_PAYMENT_KEY, supplierId, new BigDecimal("100.00"), "EUR", DATE));
            long apPaymentId = payables.recordPayment(ADMIN, ENTITY_ID, AP_PAYMENT_REFERENCE, AP_PAYMENT_KEY,
                    supplierId, new BigDecimal("100.00"), "EUR", DATE);
            assertEquals(apPaymentId, payables.recordPayment(ADMIN, ENTITY_ID, AP_PAYMENT_REFERENCE,
                    AP_PAYMENT_KEY, supplierId, new BigDecimal("100.00"), "EUR", DATE));
            assertThrows(SecurityException.class, () -> payables.allocatePayment(VIEWER, ENTITY_ID,
                    apPaymentId, apInvoiceId, new BigDecimal("100.00")));
            payables.allocatePayment(ADMIN, ENTITY_ID, apPaymentId, apInvoiceId, new BigDecimal("100.00"));
            assertEquals(new BigDecimal("188.00"), payables.invoice(VIEWER, ENTITY_ID, apInvoiceId).openBalance());
            assertEquals(new BigDecimal("188.00"), payables.supplierOpenBalance(VIEWER, ENTITY_ID, supplierId));
            assertAccountBalance(accounting, AccountRole.ACCOUNTS_PAYABLE,
                    new BigDecimal("0.00"), new BigDecimal("188.00"));

            assertThrows(IllegalArgumentException.class,
                    () -> receivables.invoice(ADMIN, otherEntityId, arInvoiceId));
            assertThrows(IllegalArgumentException.class,
                    () -> payables.invoice(ADMIN, otherEntityId, apInvoiceId));
            assertThrows(SecurityException.class,
                    () -> receivables.invoice(VIEWER, otherEntityId, arInvoiceId));
            assertThrows(SecurityException.class,
                    () -> payables.supplierOpenBalance(VIEWER, otherEntityId, supplierId));
            ids = new ScenarioIds(customerId, salesOrderId, shipmentId, arInvoiceId, arPaymentId,
                    supplierId, purchaseOrderId, receiptId, apInvoiceId, apPaymentId, otherEntityId);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            SalesService sales = context.getBean(SalesService.class);
            FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
            ReceivablesService receivables = context.getBean(ReceivablesService.class);
            ProcurementService procurement = context.getBean(ProcurementService.class);
            PayablesService payables = context.getBean(PayablesService.class);
            AccountingService accounting = context.getBean(AccountingService.class);

            fulfillment.confirmShipment(ADMIN, ENTITY_ID, ids.shipmentId());
            assertEquals(ids.arInvoiceId(), receivables.createSalesInvoice(ADMIN, ENTITY_ID, AR_INVOICE_REFERENCE,
                    AR_INVOICE_KEY, ids.salesOrderId(), DATE,
                    List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), ids.shipmentId()))));
            assertEquals(ids.arPaymentId(), receivables.recordPayment(ADMIN, ENTITY_ID, AR_PAYMENT_REFERENCE,
                    AR_PAYMENT_KEY, ids.customerId(), new BigDecimal("100.00"), "EUR", DATE));
            assertEquals(ids.receiptId(), procurement.recordReceipt(ADMIN, ENTITY_ID, ids.purchaseOrderId(),
                    RECEIPT_KEY, RECEIPT_REFERENCE, DATE,
                    List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("6"), UNIT, null, null))));
            assertEquals(ids.apInvoiceId(), payables.createSupplierInvoice(ADMIN, ENTITY_ID, AP_INVOICE_REFERENCE,
                    AP_INVOICE_KEY, ids.supplierId(), ids.purchaseOrderId(), DATE, "QA234-SUPPLIER-INVOICE",
                    List.of(new PayableInvoiceLineRequest(1, new BigDecimal("6"), new BigDecimal("40.00"),
                            TAX_CATEGORY, ids.receiptId(), 1))));
            assertEquals(ids.apPaymentId(), payables.recordPayment(ADMIN, ENTITY_ID, AP_PAYMENT_REFERENCE,
                    AP_PAYMENT_KEY, ids.supplierId(), new BigDecimal("100.00"), "EUR", DATE));

            assertEquals("CONFIRMED", fulfillment.shipment(VIEWER, ENTITY_ID, ids.shipmentId()).status());
            assertEquals(new BigDecimal("3.000000"), sales.order(VIEWER, ENTITY_ID, ids.salesOrderId())
                    .lines().getFirst().shippedQuantity());
            assertEquals(ReceivableInvoiceStatus.POSTED,
                    receivables.invoice(VIEWER, ENTITY_ID, ids.arInvoiceId()).status());
            assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, ENTITY_ID, ids.arInvoiceId())
                    .openBalance());
            assertEquals(new BigDecimal("152.00"), receivables.customerOpenBalance(VIEWER, ENTITY_ID,
                    ids.customerId()));
            assertEquals(PayableInvoiceStatus.POSTED,
                    payables.invoice(VIEWER, ENTITY_ID, ids.apInvoiceId()).status());
            assertEquals(new BigDecimal("188.00"), payables.invoice(VIEWER, ENTITY_ID, ids.apInvoiceId())
                    .openBalance());
            assertEquals(new BigDecimal("188.00"), payables.supplierOpenBalance(VIEWER, ENTITY_ID,
                    ids.supplierId()));
            assertAccountBalance(accounting, AccountRole.ACCOUNTS_RECEIVABLE,
                    new BigDecimal("152.00"), new BigDecimal("0.00"));
            assertAccountBalance(accounting, AccountRole.ACCOUNTS_PAYABLE,
                    new BigDecimal("0.00"), new BigDecimal("188.00"));
            assertThrows(IllegalArgumentException.class,
                    () -> receivables.invoice(ADMIN, ids.otherEntityId(), ids.arInvoiceId()));
            assertThrows(IllegalArgumentException.class,
                    () -> payables.invoice(ADMIN, ids.otherEntityId(), ids.apInvoiceId()));
        }
    }

    /** Starts the real named-module application on an isolated file-backed H2 database. */
    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    /** Asserts the exact ending debit/credit balance returned by the Accounting public API. */
    private static void assertAccountBalance(AccountingService accounting, AccountRole role,
                                             BigDecimal debit, BigDecimal credit) {
        long accountId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, role).id();
        TrialBalanceRow row = accounting.trialBalance(VIEWER, ENTITY_ID, DATE).stream()
                .filter(balance -> balance.accountId() == accountId)
                .findFirst().orElseThrow();
        assertEquals(0, debit.compareTo(row.debitBalance()));
        assertEquals(0, credit.compareTo(row.creditBalance()));
    }

    /** Persists the generated identifiers needed for the second-context reload checks. */
    private record ScenarioIds(long customerId, long salesOrderId, long shipmentId, long arInvoiceId,
                               long arPaymentId, long supplierId, long purchaseOrderId, long receiptId,
                               long apInvoiceId, long apPaymentId, long otherEntityId) {}

}