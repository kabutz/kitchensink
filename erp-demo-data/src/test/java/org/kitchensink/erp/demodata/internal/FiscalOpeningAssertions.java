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

/** Verifies the demo fiscal/opening part only through Platform and Accounting public APIs. */
final class FiscalOpeningAssertions {
    private static final BigDecimal OPENING_CASH_IN_HAND = new BigDecimal("100000.00");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final List<String> ENTITY_CODES = List.of("DEMO-MFG", "DEMO-RETAIL", "DEMO-WHOLESALE");

    private FiscalOpeningAssertions() {}

    /** Checks contiguous open periods, one balanced opening source and no simulated P&amp;L activity. */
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
            assertEquals(List.of("1000", "3000"), accounts.stream().map(AccountingAccount::code).toList(),
                    entity.code() + " has no bank account in the opening chart");
            assertEquals(List.of("Cash in hand", "Opening equity"),
                    accounts.stream().map(AccountingAccount::name).toList());
            assertEquals(List.of(AccountType.ASSET, AccountType.EQUITY),
                    accounts.stream().map(AccountingAccount::type).toList());
            var journalPage = accounting.searchJournals(actor, entity.id(), "DEMO-OPEN", JournalStatus.POSTED, 0, 10);
            assertEquals(1, journalPage.entries().size(), entity.code() + " opening-journal count");
            assertFalse(journalPage.hasNext());
            JournalEntry opening = journalPage.entries().getFirst();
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
            assertEquals(List.of("1000", "3000"), trialBalance.stream().map(TrialBalanceRow::accountCode).toList());
            BigDecimal debits = trialBalance.stream().map(TrialBalanceRow::debitTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal credits = trialBalance.stream().map(TrialBalanceRow::creditTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance");
            assertEquals(OPENING_CASH_IN_HAND, debits, entity.code() + " opening debit total");
            var profitAndLoss = accounting.profitAndLoss(actor, entity.id(), run.historyStartsOn(), run.endDate());
            assertTrue(profitAndLoss.rows().isEmpty(), entity.code() + " has no simulated revenue or costs");
            assertEquals(0, profitAndLoss.total().compareTo(BigDecimal.ZERO));

            summary.add(entity.code() + ": " + periods.size() + " open monthly periods; cash-in-hand/equity "
                    + OPENING_CASH_IN_HAND + " " + entity.currency() + "; trial balance difference "
                    + debits.subtract(credits) + "; P&L " + profitAndLoss.total());
        }
        return List.copyOf(summary);
    }
}