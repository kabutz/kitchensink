// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.treasury.api.BankAccount;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.BankStatement;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.TreasuryService;

import static org.junit.jupiter.api.Assertions.*;

/** Public-service assertions for matched supplier invoices, AP balances and bank reconciliation. */
final class SupplierPayablesHistoryAssertions {
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private SupplierPayablesHistoryAssertions() {}

    /** Verifies settlement evidence for each company and reports per-company ledger balances. */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
                                      ProcurementService procurement, PayablesService payables,
                                      TreasuryService treasury, AccountingService accounting) {
        List<LegalEntity> entities = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().startsWith("DEMO-"))
                .sorted(Comparator.comparing(LegalEntity::code)).toList();
        assertEquals(3, entities.size());
        List<String> evidence = new ArrayList<>();
        int invoiceCount = 0;
        int paymentCount = 0;
        for (LegalEntity entity : entities) {
            String shortCode = shortCode(entity.code());
            List<PurchaseReceiptMatchingSnapshot> receipts = purchaseHistoryReceipts(actor, entity, shortCode,
                    procurement);
            List<PayableInvoice> invoices = postedPurchaseInvoices(actor, entity.id(), payables);
            assertEquals(receipts.size(), invoices.size(), entity.code() + " has one posted invoice per history receipt");
            List<PayableInvoice> assetInvoices = postedAssetInvoices(actor, entity.id(), shortCode, payables);
            int companyIndex = companyIndex(entity.code());
            assertEquals(DemoTargets.share(run.profile().targets().fixedAssets(), companyIndex), assetInvoices.size(),
                    entity.code() + " has one posted expense invoice per fixed asset");
            List<PayableInvoice> sourceCostInvoices = postedSourceCostInvoices(actor, entity, payables);
            for (PayableInvoice invoice : assetInvoices) {
                assertNull(invoice.purchaseOrderId(), "fixed-asset acquisition is a non-PO expense invoice");
                assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
                assertNotNull(invoice.journalId());
                assertTrue(!invoice.invoiceDate().isBefore(run.historyStartsOn())
                                && !invoice.invoiceDate().isAfter(run.endDate()),
                        entity.code() + " fixed-asset invoice date is inside the history window");
            }
            Set<Long> receiptIds = receipts.stream().map(PurchaseReceiptMatchingSnapshot::receiptId)
                    .collect(java.util.stream.Collectors.toSet());
            Set<Long> invoicedReceipts = new HashSet<>();
            for (PayableInvoice invoice : invoices) {
                assertEquals(entity.currency(), invoice.currency(), entity.code() + " invoice functional currency");
                assertTrue(!invoice.invoiceDate().isBefore(run.historyStartsOn())
                                && !invoice.invoiceDate().isAfter(run.endDate()),
                        entity.code() + " invoice date is inside the history window");
                assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
                assertEquals(PayableMatchStatus.MATCHED, invoice.matchStatus());
                assertNotNull(invoice.journalId());
                for (var line : invoice.lines()) {
                    assertEquals(PayableMatchStatus.MATCHED, line.matchStatus());
                    assertFalse(line.receiptAllocations().isEmpty(), "supplier invoice line has receipt allocations");
                    BigDecimal allocatedQuantity = BigDecimal.ZERO;
                    for (var allocation : line.receiptAllocations()) {
                        assertTrue(receiptIds.contains(allocation.procurementReceiptId()),
                                "invoice allocation uses a purchase-history receipt");
                        PurchaseReceiptMatchingSnapshot receipt = receipts.stream()
                                .filter(candidate -> candidate.receiptId() == allocation.procurementReceiptId())
                                .findFirst().orElseThrow();
                        var receiptLine = receipt.lines().stream()
                                .filter(candidate -> candidate.lineNumber() == allocation.receiptLineNumber())
                                .findFirst().orElseThrow();
                        assertEquals(0, allocation.matchedBaseQuantity().compareTo(receiptLine.baseQuantity()),
                                "invoice allocation matches immutable receipt base quantity");
                        assertNotNull(allocation.functionalCurrencySourceAmount());
                        allocatedQuantity = allocatedQuantity.add(allocation.matchedBaseQuantity());
                        invoicedReceipts.add(allocation.procurementReceiptId());
                    }
                    assertEquals(0, allocatedQuantity.compareTo(line.quantity()),
                            "EA purchase line quantity equals its receipt base allocation");
                }
            }
            assertEquals(receiptIds, invoicedReceipts, entity.code() + " every history receipt is invoiced");

            List<PayablePayment> payments = payments(actor, entity.id(), payables);
            Set<Long> paidInvoices = new HashSet<>();
            for (PayablePayment payment : payments) {
                assertEquals(PayablePaymentStatus.ALLOCATED, payment.status());
                assertEquals(entity.currency(), payment.currency(), entity.code() + " payment functional currency");
                assertEquals(run.endDate(), payment.paymentDate(), entity.code() + " payment date is bounded");
                assertNotNull(payment.journalId());
                assertEquals(0, payment.amount().compareTo(payment.allocatedAmount()));
                assertEquals(0, payment.remainingAmount().compareTo(ZERO));
                payment.allocations().forEach(allocation -> paidInvoices.add(allocation.invoiceId()));
            }
            int expectedPaidInvoiceCount = Math.max(1, invoices.size() / 2);
            assertEquals(expectedPaidInvoiceCount, paidInvoices.size(), entity.code() + " paid invoice share");
            assertEquals(expectedPaidInvoiceCount,
                    invoices.stream().filter(invoice -> invoice.openBalance().compareTo(ZERO) == 0).count(),
                    entity.code() + " settled invoice count");
            if (!run.profile().testOnly()) {
                assertTrue(paidInvoices.size() < invoices.size(), entity.code() + " retains posted AP balances");
            }

            BigDecimal openInvoiceBalance = java.util.stream.Stream.concat(
                            java.util.stream.Stream.concat(invoices.stream(), assetInvoices.stream()),
                            sourceCostInvoices.stream())
                    .map(PayableInvoice::openBalance)
                    .reduce(ZERO, BigDecimal::add);
            BigDecimal agingBalance = payables.aging(actor, entity.id(), run.endDate()).stream()
                    .map(bucket -> bucket.amount()).reduce(ZERO, BigDecimal::add);
            assertEquals(0, openInvoiceBalance.compareTo(agingBalance), entity.code() + " AP aging equals open invoices");

            var trialBalance = accounting.trialBalance(actor, entity.id(), run.endDate());
            var apAccount = accounting.requireMappedAccount(actor, entity.id(), AccountRole.ACCOUNTS_PAYABLE);
            TrialBalanceRow apRow = row(trialBalance, apAccount.id(), entity.code() + " AP ledger account");
            assertEquals(0, apRow.creditBalance().subtract(apRow.debitBalance()).compareTo(openInvoiceBalance),
                    entity.code() + " AP subledger equals the AP ledger account");
            var cashAccount = accounting.requireMappedAccount(actor, entity.id(), AccountRole.CASH);
            TrialBalanceRow cashRow = row(trialBalance, cashAccount.id(), entity.code() + " Cash ledger account");
            BigDecimal cashBalance = cashRow.debitBalance().subtract(cashRow.creditBalance());

            String bankCode = "DEMO-BANK-" + shortCode;
            List<BankAccount> bankAccounts = treasury.searchBankAccounts(actor, entity.id(), bankCode,
                    true, 0, 10).entries().stream().filter(bank -> bank.code().equals(bankCode)).toList();
            assertEquals(1, bankAccounts.size(), entity.code() + " simulated settlement bank account");
            BankAccount bank = bankAccounts.getFirst();
            assertEquals(entity.currency(), bank.currency(), entity.code() + " bank functional currency");
            var statements = treasury.searchStatements(actor, entity.id(), bank.id(), "", 0, 10).entries();
            assertEquals(2, statements.size(),
                    entity.code() + " imported supplier and customer payment statements");
            BankStatement statement = statements.stream()
                    .filter(candidate -> candidate.statementReference().equals("DEMO-AP-STMT-" + shortCode))
                    .findFirst().map(candidate -> treasury.statement(actor, entity.id(), candidate.id()))
                    .orElseThrow(() -> new AssertionError(entity.code() + " supplier payment statement is missing"));
            assertEquals(payments.size(), statement.lines().size(), entity.code() + " each supplier payment is imported");
            assertTrue(statement.lines().stream().allMatch(line -> line.status() == StatementLineStatus.MATCHED),
                    entity.code() + " every supplier payment statement line is matched");
            BankStatement receiptStatement = statements.stream()
                    .filter(candidate -> candidate.statementReference().equals("DEMO-SS-STMT-" + shortCode))
                    .findFirst().map(candidate -> treasury.statement(actor, entity.id(), candidate.id()))
                    .orElseThrow(() -> new AssertionError(entity.code() + " customer receipt statement is missing"));
            assertFalse(receiptStatement.lines().isEmpty(), entity.code() + " customer receipt statement has lines");
            assertTrue(receiptStatement.lines().stream().allMatch(line ->
                    line.status() == StatementLineStatus.MATCHED && line.reference().startsWith("DEMO-SS-PAY-")),
                    entity.code() + " every serial customer receipt is imported and matched");
            BankReconciliation reconciliation = treasury.reconcileReport(actor, entity.id(), bank.id(), run.endDate());
            assertEquals(0, reconciliation.difference().compareTo(ZERO), entity.code() + " bank reconciliation difference");
            assertEquals(0, reconciliation.statementBalance().compareTo(cashBalance),
                    entity.code() + " statement balance equals Cash ledger");
            assertEquals(0, reconciliation.bookBalance().compareTo(cashBalance),
                    entity.code() + " reconciliation book balance equals Cash ledger");
            assertTrue(reconciliation.unmatchedStatementLines().isEmpty(), entity.code() + " no unmatched bank lines");

            BigDecimal debits = trialBalance.stream().map(TrialBalanceRow::debitTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal credits = trialBalance.stream().map(TrialBalanceRow::creditTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance remains balanced");
            invoiceCount += invoices.size();
            paymentCount += payments.size();
            evidence.add(entity.code() + ": " + invoices.size() + " posted supplier invoices, "
                    + paidInvoices.size() + " settled, " + assetInvoices.size() + " asset expense invoices, "
                    + sourceCostInvoices.size() + " production overhead invoices, "
                    + payments.size() + " payments, AP "
                    + openInvoiceBalance + " = ledger, statement " + reconciliation.statementBalance()
                    + " = Cash ledger.");
        }
        assertEquals(run.payableInvoices(), invoiceCount, "manifest posted supplier invoice count");
        assertEquals(run.payablePayments(), paymentCount, "manifest supplier payment count");
        return List.copyOf(evidence);
    }

    private static List<PurchaseReceiptMatchingSnapshot> purchaseHistoryReceipts(Actor actor, LegalEntity entity,
                                                                                 String shortCode,
                                                                                 ProcurementService procurement) {
        List<PurchaseReceiptMatchingSnapshot> receipts = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = procurement.searchReceipts(actor, entity.id(), "", page, 100);
            for (var receipt : result.entries()) {
                PurchaseOrder order = procurement.purchaseOrder(actor, entity.id(), receipt.purchaseOrderId());
                boolean purchaseHistoryOrder = order.reference().startsWith("DEMO-PO-HIST-" + shortCode + "-");
                boolean retailLateDeliveryOrder = shortCode.equals("RTL")
                        && order.reference().startsWith("DEMO-PO-LATE-RTL-");
                boolean manufacturingRecipeOrder = shortCode.equals("MFG")
                        && order.reference().startsWith("DEMO-PO-REC-MFG-");
                if (purchaseHistoryOrder || retailLateDeliveryOrder || manufacturingRecipeOrder) {
                    receipts.add(procurement.receiptMatchingSnapshot(actor, entity.id(), receipt.id()));
                }
            }
            if (!result.hasNext()) return List.copyOf(receipts);
        }
    }

    private static List<PayableInvoice> postedPurchaseInvoices(Actor actor, long entityId, PayablesService payables) {
        List<PayableInvoice> invoices = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entityId, "", PayableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream().filter(invoice -> invoice.purchaseOrderId() != null).toList());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    private static List<PayableInvoice> postedAssetInvoices(Actor actor, long entityId, String shortCode,
                                                              PayablesService payables) {
        List<PayableInvoice> invoices = new ArrayList<>();
        String prefix = "DEMO-FA-INV-" + shortCode + "-";
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entityId, "", PayableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream().filter(invoice -> invoice.purchaseOrderId() == null
                    && invoice.reference().startsWith(prefix)).toList());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    private static List<PayableInvoice> postedSourceCostInvoices(Actor actor, LegalEntity entity,
                                                                  PayablesService payables) {
        if (!entity.code().equals("DEMO-MFG")) {
            return List.of();
        }
        List<PayableInvoice> invoices = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entity.id(),
                    ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX, PayableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream()
                    .filter(invoice -> invoice.invoiceKind() == PayableInvoiceKind.EXPENSE
                            && invoice.purchaseOrderId() == null
                            && invoice.reference().startsWith(ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX))
                    .toList());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    private static int companyIndex(String companyCode) {
        return switch (companyCode) {
            case "DEMO-MFG" -> 0;
            case "DEMO-WHOLESALE" -> 1;
            case "DEMO-RETAIL" -> 2;
            default -> throw new IllegalArgumentException("Unknown demo company " + companyCode);
        };
    }

    private static List<PayablePayment> payments(Actor actor, long entityId, PayablesService payables) {
        List<PayablePayment> payments = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = payables.searchPayments(actor, entityId, "", null, page, 100);
            payments.addAll(result.entries());
            if (!result.hasNext()) return List.copyOf(payments);
        }
    }

    private static TrialBalanceRow row(List<TrialBalanceRow> rows, long accountId, String message) {
        return rows.stream().filter(candidate -> candidate.accountId() == accountId).findFirst()
                .orElseThrow(() -> new AssertionError(message));
    }

    private static String shortCode(String entityCode) {
        return switch (entityCode) {
            case "DEMO-MFG" -> "MFG";
            case "DEMO-WHOLESALE" -> "WHL";
            case "DEMO-RETAIL" -> "RTL";
            default -> throw new IllegalArgumentException("Unknown demo entity: " + entityCode);
        };
    }
}