// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesReservation;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.BankStatement;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.MovementCostPostingStatus;
import org.kitchensink.erp.workflow.api.MovementLineCostPosting;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Verifies the complete lead-to-bank journey and its durable public source links. */
class QaQuoteToBankIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Instant FIXED_INSTANT = Instant.parse("2030-07-05T12:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2030, 7, 5);
    private static final BigDecimal QUANTITY = new BigDecimal("3");
    private static final BigDecimal UNIT_PRICE = new BigDecimal("70.00");
    private static final BigDecimal UNIT_COST = new BigDecimal("20.00");
    private static final BigDecimal INITIAL_STOCK_VALUE = new BigDecimal("60.00");
    private static final BigDecimal NET = new BigDecimal("210.00");
    private static final BigDecimal VAT = new BigDecimal("42.00");
    private static final BigDecimal GROSS = new BigDecimal("252.00");
    private static final BigDecimal COGS = new BigDecimal("60.00");
    private static final String UNIT = "KSREC353-EA";
    private static final String TAX_CATEGORY = "KSREC353-VAT20";
    private static final String STATEMENT_CSV = """
            bookingDate,valueDate,amount,currency,counterparty,reference,externalId
            2030-07-05,2030-07-05,252.00,EUR,Fictional customer,KSREC353-AR-PAYMENT,KSREC353-EXT-1
            """;

    /** Runs the commercial journey, closes the context, then verifies durable retries after reopening the same DB. */
    @Test
    void leadToCashReconcilesExactlyAndRetainsLinksAcrossFileDatabaseRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        addQuotationApiRead();
        Path database = temporary.resolve("qa-quote-to-bank").toAbsolutePath().normalize();
        Scenario scenario;
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createAndReconcile(context);
        }
        try (ConfigurableApplicationContext context = startDatabase(database)) {
            verifyDurabilityAndRetries(context, scenario);
        }
    }

    /** Builds and reconciles one fully shipped order from a converted lead using only public contracts. */
    private static Scenario createAndReconcile(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        CrmService crm = context.getBean(CrmService.class);
        CrmWorkflowService crmWorkflows = context.getBean(CrmWorkflowService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PricingService pricing = context.getBean(PricingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        QuotationService quotations = context.getBean(QuotationService.class);
        SalesService sales = context.getBean(SalesService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        ShipmentPostingWorkflowService shipmentWorkflow = context.getBean(ShipmentPostingWorkflowService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        TreasuryService treasury = context.getBean(TreasuryService.class);

        long entityId = createEntity(platform);
        Chart chart = createChart(accounting, entityId);
        CatalogFixture catalogFixture = createCatalogAndPricing(catalog, pricing, entityId);
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "KSREC353-WH", "Fictional QA warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "KSREC353-BIN", "Fictional QA stock");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "KSREC353-OPENSTK", binId,
                DATE.minusDays(1), "Fictional opening stock", List.of(new StockItemRequest(catalogFixture.skuId(),
                        QUANTITY, UNIT, UNIT_COST, null, null, List.of(), "Opening inventory")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        long openingJournalId = accounting.postBalanced(ADMIN, entityId, "KSREC353-OPENJNL", "OPENING",
                "KSREC353-OPENSTK", DATE.minusDays(1), "Fictional opening inventory", List.of(
                        new JournalLineRequest(chart.inventoryAccountId(), INITIAL_STOCK_VALUE, BigDecimal.ZERO,
                                null, "Three units at EUR 20.00"),
                        new JournalLineRequest(chart.equityAccountId(), BigDecimal.ZERO, INITIAL_STOCK_VALUE,
                                null, "Opening balance offset")));
        assertMoney(INITIAL_STOCK_VALUE.toPlainString(), inventory.valuation(ADMIN, entityId, warehouseId).totalValue());

        long leadId = crmWorkflows.createLead(ADMIN, entityId, "KSREC353-LEAD", "Fictional lead",
                "Fictional customer company", AccountType.ORGANIZATION, "lead@example.invalid", "", "QA fixture");
        crmWorkflows.qualifyLead(ADMIN, entityId, leadId, true);
        long accountId = crmWorkflows.convertLead(ADMIN, entityId, leadId);
        assertEquals(accountId, crmWorkflows.convertLead(ADMIN, entityId, leadId));
        assertEquals("LEAD-" + leadId, crm.account(ADMIN, entityId, accountId).customerIdentifier());
        crm.setCreditStatus(ADMIN, entityId, accountId, CreditStatus.APPROVED);

        long quoteId = quotations.createQuote(ADMIN, entityId, "KSREC353-QUOTE", accountId,
                DATE.plusDays(30), catalogFixture.priceBookId(), "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Fictional item", catalogFixture.skuId(),
                        QUANTITY, UNIT, false, 5, UNIT_COST)));
        quotations.submitRevision(ADMIN, entityId, quoteId, 1);
        quotations.approveRevision(ADMIN, entityId, quoteId, 1, "");
        quotations.acceptRevision(ADMIN, entityId, quoteId, 1, "BASE", List.of());
        quotations.acceptRevision(ADMIN, entityId, quoteId, 1, "BASE", List.of());
        assertEquals(QuotationStatus.ACCEPTED, quotations.quote(ADMIN, entityId, quoteId).status());

        List<SalesQuoteLineRequest> quotedLines = List.of(new SalesQuoteLineRequest(1, QUANTITY));
        long orderId = sales.createOrderFromQuote(ADMIN, entityId, "KSREC353-ORDER", quoteId, DATE, quotedLines);
        assertEquals(orderId, sales.createOrderFromQuote(ADMIN, entityId,
                "KSREC353-ORDER", quoteId, DATE, quotedLines));
        SalesOrder order = sales.order(ADMIN, entityId, orderId);
        assertEquals(quoteId, order.quotationId());
        assertMoney(NET.toPlainString(), order.netAmount());
        assertMoney(VAT.toPlainString(), order.taxAmount());
        assertMoney(GROSS.toPlainString(), order.grossAmount());
        sales.submitOrder(ADMIN, entityId, orderId);
        long reservationId = sales.reserveLine(ADMIN, entityId, orderId, 1, "KSREC353-RESERVATION",
                QUANTITY, DATE, null, null);
        assertEquals(reservationId, sales.reserveLine(ADMIN, entityId, orderId, 1,
                "KSREC353-RESERVATION", QUANTITY, DATE, null, null));

        long shipmentId = createPackedShipment(fulfillment, entityId, orderId, reservationId);
        ShipmentCostPostingRun run = shipmentWorkflow.confirmShipmentAndPostCogs(ADMIN, entityId, shipmentId, DATE);
        assertEquals(run, shipmentWorkflow.confirmShipmentAndPostCogs(ADMIN, entityId, shipmentId, DATE));
        MovementLineCostPosting posting = run.postings().getFirst();
        assertEquals(MovementCostPostingStatus.POSTED, posting.status());
        assertMoney(COGS.toPlainString(), posting.cogsAmount());
        assertEquals(1, run.postings().size());
        assertEquals(shipmentId, run.shipmentId());
        InventoryMovement movement = inventory.movement(ADMIN, entityId, posting.inventoryMovementId());
        assertMoney("3.000000", movement.lines().getFirst().quantity());
        assertMoney("60.00", movement.lines().getFirst().extendedCost());
        SalesReservation reservation = sales.reservations(ADMIN, entityId, orderId).getFirst();
        assertEquals(reservationId, reservation.id());
        assertEquals(posting.inventoryMovementId(), reservation.inventoryMovementId());
        FulfillmentStockEffect stockEffect = fulfillment.shipmentStockEffects(ADMIN, entityId, shipmentId).getFirst();
        assertEquals(posting.inventoryMovementId(), stockEffect.inventoryMovementId());
        assertMoney("-60.00", stockEffect.stockValueChange());
        assertMoney("0.00", inventory.valuation(ADMIN, entityId, warehouseId).totalValue());

        long invoiceId = receivables.createSalesInvoice(ADMIN, entityId, "KSREC353-AR-INVOICE",
                "KSREC353-AR-INVOICE-KEY", orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, QUANTITY, shipmentId)));
        assertEquals(invoiceId, receivables.createSalesInvoice(ADMIN, entityId, "KSREC353-AR-INVOICE",
                "KSREC353-AR-INVOICE-KEY", orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, QUANTITY, shipmentId))));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        ReceivableInvoice invoice = receivables.invoice(ADMIN, entityId, invoiceId);
        assertMoney(NET.toPlainString(), invoice.netAmount());
        assertMoney(VAT.toPlainString(), invoice.taxAmount());
        assertMoney(GROSS.toPlainString(), invoice.grossAmount());
        assertEquals(shipmentId, invoice.lines().getFirst().shipmentId());

        long paymentId = receivables.recordPayment(ADMIN, entityId, "KSREC353-AR-PAYMENT",
                "KSREC353-AR-PAYMENT-KEY", accountId, GROSS, "EUR", DATE);
        assertEquals(paymentId, receivables.recordPayment(ADMIN, entityId, "KSREC353-AR-PAYMENT",
                "KSREC353-AR-PAYMENT-KEY", accountId, GROSS, "EUR", DATE));
        receivables.allocatePayment(ADMIN, entityId, paymentId, invoiceId, GROSS);
        var payment = receivables.payment(ADMIN, entityId, paymentId);
        assertMoney("252.00", payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertEquals(invoiceId, payment.allocations().getFirst().invoiceId());
        assertMoney("0.00", receivables.invoice(ADMIN, entityId, invoiceId).openBalance());

        long bankAccountId = treasury.createBankAccount(ADMIN, entityId, "KSREC353-BANK",
                "Fictional QA bank", "EUR", "SIM00KSREC35300000001");
        long statementId = treasury.importStatement(ADMIN, entityId, bankAccountId, "KSREC353-STATEMENT", DATE,
                BigDecimal.ZERO, GROSS, STATEMENT_CSV, "KSREC353-STATEMENT-KEY");
        BankStatement imported = treasury.statement(ADMIN, entityId, statementId);
        assertEquals(1, imported.lines().size());
        var statementLine = imported.lines().getFirst();
        assertEquals(StatementLineStatus.UNMATCHED, statementLine.status());
        assertMoney("252.00", statementLine.amount());
        assertTrue(treasury.suggestMatches(ADMIN, entityId, statementLine.id()).stream()
                .anyMatch(candidate -> candidate.type() == MatchTargetType.RECEIVABLE_PAYMENT
                        && candidate.id() == paymentId && candidate.amount().compareTo(GROSS) == 0));
        BankReconciliation beforeMatch = treasury.reconcileReport(ADMIN, entityId, bankAccountId, DATE);
        assertMoney("252.00", beforeMatch.statementBalance());
        assertMoney("252.00", beforeMatch.bookBalance());
        assertMoney("0.00", beforeMatch.difference());
        assertEquals(1, beforeMatch.unmatchedStatementLines().size());
        assertEquals(paymentId, beforeMatch.unmatchedBookItems().getFirst().id());

        treasury.matchLines(ADMIN, entityId, statementLine.id(), List.of(
                new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, paymentId, GROSS)));
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, entityId,
                bankAccountId, "KSREC353-DUPLICATE-STATEMENT", DATE, BigDecimal.ZERO, GROSS,
                STATEMENT_CSV, "KSREC353-DUPLICATE-KEY"));
        assertEquals(1, treasury.searchStatements(ADMIN, entityId, bankAccountId, "", 0, 10).entries().size());
        assertEquals(1, treasury.statement(ADMIN, entityId, statementId).lineCount());

        List<TrialBalanceRow> balances = assertTrialBalance(accounting, entityId, chart);
        BankReconciliation reconciled = treasury.reconcileReport(ADMIN, entityId, bankAccountId, DATE);
        assertMoney("252.00", reconciled.statementBalance());
        assertMoney("252.00", reconciled.bookBalance());
        assertMoney("0.00", reconciled.difference());
        assertTrue(reconciled.unmatchedStatementLines().isEmpty());
        assertTrue(reconciled.unmatchedBookItems().isEmpty());
        assertEquals(StatementLineStatus.MATCHED,
                treasury.statement(ADMIN, entityId, statementId).lines().getFirst().status());
        assertMoney("252.00", treasury.statement(ADMIN, entityId, statementId).lines().getFirst().matchedAmount());

        List<JournalEntry> journals = List.of(accounting.journal(ADMIN, entityId, openingJournalId),
                accounting.journal(ADMIN, entityId, posting.journalId()),
                accounting.journal(ADMIN, entityId, invoice.journalId()),
                accounting.journal(ADMIN, entityId, payment.journalId()));
        return new Scenario(entityId, leadId, accountId, quoteId, orderId, reservationId, shipmentId,
                run, invoiceId, paymentId, bankAccountId, statementId, chart, balances, journals);
    }

    /** Reopens the file database and checks persisted links, exact retries, and unchanged financial totals. */
    private static void verifyDurabilityAndRetries(ConfigurableApplicationContext context, Scenario scenario) {
        long entityId = scenario.entityId();
        PlatformService platform = context.getBean(PlatformService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        CrmService crm = context.getBean(CrmService.class);
        CrmWorkflowService crmWorkflows = context.getBean(CrmWorkflowService.class);
        QuotationService quotations = context.getBean(QuotationService.class);
        SalesService sales = context.getBean(SalesService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        ShipmentPostingWorkflowService shipmentWorkflow = context.getBean(ShipmentPostingWorkflowService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        TreasuryService treasury = context.getBean(TreasuryService.class);

        assertEquals(scenario.accountId(), crmWorkflows.lead(ADMIN, entityId, scenario.leadId()).convertedAccountId());
        assertEquals(scenario.accountId(), crmWorkflows.convertLead(ADMIN, entityId, scenario.leadId()));
        assertEquals("LEAD-" + scenario.leadId(),
                crm.account(ADMIN, entityId, scenario.accountId()).customerIdentifier());
        assertEquals(scenario.accountId(), quotations.quote(ADMIN, entityId, scenario.quoteId()).accountId());
        assertEquals(QuotationStatus.ACCEPTED, quotations.quote(ADMIN, entityId, scenario.quoteId()).status());
        var conversions = quotations.conversions(ADMIN, entityId, scenario.quoteId());
        assertEquals(1, conversions.size());
        var conversion = conversions.getFirst();

        SalesOrder order = sales.order(ADMIN, entityId, scenario.orderId());
        assertEquals(scenario.quoteId(), order.quotationId());
        assertEquals(1, order.quotationRevision());
        assertEquals(conversion.id(), order.quotationConversionId());
        assertEquals(scenario.orderId(), sales.createOrderFromQuote(ADMIN, entityId, "KSREC353-ORDER",
                scenario.quoteId(), DATE, List.of(new SalesQuoteLineRequest(1, QUANTITY))));
        assertEquals(scenario.reservationId(), sales.reserveLine(ADMIN, entityId, scenario.orderId(), 1,
                "KSREC353-RESERVATION", QUANTITY, DATE, null, null));
        assertEquals(scenario.reservationId(), sales.reservations(ADMIN, entityId, scenario.orderId())
                .getFirst().id());

        Shipment shipment = fulfillment.shipment(ADMIN, entityId, scenario.shipmentId());
        assertEquals("CONFIRMED", shipment.status());
        assertEquals(scenario.orderId(), shipment.salesOrderId());
        assertEquals(scenario.shipmentRun(), shipmentWorkflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, scenario.shipmentId(), DATE));
        assertEquals(scenario.shipmentRun(), shipmentWorkflow.shipmentCostPostingRun(
                ADMIN, entityId, scenario.shipmentRun().runId()));
        assertEquals(scenario.shipmentRun().postings().getFirst().inventoryMovementId(),
                sales.reservations(ADMIN, entityId, scenario.orderId()).getFirst().inventoryMovementId());
        InventoryService inventory = context.getBean(InventoryService.class);
        InventoryMovement movement = inventory.movement(ADMIN, entityId,
                scenario.shipmentRun().postings().getFirst().inventoryMovementId());
        assertMoney("3.000000", movement.lines().getFirst().quantity());
        assertMoney(COGS.toPlainString(), movement.lines().getFirst().extendedCost());
        assertEquals(scenario.shipmentRun().postings().getFirst().journalId(), scenario.journals().get(1).id());
        assertEquals(scenario.shipmentId(),
                fulfillment.shipmentStockEffects(ADMIN, entityId, scenario.shipmentId()).getFirst().shipmentId());

        ReceivableInvoice invoice = receivables.invoice(ADMIN, entityId, scenario.invoiceId());
        assertEquals(scenario.orderId(), invoice.salesOrderId());
        assertEquals(scenario.shipmentId(), invoice.lines().getFirst().shipmentId());
        assertEquals(scenario.journals().get(2).id(), invoice.journalId());
        assertMoney(NET.toPlainString(), invoice.netAmount());
        assertMoney(VAT.toPlainString(), invoice.taxAmount());
        assertMoney(GROSS.toPlainString(), invoice.grossAmount());
        assertEquals(scenario.invoiceId(), receivables.createSalesInvoice(ADMIN, entityId, "KSREC353-AR-INVOICE",
                "KSREC353-AR-INVOICE-KEY", scenario.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, QUANTITY, scenario.shipmentId()))));
        assertEquals(scenario.paymentId(), receivables.recordPayment(ADMIN, entityId, "KSREC353-AR-PAYMENT",
                "KSREC353-AR-PAYMENT-KEY", scenario.accountId(), GROSS, "EUR", DATE));
        var payment = receivables.payment(ADMIN, entityId, scenario.paymentId());
        assertEquals(scenario.invoiceId(), payment.allocations().getFirst().invoiceId());
        assertEquals(scenario.journals().get(3).id(), payment.journalId());
        assertMoney(GROSS.toPlainString(), payment.amount());
        assertMoney(GROSS.toPlainString(), payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertMoney("0.00", invoice.openBalance());

        BankStatement statement = treasury.statement(ADMIN, entityId, scenario.statementId());
        assertEquals(1, statement.lineCount());
        assertEquals(StatementLineStatus.MATCHED, statement.lines().getFirst().status());
        assertMoney("252.00", statement.lines().getFirst().matchedAmount());
        assertThrows(IllegalArgumentException.class, () -> treasury.importStatement(ADMIN, entityId,
                scenario.bankAccountId(), "KSREC353-DUPLICATE-STATEMENT", DATE, BigDecimal.ZERO, GROSS,
                STATEMENT_CSV, "KSREC353-DUPLICATE-KEY"));
        assertEquals(1, treasury.searchStatements(ADMIN, entityId, scenario.bankAccountId(), "", 0, 10)
                .entries().size());

        assertEquals(scenario.journals(), scenario.journals().stream()
                .map(journal -> accounting.journal(ADMIN, entityId, journal.id())).toList());
        assertEquals(scenario.balances(), assertTrialBalance(accounting, entityId, scenario.chart()));
        assertEquals(2, context.getBean(InventoryService.class)
                .searchMovements(ADMIN, entityId, "", 0, 20).entries().size());
        assertEquals(1, sales.searchOrders(ADMIN, entityId, "", null, 0, 10).entries().size());
        assertEquals(1, receivables.searchInvoices(ADMIN, entityId, "", null, 0, 10).entries().size());
        assertEquals(1, receivables.searchPayments(ADMIN, entityId, "", null, 0, 10).entries().size());
        BankReconciliation report = treasury.reconcileReport(ADMIN, entityId, scenario.bankAccountId(), DATE);
        assertMoney("252.00", report.statementBalance());
        assertMoney("252.00", report.bookBalance());
        assertMoney("0.00", report.difference());
        assertTrue(report.unmatchedStatementLines().isEmpty());
        assertTrue(report.unmatchedBookItems().isEmpty());
        assertEquals(LocalDate.of(2030, 1, 1), platform.fiscalPeriodOn(ADMIN, entityId, DATE)
                .orElseThrow().startsOn());
        assertEquals(4, accounting.searchJournals(ADMIN, entityId, "", null, 0, 10).entries().size());
    }

    /** Creates the isolated legal entity and the open business period used by every posting. */
    private static long createEntity(PlatformService platform) {
        platform.createLegalEntity(ADMIN, "KSREC353-ENTITY", "Fictional lead-to-cash entity", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("KSREC353-ENTITY")).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, entityId, "KSREC353-FY2030",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        return entityId;
    }

    /** Creates entity-owned ledger accounts and stable role mappings for the financial postings. */
    private static Chart createChart(AccountingService accounting, long entityId) {
        long cash = account(accounting, entityId, "1000", "Cash", org.kitchensink.erp.accounting.api.AccountType.ASSET);
        long receivables = account(accounting, entityId, "1100", "Trade receivables",
                org.kitchensink.erp.accounting.api.AccountType.ASSET);
        long inventory = account(accounting, entityId, "1300", "Inventory",
                org.kitchensink.erp.accounting.api.AccountType.ASSET);
        long outputVat = account(accounting, entityId, "2200", "Output VAT",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY);
        long equity = account(accounting, entityId, "3000", "Opening equity",
                org.kitchensink.erp.accounting.api.AccountType.EQUITY);
        long revenue = account(accounting, entityId, "4000", "Product revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE);
        long cogs = account(accounting, entityId, "5000", "Cost of goods sold",
                org.kitchensink.erp.accounting.api.AccountType.EXPENSE);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, receivables);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INVENTORY, inventory);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, outputVat);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.COGS, cogs);
        return new Chart(cash, receivables, inventory, outputVat, equity, revenue, cogs);
    }

    /** Creates an account with the requested financial statement classification. */
    private static long account(AccountingService accounting, long entityId, String code, String name,
                                org.kitchensink.erp.accounting.api.AccountType type) {
        return accounting.createAccount(ADMIN, entityId, code, name, type, null);
    }

    /** Creates one active product, exclusive VAT rule, and EUR sales price book. */
    private static CatalogFixture createCatalogAndPricing(CatalogService catalog, PricingService pricing,
                                                          long entityId) {
        catalog.createFamily(ADMIN, entityId, "KSREC353-FAMILY", "Fictional QA products");
        catalog.createCategory(ADMIN, entityId, "KSREC353-CATEGORY", "Fictional QA parts", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Fictional each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, "KSREC353-SKU", "Fictional pump part",
                "KSREC353-FAMILY", "KSREC353-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive illustrative VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, new BigDecimal("20.00"), false,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, TAX_CATEGORY);
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, "KSREC353-BOOK",
                "Fictional QA price book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, priceBookId, skuId, UNIT_PRICE, TAX_CATEGORY);
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
        return new CatalogFixture(skuId, priceBookId);
    }

    /** Picks and packs the reserved quantity into one fully confirmed shipment. */
    private static long createPackedShipment(FulfillmentService fulfillment, long entityId,
                                             long orderId, long reservationId) {
        long waveId = fulfillment.createPickWave(ADMIN, entityId, "KSREC353-WAVE", orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, entityId, waveId);
        fulfillment.recordPick(ADMIN, entityId, waveId, 1, QUANTITY);
        long shipmentId = fulfillment.createShipment(ADMIN, entityId, "KSREC353-SHIPMENT", waveId,
                "Fictional recipient", "1 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, entityId, shipmentId, "KSREC353-PARCEL", "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, entityId, shipmentId, parcelId, 1, QUANTITY);
        var rates = fulfillment.simulateRates(ADMIN, entityId, shipmentId, "KSREC353-RATE-REQUEST");
        fulfillment.selectRate(ADMIN, entityId, shipmentId, rates.getFirst().id());
        fulfillment.markPacked(ADMIN, entityId, shipmentId);
        return shipmentId;
    }

    /** Asserts exact ending account balances and balanced aggregate trial-balance totals. */
    private static List<TrialBalanceRow> assertTrialBalance(AccountingService accounting, long entityId, Chart chart) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, DATE);
        assertBalance(rows, chart.cashAccountId(), "252.00", "0.00");
        assertBalance(rows, chart.receivablesAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.inventoryAccountId(), "0.00", "0.00");
        assertBalance(rows, chart.outputVatAccountId(), "0.00", "42.00");
        assertBalance(rows, chart.equityAccountId(), "0.00", "60.00");
        assertBalance(rows, chart.revenueAccountId(), "0.00", "210.00");
        assertBalance(rows, chart.cogsAccountId(), "60.00", "0.00");
        assertMoney("312.00", rows.stream().map(TrialBalanceRow::debitBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("312.00", rows.stream().map(TrialBalanceRow::creditBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("624.00", rows.stream().map(TrialBalanceRow::debitTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("624.00", rows.stream().map(TrialBalanceRow::creditTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return rows;
    }

    /** Asserts one account's debit and credit ending balances, including an omitted zero row. */
    private static void assertBalance(List<TrialBalanceRow> rows, long accountId, String debit, String credit) {
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElse(null);
        assertMoney(debit, row == null ? BigDecimal.ZERO : row.debitBalance());
        assertMoney(credit, row == null ? BigDecimal.ZERO : row.creditBalance());
    }

    /** Starts the real application on the same isolated file database with controlled business clocks. */
    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("quotationClock", clock);
                    beanFactory.registerSingleton("salesClock", clock);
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

    /** Compares money by value so scale differences do not obscure correct ledger amounts. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but was " + actual);
    }

    /** Adds the out-of-scope quotation-module readability edge to this test module only. */
    private static void addQuotationApiRead() {
        Module quotationModule = ModuleLayer.boot().findModule("org.kitchensink.erp.quotations").orElseThrow();
        QaQuoteToBankIT.class.getModule().addReads(quotationModule);
    }

    /** Stable account identifiers for this isolated legal entity. */
    private record Chart(long cashAccountId, long receivablesAccountId, long inventoryAccountId,
                         long outputVatAccountId, long equityAccountId, long revenueAccountId,
                         long cogsAccountId) {}

    /** Catalog identifiers used to make the price and stock fixture refer to the same SKU. */
    private record CatalogFixture(long skuId, long priceBookId) {}

    /** Identifiers and persisted evidence that are re-read after the application context restarts. */
    private record Scenario(long entityId, long leadId, long accountId, long quoteId, long orderId,
                            long reservationId, long shipmentId, ShipmentCostPostingRun shipmentRun,
                            long invoiceId, long paymentId, long bankAccountId, long statementId,
                            Chart chart, List<TrialBalanceRow> balances, List<JournalEntry> journals) {
        private Scenario {
            balances = List.copyOf(balances);
            journals = List.copyOf(journals);
        }
    }
}