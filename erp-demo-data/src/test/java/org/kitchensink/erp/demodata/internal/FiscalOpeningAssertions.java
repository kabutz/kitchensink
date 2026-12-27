// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies demo fiscal periods, opening balances and account reporting through public APIs. */
final class FiscalOpeningAssertions {
    private static final BigDecimal OPENING_CASH_IN_HAND = new BigDecimal("100000.00");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final List<String> ENTITY_CODES = List.of("DEMO-MFG", "DEMO-RETAIL", "DEMO-WHOLESALE");

    private FiscalOpeningAssertions() {}

    /** Checks open periods, opening balances, account mappings, ledger balance and statement coverage. */
    static List<String> assertOpeningData(Actor actor, DemoRun run,
                                          PlatformService platform, AccountingService accounting) {
        List<LegalEntity> entities = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(LegalEntity::code)).toList();
        assertEquals(ENTITY_CODES, entities.stream().map(LegalEntity::code).toList());

        List<String> summary = new ArrayList<>();
        for (LegalEntity entity : entities) {
            List<FiscalPeriod> periods = platform.fiscalPeriods(actor, entity.id());
            int expectedPeriodCount = Math.toIntExact(ChronoUnit.MONTHS.between(
                    YearMonth.from(run.historyStartsOn()), YearMonth.from(run.endDate())) + 1);
            assertEquals(expectedPeriodCount, periods.size(), entity.code() + " fiscal-period count");
            YearMonth month = YearMonth.from(run.historyStartsOn());
            for (FiscalPeriod period : periods) {
                LocalDate expectedStart = month.atDay(1).isBefore(run.historyStartsOn())
                        ? run.historyStartsOn() : month.atDay(1);
                LocalDate expectedEnd = month.atEndOfMonth().isAfter(run.endDate())
                        ? run.endDate() : month.atEndOfMonth();
                assertEquals("DEMO-" + month, period.name(), entity.code() + " period name");
                assertEquals(expectedStart, period.startsOn(), entity.code() + " period start");
                assertEquals(expectedEnd, period.endsOn(), entity.code() + " period end");
                assertFalse(period.closed(), entity.code() + " periods stay open without later postings");
                month = month.plusMonths(1);
            }
            assertEquals(run.historyStartsOn(), periods.getFirst().startsOn());
            assertEquals(run.endDate(), periods.getLast().endsOn());

            List<AccountingAccount> accounts = accounting.accounts(actor, entity.id(), true);
            boolean manufacturing = entity.code().equals("DEMO-MFG");
            List<String> expectedCodes = manufacturing
                    ? List.of("1000", "1100", "1200", "1210", "1400", "1405", "1600", "1690", "1695",
                    "2100", "2110", "2120", "2200", "2300", "3000", "4000", "5000", "5100", "5800",
                    "5900", "6100", "6105", "6106", "7400")
                    : List.of("1000", "1100", "1200", "1400", "1405", "1600", "1690", "1695", "2100",
                    "2200", "2300", "3000", "4000", "5000", "5900", "6100", "6105", "6106", "7400");
            assertEquals(expectedCodes, accounts.stream().map(AccountingAccount::code).toList(),
                    entity.code() + " chart accounts");
            assertTrue(accounts.stream().noneMatch(account -> account.name().toLowerCase(java.util.Locale.ROOT)
                    .contains("bank")), entity.code() + " opening chart has no Treasury bank account");
            List<String> expectedNames = manufacturing
                    ? List.of("Cash in hand", "Trade receivables", "Inventory", "Manufacturing work in progress",
                    "Recoverable input VAT", "Asset disposal clearing", "Fixed-asset cost", "Accumulated depreciation",
                    "Accumulated impairment",
                    "Trade payables", "Illustrative payroll withholding payable", "Net payroll payable",
                    "Output VAT payable", "Receipt accrual", "Opening equity", "Sales revenue", "Cost of goods sold",
                    "Gross payroll expense", "Production scrap expense", "Purchase price variance expense",
                    "Depreciation expense", "Impairment loss",
                    "Asset disposal loss", "Asset disposal gain")
                    : List.of("Cash in hand", "Trade receivables", "Inventory", "Recoverable input VAT",
                    "Asset disposal clearing", "Fixed-asset cost", "Accumulated depreciation", "Accumulated impairment",
                    "Trade payables", "Output VAT payable", "Receipt accrual", "Opening equity", "Sales revenue",
                    "Cost of goods sold", "Purchase price variance expense", "Depreciation expense", "Impairment loss",
                    "Asset disposal loss", "Asset disposal gain");
            assertEquals(expectedNames, accounts.stream().map(AccountingAccount::name).toList());
            List<AccountType> expectedTypes = manufacturing
                    ? List.of(AccountType.ASSET, AccountType.ASSET, AccountType.ASSET, AccountType.ASSET,
                    AccountType.ASSET, AccountType.ASSET, AccountType.ASSET, AccountType.ASSET,
                    AccountType.ASSET,
                    AccountType.LIABILITY, AccountType.LIABILITY, AccountType.LIABILITY, AccountType.LIABILITY,
                    AccountType.LIABILITY, AccountType.EQUITY, AccountType.REVENUE, AccountType.EXPENSE,
                    AccountType.EXPENSE, AccountType.EXPENSE, AccountType.EXPENSE, AccountType.EXPENSE,
                    AccountType.EXPENSE,
                    AccountType.EXPENSE, AccountType.REVENUE)
                    : List.of(AccountType.ASSET, AccountType.ASSET, AccountType.ASSET, AccountType.ASSET,
                    AccountType.ASSET, AccountType.ASSET, AccountType.ASSET, AccountType.ASSET,
                    AccountType.LIABILITY, AccountType.LIABILITY, AccountType.LIABILITY,
                    AccountType.EQUITY, AccountType.REVENUE, AccountType.EXPENSE, AccountType.EXPENSE,
                    AccountType.EXPENSE, AccountType.EXPENSE, AccountType.EXPENSE, AccountType.REVENUE);
            assertEquals(expectedTypes, accounts.stream().map(AccountingAccount::type).toList());
            assertEquals("1200", accounting.requireMappedAccount(actor, entity.id(), AccountRole.INVENTORY).code());
            if (manufacturing) {
                assertEquals("1210", accounting.requireMappedAccount(actor, entity.id(), AccountRole.WORK_IN_PROGRESS).code());
                assertEquals("5800", accounting.requireMappedAccount(actor, entity.id(),
                        AccountRole.PRODUCTION_SCRAP_EXPENSE).code());
            }
            assertEquals("2300", accounting.requireMappedAccount(actor, entity.id(), AccountRole.RECEIPT_ACCRUAL).code());
            assertEquals("5000", accounting.requireMappedAccount(actor, entity.id(), AccountRole.COGS).code());
            var openingSource = accounting.sourceJournals(actor, entity.id(), "OPENING",
                    "DEMO-OPENING-" + entity.code(), 0, 1);
            assertEquals(1L, openingSource.totalJournalCount(), entity.code() + " cash opening-journal count");
            assertEquals(1, openingSource.journals().entries().size());
            assertFalse(openingSource.journals().hasNext());
            JournalEntry opening = openingSource.journals().entries().getFirst();
            assertEquals(entity.id(), opening.entityId());
            assertEquals("OPEN-" + entity.code().substring("DEMO-".length()), opening.reference());
            assertEquals("OPENING", opening.sourceType());
            assertEquals("DEMO-OPENING-" + entity.code(), opening.sourceReference());
            assertEquals(run.historyStartsOn(), opening.journalDate());
            assertEquals(JournalStatus.POSTED, opening.status());
            assertEquals(entity.currency(), opening.currency());
            Map<String, JournalLine> lines = new TreeMap<>();
            for (JournalLine line : opening.lines()) lines.put(line.accountCode(), line);
            assertEquals(List.of("1000", "3000"), List.copyOf(lines.keySet()));
            assertEquals("Cash in hand", lines.get("1000").accountName());
            assertEquals(OPENING_CASH_IN_HAND, lines.get("1000").debit());
            assertEquals(ZERO, lines.get("1000").credit());
            assertEquals(ZERO, lines.get("3000").debit());
            assertEquals(OPENING_CASH_IN_HAND, lines.get("3000").credit());

            List<TrialBalanceRow> trialBalance = accounting.trialBalance(actor, entity.id(), run.endDate());
            assertEquals(expectedCodes, trialBalance.stream().map(TrialBalanceRow::accountCode).toList());
            BigDecimal debits = trialBalance.stream().map(TrialBalanceRow::debitTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal credits = trialBalance.stream().map(TrialBalanceRow::creditTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance");
            var profitAndLoss = accounting.profitAndLoss(actor, entity.id(), run.historyStartsOn(), run.endDate());
            assertTrue(profitAndLoss.rows().stream().anyMatch(row -> row.accountCode().equals("4000")),
                    entity.code() + " reports generated Sales revenue");
            assertTrue(profitAndLoss.rows().stream().anyMatch(row -> row.accountCode().equals("5000")),
                    entity.code() + " reports posted inventory cost of sales");

            summary.add(entity.code() + ": " + periods.size() + " open monthly periods; cash-in-hand/equity "
                    + OPENING_CASH_IN_HAND + " " + entity.currency() + "; trial balance difference "
                    + debits.subtract(credits) + "; posted profit " + profitAndLoss.total());
        }
        return List.copyOf(summary);
    }
}