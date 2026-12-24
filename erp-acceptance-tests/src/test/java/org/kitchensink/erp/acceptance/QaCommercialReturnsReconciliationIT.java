// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.payables.api.PayableCreditNote;
import org.kitchensink.erp.payables.api.PayableCreditStatus;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceReceiptAllocationRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayableReturnCreditLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedRefundRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.BankStatement;
import org.kitchensink.erp.treasury.api.MatchSuggestion;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingResult;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingResult;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies customer and supplier returns against their owned stock, ledger, subledger and bank evidence. */
class QaCommercialReturnsReconciliationIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2041, 6, 15);
    private static final LocalDate PERIOD_START = LocalDate.of(2041, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2041, 12, 31);
    private static final Instant FIXED_INSTANT = Instant.parse("2041-06-15T12:00:00Z");
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal THREE = new BigDecimal("3");
    private static final BigDecimal TEN = new BigDecimal("10");
    private static final BigDecimal UNIT_COST = new BigDecimal("40.00");
    private static final BigDecimal UNIT_PRICE = new BigDecimal("70.00");
    private static final BigDecimal VAT_RATE = new BigDecimal("20.00");
    private static final String UNIT = "KS367-EA";
    private static final String SKU = "KS367-SKU";
    private static final String TAX_CATEGORY = "KS367-VAT20";

    @Test
    void customerReturnReconcilesCostCreditRefundAndBankAfterRollbackAndRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-customer-return-reconciliation").toAbsolutePath().normalize();
        CustomerScenario scenario;
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createCustomerScenario(context);
        }
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            verifyCustomerRestart(context, scenario);
        }
    }

    @Test
    void supplierReturnReconcilesOriginalLayerCreditPaymentAndBankAfterRollbackAndRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-supplier-return-reconciliation").toAbsolutePath().normalize();
        SupplierScenario scenario;
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createSupplierScenario(context);
        }
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            verifySupplierRestart(context, scenario);
        }
    }

    private static CustomerScenario createCustomerScenario(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        CrmService crm = context.getBean(CrmService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PricingService pricing = context.getBean(PricingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        SalesService sales = context.getBean(SalesService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        ShipmentPostingWorkflowService shipmentWorkflow = context.getBean(ShipmentPostingWorkflowService.class);
        CustomerReturnPostingWorkflowService returnWorkflow =
                context.getBean(CustomerReturnPostingWorkflowService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        TreasuryService treasury = context.getBean(TreasuryService.class);

        long entityId = createEntity(platform, "KS367-CUSTOMER", "Customer return reconciliation");
        CustomerChart chart = createCustomerChart(accounting, entityId);
        long customerId = crm.createAccount(ADMIN, entityId, "KS367-CUSTOMER-ACCOUNT", "Return reconciliation customer",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "KS367-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        long skuId = createSku(catalog, pricing, entityId);
        long priceBookId = createSalesPriceBook(pricing, entityId, skuId);
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "KS367-C-WH", "Customer return warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "KS367-C-BIN", "Customer return stock");
        long stockReceiptId = inventory.createReceipt(ADMIN, entityId, "KS367-C-OPENING", binId,
                DATE.minusDays(1), "Opening stock for return reconciliation",
                List.of(new StockItemRequest(skuId, TEN, UNIT, UNIT_COST, null, null, List.of(), "Opening stock")));
        inventory.postReceipt(ADMIN, entityId, stockReceiptId);
        long openingJournalId = accounting.postBalanced(ADMIN, entityId, "KS367-C-OPEN-JNL", "OPENING",
                "KS367-C-OPENING", DATE.minusDays(1), "Opening inventory balance", List.of(
                        new JournalLineRequest(chart.inventoryAccountId(), new BigDecimal("400.00"), BigDecimal.ZERO,
                                null, "Ten units at EUR 40.00"),
                        new JournalLineRequest(chart.equityAccountId(), BigDecimal.ZERO, new BigDecimal("400.00"),
                                null, "Opening balance offset")));
        JournalEntry openingJournal = accounting.journal(ADMIN, entityId, openingJournalId);
        assertEquals(JournalStatus.POSTED, openingJournal.status());
        assertEquals(DATE.minusDays(1), openingJournal.journalDate());
        assertEquals(2, openingJournal.lines().size());
        var openingInventory = openingJournal.lines().stream()
                .filter(line -> line.accountId() == chart.inventoryAccountId()).findFirst().orElseThrow();
        var openingEquity = openingJournal.lines().stream()
                .filter(line -> line.accountId() == chart.equityAccountId()).findFirst().orElseThrow();
        assertMoney("400.00", openingInventory.debit());
        assertMoney("0.00", openingInventory.credit());
        assertMoney("0.00", openingEquity.debit());
        assertMoney("400.00", openingEquity.credit());

        long orderId = sales.createOrder(ADMIN, entityId, "KS367-C-SALES-ORDER", customerId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, THREE, null, null)));
        sales.submitOrder(ADMIN, entityId, orderId);
        long firstReservationId = sales.reserveLine(ADMIN, entityId, orderId, 1,
                "KS367-C-RESERVE-ONE", ONE, DATE, null, null);
        long secondReservationId = sales.reserveLine(ADMIN, entityId, orderId, 1,
                "KS367-C-RESERVE-TWO", TWO, DATE.plusDays(1), null, null);
        long firstShipmentId = createPackedShipment(fulfillment, entityId, orderId, firstReservationId, ONE,
                "KS367-C-WAVE-ONE", "KS367-C-SHIP-ONE", "KS367-C-PARCEL-ONE");
        long secondShipmentId = createPackedShipment(fulfillment, entityId, orderId, secondReservationId, TWO,
                "KS367-C-WAVE-TWO", "KS367-C-SHIP-TWO", "KS367-C-PARCEL-TWO");
        ShipmentCostPostingRun firstRun = shipmentWorkflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, firstShipmentId, DATE);
        ShipmentCostPostingRun secondRun = shipmentWorkflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, secondShipmentId, DATE.plusDays(1));
        assertMoney("40.00", firstRun.postings().getFirst().cogsAmount());
        assertMoney("80.00", secondRun.postings().getFirst().cogsAmount());
        assertJournal(accounting, entityId, firstRun.postings().getFirst().journalId(), DATE, Map.of(
                AccountRole.COGS, new Amounts("40.00", "0.00"),
                AccountRole.INVENTORY, new Amounts("0.00", "40.00")));
        assertJournal(accounting, entityId, secondRun.postings().getFirst().journalId(), DATE.plusDays(1), Map.of(
                AccountRole.COGS, new Amounts("80.00", "0.00"),
                AccountRole.INVENTORY, new Amounts("0.00", "80.00")));
        assertInventory(inventory, entityId, warehouseId, skuId, "7", "280.00");

        receivables.configurePaymentTerms(ADMIN, entityId, 14);
        long firstInvoiceId = createAndPostSalesInvoice(receivables, entityId, orderId, firstShipmentId,
                "KS367-C-AR-ONE", "KS367-C-AR-KEY-ONE", DATE, ONE);
        long secondInvoiceId = createAndPostSalesInvoice(receivables, entityId, orderId, secondShipmentId,
                "KS367-C-AR-TWO", "KS367-C-AR-KEY-TWO", DATE.plusDays(1), TWO);
        assertInvoice(receivables.invoice(ADMIN, entityId, firstInvoiceId), "70.00", "14.00", "84.00");
        assertInvoice(receivables.invoice(ADMIN, entityId, secondInvoiceId), "140.00", "28.00", "168.00");

        long paymentId = receivables.recordPayment(ADMIN, entityId, "KS367-C-AR-PAYMENT",
                "KS367-C-AR-PAYMENT-KEY", customerId, new BigDecimal("252.00"), "EUR", DATE.plusDays(1));
        String firstAllocation = "KS367-C-ALLOC-ONE";
        String secondAllocation = "KS367-C-ALLOC-TWO";
        receivables.allocatePayment(ADMIN, entityId, paymentId, firstInvoiceId, firstAllocation,
                new BigDecimal("84.00"));
        receivables.allocatePayment(ADMIN, entityId, paymentId, secondInvoiceId, secondAllocation,
                new BigDecimal("168.00"));
        ReceivablePayment payment = receivables.payment(ADMIN, entityId, paymentId);
        assertMoney("252.00", payment.amount());
        assertMoney("252.00", payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertJournal(accounting, entityId, payment.journalId(), DATE.plusDays(1), Map.of(
                AccountRole.CASH, new Amounts("252.00", "0.00"),
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("0.00", "252.00")));

        long bankAccountId = treasury.createBankAccount(ADMIN, entityId, "KS367-C-BANK",
                "Customer return bank", "EUR", "SIM00KS367CUSTOMER00001");
        long paymentStatementId = treasury.importStatement(ADMIN, entityId, bankAccountId,
                "KS367-C-PAYMENT-STMT", DATE.plusDays(1), BigDecimal.ZERO, new BigDecimal("252.00"),
                bankCsv(DATE.plusDays(1), "252.00", "KS367-C-AR-PAYMENT", "KS367-C-AR-EXT"),
                "KS367-C-PAYMENT-STMT-KEY");
        BankStatement paymentStatement = treasury.statement(ADMIN, entityId, paymentStatementId);
        long paymentStatementLineId = paymentStatement.lines().getFirst().id();
        assertTrue(treasury.suggestMatches(ADMIN, entityId, paymentStatementLineId).stream()
                .anyMatch(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_PAYMENT
                        && candidate.id() == paymentId && candidate.amount().compareTo(new BigDecimal("252.00")) == 0));
        treasury.matchLines(ADMIN, entityId, paymentStatementLineId,
                List.of(new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, paymentId, new BigDecimal("252.00"))));
        assertReconciled(treasury, entityId, bankAccountId, DATE.plusDays(1), "252.00");

        List<TrialBalanceRow> beforeReturn = assertCustomerBalances(accounting, entityId, chart,
                "252.00", "280.00", "42.00", "400.00", "210.00", "120.00", "652.00", "1024.00");
        int movementCountBeforeReturn = movementCount(inventory, entityId);
        long salesReturnId = sales.requestReturn(ADMIN, entityId, orderId, "KS367-C-SALES-RETURN",
                "KS367-C-SALES-RETURN-KEY", "Fictional resalable return",
                List.of(new SalesReturnLineRequest(1, ONE)));
        sales.decideReturn(ADMIN, entityId, salesReturnId, true, "Approve one returned unit");
        long fulfillmentReturnId = fulfillment.receiveReturn(ADMIN, entityId, "KS367-C-RETURN-RECEIPT",
                salesReturnId, List.of(new ReturnLineRequest(1, ONE)));
        fulfillment.inspectReturnLine(ADMIN, entityId, fulfillmentReturnId, 1,
                ReturnCondition.RESTOCKABLE, "Inspected as resalable");
        assertEquals("INSPECTED", fulfillment.returnDocument(ADMIN, entityId, fulfillmentReturnId).status());
        assertTrue(fulfillment.returnStockEffects(ADMIN, entityId, fulfillmentReturnId).isEmpty());
        assertEquals(beforeReturn, accounting.trialBalance(ADMIN, entityId, DATE.plusDays(2)));
        assertInventory(inventory, entityId, warehouseId, skuId, "7", "280.00");
        assertEquals(movementCountBeforeReturn, movementCount(inventory, entityId));

        assertRollbackAfterPosting(context,
                () -> returnWorkflow.postReturnDispositionAndReverseCogs(ADMIN, entityId, fulfillmentReturnId,
                        binId, DATE.plusDays(2)),
                result -> {
                    assertMoney("1.000000", result.restockedQuantity());
                    assertMoney("40.00", result.inventoryValueRestored());
                    assertEquals("POSTED", fulfillment.returnDocument(ADMIN, entityId, fulfillmentReturnId).status());
                    assertInventory(inventory, entityId, warehouseId, skuId, "8", "320.00");
                });
        assertEquals("INSPECTED", fulfillment.returnDocument(ADMIN, entityId, fulfillmentReturnId).status());
        assertTrue(fulfillment.returnStockEffects(ADMIN, entityId, fulfillmentReturnId).isEmpty());
        assertEquals(beforeReturn, accounting.trialBalance(ADMIN, entityId, DATE.plusDays(2)));
        assertInventory(inventory, entityId, warehouseId, skuId, "7", "280.00");
        assertEquals(movementCountBeforeReturn, movementCount(inventory, entityId));
        assertEquals(0, accounting.sourceJournals(ADMIN, entityId, "CUST-RETURN-COGS",
                Long.toString(fulfillmentReturnId), 0, 10).totalJournalCount());
        assertThrows(IllegalArgumentException.class,
                () -> returnWorkflow.customerReturnPostingResult(ADMIN, entityId, fulfillmentReturnId));

        CustomerReturnPostingResult returnPosting = returnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, entityId, fulfillmentReturnId, binId, DATE.plusDays(2));
        assertEquals(returnPosting, returnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, entityId, fulfillmentReturnId, binId, DATE.plusDays(2)));
        assertMoney("1.000000", returnPosting.restockedQuantity());
        assertMoney("0.000000", returnPosting.scrappedQuantity());
        assertMoney("40.00", returnPosting.inventoryValueRestored());
        assertEquals(1, returnPosting.lines().size());
        assertMoney("40.00", returnPosting.lines().getFirst().stockValueChange());
        assertEquals(firstRun.postings().getFirst().journalId(),
                returnPosting.lines().getFirst().sourceCogsJournalId());
        assertJournal(accounting, entityId, returnPosting.returnCogsJournalId(), DATE.plusDays(2), Map.of(
                AccountRole.INVENTORY, new Amounts("40.00", "0.00"),
                AccountRole.COGS, new Amounts("0.00", "40.00")));
        assertInventory(inventory, entityId, warehouseId, skuId, "8", "320.00");

        LocalDate refundDate = DATE.plusDays(2);
        ReceivableAllocatedRefundRequest refundRequest = new ReceivableAllocatedRefundRequest(paymentId,
                firstInvoiceId, firstAllocation, salesReturnId, fulfillmentReturnId,
                "KS367-C-CREDIT-ONE", refundDate, "Refund one resalable returned unit",
                List.of(new ReceivableCreditLineRequest(1, ONE)));
        ReceivableAllocatedPaymentRefund refund = receivables.refundAllocatedPayment(ADMIN, entityId,
                "KS367-C-CASH-REFUND", refundRequest);
        assertEquals(refund, receivables.refundAllocatedPayment(ADMIN, entityId,
                "KS367-C-CASH-REFUND", refundRequest));
        assertMoney("84.00", refund.amount());
        assertEquals(returnPosting.fulfillmentReturnId(), refund.fulfillmentReturnId());
        assertEquals(salesReturnId, refund.salesReturnId());
        assertEquals(returnPosting.fulfillmentReturnId(), fulfillment.returnDocument(
                ADMIN, entityId, fulfillmentReturnId).id());
        assertJournal(accounting, entityId, refund.creditJournalId(), refundDate, Map.of(
                AccountRole.REVENUE, new Amounts("70.00", "0.00"),
                AccountRole.OUTPUT_VAT, new Amounts("14.00", "0.00"),
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("0.00", "84.00")));
        assertJournal(accounting, entityId, refund.refundJournalId(), refundDate, Map.of(
                AccountRole.ACCOUNTS_RECEIVABLE, new Amounts("84.00", "0.00"),
                AccountRole.CASH, new Amounts("0.00", "84.00")));
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(ADMIN, entityId, firstInvoiceId).status());
        assertMoney("0.00", receivables.invoice(ADMIN, entityId, firstInvoiceId).openBalance());
        assertMoney("0.00", receivables.invoice(ADMIN, entityId, secondInvoiceId).openBalance());
        ReceivablePayment refundedPayment = receivables.payment(ADMIN, entityId, paymentId);
        assertMoney("252.00", refundedPayment.amount());
        assertMoney("84.00", refundedPayment.refundedAmount());
        assertMoney("168.00", refundedPayment.allocatedAmount());
        assertMoney("0.00", refundedPayment.remainingAmount());

        long refundStatementId = treasury.importStatement(ADMIN, entityId, bankAccountId,
                "KS367-C-REFUND-STMT", refundDate, new BigDecimal("252.00"), new BigDecimal("168.00"),
                bankCsv(refundDate, "-84.00", "KS367-C-CASH-REFUND", "KS367-C-REFUND-EXT"),
                "KS367-C-REFUND-STMT-KEY");
        BankStatement refundStatement = treasury.statement(ADMIN, entityId, refundStatementId);
        long refundStatementLineId = refundStatement.lines().getFirst().id();
        assertEquals(StatementLineStatus.UNMATCHED, refundStatement.lines().getFirst().status());
        BankReconciliation unmatchedRefundReconciliation = treasury.reconcileReport(
                ADMIN, entityId, bankAccountId, refundDate);
        assertMoney("168.00", unmatchedRefundReconciliation.statementBalance());
        assertMoney("168.00", unmatchedRefundReconciliation.bookBalance());
        assertMoney("0.00", unmatchedRefundReconciliation.difference());
        assertEquals(1, unmatchedRefundReconciliation.unmatchedStatementLines().size());
        assertEquals(1, unmatchedRefundReconciliation.unmatchedBookItems().size());
        assertEquals(MatchTargetType.RECEIVABLE_REFUND,
                unmatchedRefundReconciliation.unmatchedBookItems().getFirst().type());
        assertEquals(refund.id(), unmatchedRefundReconciliation.unmatchedBookItems().getFirst().id());
        assertMoney("84.00", unmatchedRefundReconciliation.unmatchedBookItems().getFirst().amount());
        assertEquals(List.of(refund), receivables.searchAllocatedPaymentRefunds(ADMIN, entityId,
                refundDate, refundDate, refund.reference(), "EUR", 10));
        List<TrialBalanceRow> balances = assertCustomerBalances(accounting, entityId, chart,
                "168.00", "320.00", "28.00", "400.00", "140.00", "80.00", "568.00", "1232.00");

        verifyRefundMatchBoundaries(context, platform, accounting, treasury, entityId,
                refundStatementLineId, refund);
        JournalEntry refundCreditJournal = accounting.journal(ADMIN, entityId, refund.creditJournalId());
        JournalEntry refundJournal = accounting.journal(ADMIN, entityId, refund.refundJournalId());
        MatchTarget refundTarget = new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                refund.id(), refund.amount());
        treasury.matchLines(ADMIN, entityId, refundStatementLineId, List.of(refundTarget));
        assertEquals(StatementLineStatus.MATCHED, treasury.statement(ADMIN, entityId,
                refundStatementId).lines().getFirst().status());
        List<Long> matchGroupIds = treasury.activeMatchGroupIdsForStatementLine(
                ADMIN, entityId, refundStatementLineId);
        assertEquals(1, matchGroupIds.size());
        treasury.unmatch(ADMIN, entityId, matchGroupIds.getFirst(), "Verify refund match release");
        assertEquals(StatementLineStatus.UNMATCHED, treasury.statement(ADMIN, entityId,
                refundStatementId).lines().getFirst().status());
        assertTrue(treasury.activeMatchGroupIdsForStatementLine(ADMIN, entityId,
                refundStatementLineId).isEmpty());
        assertRefundSuggestion(treasury, entityId, refundStatementLineId, refund.id(), "84.00");
        treasury.matchLines(ADMIN, entityId, refundStatementLineId, List.of(refundTarget));
        refundStatement = treasury.statement(ADMIN, entityId, refundStatementId);
        assertEquals(StatementLineStatus.MATCHED, refundStatement.lines().getFirst().status());
        assertEquals(balances, accounting.trialBalance(ADMIN, entityId, refundDate));
        assertEquals(refundCreditJournal, accounting.journal(ADMIN, entityId, refund.creditJournalId()));
        assertEquals(refundJournal, accounting.journal(ADMIN, entityId, refund.refundJournalId()));
        BankReconciliation refundReconciliation = treasury.reconcileReport(
                ADMIN, entityId, bankAccountId, refundDate);
        assertMoney("168.00", refundReconciliation.statementBalance());
        assertMoney("168.00", refundReconciliation.bookBalance());
        assertMoney("0.00", refundReconciliation.difference());
        assertTrue(refundReconciliation.unmatchedStatementLines().isEmpty());
        assertTrue(refundReconciliation.unmatchedBookItems().isEmpty());

        return new CustomerScenario(entityId, customerId, warehouseId, skuId, orderId, firstInvoiceId,
                secondInvoiceId, paymentId, salesReturnId, fulfillmentReturnId, bankAccountId,
                paymentStatementId, refundStatementId, firstAllocation, refundRequest, returnPosting, refund,
                chart, balances, refundCreditJournal, refundJournal, refundStatement, refundReconciliation);
    }

    private static void verifyRefundMatchBoundaries(ConfigurableApplicationContext context,
            PlatformService platform, AccountingService accounting, TreasuryService treasury,
            long entityId, long refundStatementLineId, ReceivableAllocatedPaymentRefund refund) {
        assertRefundSuggestion(treasury, entityId, refundStatementLineId, refund.id(), "84.00");

        long validationBankId = treasury.createBankAccount(ADMIN, entityId, "KS367-C-VALIDATION-EUR",
                "Refund validation EUR account", "EUR", "SIM00KS367VALIDATIONEUR01");
        BankStatement partialStatement = importBoundaryStatement(treasury, entityId, validationBankId,
                "KS367-C-PARTIAL-MATCH", "1000.00", "-30.00", "EUR");
        long partialLineId = partialStatement.lines().getFirst().id();
        treasury.matchLines(ADMIN, entityId, partialLineId, List.of(new MatchTarget(
                MatchTargetType.RECEIVABLE_REFUND, refund.id(), new BigDecimal("30.00"))));
        assertEquals(StatementLineStatus.MATCHED, treasury.statement(ADMIN, entityId,
                partialStatement.id()).lines().getFirst().status());
        assertRefundSuggestion(treasury, entityId, refundStatementLineId, refund.id(), "54.00");
        List<Long> partialGroupIds = treasury.activeMatchGroupIdsForStatementLine(ADMIN, entityId, partialLineId);
        assertEquals(1, partialGroupIds.size());
        treasury.unmatch(ADMIN, entityId, partialGroupIds.getFirst(), "Release partial refund match");
        assertEquals(StatementLineStatus.UNMATCHED, treasury.statement(ADMIN, entityId,
                partialStatement.id()).lines().getFirst().status());
        assertRefundSuggestion(treasury, entityId, refundStatementLineId, refund.id(), "84.00");

        BankStatement wrongSignStatement = importBoundaryStatement(treasury, entityId, validationBankId,
                "KS367-C-WRONG-SIGN", "0.00", "84.00", "EUR");
        long wrongSignLineId = wrongSignStatement.lines().getFirst().id();
        assertNoRefundSuggestion(treasury, entityId, wrongSignLineId);
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, entityId,
                wrongSignLineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, entityId,
                List.of(wrongSignLineId), new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.00"))));
        assertEquals(StatementLineStatus.UNMATCHED, treasury.statement(ADMIN, entityId,
                wrongSignStatement.id()).lines().getFirst().status());

        BankStatement overmatchStatement = importBoundaryStatement(treasury, entityId, validationBankId,
                "KS367-C-OVERMATCH", "1000.00", "-84.01", "EUR");
        long overmatchLineId = overmatchStatement.lines().getFirst().id();
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, entityId,
                overmatchLineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.01")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, entityId,
                List.of(overmatchLineId), new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.01"))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, entityId,
                overmatchLineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("-84.00")))));
        assertEquals(StatementLineStatus.UNMATCHED, treasury.statement(ADMIN, entityId,
                overmatchStatement.id()).lines().getFirst().status());

        long usdBankId = treasury.createBankAccount(ADMIN, entityId, "KS367-C-VALIDATION-USD",
                "Refund validation USD account", "USD", "SIM00KS367VALIDATIONUSD01");
        BankStatement wrongCurrencyStatement = importBoundaryStatement(treasury, entityId, usdBankId,
                "KS367-C-WRONG-CURRENCY", "1000.00", "-84.00", "USD");
        long wrongCurrencyLineId = wrongCurrencyStatement.lines().getFirst().id();
        assertNoRefundSuggestion(treasury, entityId, wrongCurrencyLineId);
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, entityId,
                wrongCurrencyLineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.00")))));
        assertThrows(IllegalArgumentException.class, () -> treasury.matchManyToOne(ADMIN, entityId,
                List.of(wrongCurrencyLineId), new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.00"))));
        assertEquals(StatementLineStatus.UNMATCHED, treasury.statement(ADMIN, entityId,
                wrongCurrencyStatement.id()).lines().getFirst().status());

        long foreignEntityId = createEntity(platform, "KS367-C-FOREIGN", "Foreign refund reconciliation");
        long foreignBankId = treasury.createBankAccount(ADMIN, foreignEntityId, "KS367-X-BANK",
                "Foreign validation EUR account", "EUR", "SIM00KS367FOREIGNBANK01");
        BankStatement foreignStatement = importBoundaryStatement(treasury, foreignEntityId, foreignBankId,
                "KS367-X-FOREIGN-REFUND", "84.00", "-84.00", "EUR");
        long foreignLineId = foreignStatement.lines().getFirst().id();
        assertNoRefundSuggestion(treasury, foreignEntityId, foreignLineId);
        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, foreignEntityId,
                foreignLineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), new BigDecimal("84.00")))));
        assertEquals(StatementLineStatus.UNMATCHED, treasury.statement(ADMIN, foreignEntityId,
                foreignStatement.id()).lines().getFirst().status());

        for (Long journalId : List.of(refund.creditJournalId(), refund.refundJournalId())) {
            assertRollbackAfterPosting(context,
                    () -> accounting.reverseJournal(ADMIN, entityId, journalId,
                            "KS367-RV-" + journalId, DATE.plusDays(3),
                            "Verify refund cannot match while a source journal is reversed"),
                    reversalId -> {
                        assertEquals(JournalStatus.REVERSED,
                                accounting.journal(ADMIN, entityId, journalId).status());
                        assertEquals(journalId, accounting.journal(ADMIN, entityId, reversalId).reversalOfId());
                        assertThrows(IllegalArgumentException.class, () -> treasury.matchLines(ADMIN, entityId,
                                refundStatementLineId, List.of(new MatchTarget(MatchTargetType.RECEIVABLE_REFUND,
                                        refund.id(), refund.amount()))));
                    });
            assertEquals(JournalStatus.POSTED, accounting.journal(ADMIN, entityId, journalId).status());
        }
    }

    private static void assertRefundSuggestion(TreasuryService treasury, long entityId, long statementLineId,
            long refundId, String amount) {
        List<MatchSuggestion> refundSuggestions = treasury.suggestMatches(ADMIN, entityId, statementLineId).stream()
                .filter(suggestion -> suggestion.type() == MatchTargetType.RECEIVABLE_REFUND).toList();
        assertEquals(1, refundSuggestions.size());
        assertEquals(refundId, refundSuggestions.getFirst().id());
        assertEquals("EUR", refundSuggestions.getFirst().currency());
        assertMoney(amount, refundSuggestions.getFirst().amount());
    }

    private static void assertNoRefundSuggestion(TreasuryService treasury, long entityId, long statementLineId) {
        assertTrue(treasury.suggestMatches(ADMIN, entityId, statementLineId).stream()
                .noneMatch(suggestion -> suggestion.type() == MatchTargetType.RECEIVABLE_REFUND));
    }

    private static BankStatement importBoundaryStatement(TreasuryService treasury, long entityId, long bankId,
            String reference, String opening, String amount, String currency) {
        LocalDate statementDate = DATE.plusDays(2);
        BigDecimal openingBalance = new BigDecimal(opening);
        BigDecimal closingBalance = openingBalance.add(new BigDecimal(amount));
        long statementId = treasury.importStatement(ADMIN, entityId, bankId, reference, statementDate,
                openingBalance, closingBalance,
                bankCsv(statementDate, amount, currency, reference + "-LINE", reference + "-EXT"),
                reference + "-KEY");
        return treasury.statement(ADMIN, entityId, statementId);
    }

    private static void verifyCustomerRestart(ConfigurableApplicationContext context, CustomerScenario scenario) {
        AccountingService accounting = context.getBean(AccountingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        CustomerReturnPostingWorkflowService returnWorkflow =
                context.getBean(CustomerReturnPostingWorkflowService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        TreasuryService treasury = context.getBean(TreasuryService.class);

        assertEquals(scenario.returnPosting(), returnWorkflow.customerReturnPostingResult(
                ADMIN, scenario.entityId(), scenario.fulfillmentReturnId()));
        assertEquals(scenario.returnPosting(), returnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), scenario.fulfillmentReturnId(),
                scenario.returnPosting().destinationBinId(), DATE.plusDays(2)));
        assertEquals(scenario.refund(), receivables.allocatedPaymentRefund(
                ADMIN, scenario.entityId(), "KS367-C-CASH-REFUND"));
        assertEquals(scenario.refund(), receivables.refundAllocatedPayment(
                ADMIN, scenario.entityId(), "KS367-C-CASH-REFUND", scenario.refundRequest()));
        assertEquals("POSTED", fulfillment.returnDocument(ADMIN, scenario.entityId(),
                scenario.fulfillmentReturnId()).status());
        assertEquals(1, fulfillment.returnStockEffects(ADMIN, scenario.entityId(),
                scenario.fulfillmentReturnId()).size());
        assertInventory(inventory, scenario.entityId(), scenario.warehouseId(), scenario.skuId(), "8", "320.00");
        assertEquals(4, movementCount(inventory, scenario.entityId()));
        assertMoney("0.00", receivables.invoice(ADMIN, scenario.entityId(), scenario.firstInvoiceId()).openBalance());
        assertMoney("0.00", receivables.invoice(ADMIN, scenario.entityId(), scenario.secondInvoiceId()).openBalance());
        assertMoney("84.00", receivables.payment(ADMIN, scenario.entityId(), scenario.paymentId()).refundedAmount());
        assertEquals(StatementLineStatus.MATCHED, treasury.statement(ADMIN, scenario.entityId(),
                scenario.paymentStatementId()).lines().getFirst().status());
        assertEquals(scenario.refundStatement(), treasury.statement(ADMIN, scenario.entityId(),
                scenario.refundStatementId()));
        assertEquals(StatementLineStatus.MATCHED, treasury.statement(ADMIN, scenario.entityId(),
                scenario.refundStatementId()).lines().getFirst().status());
        assertEquals(scenario.refundCreditJournal(), accounting.journal(ADMIN, scenario.entityId(),
                scenario.refund().creditJournalId()));
        assertEquals(scenario.refundJournal(), accounting.journal(ADMIN, scenario.entityId(),
                scenario.refund().refundJournalId()));
        assertReconciled(treasury, scenario.entityId(), scenario.bankAccountId(), DATE.plusDays(2), "168.00");
        assertEquals(scenario.refundReconciliation(), treasury.reconcileReport(ADMIN,
                scenario.entityId(), scenario.bankAccountId(), DATE.plusDays(2)));
        assertEquals(scenario.balances(), accounting.trialBalance(ADMIN, scenario.entityId(), DATE.plusDays(2)));
    }

    private static SupplierScenario createSupplierScenario(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        CrmService crm = context.getBean(CrmService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PricingService pricing = context.getBean(PricingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        ProcurementService procurement = context.getBean(ProcurementService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        PurchaseReceiptPostingWorkflowService receiptWorkflow =
                context.getBean(PurchaseReceiptPostingWorkflowService.class);
        SupplierReturnPostingWorkflowService returnWorkflow =
                context.getBean(SupplierReturnPostingWorkflowService.class);
        TreasuryService treasury = context.getBean(TreasuryService.class);

        long entityId = createEntity(platform, "KS367-SUPPLIER", "Supplier return reconciliation");
        SupplierChart chart = createSupplierChart(accounting, entityId);
        String approverId = "ks367-proc-approver";
        platform.createLocalPersona(ADMIN, approverId, "Supplier purchase approver", Actor.Role.ADMIN);
        Actor approver = platform.localActor(approverId);
        long supplierId = crm.createAccount(ADMIN, entityId, "KS367-SUPPLIER-ACCOUNT", "Return reconciliation supplier",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, null, "KS367-SUPPLIER-ID");
        long skuId = createSku(catalog, pricing, entityId);
        procurement.configure(ADMIN, entityId, new BigDecimal("10000.00"), BigDecimal.ZERO);
        payables.configure(ADMIN, entityId, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"));
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "KS367-S-WH", "Supplier return warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "KS367-S-BIN", "Supplier return stock");

        long orderId = procurement.createPurchaseOrder(ADMIN, entityId, "KS367-S-PO", supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, TEN, UNIT, UNIT_COST, "Returnable stock")));
        procurement.submitPurchaseOrder(ADMIN, entityId, orderId);
        procurement.approvePurchaseOrder(approver, entityId, orderId, "Approved for supplier return acceptance");
        procurement.acknowledgePurchaseOrder(ADMIN, entityId, orderId, "KS367-S-ACK", DATE);
        long receiptId = procurement.recordReceipt(ADMIN, entityId, orderId, "KS367-S-RECEIPT-KEY",
                "KS367-S-RECEIPT", DATE, List.of(new PurchaseReceiptLineRequest(1, TEN, UNIT, null, null)));
        PurchaseReceiptPostingResult receiptPosting = receiptWorkflow.postReceipt(ADMIN, entityId, receiptId, binId);
        assertEquals(1, receiptPosting.lines().size());
        assertMoney("10.000000", receiptPosting.lines().getFirst().baseQuantity());
        assertMoney("400.00", receiptPosting.lines().getFirst().sourceExtension());
        assertInventory(inventory, entityId, warehouseId, skuId, "10", "400.00");
        assertJournal(accounting, entityId, receiptPosting.lines().getFirst().journalId(), DATE, Map.of(
                AccountRole.INVENTORY, new Amounts("400.00", "0.00"),
                AccountRole.RECEIPT_ACCRUAL, new Amounts("0.00", "400.00")));

        long invoiceId = payables.createSupplierInvoice(ADMIN, entityId, "KS367-S-AP-INVOICE",
                "KS367-S-AP-INVOICE-KEY", supplierId, orderId, DATE, "KS367-S-SUPPLIER-INVOICE",
                List.of(new PayableInvoiceLineRequest(1, TEN, UNIT_COST, TAX_CATEGORY, null, null,
                        List.of(new PayableInvoiceReceiptAllocationRequest(receiptId, 1, TEN)))));
        payables.matchInvoice(ADMIN, entityId, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(ADMIN, entityId, invoiceId).status());
        payables.postInvoice(ADMIN, entityId, invoiceId);
        assertMoney("400.00", payables.invoice(ADMIN, entityId, invoiceId).netAmount());
        assertMoney("80.00", payables.invoice(ADMIN, entityId, invoiceId).taxAmount());
        assertMoney("480.00", payables.invoice(ADMIN, entityId, invoiceId).openBalance());
        List<TrialBalanceRow> beforeReturn = assertSupplierBalances(accounting, entityId, chart,
                "400.00", "0.00", "80.00", "480.00", "0.00", "480.00", "880.00");
        int movementCountBeforeReturn = movementCount(inventory, entityId);

        long supplierReturnId = procurement.returnToSupplier(ADMIN, entityId, receiptId, 1,
                "KS367-S-RETURN", ONE, DATE.plusDays(1), "Fictional return of one unit");
        assertEquals("RECORDED", procurement.supplierReturn(ADMIN, entityId, supplierReturnId).status());
        assertFalse(procurement.supplierReturn(ADMIN, entityId, supplierReturnId).financiallyPosted());
        assertInventory(inventory, entityId, warehouseId, skuId, "10", "400.00");
        assertEquals(beforeReturn, accounting.trialBalance(ADMIN, entityId, DATE.plusDays(1)));
        assertEquals(movementCountBeforeReturn, movementCount(inventory, entityId));

        long creditNoteId = payables.createReturnCreditNote(ADMIN, entityId, "KS367-S-RETURN-CREDIT",
                "KS367-S-RETURN-CREDIT-KEY", invoiceId, DATE.plusDays(1),
                List.of(new PayableReturnCreditLineRequest(supplierReturnId, 1, ONE)));
        assertEquals(PayableCreditStatus.DRAFT, payables.creditNote(ADMIN, entityId, creditNoteId).status());
        assertMoney("48.00", payables.creditNote(ADMIN, entityId, creditNoteId).grossAmount());

        assertRollbackAfterPosting(context,
                () -> returnWorkflow.postSupplierReturnAndCredit(ADMIN, entityId, supplierReturnId, creditNoteId),
                result -> {
                    assertMoney("40.00", result.inventoryValueRemoved());
                    assertMoney("48.00", result.creditGrossAmount());
                    assertTrue(procurement.supplierReturn(ADMIN, entityId, supplierReturnId).financiallyPosted());
                    assertEquals(PayableCreditStatus.POSTED,
                            payables.creditNote(ADMIN, entityId, creditNoteId).status());
                    assertInventory(inventory, entityId, warehouseId, skuId, "9", "360.00");
                });
        assertEquals("RECORDED", procurement.supplierReturn(ADMIN, entityId, supplierReturnId).status());
        assertFalse(procurement.supplierReturn(ADMIN, entityId, supplierReturnId).financiallyPosted());
        PayableCreditNote uncommittedCredit = payables.creditNote(ADMIN, entityId, creditNoteId);
        assertEquals(PayableCreditStatus.DRAFT, uncommittedCredit.status());
        assertNull(uncommittedCredit.journalId());
        assertInventory(inventory, entityId, warehouseId, skuId, "10", "400.00");
        assertEquals(beforeReturn, accounting.trialBalance(ADMIN, entityId, DATE.plusDays(1)));
        assertEquals(movementCountBeforeReturn, movementCount(inventory, entityId));
        assertThrows(IllegalArgumentException.class,
                () -> returnWorkflow.supplierReturnPostingResult(ADMIN, entityId, supplierReturnId));

        SupplierReturnPostingResult returnPosting = returnWorkflow.postSupplierReturnAndCredit(
                ADMIN, entityId, supplierReturnId, creditNoteId);
        assertEquals(returnPosting, returnWorkflow.postSupplierReturnAndCredit(
                ADMIN, entityId, supplierReturnId, creditNoteId));
        assertMoney("1.000000", returnPosting.baseQuantity());
        assertMoney("40.00", returnPosting.inventoryValueRemoved());
        assertMoney("40.00", returnPosting.creditNetAmount());
        assertMoney("8.00", returnPosting.creditTaxAmount());
        assertMoney("48.00", returnPosting.creditGrossAmount());
        assertEquals(supplierReturnId, procurement.supplierReturn(ADMIN, entityId, supplierReturnId).id());
        assertTrue(procurement.supplierReturn(ADMIN, entityId, supplierReturnId).financiallyPosted());
        assertEquals(PayableCreditStatus.POSTED, payables.creditNote(ADMIN, entityId, creditNoteId).status());
        assertEquals(returnPosting.creditJournalId(), payables.creditNote(ADMIN, entityId, creditNoteId).journalId());
        assertJournal(accounting, entityId, returnPosting.returnJournalId(), DATE.plusDays(1), Map.of(
                AccountRole.RECEIPT_ACCRUAL, new Amounts("40.00", "0.00"),
                AccountRole.INVENTORY, new Amounts("0.00", "40.00")));
        assertJournal(accounting, entityId, returnPosting.creditJournalId(), DATE.plusDays(1), Map.of(
                AccountRole.ACCOUNTS_PAYABLE, new Amounts("48.00", "0.00"),
                AccountRole.RECEIPT_ACCRUAL, new Amounts("0.00", "40.00"),
                AccountRole.INPUT_VAT, new Amounts("0.00", "8.00")));
        assertInventory(inventory, entityId, warehouseId, skuId, "9", "360.00");
        assertMoney("432.00", payables.invoice(ADMIN, entityId, invoiceId).openBalance());
        assertMoney("432.00", payables.supplierOpenBalance(ADMIN, entityId, supplierId));

        long paymentId = payables.recordPayment(ADMIN, entityId, "KS367-S-AP-PAYMENT",
                "KS367-S-AP-PAYMENT-KEY", supplierId, new BigDecimal("432.00"), "EUR", DATE.plusDays(2));
        payables.allocatePayment(ADMIN, entityId, paymentId, invoiceId, new BigDecimal("432.00"));
        PayablePayment payment = payables.payment(ADMIN, entityId, paymentId);
        assertMoney("432.00", payment.amount());
        assertMoney("432.00", payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertMoney("0.00", payables.invoice(ADMIN, entityId, invoiceId).openBalance());
        assertMoney("0.00", payables.supplierOpenBalance(ADMIN, entityId, supplierId));
        assertJournal(accounting, entityId, payment.journalId(), DATE.plusDays(2), Map.of(
                AccountRole.ACCOUNTS_PAYABLE, new Amounts("432.00", "0.00"),
                AccountRole.CASH, new Amounts("0.00", "432.00")));

        long bankAccountId = treasury.createBankAccount(ADMIN, entityId, "KS367-S-BANK",
                "Supplier return bank", "EUR", "SIM00KS367SUPPLIER00001");
        long statementId = treasury.importStatement(ADMIN, entityId, bankAccountId, "KS367-S-PAYMENT-STMT",
                DATE.plusDays(2), BigDecimal.ZERO, new BigDecimal("-432.00"),
                bankCsv(DATE.plusDays(2), "-432.00", "KS367-S-AP-PAYMENT", "KS367-S-AP-EXT"),
                "KS367-S-PAYMENT-STMT-KEY");
        BankStatement statement = treasury.statement(ADMIN, entityId, statementId);
        long statementLineId = statement.lines().getFirst().id();
        assertTrue(treasury.suggestMatches(ADMIN, entityId, statementLineId).stream()
                .anyMatch(candidate -> candidate.type() == MatchTargetType.PAYABLE_PAYMENT
                        && candidate.id() == paymentId && candidate.amount().compareTo(new BigDecimal("432.00")) == 0));
        treasury.matchLines(ADMIN, entityId, statementLineId,
                List.of(new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, paymentId, new BigDecimal("432.00"))));
        assertEquals(StatementLineStatus.MATCHED,
                treasury.statement(ADMIN, entityId, statementId).lines().getFirst().status());
        assertReconciled(treasury, entityId, bankAccountId, DATE.plusDays(2), "-432.00");
        List<TrialBalanceRow> balances = assertSupplierBalances(accounting, entityId, chart,
                "360.00", "0.00", "72.00", "0.00", "432.00", "432.00", "1400.00");

        return new SupplierScenario(entityId, supplierId, skuId, warehouseId, receiptId, orderId, invoiceId,
                supplierReturnId, creditNoteId, paymentId, bankAccountId, statementId, returnPosting,
                receiptPosting, balances, chart);
    }

    private static void verifySupplierRestart(ConfigurableApplicationContext context, SupplierScenario scenario) {
        AccountingService accounting = context.getBean(AccountingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        ProcurementService procurement = context.getBean(ProcurementService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        PurchaseReceiptPostingWorkflowService receiptWorkflow =
                context.getBean(PurchaseReceiptPostingWorkflowService.class);
        SupplierReturnPostingWorkflowService returnWorkflow =
                context.getBean(SupplierReturnPostingWorkflowService.class);
        TreasuryService treasury = context.getBean(TreasuryService.class);

        assertEquals(scenario.receiptPosting(), receiptWorkflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.receiptId(), scenario.returnPosting().sourceBinId()));
        assertEquals(scenario.returnPosting(), returnWorkflow.supplierReturnPostingResult(
                ADMIN, scenario.entityId(), scenario.supplierReturnId()));
        assertEquals(scenario.returnPosting(), returnWorkflow.postSupplierReturnAndCredit(
                ADMIN, scenario.entityId(), scenario.supplierReturnId(), scenario.creditNoteId()));
        assertTrue(procurement.supplierReturn(ADMIN, scenario.entityId(), scenario.supplierReturnId()).financiallyPosted());
        assertEquals(PayableCreditStatus.POSTED,
                payables.creditNote(ADMIN, scenario.entityId(), scenario.creditNoteId()).status());
        assertMoney("0.00", payables.invoice(ADMIN, scenario.entityId(), scenario.invoiceId()).openBalance());
        assertMoney("432.00", payables.payment(ADMIN, scenario.entityId(), scenario.paymentId()).amount());
        assertInventory(inventory, scenario.entityId(), scenario.warehouseId(), scenario.skuId(), "9", "360.00");
        assertEquals(2, movementCount(inventory, scenario.entityId()));
        assertEquals(StatementLineStatus.MATCHED, treasury.statement(ADMIN, scenario.entityId(),
                scenario.statementId()).lines().getFirst().status());
        assertReconciled(treasury, scenario.entityId(), scenario.bankAccountId(), DATE.plusDays(2), "-432.00");
        assertEquals(scenario.balances(), accounting.trialBalance(ADMIN, scenario.entityId(), DATE.plusDays(2)));
    }

    private static long createEntity(PlatformService platform, String code, String name) {
        platform.createLegalEntity(ADMIN, code, name, "EUR");
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, entityId, code + "-FY2041", PERIOD_START, PERIOD_END);
        return entityId;
    }

    private static CustomerChart createCustomerChart(AccountingService accounting, long entityId) {
        long cash = account(accounting, entityId, "KS367-C-CASH", "Customer cash", AccountType.ASSET);
        long receivables = account(accounting, entityId, "KS367-C-AR", "Customer receivables", AccountType.ASSET);
        long inventory = account(accounting, entityId, "KS367-C-INV", "Customer inventory", AccountType.ASSET);
        long outputVat = account(accounting, entityId, "KS367-C-VAT", "Customer output VAT", AccountType.LIABILITY);
        long equity = account(accounting, entityId, "KS367-C-EQUITY", "Customer opening equity", AccountType.EQUITY);
        long revenue = account(accounting, entityId, "KS367-C-REVENUE", "Customer revenue", AccountType.REVENUE);
        long cogs = account(accounting, entityId, "KS367-C-COGS", "Customer cost of sales", AccountType.EXPENSE);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, receivables);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INVENTORY, inventory);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, outputVat);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.COGS, cogs);
        return new CustomerChart(cash, receivables, inventory, outputVat, equity, revenue, cogs);
    }

    private static SupplierChart createSupplierChart(AccountingService accounting, long entityId) {
        long cash = account(accounting, entityId, "KS367-S-CASH", "Supplier cash", AccountType.ASSET);
        long inventory = account(accounting, entityId, "KS367-S-INV", "Supplier inventory", AccountType.ASSET);
        long accrual = account(accounting, entityId, "KS367-S-ACCRUAL", "Supplier receipt accrual",
                AccountType.LIABILITY);
        long inputVat = account(accounting, entityId, "KS367-S-VAT", "Supplier input VAT", AccountType.ASSET);
        long payables = account(accounting, entityId, "KS367-S-AP", "Supplier payables", AccountType.LIABILITY);
        long expense = account(accounting, entityId, "KS367-S-EXPENSE", "Supplier price variance", AccountType.EXPENSE);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INVENTORY, inventory);
        accounting.mapAccount(ADMIN, entityId, AccountRole.RECEIPT_ACCRUAL, accrual);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INPUT_VAT, inputVat);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_PAYABLE, payables);
        accounting.mapAccount(ADMIN, entityId, AccountRole.EXPENSE, expense);
        return new SupplierChart(cash, inventory, accrual, inputVat, payables, expense);
    }

    private static long createSku(CatalogService catalog, PricingService pricing, long entityId) {
        catalog.createFamily(ADMIN, entityId, "KS367-FAMILY", "Commercial return products");
        catalog.createCategory(ADMIN, entityId, "KS367-CATEGORY", "Commercial return goods", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Acceptance each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, SKU, "Fictional returnable pump",
                "KS367-FAMILY", "KS367-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive illustrative 20 percent VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, VAT_RATE, false, PERIOD_START, PERIOD_END);
        return skuId;
    }

    private static long createSalesPriceBook(PricingService pricing, long entityId, long skuId) {
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, TAX_CATEGORY);
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, "KS367-C-BOOK",
                "Customer return acceptance book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, priceBookId, skuId, UNIT_PRICE, TAX_CATEGORY);
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
        return priceBookId;
    }

    private static long account(AccountingService accounting, long entityId, String code, String name,
                                AccountType type) {
        return accounting.createAccount(ADMIN, entityId, code, name, type, null);
    }

    private static long createPackedShipment(FulfillmentService fulfillment, long entityId, long orderId,
                                             long reservationId, BigDecimal quantity, String waveReference,
                                             String shipmentReference, String parcelReference) {
        long waveId = fulfillment.createPickWave(ADMIN, entityId, waveReference, orderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, entityId, waveId);
        fulfillment.recordPick(ADMIN, entityId, waveId, 1, quantity);
        long shipmentId = fulfillment.createShipment(ADMIN, entityId, shipmentReference, waveId,
                "Fictional recipient", "1 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, entityId, shipmentId, parcelReference, "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, entityId, shipmentId, parcelId, 1, quantity);
        var rates = fulfillment.simulateRates(ADMIN, entityId, shipmentId, shipmentReference + "-RATE");
        fulfillment.selectRate(ADMIN, entityId, shipmentId, rates.getFirst().id());
        fulfillment.markPacked(ADMIN, entityId, shipmentId);
        return shipmentId;
    }

    private static long createAndPostSalesInvoice(ReceivablesService receivables, long entityId, long orderId,
                                                  long shipmentId, String reference, String sourceKey,
                                                  LocalDate invoiceDate, BigDecimal quantity) {
        long invoiceId = receivables.createSalesInvoice(ADMIN, entityId, reference, sourceKey, orderId, invoiceDate,
                List.of(new ReceivableInvoiceLineRequest(1, quantity, shipmentId)));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        return invoiceId;
    }

    private static void assertInvoice(ReceivableInvoice invoice, String net, String tax, String gross) {
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertMoney(net, invoice.netAmount());
        assertMoney(tax, invoice.taxAmount());
        assertMoney(gross, invoice.grossAmount());
        assertMoney(gross, invoice.openBalance());
    }

    private static void assertInventory(InventoryService inventory, long entityId, long warehouseId,
                                        long skuId, String quantity, String value) {
        var valuation = inventory.valuation(ADMIN, entityId, warehouseId);
        assertMoney(value, valuation.totalValue());
        assertEquals(1, valuation.rows().size());
        assertEquals(skuId, valuation.rows().getFirst().skuId());
        assertMoney(quantity, valuation.rows().getFirst().quantity());
        assertMoney(value, valuation.rows().getFirst().value());
    }

    private static List<TrialBalanceRow> assertCustomerBalances(AccountingService accounting, long entityId,
                                                                 CustomerChart chart, String cash, String inventory,
                                                                 String outputVat, String equity, String revenue,
                                                                 String cogs, String endingBalanceTotal,
                                                                 String activityTotal) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, DATE.plusDays(2));
        assertBalance(rows, chart.cashAccountId(), cash, "0.00");
        assertBalance(rows, chart.receivablesAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.inventoryAccountId(), inventory, "0.00");
        assertBalance(rows, chart.outputVatAccountId(), "0.00", outputVat);
        assertBalance(rows, chart.equityAccountId(), "0.00", equity);
        assertBalance(rows, chart.revenueAccountId(), "0.00", revenue);
        assertBalance(rows, chart.cogsAccountId(), cogs, "0.00");
        assertMoney(endingBalanceTotal, rows.stream().map(TrialBalanceRow::debitBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney(endingBalanceTotal, rows.stream().map(TrialBalanceRow::creditBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney(activityTotal, rows.stream().map(TrialBalanceRow::debitTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney(activityTotal, rows.stream().map(TrialBalanceRow::creditTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return rows;
    }

    private static List<TrialBalanceRow> assertSupplierBalances(AccountingService accounting, long entityId,
                                                                SupplierChart chart, String inventory,
                                                                String accrual, String inputVat, String payables,
                                                                String cashCredit, String debitBalanceTotal,
                                                                String activityTotal) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, DATE.plusDays(2));
        assertBalance(rows, chart.cashAccountId(), "0.00", cashCredit);
        assertBalance(rows, chart.inventoryAccountId(), inventory, "0.00");
        assertBalance(rows, chart.accrualAccountId(), "0.00", accrual);
        assertBalance(rows, chart.inputVatAccountId(), inputVat, "0.00");
        assertBalance(rows, chart.payablesAccountId(), "0.00", payables);
        assertBalance(rows, chart.expenseAccountId(), "0.00", "0.00");
        assertMoney(debitBalanceTotal, rows.stream().map(TrialBalanceRow::debitBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney(debitBalanceTotal, rows.stream().map(TrialBalanceRow::creditBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney(activityTotal, rows.stream().map(TrialBalanceRow::debitTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney(activityTotal, rows.stream().map(TrialBalanceRow::creditTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return rows;
    }

    private static void assertBalance(List<TrialBalanceRow> rows, long accountId, String debit, String credit) {
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElse(null);
        assertMoney(debit, row == null ? BigDecimal.ZERO : row.debitBalance());
        assertMoney(credit, row == null ? BigDecimal.ZERO : row.creditBalance());
    }

    private static void assertJournal(AccountingService accounting, long entityId, Long journalId, LocalDate date,
                                      Map<AccountRole, Amounts> expected) {
        JournalEntry journal = accounting.journal(ADMIN, entityId, journalId);
        assertEquals(entityId, journal.entityId());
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

    private static void assertReconciled(TreasuryService treasury, long entityId, long bankAccountId,
                                         LocalDate asOf, String balance) {
        BankReconciliation report = treasury.reconcileReport(ADMIN, entityId, bankAccountId, asOf);
        assertMoney(balance, report.statementBalance());
        assertMoney(balance, report.bookBalance());
        assertMoney("0.00", report.difference());
        assertTrue(report.unmatchedBookItems().isEmpty());
    }

    private static String bankCsv(LocalDate date, String amount, String reference, String externalId) {
        return bankCsv(date, amount, "EUR", reference, externalId);
    }

    private static String bankCsv(LocalDate date, String amount, String currency,
                                  String reference, String externalId) {
        return """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                %1$s,%1$s,%2$s,%3$s,Fictional counterparty,%4$s,%5$s
                """.formatted(date, amount, currency, reference, externalId);
    }

    private static int movementCount(InventoryService inventory, long entityId) {
        return inventory.searchMovements(ADMIN, entityId, "", 0, 100).entries().size();
    }

    private static <T> void assertRollbackAfterPosting(ConfigurableApplicationContext context,
                                                      Supplier<T> posting, Consumer<T> inspect) {
        TransactionTemplate transaction = new TransactionTemplate(
                context.getBean(PlatformTransactionManager.class));
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            T result = posting.get();
            inspect.accept(result);
            throw new IllegalStateException("Injected failure after all coordinated effects were written.");
        }));
    }

    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("salesClock", clock);
                    beanFactory.registerSingleton("fulfillmentClock", clock);
                    beanFactory.registerSingleton("receivablesClock", clock);
                    beanFactory.registerSingleton("procurementClock", clock);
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

    private record CustomerChart(long cashAccountId, long receivablesAccountId, long inventoryAccountId,
                                 long outputVatAccountId, long equityAccountId, long revenueAccountId,
                                 long cogsAccountId) {}

    private record SupplierChart(long cashAccountId, long inventoryAccountId, long accrualAccountId,
                                 long inputVatAccountId, long payablesAccountId, long expenseAccountId) {}

    private record CustomerScenario(long entityId, long customerId, long warehouseId, long skuId, long orderId,
                                    long firstInvoiceId, long secondInvoiceId, long paymentId, long salesReturnId,
                                    long fulfillmentReturnId, long bankAccountId, long paymentStatementId,
                                    long refundStatementId, String firstAllocation,
                                    ReceivableAllocatedRefundRequest refundRequest,
                                    CustomerReturnPostingResult returnPosting,
                                    ReceivableAllocatedPaymentRefund refund, CustomerChart chart,
                                    List<TrialBalanceRow> balances, JournalEntry refundCreditJournal,
                                    JournalEntry refundJournal, BankStatement refundStatement,
                                    BankReconciliation refundReconciliation) {
        private CustomerScenario {
            balances = List.copyOf(balances);
        }
    }

    private record SupplierScenario(long entityId, long supplierId, long skuId, long warehouseId, long receiptId,
                                    long orderId, long invoiceId, long supplierReturnId, long creditNoteId,
                                    long paymentId, long bankAccountId, long statementId,
                                    SupplierReturnPostingResult returnPosting,
                                    PurchaseReceiptPostingResult receiptPosting, List<TrialBalanceRow> balances,
                                    SupplierChart chart) {
        private SupplierScenario {
            balances = List.copyOf(balances);
        }
    }
}