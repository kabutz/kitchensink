// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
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
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutRequest;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutRefundLineRequest;
import org.kitchensink.erp.workflow.api.CheckoutRefundRequest;
import org.kitchensink.erp.workflow.api.CheckoutRefundResult;
import org.kitchensink.erp.workflow.api.CheckoutSettlementResult;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Reconciles a paid storefront checkout and partial refund through owner records, journals, rollback and restart. */
class QaStorefrontCheckoutReconciliationIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2042, 6, 15);
    private static final LocalDate PERIOD_START = LocalDate.of(2042, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2042, 12, 31);
    private static final Instant FIXED_INSTANT = Instant.parse("2042-06-15T12:00:00Z");
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal FIVE = new BigDecimal("5");
    private static final BigDecimal UNIT_COST = new BigDecimal("20.00");
    private static final BigDecimal UNIT_PRICE = new BigDecimal("50.00");
    private static final BigDecimal VAT_RATE = new BigDecimal("20.00");
    private static final String UNIT = "KS381-EA";
    private static final String SKU = "KS381-CHECKOUT-SKU";
    private static final String TAX_CATEGORY = "KS381-VAT20";

    @Test
    void paidCheckoutAndPartialRefundReconcileAfterRollbackRetryAndRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-storefront-checkout-reconciliation").toAbsolutePath().normalize();
        Scenario scenario;
        CheckoutSettlementResult settlement;
        CheckoutRefundResult refund;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createScenario(context);
            PlatformService platform = context.getBean(PlatformService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            CheckoutWorkflowService workflow = context.getBean(CheckoutWorkflowService.class);
            FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
            InventoryService inventory = context.getBean(InventoryService.class);
            ReceivablesService receivables = context.getBean(ReceivablesService.class);
            SalesService sales = context.getBean(SalesService.class);

            StorefrontCheckoutSource declined = context.getBean(StorefrontService.class).simulateCheckout(
                    ADMIN, scenario.entityId(), "KS381-DECLINED", scenario.request(), StorefrontPaymentOutcome.DECLINED);
            assertEquals(StorefrontCheckoutStatus.DECLINED, declined.status());
            assertThrows(IllegalArgumentException.class, () -> settle(workflow, declined));
            assertNoSettlementEffects(context, scenario);

            int auditsBeforeSettlement = platform.audit(ADMIN).size();
            CheckoutSettlementResult failedSettlement = rollbackAfterEffects(context,
                    () -> settle(workflow, scenario.source()),
                    result -> assertSettlementEvidence(context, scenario, result));
            assertThrows(IllegalArgumentException.class,
                    () -> sales.order(ADMIN, scenario.entityId(), failedSettlement.salesOrderId()));
            assertThrows(IllegalArgumentException.class,
                    () -> fulfillment.shipment(ADMIN, scenario.entityId(), failedSettlement.shipmentId()));
            assertThrows(IllegalArgumentException.class,
                    () -> receivables.invoice(ADMIN, scenario.entityId(), failedSettlement.invoiceId()));
            assertThrows(IllegalArgumentException.class,
                    () -> receivables.payment(ADMIN, scenario.entityId(), failedSettlement.paymentId()));
            assertNoSettlementEffects(context, scenario);
            assertEquals(scenario.openingBalances(), accounting.trialBalance(ADMIN, scenario.entityId(), DATE));
            assertEquals(auditsBeforeSettlement, platform.audit(ADMIN).size());

            settlement = settle(workflow, scenario.source());
            assertSettlementEvidence(context, scenario, settlement);
            int settledMovements = movementCount(inventory, scenario.entityId());
            List<TrialBalanceRow> settledBalances = accounting.trialBalance(ADMIN, scenario.entityId(), DATE);
            int auditsAfterSettlement = platform.audit(ADMIN).size();
            assertEquals(settlement, settle(workflow, scenario.source()));
            assertEquals(settledMovements, movementCount(inventory, scenario.entityId()));
            assertEquals(settledBalances, accounting.trialBalance(ADMIN, scenario.entityId(), DATE));
            assertEquals(auditsAfterSettlement, platform.audit(ADMIN).size());

            ReceivableInvoice invoiceBeforeRefund = receivables.invoice(
                    ADMIN, scenario.entityId(), settlement.invoiceId());
            ReceivablePayment paymentBeforeRefund = receivables.payment(
                    ADMIN, scenario.entityId(), settlement.paymentId());
            int movementsBeforeRefund = movementCount(inventory, scenario.entityId());
            int auditsBeforeRefund = platform.audit(ADMIN).size();
            CheckoutRefundResult failedRefund = rollbackAfterEffects(context,
                    () -> workflow.returnAndRefundCheckout(ADMIN, scenario.entityId(),
                            scenario.source().checkoutId(), scenario.refundRequest()),
                    result -> assertRefundEvidence(context, scenario, settlement, result));
            assertEquals(invoiceBeforeRefund,
                    receivables.invoice(ADMIN, scenario.entityId(), settlement.invoiceId()));
            assertEquals(paymentBeforeRefund,
                    receivables.payment(ADMIN, scenario.entityId(), settlement.paymentId()));
            assertEquals(settledBalances, accounting.trialBalance(ADMIN, scenario.entityId(), DATE.plusDays(1)));
            assertEquals(movementsBeforeRefund, movementCount(inventory, scenario.entityId()));
            assertStock(inventory, scenario, "3", "60.00");
            assertThrows(IllegalArgumentException.class,
                    () -> sales.returnAuthorization(ADMIN, scenario.entityId(), failedRefund.salesReturnId()));
            assertThrows(IllegalArgumentException.class,
                    () -> fulfillment.returnDocument(ADMIN, scenario.entityId(), failedRefund.fulfillmentReturnId()));
            assertThrows(IllegalArgumentException.class,
                    () -> receivables.creditNote(ADMIN, scenario.entityId(), failedRefund.creditNoteId()));
            assertThrows(IllegalArgumentException.class,
                    () -> receivables.allocatedPaymentRefund(ADMIN, scenario.entityId(), failedRefund.refundReference()));
            assertEquals(auditsBeforeRefund, platform.audit(ADMIN).size());

            refund = workflow.returnAndRefundCheckout(ADMIN, scenario.entityId(),
                    scenario.source().checkoutId(), scenario.refundRequest());
            assertRefundEvidence(context, scenario, settlement, refund);
            int finalMovements = movementCount(inventory, scenario.entityId());
            List<TrialBalanceRow> finalBalances = accounting.trialBalance(ADMIN, scenario.entityId(), DATE.plusDays(1));
            int auditsAfterRefund = platform.audit(ADMIN).size();
            assertEquals(refund, workflow.returnAndRefundCheckout(ADMIN, scenario.entityId(),
                    scenario.source().checkoutId(), scenario.refundRequest()));
            assertEquals(finalMovements, movementCount(inventory, scenario.entityId()));
            assertEquals(finalBalances, accounting.trialBalance(ADMIN, scenario.entityId(), DATE.plusDays(1)));
            assertEquals(auditsAfterRefund, platform.audit(ADMIN).size());
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            CheckoutWorkflowService workflow = context.getBean(CheckoutWorkflowService.class);
            assertEquals(settlement, settle(workflow, scenario.source()));
            assertEquals(refund, workflow.returnAndRefundCheckout(ADMIN, scenario.entityId(),
                    scenario.source().checkoutId(), scenario.refundRequest()));
            assertRefundEvidence(context, scenario, settlement, refund);
        }
    }

    private static Scenario createScenario(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        CrmService crm = context.getBean(CrmService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PricingService pricing = context.getBean(PricingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        StorefrontService storefront = context.getBean(StorefrontService.class);

        long entityId = createEntity(platform, "KS381-CHECKOUT", "Storefront reconciliation");
        Chart chart = createChart(accounting, entityId);
        long customerId = crm.createAccount(ADMIN, entityId, "KS381-CUSTOMER", "Checkout reconciliation customer",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "KS381-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        long billToId = crm.createAddress(ADMIN, entityId, customerId, AddressType.BILLING,
                "1 Example Road", "", "Berlin", "", "10115", "DE");
        long shipToId = crm.createAddress(ADMIN, entityId, customerId, AddressType.SHIPPING,
                "2 Example Road", "", "Berlin", "", "10117", "DE");

        catalog.createFamily(ADMIN, entityId, "KS381-FAMILY", "Checkout products");
        catalog.createCategory(ADMIN, entityId, "KS381-CATEGORY", "Checkout goods", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Acceptance each", "COUNT", ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, SKU, "Fictional checkout item",
                "KS381-FAMILY", "KS381-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, entityId, "KS381-B2C", "Checkout publication",
                CatalogChannel.B2C);
        catalog.includeSku(ADMIN, entityId, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, entityId, publicationId, PublicationStatus.ACTIVE);

        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive acceptance VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, VAT_RATE, false,
                PERIOD_START, PERIOD_END);
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, TAX_CATEGORY);
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, "KS381-BOOK",
                "Checkout price book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, priceBookId, skuId, UNIT_PRICE, TAX_CATEGORY);
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId,
                "KS381-WAREHOUSE", "Checkout warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "KS381-MAIN", "Checkout stock");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "KS381-OPENING", binId,
                DATE.minusDays(1), "Opening checkout stock",
                List.of(new StockItemRequest(skuId, FIVE, UNIT, UNIT_COST,
                        null, null, List.of(), "Opening stock")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        long openingJournalId = accounting.postBalanced(ADMIN, entityId, "KS381-OPEN-JNL", "OPENING",
                "KS381-OPENING", DATE.minusDays(1), "Opening inventory balance", List.of(
                        new JournalLineRequest(chart.inventoryAccountId(), new BigDecimal("100.00"), BigDecimal.ZERO,
                                null, "Five units at EUR 20.00"),
                        new JournalLineRequest(chart.equityAccountId(), BigDecimal.ZERO, new BigDecimal("100.00"),
                                null, "Opening balance offset")));
        assertEquals(JournalStatus.POSTED, accounting.journal(ADMIN, entityId, openingJournalId).status());

        context.getBean(ReceivablesService.class).configurePaymentTerms(ADMIN, entityId, 14);
        storefront.setCartQuantity(ADMIN, entityId, skuId, TWO);
        StorefrontCheckoutRequest request = new StorefrontCheckoutRequest(customerId, priceBookId, "", "EUR", DATE,
                billToId, 1, shipToId, 1, "STANDARD_DELIVERY");
        StorefrontCheckoutSource source = storefront.simulateCheckout(ADMIN, entityId,
                "KS381-APPROVED", request, StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, source.status());
        assertMoney("120.00", source.total());

        CheckoutRefundRequest refundRequest = new CheckoutRefundRequest(
                "KS381-RETURN", "KS381-RETURN-KEY", "One resalable returned unit",
                "KS381-RETURN-RECEIPT", "KS381-CREDIT", "KS381-CASH-REFUND", binId,
                DATE.plusDays(1), List.of(new CheckoutRefundLineRequest(1, ONE,
                        ReturnCondition.RESTOCKABLE, "Inspected as resalable")));
        List<TrialBalanceRow> openingBalances = accounting.trialBalance(ADMIN, entityId, DATE);
        assertOpeningBalances(openingBalances, chart);
        assertStock(inventory, entityId, warehouseId, skuId, "5", "100.00");
        return new Scenario(entityId, customerId, warehouseId, binId, skuId, priceBookId,
                request, source, refundRequest, chart, openingBalances, movementCount(inventory, entityId));
    }

    private static void assertNoSettlementEffects(ConfigurableApplicationContext context, Scenario scenario) {
        SalesService sales = context.getBean(SalesService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        assertTrue(sales.searchOrders(ADMIN, scenario.entityId(), "KS381-ORDER", null, 0, 10)
                .entries().isEmpty());
        assertTrue(receivables.searchInvoices(ADMIN, scenario.entityId(), "KS381-INVOICE",
                ReceivableInvoiceStatus.POSTED, 0, 10).entries().isEmpty());
        assertEquals(scenario.openingBalances(), context.getBean(AccountingService.class)
                .trialBalance(ADMIN, scenario.entityId(), DATE));
        assertStock(inventory, scenario, "5", "100.00");
        assertEquals(scenario.openingMovementCount(), movementCount(inventory, scenario.entityId()));
    }

    private static CheckoutSettlementResult settle(CheckoutWorkflowService workflow, StorefrontCheckoutSource source) {
        return workflow.settleApprovedCheckout(ADMIN, source.entityId(), source.checkoutId(),
                "KS381-ORDER", "KS381-SHIPMENT", "KS381-INVOICE", "KS381-PAYMENT", "KS381-ALLOCATION", DATE);
    }

    private static void assertSettlementEvidence(ConfigurableApplicationContext context, Scenario scenario,
                                                 CheckoutSettlementResult result) {
        AccountingService accounting = context.getBean(AccountingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        SalesService sales = context.getBean(SalesService.class);
        ShipmentPostingWorkflowService shipmentPosting = context.getBean(ShipmentPostingWorkflowService.class);

        assertEquals(scenario.entityId(), result.entityId());
        assertEquals(scenario.source().checkoutId(), result.checkoutId());
        assertEquals("KS381-ORDER", result.salesOrderReference());
        assertEquals("KS381-SHIPMENT", result.shipmentReference());
        assertEquals("KS381-INVOICE", result.invoiceReference());
        assertEquals("KS381-PAYMENT", result.paymentReference());
        assertEquals("KS381-ALLOCATION", result.allocationReference());
        assertEquals(DATE, result.settlementDate());
        assertEquals("EUR", result.currency());
        assertMoney("120.00", result.grossAmount());

        var order = sales.order(ADMIN, scenario.entityId(), result.salesOrderId());
        assertEquals("KS381-ORDER", order.reference());
        assertEquals(1, order.lines().size());
        assertMoney("2.000", order.lines().getFirst().shippedQuantity());
        var shipment = fulfillment.shipment(ADMIN, scenario.entityId(), result.shipmentId());
        assertEquals("CONFIRMED", shipment.status());
        assertEquals(order.id(), shipment.salesOrderId());

        ShipmentCostPostingRun postingRun = shipmentPosting.shipmentCostPostingRun(
                ADMIN, scenario.entityId(), result.shipmentPostingRunId());
        assertEquals(shipment.id(), postingRun.shipmentId());
        assertEquals(DATE, postingRun.shippedOn());
        assertEquals(1, postingRun.postings().size());
        assertMoney("40.00", postingRun.postings().getFirst().cogsAmount());
        assertJournal(accounting, scenario.entityId(), postingRun.postings().getFirst().journalId(), DATE, Map.of(
                AccountRole.COGS, new Amounts("40.00", "0.00"),
                AccountRole.INVENTORY, new Amounts("0.00", "40.00")));

        ReceivableInvoice invoice = receivables.invoice(ADMIN, scenario.entityId(), result.invoiceId());
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertEquals(order.id(), invoice.salesOrderId());
        assertMoney("100.00", invoice.netAmount());
        assertMoney("20.00", invoice.taxAmount());
        assertMoney("120.00", invoice.grossAmount());
        assertMoney("0.00", invoice.openBalance());
        assertEquals(2, invoice.lines().size());
        assertMoney("100.00", invoice.lines().getFirst().netAmount());
        assertMoney("20.00", invoice.lines().getFirst().taxAmount());
        assertMoney("120.00", invoice.lines().getFirst().grossAmount());
        assertEquals(scenario.source().lines().getFirst().taxCategory(), invoice.lines().getFirst().taxCategory());
        assertJournal(accounting, scenario.entityId(), invoice.journalId(), DATE, Map.of(
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("120.00", "0.00"),
                AccountRole.REVENUE, new Amounts("0.00", "100.00"),
                AccountRole.OUTPUT_VAT, new Amounts("0.00", "20.00")));

        ReceivablePayment payment = receivables.payment(ADMIN, scenario.entityId(), result.paymentId());
        assertEquals(ReceivablePaymentStatus.ALLOCATED, payment.status());
        assertMoney("120.00", payment.amount());
        assertMoney("120.00", payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertEquals(invoice.id(), payment.allocations().getFirst().invoiceId());
        assertJournal(accounting, scenario.entityId(), payment.journalId(), DATE, Map.of(
                AccountRole.CASH, new Amounts("120.00", "0.00"),
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("0.00", "120.00")));

        assertStock(inventory, scenario, "3", "60.00");
        List<TrialBalanceRow> balances = accounting.trialBalance(ADMIN, scenario.entityId(), DATE);
        assertBalance(balances, scenario.chart().cashAccountId(), "120.00", "0.00");
        assertBalance(balances, scenario.chart().receivablesAccountId(), "0.00", "0.00");
        assertBalance(balances, scenario.chart().inventoryAccountId(), "60.00", "0.00");
        assertBalance(balances, scenario.chart().outputVatAccountId(), "0.00", "20.00");
        assertBalance(balances, scenario.chart().equityAccountId(), "0.00", "100.00");
        assertBalance(balances, scenario.chart().revenueAccountId(), "0.00", "100.00");
        assertBalance(balances, scenario.chart().cogsAccountId(), "40.00", "0.00");
        assertBalanced(balances);
    }

    private static void assertRefundEvidence(ConfigurableApplicationContext context, Scenario scenario,
                                             CheckoutSettlementResult settlement, CheckoutRefundResult result) {
        AccountingService accounting = context.getBean(AccountingService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        SalesService sales = context.getBean(SalesService.class);

        assertEquals(settlement.checkoutId(), result.checkoutId());
        assertEquals(settlement.salesOrderId(), result.salesOrderId());
        assertEquals(settlement.shipmentId(), result.shipmentId());
        assertEquals(settlement.invoiceId(), result.invoiceId());
        assertEquals(settlement.paymentId(), result.paymentId());
        assertEquals(scenario.refundRequest().salesReturnReference(), result.salesReturnReference());
        assertEquals(scenario.refundRequest().fulfillmentReturnReference(), result.fulfillmentReturnReference());
        assertEquals(scenario.refundRequest().creditNoteReference(), result.creditNoteReference());
        assertEquals(scenario.refundRequest().refundReference(), result.refundReference());
        assertEquals(DATE.plusDays(1), result.refundDate());
        assertEquals("EUR", result.currency());
        assertMoney("60.00", result.refundAmount());
        assertMoney("20.00", result.inventoryValueRestored());
        assertNotNull(result.returnCogsJournalId());

        var authorization = sales.returnAuthorization(ADMIN, scenario.entityId(), result.salesReturnId());
        assertEquals(SalesReturnStatus.APPROVED, authorization.status());
        assertEquals("POSTED", fulfillment.returnDocument(ADMIN, scenario.entityId(),
                result.fulfillmentReturnId()).status());
        assertEquals(ReturnCondition.RESTOCKABLE, fulfillment.returnDocument(ADMIN, scenario.entityId(),
                result.fulfillmentReturnId()).lines().getFirst().condition());
        assertEquals(1, fulfillment.returnStockEffects(ADMIN, scenario.entityId(),
                result.fulfillmentReturnId()).size());

        var credit = receivables.creditNote(ADMIN, scenario.entityId(), result.creditNoteId());
        assertEquals(ReceivableCreditStatus.POSTED, credit.status());
        assertMoney("50.00", credit.netAmount());
        assertMoney("10.00", credit.taxAmount());
        assertMoney("60.00", credit.grossAmount());
        ReceivableInvoice invoice = receivables.invoice(ADMIN, scenario.entityId(), settlement.invoiceId());
        assertMoney("100.00", invoice.netAmount());
        assertMoney("20.00", invoice.taxAmount());
        assertMoney("120.00", invoice.grossAmount());
        assertJournal(accounting, scenario.entityId(), invoice.journalId(), DATE, Map.of(
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("120.00", "0.00"),
                AccountRole.REVENUE, new Amounts("0.00", "100.00"),
                AccountRole.OUTPUT_VAT, new Amounts("0.00", "20.00")));
        assertJournal(accounting, scenario.entityId(), result.creditJournalId(), DATE.plusDays(1), Map.of(
                AccountRole.REVENUE, new Amounts("50.00", "0.00"),
                AccountRole.OUTPUT_VAT, new Amounts("10.00", "0.00"),
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("0.00", "60.00")));
        var paymentRefund = receivables.allocatedPaymentRefund(ADMIN, scenario.entityId(), result.refundReference());
        assertEquals(result.refundId(), paymentRefund.id());
        assertMoney("60.00", paymentRefund.amount());
        assertJournal(accounting, scenario.entityId(), result.refundJournalId(), DATE.plusDays(1), Map.of(
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("60.00", "0.00"),
                AccountRole.CASH, new Amounts("0.00", "60.00")));
        assertJournal(accounting, scenario.entityId(), result.returnCogsJournalId(), DATE.plusDays(1), Map.of(
                AccountRole.INVENTORY, new Amounts("20.00", "0.00"),
                AccountRole.COGS, new Amounts("0.00", "20.00")));

        ReceivablePayment payment = receivables.payment(ADMIN, scenario.entityId(), settlement.paymentId());
        assertMoney("120.00", payment.amount());
        assertMoney("60.00", payment.refundedAmount());
        assertMoney("60.00", payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertJournal(accounting, scenario.entityId(), payment.journalId(), DATE, Map.of(
                AccountRole.CASH, new Amounts("120.00", "0.00"),
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("0.00", "120.00")));
        assertStock(inventory, scenario, "4", "80.00");
        List<TrialBalanceRow> balances = accounting.trialBalance(ADMIN, scenario.entityId(), DATE.plusDays(1));
        assertBalance(balances, scenario.chart().cashAccountId(), "60.00", "0.00");
        assertBalance(balances, scenario.chart().receivablesAccountId(), "0.00", "0.00");
        assertBalance(balances, scenario.chart().inventoryAccountId(), "80.00", "0.00");
        assertBalance(balances, scenario.chart().outputVatAccountId(), "0.00", "10.00");
        assertBalance(balances, scenario.chart().equityAccountId(), "0.00", "100.00");
        assertBalance(balances, scenario.chart().revenueAccountId(), "0.00", "50.00");
        assertBalance(balances, scenario.chart().cogsAccountId(), "20.00", "0.00");
        assertBalanced(balances);
    }

    private static void assertOpeningBalances(List<TrialBalanceRow> rows, Chart chart) {
        assertBalance(rows, chart.cashAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.receivablesAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.inventoryAccountId(), "100.00", "0.00");
        assertBalance(rows, chart.outputVatAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.equityAccountId(), "0.00", "100.00");
        assertBalance(rows, chart.revenueAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.cogsAccountId(), "0.00", "0.00");
        assertBalanced(rows);
    }

    private static void assertJournal(AccountingService accounting, long entityId, Long journalId, LocalDate date,
                                      Map<AccountRole, Amounts> expected) {
        assertNotNull(journalId);
        JournalEntry journal = accounting.journal(ADMIN, entityId, journalId);
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(date, journal.journalDate());
        assertEquals(expected.size(), journal.lines().size());
        for (Map.Entry<AccountRole, Amounts> entry : expected.entrySet()) {
            long accountId = accounting.requireMappedAccount(ADMIN, entityId, entry.getKey()).id();
            var line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                    .findFirst().orElseThrow();
            assertMoney(entry.getValue().debit(), line.debit());
            assertMoney(entry.getValue().credit(), line.credit());
        }
        BigDecimal debits = journal.lines().stream().map(line -> line.debit())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(line -> line.credit())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits));
    }

    private static void assertBalance(List<TrialBalanceRow> rows, long accountId, String debit, String credit) {
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElse(null);
        assertMoney(debit, row == null ? BigDecimal.ZERO : row.debitBalance());
        assertMoney(credit, row == null ? BigDecimal.ZERO : row.creditBalance());
    }

    private static void assertBalanced(List<TrialBalanceRow> rows) {
        BigDecimal debits = rows.stream().map(TrialBalanceRow::debitTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = rows.stream().map(TrialBalanceRow::creditTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits));
        BigDecimal debitBalances = rows.stream().map(TrialBalanceRow::debitBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal creditBalances = rows.stream().map(TrialBalanceRow::creditBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debitBalances.compareTo(creditBalances));
    }

    private static void assertStock(InventoryService inventory, Scenario scenario, String quantity, String value) {
        assertStock(inventory, scenario.entityId(), scenario.warehouseId(), scenario.skuId(), quantity, value);
    }

    private static void assertStock(InventoryService inventory, long entityId, long warehouseId, long skuId,
                                    String quantity, String value) {
        var valuation = inventory.valuation(ADMIN, entityId, warehouseId);
        assertMoney(value, valuation.totalValue());
        assertEquals(1, valuation.rows().size());
        assertEquals(skuId, valuation.rows().getFirst().skuId());
        assertMoney(quantity, valuation.rows().getFirst().quantity());
        assertMoney(value, valuation.rows().getFirst().value());
    }

    private static int movementCount(InventoryService inventory, long entityId) {
        return inventory.searchMovements(ADMIN, entityId, "", 0, 100).entries().size();
    }

    private static long createEntity(PlatformService platform, String code, String name) {
        platform.createLegalEntity(ADMIN, code, name, "EUR");
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, entityId, code + "-FY2042", PERIOD_START, PERIOD_END);
        return entityId;
    }

    private static Chart createChart(AccountingService accounting, long entityId) {
        long cash = account(accounting, entityId, "KS381-CASH", "Checkout cash", AccountType.ASSET);
        long receivables = account(accounting, entityId, "KS381-AR", "Checkout receivables", AccountType.ASSET);
        long inventory = account(accounting, entityId, "KS381-INVENTORY", "Checkout inventory", AccountType.ASSET);
        long outputVat = account(accounting, entityId, "KS381-VAT", "Checkout output VAT", AccountType.LIABILITY);
        long equity = account(accounting, entityId, "KS381-EQUITY", "Checkout opening equity", AccountType.EQUITY);
        long revenue = account(accounting, entityId, "KS381-REVENUE", "Checkout revenue", AccountType.REVENUE);
        long cogs = account(accounting, entityId, "KS381-COGS", "Checkout cost of sales", AccountType.EXPENSE);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, receivables);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INVENTORY, inventory);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, outputVat);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.COGS, cogs);
        return new Chart(cash, receivables, inventory, outputVat, equity, revenue, cogs);
    }

    private static long account(AccountingService accounting, long entityId, String code, String name,
                                AccountType type) {
        return accounting.createAccount(ADMIN, entityId, code, name, type, null);
    }

    private static <T> T rollbackAfterEffects(ConfigurableApplicationContext context,
                                              Supplier<T> operation, Consumer<T> inspect) {
        AtomicReference<T> attempted = new AtomicReference<>();
        TransactionTemplate transaction = new TransactionTemplate(
                context.getBean(PlatformTransactionManager.class));
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            T result = operation.get();
            attempted.set(result);
            inspect.accept(result);
            throw new IllegalStateException("Injected failure after all coordinated effects were written.");
        }));
        return attempted.get();
    }

    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("storefrontClock", clock);
                    beanFactory.registerSingleton("salesClock", clock);
                    beanFactory.registerSingleton("fulfillmentClock", clock);
                    beanFactory.registerSingleton("receivablesClock", clock);
                    beanFactory.registerSingleton("subscriptionClock", clock);
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but was " + actual);
    }

    private record Amounts(String debit, String credit) {}

    private record Chart(long cashAccountId, long receivablesAccountId, long inventoryAccountId,
                         long outputVatAccountId, long equityAccountId, long revenueAccountId,
                         long cogsAccountId) {}

    private record Scenario(long entityId, long customerId, long warehouseId, long binId, long skuId,
                            long priceBookId, StorefrontCheckoutRequest request, StorefrontCheckoutSource source,
                            CheckoutRefundRequest refundRequest, Chart chart,
                            List<TrialBalanceRow> openingBalances, int openingMovementCount) {
        private Scenario {
            openingBalances = List.copyOf(openingBalances);
        }
    }
}