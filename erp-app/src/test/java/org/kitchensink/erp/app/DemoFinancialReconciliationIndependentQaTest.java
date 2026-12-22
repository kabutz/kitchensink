// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.treasury.api.BankAccount;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Independently checks the Tiny demo's public financial report sources. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:demo_financial_reconciliation_qa;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
        "spring.aop.proxy-target-class=false",
        "kitchensink.demo.allow-tiny=true"
})
class DemoFinancialReconciliationIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END_DATE = LocalDate.of(2025, 11, 30);

    @Autowired private DemoDataService demo;
    @Autowired private PlatformService platform;
    @Autowired private AccountingService accounting;
    @Autowired private InventoryService inventory;
    @Autowired private ReceivablesService receivables;
    @Autowired private TreasuryService treasury;
    @Autowired private ReportingService reporting;

    /** Checks Tiny financial statements and reports physical stock alongside its posted control balance. */
    @Test
    void tinySeedFinancialControlsAndDashboardAgree(TestReporter reporter) {
        var run = demo.seed(ADMIN, DemoProfile.TINY, END_DATE);
        assertEquals(run, demo.seed(ADMIN, DemoProfile.TINY, END_DATE), "same seed request is idempotent");

        List<LegalEntity> entities = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().startsWith("DEMO-"))
                .sorted(Comparator.comparing(LegalEntity::code)).toList();
        assertEquals(List.of("DEMO-MFG", "DEMO-RETAIL", "DEMO-WHOLESALE"),
                entities.stream().map(LegalEntity::code).toList());

        for (LegalEntity entity : entities) {
            List<TrialBalanceRow> trialBalance = accounting.trialBalance(ADMIN, entity.id(), END_DATE);
            BigDecimal debits = trialBalance.stream().map(TrialBalanceRow::debitTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal credits = trialBalance.stream().map(TrialBalanceRow::creditTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance");

            var receivableAccount = accounting.requireMappedAccount(ADMIN, entity.id(),
                    AccountRole.ACCOUNTS_RECEIVABLE);
            BigDecimal openReceivables = receivables.aging(ADMIN, entity.id(), END_DATE).stream()
                    .map(bucket -> bucket.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, openReceivables.compareTo(BigDecimal.ZERO),
                    entity.code() + " Tiny seed has no open receivables");
            assertEquals(0, openReceivables.compareTo(debitBalance(trialBalance, receivableAccount.id())),
                    entity.code() + " receivables aging equals its ledger control");

            var cashAccount = accounting.requireMappedAccount(ADMIN, entity.id(), AccountRole.CASH);
            BigDecimal cashLedger = debitBalance(trialBalance, cashAccount.id());
            String bankCode = "DEMO-BANK-" + shortCode(entity.code());
            List<BankAccount> banks = treasury.searchBankAccounts(ADMIN, entity.id(), bankCode,
                            true, 0, 10).entries().stream()
                    .filter(bank -> bank.code().equals(bankCode)).toList();
            assertEquals(1, banks.size(), entity.code() + " has its settlement bank account");
            BankAccount bank = banks.getFirst();
            assertEquals(entity.currency(), bank.currency());
            var reconciliation = treasury.reconcileReport(ADMIN, entity.id(), bank.id(), END_DATE);
            assertEquals(0, reconciliation.difference().compareTo(BigDecimal.ZERO),
                    entity.code() + " statement reconciles to the book");
            assertEquals(0, reconciliation.statementBalance().compareTo(cashLedger),
                    entity.code() + " statement equals cash control");
            assertEquals(0, reconciliation.bookBalance().compareTo(cashLedger),
                    entity.code() + " Treasury book equals cash control");
            assertTrue(reconciliation.unmatchedStatementLines().isEmpty(),
                    entity.code() + " has no unmatched statement lines");

            var dashboard = reporting.financialDashboard(ADMIN, entity.id(), run.historyStartsOn(), END_DATE,
                    END_DATE);
            assertEquals(entity.id(), dashboard.entity().id());
            assertEquals(accounting.profitAndLoss(ADMIN, entity.id(), run.historyStartsOn(), END_DATE),
                    dashboard.profitAndLoss(), entity.code() + " dashboard P&L uses the ledger statement");
            BigDecimal pnlRowsTotal = dashboard.profitAndLoss().rows().stream().map(row -> row.amount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, pnlRowsTotal.compareTo(dashboard.profitAndLoss().total()),
                    entity.code() + " P&L total equals its posted statement rows");
            assertTrue(dashboard.profitAndLoss().rows().stream().anyMatch(row -> row.amount().signum() != 0),
                    entity.code() + " has posted P&L activity");
            assertEquals(accounting.balanceSheet(ADMIN, entity.id(), END_DATE), dashboard.balanceSheet(),
                    entity.code() + " dashboard balance sheet uses the ledger statement");

            var inventoryAccount = accounting.requireMappedAccount(ADMIN, entity.id(), AccountRole.INVENTORY);
            BigDecimal inventoryLedger = debitBalance(trialBalance, inventoryAccount.id());
            BigDecimal reportedInventory = dashboard.balanceSheet().rows().stream()
                    .filter(row -> row.accountId() == inventoryAccount.id()).findFirst().orElseThrow().amount();
            assertEquals(0, reportedInventory.compareTo(inventoryLedger),
                    entity.code() + " reported inventory equals the posted control balance");
            BigDecimal onHandInventory = inventory.valuation(ADMIN, entity.id(), null).totalValue();
            BigDecimal inTransitInventory = inTransitInventoryValue(entity.id());
            BigDecimal ownedInventory = onHandInventory.add(inTransitInventory);
            assertTrue(onHandInventory.signum() > 0, entity.code() + " has on-hand physical inventory");
            assertTrue(inTransitInventory.signum() > 0, entity.code() + " has owned stock in transit");
            assertEquals(0, ownedInventory.compareTo(inventoryLedger),
                    entity.code() + " on-hand plus in-transit stock reconciles to the posted Inventory balance");

            String evidence = "entity=" + entity.code() + "; currency=" + entity.currency()
                            + "; openAR=" + openReceivables + "; cashLedger=" + cashLedger
                            + "; statement=" + reconciliation.statementBalance()
                            + "; onHandInventory=" + onHandInventory
                            + "; inTransitInventory=" + inTransitInventory
                            + "; ownedInventory=" + ownedInventory
                            + "; inventoryLedger=" + inventoryLedger
                            + "; stockDifference=" + ownedInventory.subtract(inventoryLedger)
                            + "; trialBalanceDebits=" + debits + "; trialBalanceCredits=" + credits
                            + "; reportedPnl=" + dashboard.profitAndLoss().total();
            reporter.publishEntry("reconciliation-" + shortCode(entity.code()), evidence);
            System.out.println("QA-229 financial reconciliation: " + evidence);
        }
    }

    private static BigDecimal debitBalance(List<TrialBalanceRow> rows, long accountId) {
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        return row.debitBalance().subtract(row.creditBalance());
    }

    private BigDecimal inTransitInventoryValue(long entityId) {
        BigDecimal value = BigDecimal.ZERO;
        for (int page = 0; ; page++) {
            var transfers = inventory.searchTransfers(ADMIN, entityId, "", "DISPATCHED", page, 100);
            for (var transfer : transfers.entries()) {
                var movements = inventory.searchMovements(ADMIN, entityId, transfer.reference() + "-OUT", 0, 100);
                var matches = movements.entries().stream().filter(movement ->
                        "TRANSFER_OUT".equals(movement.sourceType())
                                && Long.toString(transfer.id()).equals(movement.sourceReference())).toList();
                assertFalse(movements.hasNext(), entityId + " transfer source movement fits one public page");
                assertEquals(1, matches.size(), entityId + " dispatched transfer has one source movement");
                var movement = matches.getFirst();
                assertEquals(transfer.reference() + "-OUT", movement.reference());
                assertEquals(transfer.transferDate(), movement.movementDate());
                assertEquals("POSTED", movement.status());
                value = value.add(movement.lines().stream().map(line -> line.extendedCost())
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
            if (!transfers.hasNext()) return value;
        }
    }

    private static String shortCode(String entityCode) {
        return switch (entityCode) {
            case "DEMO-MFG" -> "MFG";
            case "DEMO-RETAIL" -> "RTL";
            case "DEMO-WHOLESALE" -> "WHL";
            default -> throw new IllegalArgumentException("Unknown demo entity: " + entityCode);
        };
    }
}