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
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceReceiptAllocationRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingLine;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingResult;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Reconciles partial purchase receipts, accrual clearing, supplier payment and restart retries. */
class QaPurchaseToPayAccrualIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2040, 6, 15);
    private static final LocalDate PERIOD_START = LocalDate.of(2040, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2040, 12, 31);
    private static final String UNIT = "KS352-EA";
    private static final String TAX_CATEGORY = "KS352-VAT20";
    private static final String FIRST_RECEIPT_REFERENCE = "KS352-RECEIPT-ONE";
    private static final String SECOND_RECEIPT_REFERENCE = "KS352-RECEIPT-TWO";
    private static final String CLOSED_RECEIPT_REFERENCE = "KS352-CLOSED-RECEIPT";
    private static final String FIRST_INVOICE_REFERENCE = "KS352-INVOICE-ONE";
    private static final String SECOND_INVOICE_REFERENCE = "KS352-INVOICE-TWO";
    private static final String PAYMENT_REFERENCE = "KS352-PAYMENT";

    @Test
    void purchaseReceiptAccrualClearsAgainstInvoicesAndRetriesAcrossCloseAndRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-purchase-to-pay-accrual").toAbsolutePath().normalize();
        Scenario scenario;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createAndSettle(context);
            verifyAccessBoundaries(context, scenario);

            PlatformService platform = context.getBean(PlatformService.class);
            platform.closeFiscalPeriod(ADMIN, scenario.entityId(), scenario.periodId());
            verifyExactRetriesAfterClose(context, scenario);
            verifyClosedReceiptHasNoPartialEffects(context, scenario);
            scenario = withBalances(context, scenario);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            verifyDurabilityAndExactRetries(context, scenario);
        }
    }

    private static Scenario createAndSettle(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        CrmService crm = context.getBean(CrmService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PricingService pricing = context.getBean(PricingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        ProcurementService procurement = context.getBean(ProcurementService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        PurchaseReceiptPostingWorkflowService workflow = context.getBean(PurchaseReceiptPostingWorkflowService.class);

        long entityId = platform.legalEntities(ADMIN).getFirst().id();
        long periodId = ensurePeriod(platform, entityId);
        String approverId = "ks-352-approver";
        platform.createLocalPersona(ADMIN, approverId, "Purchase receipt approver", Actor.Role.ADMIN);
        Actor approver = platform.localActor(approverId);
        platform.createLegalEntity(ADMIN, "KS352-OTHER", "Foreign-entity acceptance fixture", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("KS352-OTHER"))
                .findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);

        long supplierId = crm.createAccount(ADMIN, entityId, "KS352-SUPPLIER", "Receipt accrual supplier",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, null, "KS352-SUPPLIER-ID");
        procurement.configure(ADMIN, entityId, new BigDecimal("10000.00"), BigDecimal.ZERO);
        payables.configure(ADMIN, entityId, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"));

        catalog.createFamily(ADMIN, entityId, "KS352-FAMILY", "Receipt accrual parts");
        catalog.createCategory(ADMIN, entityId, "KS352-CATEGORY", "Receipt accrual parts", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "Acceptance each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, "KS352-SKU", "Receipt accrual item",
                "KS352-FAMILY", "KS352-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive illustrative 20 percent VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, new BigDecimal("20.00"), false,
                PERIOD_START, PERIOD_END);

        long inventoryAccount = account(accounting, entityId, "KS352-INV", "Receipt inventory", AccountType.ASSET);
        long accrualAccount = account(accounting, entityId, "KS352-ACCRUAL", "Receipt accrual", AccountType.LIABILITY);
        long inputVatAccount = account(accounting, entityId, "KS352-INPUT-VAT", "Input VAT", AccountType.ASSET);
        long payableAccount = account(accounting, entityId, "KS352-AP", "Accounts payable", AccountType.LIABILITY);
        long expenseAccount = account(accounting, entityId, "KS352-EXPENSE", "Price variance expense", AccountType.EXPENSE);
        long cashAccount = account(accounting, entityId, "KS352-CASH", "Cash", AccountType.ASSET);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INVENTORY, inventoryAccount);
        accounting.mapAccount(ADMIN, entityId, AccountRole.RECEIPT_ACCRUAL, accrualAccount);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INPUT_VAT, inputVatAccount);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_PAYABLE, payableAccount);
        accounting.mapAccount(ADMIN, entityId, AccountRole.EXPENSE, expenseAccount);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cashAccount);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "KS352-WH", "Receipt accrual warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "KS352-BIN", "Receipt accrual stock");
        long orderId = createApprovedOrder(procurement, entityId, supplierId, approver, "KS352-PO",
                skuId, new BigDecimal("10"), new BigDecimal("10.00"));

        long firstReceiptId = recordReceipt(procurement, entityId, orderId, "KS352-RECEIPT-ONE-KEY",
                FIRST_RECEIPT_REFERENCE, new BigDecimal("4"));
        PurchaseReceiptPostingResult firstPosting = workflow.postReceipt(ADMIN, entityId, firstReceiptId, binId);
        assertPosting(context, firstPosting, skuId, warehouseId, binId,
                "4", "10.00", "40.00", "4", "40.00");
        assertJournal(accounting, entityId, firstPosting.lines().getFirst().journalId(), DATE,
                Map.of(AccountRole.INVENTORY, new Amounts("40.00", "0.00"),
                        AccountRole.RECEIPT_ACCRUAL, new Amounts("0.00", "40.00")));

        procurement.amendPurchaseOrderLine(ADMIN, entityId, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Amend only the outstanding six units");
        long secondReceiptId = recordReceipt(procurement, entityId, orderId, "KS352-RECEIPT-TWO-KEY",
                SECOND_RECEIPT_REFERENCE, new BigDecimal("6"));
        PurchaseReceiptPostingResult secondPosting = workflow.postReceipt(ADMIN, entityId, secondReceiptId, binId);
        assertPosting(context, secondPosting, skuId, warehouseId, binId,
                "6", "12.00", "72.00", "10", "112.00");
        assertJournal(accounting, entityId, secondPosting.lines().getFirst().journalId(), DATE,
                Map.of(AccountRole.INVENTORY, new Amounts("72.00", "0.00"),
                        AccountRole.RECEIPT_ACCRUAL, new Amounts("0.00", "72.00")));

        long firstInvoiceId = createAndPostInvoice(payables, accounting, entityId, supplierId, orderId,
                "KS352-INVOICE-ONE", FIRST_INVOICE_REFERENCE, "KS352-SUP-INV-ONE",
                new BigDecimal("4"), firstReceiptId, "48.00", "9.60", "57.60", "8.00", "40.00");
        long secondInvoiceId = createAndPostInvoice(payables, accounting, entityId, supplierId, orderId,
                "KS352-INVOICE-TWO", SECOND_INVOICE_REFERENCE, "KS352-SUP-INV-TWO",
                new BigDecimal("6"), secondReceiptId, "72.00", "14.40", "86.40", "0.00", "72.00");

        long paymentId = payables.recordPayment(ADMIN, entityId, PAYMENT_REFERENCE, "KS352-PAYMENT-KEY",
                supplierId, new BigDecimal("144.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, entityId, paymentId, firstInvoiceId, new BigDecimal("57.60"));
        payables.allocatePayment(ADMIN, entityId, paymentId, secondInvoiceId, new BigDecimal("86.40"));
        PayablePayment payment = payables.payment(ADMIN, entityId, paymentId);
        assertMoney("144.00", payment.amount());
        assertMoney("144.00", payment.allocatedAmount());
        assertMoney("0.00", payment.remainingAmount());
        assertEquals(2, payment.allocations().size());
        assertAllocation(payment, firstInvoiceId, "57.60");
        assertAllocation(payment, secondInvoiceId, "86.40");
        assertMoney("0.00", payables.invoice(ADMIN, entityId, firstInvoiceId).openBalance());
        assertMoney("0.00", payables.invoice(ADMIN, entityId, secondInvoiceId).openBalance());
        assertMoney("0.00", payables.supplierOpenBalance(ADMIN, entityId, supplierId));
        assertJournal(accounting, entityId, payment.journalId(), DATE,
                Map.of(AccountRole.ACCOUNTS_PAYABLE, new Amounts("144.00", "0.00"),
                        AccountRole.CASH, new Amounts("0.00", "144.00")));

        long closedOrderId = createApprovedOrder(procurement, entityId, supplierId, approver, "KS352-CLOSED-PO",
                skuId, BigDecimal.ONE, new BigDecimal("12.00"));
        long closedReceiptId = recordReceipt(procurement, entityId, closedOrderId, "KS352-CLOSED-KEY",
                CLOSED_RECEIPT_REFERENCE, BigDecimal.ONE);
        List<TrialBalanceRow> balances = assertReconciled(accounting, inventory, entityId, warehouseId, skuId);
        return new Scenario(entityId, periodId(platform, entityId), otherEntityId, supplierId, skuId,
                warehouseId, binId, orderId, firstReceiptId, secondReceiptId, closedReceiptId,
                firstPosting, secondPosting, firstInvoiceId, secondInvoiceId, paymentId, payment, balances);
    }

    private static long ensurePeriod(PlatformService platform, long entityId) {
        if (platform.fiscalPeriodOn(ADMIN, entityId, DATE).isEmpty()) {
            platform.createFiscalPeriod(ADMIN, entityId, "KS352-FY2040", PERIOD_START, PERIOD_END);
        }
        return periodId(platform, entityId);
    }

    private static long periodId(PlatformService platform, long entityId) {
        FiscalPeriod period = platform.fiscalPeriodOn(ADMIN, entityId, DATE).orElseThrow();
        assertEquals(PERIOD_START, period.startsOn());
        assertEquals(PERIOD_END, period.endsOn());
        return period.id();
    }

    private static long account(AccountingService accounting, long entityId, String code,
                                String name, AccountType type) {
        return accounting.createAccount(ADMIN, entityId, code, name, type, null);
    }

    private static long createApprovedOrder(ProcurementService procurement, long entityId, long supplierId,
                                            Actor approver,
                                            String reference, long skuId, BigDecimal quantity,
                                            BigDecimal unitPrice) {
        long orderId = procurement.createPurchaseOrder(ADMIN, entityId, reference, supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, UNIT, unitPrice, "Receipt accrual item")));
        procurement.submitPurchaseOrder(ADMIN, entityId, orderId);
        procurement.approvePurchaseOrder(approver, entityId, orderId, "Approved for receipt accrual acceptance");
        procurement.acknowledgePurchaseOrder(ADMIN, entityId, orderId, reference + "-ACK", DATE);
        return orderId;
    }

    private static long recordReceipt(ProcurementService procurement, long entityId, long orderId,
                                       String sourceKey, String reference, BigDecimal quantity) {
        return procurement.recordReceipt(ADMIN, entityId, orderId, sourceKey, reference, DATE,
                List.of(new PurchaseReceiptLineRequest(1, quantity, UNIT, null, null)));
    }

    private static long createAndPostInvoice(PayablesService payables, AccountingService accounting,
                                             long entityId, long supplierId, long orderId, String sourceKey,
                                             String reference, String supplierInvoiceNumber, BigDecimal quantity,
                                             long receiptId, String net, String tax, String gross,
                                             String variance, String receiptAmount) {
        PayableInvoiceLineRequest line = invoiceLine(quantity, receiptId);
        long invoiceId = payables.createSupplierInvoice(ADMIN, entityId, reference, sourceKey, supplierId,
                orderId, DATE, supplierInvoiceNumber, List.of(line));
        payables.matchInvoice(ADMIN, entityId, invoiceId);
        PayableInvoice matched = payables.invoice(ADMIN, entityId, invoiceId);
        assertEquals(PayableInvoiceStatus.APPROVED, matched.status());
        assertEquals(PayableMatchStatus.MATCHED, matched.matchStatus());
        assertMoney(net, matched.netAmount());
        assertMoney(tax, matched.taxAmount());
        assertMoney(gross, matched.grossAmount());
        assertEquals(1, matched.lines().size());
        assertMoney(variance, matched.lines().getFirst().priceVarianceAmount());
        assertEquals(1, matched.lines().getFirst().receiptAllocations().size());
        assertMoney(quantity.toPlainString(),
                matched.lines().getFirst().receiptAllocations().getFirst().matchedBaseQuantity());
        assertMoney(receiptAmount,
                matched.lines().getFirst().receiptAllocations().getFirst().functionalCurrencySourceAmount());

        payables.postInvoice(ADMIN, entityId, invoiceId);
        PayableInvoice posted = payables.invoice(ADMIN, entityId, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, posted.status());
        assertMoney(gross, posted.openBalance());
        assertJournal(accounting, entityId, posted.journalId(), DATE,
                invoiceJournalLines(receiptAmount, variance, tax, gross));
        return invoiceId;
    }

    private static PayableInvoiceLineRequest invoiceLine(BigDecimal quantity, long receiptId) {
        return new PayableInvoiceLineRequest(1, quantity, new BigDecimal("12.00"), TAX_CATEGORY,
                null, null, List.of(new PayableInvoiceReceiptAllocationRequest(receiptId, 1, quantity)));
    }

    private static Map<AccountRole, Amounts> invoiceJournalLines(String receiptAmount, String variance,
                                                                 String tax, String gross) {
        if (new BigDecimal(variance).signum() == 0) {
            return Map.of(AccountRole.RECEIPT_ACCRUAL, new Amounts(receiptAmount, "0.00"),
                    AccountRole.INPUT_VAT, new Amounts(tax, "0.00"),
                    AccountRole.ACCOUNTS_PAYABLE, new Amounts("0.00", gross));
        }
        return Map.of(AccountRole.RECEIPT_ACCRUAL, new Amounts(receiptAmount, "0.00"),
                AccountRole.EXPENSE, new Amounts(variance, "0.00"),
                AccountRole.INPUT_VAT, new Amounts(tax, "0.00"),
                AccountRole.ACCOUNTS_PAYABLE, new Amounts("0.00", gross));
    }

    private static void assertPosting(ConfigurableApplicationContext context, PurchaseReceiptPostingResult posting,
                                      long skuId, long warehouseId, long binId, String receiptQuantity,
                                      String unitCost, String receiptValue, String totalQuantity, String totalValue) {
        assertEquals(1, posting.lines().size());
        PurchaseReceiptPostingLine line = posting.lines().getFirst();
        assertMoney(receiptValue, line.sourceExtension());
        assertMoney(receiptQuantity, line.baseQuantity());
        assertMoney(unitCost, line.unitCost());
        InventoryService inventory = context.getBean(InventoryService.class);
        InventoryMovement movement = inventory.movement(ADMIN, posting.entityId(), posting.inventoryMovementId());
        assertEquals(posting.inventoryMovementId(), movement.id());
        assertEquals(DATE, movement.movementDate());
        assertEquals(1, movement.lines().size());
        InventoryMovementLine movementLine = movement.lines().getFirst();
        assertEquals(skuId, movementLine.skuId());
        assertEquals(binId, movementLine.toBinId());
        assertMoney(receiptQuantity, movementLine.quantity());
        assertMoney(unitCost, movementLine.unitCost());
        assertMoney(receiptValue, movementLine.extendedCost());
        InventoryValuation valuation = inventory.valuation(ADMIN, posting.entityId(), warehouseId);
        assertMoney(totalValue, valuation.totalValue());
        assertEquals(1, valuation.rows().size());
        assertEquals(skuId, valuation.rows().getFirst().skuId());
        assertMoney(totalQuantity, valuation.rows().getFirst().quantity());
        assertMoney(totalValue, valuation.rows().getFirst().value());
    }

    private static void assertJournal(AccountingService accounting, long entityId, Long journalId,
                                      LocalDate date, Map<AccountRole, Amounts> expected) {
        JournalEntry journal = accounting.journal(ADMIN, entityId, journalId);
        assertEquals(entityId, journal.entityId());
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(date, journal.journalDate());
        assertEquals(expected.size(), journal.lines().size());
        for (Map.Entry<AccountRole, Amounts> entry : expected.entrySet()) {
            long accountId = accounting.requireMappedAccount(ADMIN, entityId, entry.getKey()).id();
            JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                    .findFirst().orElseThrow();
            assertMoney(entry.getValue().debit(), line.debit());
            assertMoney(entry.getValue().credit(), line.credit());
        }
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits));
    }

    private static List<TrialBalanceRow> assertReconciled(AccountingService accounting, InventoryService inventory,
                                                          long entityId, long warehouseId, long skuId) {
        InventoryValuation valuation = inventory.valuation(ADMIN, entityId, warehouseId);
        assertMoney("112.00", valuation.totalValue());
        assertEquals(1, valuation.rows().size());
        assertEquals(skuId, valuation.rows().getFirst().skuId());
        assertMoney("10", valuation.rows().getFirst().quantity());
        assertMoney("112.00", valuation.rows().getFirst().value());

        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, DATE);
        assertRoleBalance(accounting, entityId, rows, AccountRole.INVENTORY,
                "112.00", "0.00", "112.00", "0.00");
        assertRoleBalance(accounting, entityId, rows, AccountRole.RECEIPT_ACCRUAL,
                "112.00", "112.00", "0.00", "0.00");
        assertRoleBalance(accounting, entityId, rows, AccountRole.INPUT_VAT,
                "24.00", "0.00", "24.00", "0.00");
        assertRoleBalance(accounting, entityId, rows, AccountRole.EXPENSE,
                "8.00", "0.00", "8.00", "0.00");
        assertRoleBalance(accounting, entityId, rows, AccountRole.ACCOUNTS_PAYABLE,
                "144.00", "144.00", "0.00", "0.00");
        assertRoleBalance(accounting, entityId, rows, AccountRole.CASH,
                "0.00", "144.00", "0.00", "144.00");
        BigDecimal debitTotal = rows.stream().map(TrialBalanceRow::debitTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal creditTotal = rows.stream().map(TrialBalanceRow::creditTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal debitBalance = rows.stream().map(TrialBalanceRow::debitBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal creditBalance = rows.stream().map(TrialBalanceRow::creditBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney("400.00", debitTotal);
        assertMoney("400.00", creditTotal);
        assertMoney("144.00", debitBalance);
        assertMoney("144.00", creditBalance);
        return rows;
    }

    private static void assertRoleBalance(AccountingService accounting, long entityId, List<TrialBalanceRow> rows,
                                         AccountRole role, String debitTotal, String creditTotal,
                                         String debitBalance, String creditBalance) {
        long accountId = accounting.requireMappedAccount(ADMIN, entityId, role).id();
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        assertMoney(debitTotal, row.debitTotal());
        assertMoney(creditTotal, row.creditTotal());
        assertMoney(debitBalance, row.debitBalance());
        assertMoney(creditBalance, row.creditBalance());
    }

    private static void verifyAccessBoundaries(ConfigurableApplicationContext context, Scenario scenario) {
        PurchaseReceiptPostingWorkflowService workflow = context.getBean(PurchaseReceiptPostingWorkflowService.class);
        assertThrows(SecurityException.class, () -> workflow.postReceipt(VIEWER, scenario.entityId(),
                scenario.firstReceiptId(), scenario.binId()));
        assertThrows(IllegalArgumentException.class, () -> workflow.postReceipt(ADMIN, scenario.otherEntityId(),
                scenario.firstReceiptId(), scenario.binId()));
    }

    private static void verifyExactRetriesAfterClose(ConfigurableApplicationContext context, Scenario scenario) {
        PurchaseReceiptPostingWorkflowService workflow = context.getBean(PurchaseReceiptPostingWorkflowService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        assertEquals(scenario.firstPosting(), workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.firstReceiptId(), scenario.binId()));
        assertEquals(scenario.secondPosting(), workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.secondReceiptId(), scenario.binId()));
        assertMoney("112.00", inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()).totalValue());
        assertEquals(2, receiptCount(inventory, scenario.entityId()));
        assertEquals(2, movementCount(inventory, scenario.entityId()));
        assertEquals(scenario.balances(), accounting.trialBalance(ADMIN, scenario.entityId(), DATE));
    }

    private static void verifyClosedReceiptHasNoPartialEffects(ConfigurableApplicationContext context,
                                                               Scenario scenario) {
        ProcurementService procurement = context.getBean(ProcurementService.class);
        PurchaseReceiptPostingWorkflowService workflow = context.getBean(PurchaseReceiptPostingWorkflowService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        InventoryValuation before = inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId());
        List<TrialBalanceRow> balancesBefore = accounting.trialBalance(ADMIN, scenario.entityId(), DATE);
        int receiptCountBefore = receiptCount(inventory, scenario.entityId());
        int movementCountBefore = movementCount(inventory, scenario.entityId());

        assertThrows(IllegalArgumentException.class, () -> workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.closedReceiptId(), scenario.binId()));
        PurchaseReceipt source = procurement.receipt(ADMIN, scenario.entityId(), scenario.closedReceiptId());
        assertEquals("RECORDED", source.status());
        assertMoney("112.00", inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()).totalValue());
        assertEquals(before, inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()));
        assertEquals(balancesBefore, accounting.trialBalance(ADMIN, scenario.entityId(), DATE));
        assertEquals(receiptCountBefore, receiptCount(inventory, scenario.entityId()));
        assertEquals(movementCountBefore, movementCount(inventory, scenario.entityId()));
        assertThrows(IllegalArgumentException.class, () -> workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.closedReceiptId(), scenario.binId()));
    }

    private static Scenario withBalances(ConfigurableApplicationContext context, Scenario scenario) {
        AccountingService accounting = context.getBean(AccountingService.class);
        return new Scenario(scenario.entityId(), scenario.periodId(), scenario.otherEntityId(), scenario.supplierId(),
                scenario.skuId(), scenario.warehouseId(), scenario.binId(), scenario.orderId(),
                scenario.firstReceiptId(), scenario.secondReceiptId(), scenario.closedReceiptId(),
                scenario.firstPosting(), scenario.secondPosting(), scenario.firstInvoiceId(),
                scenario.secondInvoiceId(), scenario.paymentId(), scenario.payment(),
                accounting.trialBalance(ADMIN, scenario.entityId(), DATE));
    }

    private static void verifyDurabilityAndExactRetries(ConfigurableApplicationContext context, Scenario scenario) {
        PlatformService platform = context.getBean(PlatformService.class);
        ProcurementService procurement = context.getBean(ProcurementService.class);
        PurchaseReceiptPostingWorkflowService workflow = context.getBean(PurchaseReceiptPostingWorkflowService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        PayablesService payables = context.getBean(PayablesService.class);
        AccountingService accounting = context.getBean(AccountingService.class);

        assertTrue(platform.fiscalPeriodOn(ADMIN, scenario.entityId(), DATE).orElseThrow().closed());
        assertEquals("RECORDED", procurement.receipt(ADMIN, scenario.entityId(), scenario.closedReceiptId()).status());
        assertEquals(scenario.firstPosting(), workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.firstReceiptId(), scenario.binId()));
        assertEquals(scenario.secondPosting(), workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.secondReceiptId(), scenario.binId()));
        assertThrows(IllegalArgumentException.class, () -> workflow.postReceipt(ADMIN, scenario.entityId(),
                scenario.closedReceiptId(), scenario.binId()));

        assertEquals(scenario.firstInvoiceId(), payables.createSupplierInvoice(ADMIN, scenario.entityId(),
                FIRST_INVOICE_REFERENCE, "KS352-INVOICE-ONE", scenario.supplierId(), scenario.orderId(), DATE,
                "KS352-SUP-INV-ONE", List.of(invoiceLine(new BigDecimal("4"), scenario.firstReceiptId()))));
        assertEquals(scenario.secondInvoiceId(), payables.createSupplierInvoice(ADMIN, scenario.entityId(),
                SECOND_INVOICE_REFERENCE, "KS352-INVOICE-TWO", scenario.supplierId(), scenario.orderId(), DATE,
                "KS352-SUP-INV-TWO", List.of(invoiceLine(new BigDecimal("6"), scenario.secondReceiptId()))));
        assertEquals(scenario.paymentId(), payables.recordPayment(ADMIN, scenario.entityId(), PAYMENT_REFERENCE,
                "KS352-PAYMENT-KEY", scenario.supplierId(), new BigDecimal("144.00"), "EUR", DATE));
        assertEquals(scenario.payment(), payables.payment(ADMIN, scenario.entityId(), scenario.paymentId()));
        assertEquals(scenario.payment().allocations(), payables.payment(ADMIN, scenario.entityId(),
                scenario.paymentId()).allocations());
        assertReconciled(accounting, inventory, scenario.entityId(), scenario.warehouseId(), scenario.skuId());
        assertEquals(scenario.balances(), accounting.trialBalance(ADMIN, scenario.entityId(), DATE));
        assertEquals(2, receiptCount(inventory, scenario.entityId()));
        assertEquals(2, movementCount(inventory, scenario.entityId()));
    }

    private static int receiptCount(InventoryService inventory, long entityId) {
        return inventory.searchReceipts(ADMIN, entityId, "", null, 0, 10).entries().size();
    }

    private static int movementCount(InventoryService inventory, long entityId) {
        return inventory.searchMovements(ADMIN, entityId, "", 0, 10).entries().size();
    }

    private static void assertAllocation(PayablePayment payment, long invoiceId, String amount) {
        var allocation = payment.allocations().stream().filter(candidate -> candidate.invoiceId() == invoiceId)
                .findFirst().orElseThrow();
        assertMoney(amount, allocation.amount());
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(Instant.parse("2040-07-05T12:00:00Z"), ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory ->
                        beanFactory.registerSingleton("procurementClock", clock)))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private record Amounts(String debit, String credit) {}

    private record Scenario(long entityId, long periodId, long otherEntityId, long supplierId, long skuId,
                            long warehouseId, long binId, long orderId, long firstReceiptId, long secondReceiptId,
                            long closedReceiptId, PurchaseReceiptPostingResult firstPosting,
                            PurchaseReceiptPostingResult secondPosting, long firstInvoiceId, long secondInvoiceId,
                            long paymentId, PayablePayment payment, List<TrialBalanceRow> balances) {}
}