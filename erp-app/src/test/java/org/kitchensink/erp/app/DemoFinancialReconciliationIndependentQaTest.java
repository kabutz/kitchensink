// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            assertTrue(dashboard.profitAndLoss().total().signum() > 0,
                    entity.code() + " has posted profit in the selected report period");
            assertEquals(accounting.balanceSheet(ADMIN, entity.id(), END_DATE), dashboard.balanceSheet(),
                    entity.code() + " dashboard balance sheet uses the ledger statement");

            var inventoryAccount = accounting.requireMappedAccount(ADMIN, entity.id(), AccountRole.INVENTORY);
            BigDecimal inventoryLedger = debitBalance(trialBalance, inventoryAccount.id());
            BigDecimal reportedInventory = dashboard.balanceSheet().rows().stream()
                    .filter(row -> row.accountId() == inventoryAccount.id()).findFirst().orElseThrow().amount();
            assertEquals(0, reportedInventory.compareTo(inventoryLedger),
                    entity.code() + " reported inventory equals the posted control balance");
            BigDecimal physicalInventory = inventory.valuation(ADMIN, entity.id(), null).totalValue();
            assertTrue(physicalInventory.signum() > 0, entity.code() + " has physical inventory");
            assertTrue(physicalInventory.compareTo(inventoryLedger) != 0,
                    entity.code() + " reports physical stock separately from its posted inventory balance");

            String evidence = "entity=" + entity.code() + "; currency=" + entity.currency()
                            + "; openAR=" + openReceivables + "; cashLedger=" + cashLedger
                            + "; statement=" + reconciliation.statementBalance()
                            + "; physicalInventory=" + physicalInventory
                            + "; inventoryLedger=" + inventoryLedger
                            + "; stockDifference=" + physicalInventory.subtract(inventoryLedger)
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

    private static String shortCode(String entityCode) {
        return switch (entityCode) {
            case "DEMO-MFG" -> "MFG";
            case "DEMO-RETAIL" -> "RTL";
            case "DEMO-WHOLESALE" -> "WHL";
            default -> throw new IllegalArgumentException("Unknown demo entity: " + entityCode);
        };
    }
}