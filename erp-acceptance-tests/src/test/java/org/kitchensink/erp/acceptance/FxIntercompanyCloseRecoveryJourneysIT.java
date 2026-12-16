// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.ConsolidationRow;
import org.kitchensink.erp.accounting.api.ConsolidationWorksheet;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.PeriodClose;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.treasury.api.BankTransfer;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Verifies bounded FX, consolidation, period-close and reversal journeys through packaged APIs. */
class FxIntercompanyCloseRecoveryJourneysIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate CONSOLIDATION_DATE = LocalDate.of(2030, 6, 15);
    private static final LocalDate POSTING_DATE = CONSOLIDATION_DATE.plusDays(1);
    private static final LocalDate OPEN_PERIOD_DATE = LocalDate.of(2031, 1, 1);
    private static final LocalDate FY30_START = LocalDate.of(2030, 1, 1);
    private static final LocalDate FY30_END = LocalDate.of(2030, 12, 31);
    private static final LocalDate FY31_END = LocalDate.of(2031, 12, 31);
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    /** Exercises FX, consolidation, close and reversal effects, then reloads them after restart. */
    @Test
    void fxTransfersConsolidationCloseAndReversalPersistAcrossRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("fx-intercompany-close-recovery").toAbsolutePath();
        Scenario scenario;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            PlatformService platform = context.getBean(PlatformService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            TreasuryService treasury = context.getBean(TreasuryService.class);

            platform.createLegalEntity(ADMIN, "QA237-OWNER", "QA FX owner", "EUR");
            platform.createLegalEntity(ADMIN, "QA237-SUB", "QA FX subsidiary", "USD");
            long ownerEntityId = entityId(platform, "QA237-OWNER");
            long subsidiaryEntityId = entityId(platform, "QA237-SUB");
            assertEquals("EUR", platform.legalEntity(ADMIN, ownerEntityId).currency());
            assertEquals("USD", platform.legalEntity(ADMIN, subsidiaryEntityId).currency());
            platform.setViewerEntityAccess(ADMIN, ownerEntityId, false);
            platform.setViewerEntityAccess(ADMIN, subsidiaryEntityId, false);

            long ownerPeriodId = createPeriod(platform, ownerEntityId, "QA237-FY30", FY30_START, FY30_END);
            long nextPeriodId = createPeriod(platform, ownerEntityId, "QA237-FY31",
                    LocalDate.of(2031, 1, 1), FY31_END);
            createPeriod(platform, subsidiaryEntityId, "QA237-SUB-FY30", FY30_START, FY30_END);

            long fxCashId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-FX-CASH", "QA FX cash", AccountType.ASSET, null);
            long fxExpenseId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-FX-EXP", "QA FX loss", AccountType.EXPENSE, null);
            long fxRevenueId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-FX-REV", "QA FX gain", AccountType.REVENUE, null);
            accounting.mapAccount(ADMIN, ownerEntityId, AccountRole.CASH, fxCashId);
            accounting.mapAccount(ADMIN, ownerEntityId, AccountRole.EXPENSE, fxExpenseId);
            accounting.mapAccount(ADMIN, ownerEntityId, AccountRole.REVENUE, fxRevenueId);

            long ownerCashId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-CONS-CASH", "QA owner cash", AccountType.ASSET, null);
            long ownerEquityId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-CONS-EQUITY", "QA owner equity", AccountType.EQUITY, null);
            long subsidiaryCashId = accounting.createAccount(ADMIN, subsidiaryEntityId,
                    "QA237-SUB-CASH", "QA subsidiary cash", AccountType.ASSET, null);
            long subsidiaryEquityId = accounting.createAccount(ADMIN, subsidiaryEntityId,
                    "QA237-SUB-EQUITY", "QA subsidiary equity", AccountType.EQUITY, null);
            accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-IC-AR", "QA intercompany receivable", AccountType.ASSET, null);
            accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-IC-AP", "QA intercompany payable", AccountType.LIABILITY, null);
            long reversalCashId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-REV-CASH", "QA reversal cash", AccountType.ASSET, null);
            long reversalRevenueId = accounting.createAccount(ADMIN, ownerEntityId,
                    "QA237-REV-REVENUE", "QA reversal revenue", AccountType.REVENUE, null);

            long eurBankId = treasury.createBankAccount(ADMIN, ownerEntityId,
                    "QA237-EUR-BANK", "QA EUR bank", "EUR", "SIM-QA237-EUR");
            long usdBankId = treasury.createBankAccount(ADMIN, ownerEntityId,
                    "QA237-USD-BANK", "QA USD bank", "USD", "SIM-QA237-USD");
            long subsidiaryBankId = treasury.createBankAccount(ADMIN, subsidiaryEntityId,
                    "QA237-SUB-BANK", "QA subsidiary bank", "USD", "SIM-QA237-SUB");
            assertEquals(ZERO, treasury.bankAccount(ADMIN, ownerEntityId, eurBankId).bookBalance());
            assertEquals(ZERO, treasury.bankAccount(ADMIN, ownerEntityId, usdBankId).bookBalance());

            long ownerOpeningId = accounting.postBalanced(ADMIN, ownerEntityId,
                    "QA237-OWNER-OPENING", "MANUAL", "QA237-OWNER-OPENING-SOURCE",
                    CONSOLIDATION_DATE, "Owner consolidation opening",
                    balancedLines(ownerCashId, ownerEquityId, new BigDecimal("100.00"), "Owner opening"));
            long subsidiaryOpeningId = accounting.postBalanced(ADMIN, subsidiaryEntityId,
                    "QA237-SUB-OPENING", "MANUAL", "QA237-SUB-OPENING-SOURCE",
                    CONSOLIDATION_DATE, "Subsidiary consolidation opening",
                    balancedLines(subsidiaryCashId, subsidiaryEquityId,
                            new BigDecimal("100.00"), "Subsidiary opening"));
            assertEquals(JournalStatus.POSTED, accounting.journal(ADMIN, ownerEntityId, ownerOpeningId).status());
            assertEquals(JournalStatus.POSTED,
                    accounting.journal(ADMIN, subsidiaryEntityId, subsidiaryOpeningId).status());

            List<TrialBalanceRow> ownerBeforeWorksheet = accounting.trialBalance(
                    ADMIN, ownerEntityId, CONSOLIDATION_DATE);
            List<TrialBalanceRow> subsidiaryBeforeWorksheet = accounting.trialBalance(
                    ADMIN, subsidiaryEntityId, CONSOLIDATION_DATE);
            long worksheetId = accounting.createConsolidationWorksheet(ADMIN, ownerEntityId,
                    List.of(ownerEntityId, subsidiaryEntityId), "EUR", CONSOLIDATION_DATE,
                    Map.of(subsidiaryEntityId, new BigDecimal("0.90000000")));
            ConsolidationWorksheet worksheetBeforeElimination = accounting.consolidationWorksheet(
                    ADMIN, ownerEntityId, worksheetId);
            assertEquals("EUR", worksheetBeforeElimination.groupCurrency());
            assertEquals(new BigDecimal("190.00"), worksheetBeforeElimination.totalDebits());
            assertEquals(worksheetBeforeElimination.totalDebits(), worksheetBeforeElimination.totalCredits());
            assertThrows(SecurityException.class, () -> accounting.createConsolidationWorksheet(VIEWER,
                    ownerEntityId, List.of(ownerEntityId, subsidiaryEntityId), "EUR", CONSOLIDATION_DATE,
                    Map.of(subsidiaryEntityId, new BigDecimal("0.90000000"))));
            assertThrows(SecurityException.class, () -> accounting.addEliminationPair(VIEWER,
                    ownerEntityId, worksheetId, "QA237-IC-AR", "QA237-IC-AP",
                    new BigDecimal("90.00"), "Unauthorized elimination"));
            assertThrows(IllegalArgumentException.class, () -> accounting.addEliminationPair(ADMIN,
                    ownerEntityId, worksheetId, "QA237-IC-AR", "QA237-IC-AR",
                    new BigDecimal("90.00"), "Invalid same-account elimination"));
            assertEquals(worksheetBeforeElimination,
                    accounting.consolidationWorksheet(ADMIN, ownerEntityId, worksheetId));

            accounting.addEliminationPair(ADMIN, ownerEntityId, worksheetId,
                    "QA237-IC-AR", "QA237-IC-AP", new BigDecimal("90.00"), "Eliminate reciprocal balances");
            ConsolidationWorksheet worksheet = accounting.consolidationWorksheet(ADMIN, ownerEntityId, worksheetId);
            assertEquals(new BigDecimal("280.00"), worksheet.totalDebits());
            assertEquals(worksheet.totalDebits(), worksheet.totalCredits());
            assertEquals(new BigDecimal("100.00"), consolidationRow(worksheet, ownerEntityId,
                    "QA237-CONS-CASH", false).debit());
            assertEquals(new BigDecimal("90.00"), consolidationRow(worksheet, subsidiaryEntityId,
                    "QA237-SUB-CASH", false).debit());
            assertEquals(new BigDecimal("90.00"), consolidationRow(worksheet, ownerEntityId,
                    "QA237-IC-AR", true).debit());
            assertEquals(new BigDecimal("90.00"), consolidationRow(worksheet, ownerEntityId,
                    "QA237-IC-AP", true).credit());
            assertEquals(ownerBeforeWorksheet,
                    accounting.trialBalance(ADMIN, ownerEntityId, CONSOLIDATION_DATE));
            assertEquals(subsidiaryBeforeWorksheet,
                    accounting.trialBalance(ADMIN, subsidiaryEntityId, CONSOLIDATION_DATE));
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.consolidationWorksheet(ADMIN, subsidiaryEntityId, worksheetId));
            assertThrows(SecurityException.class,
                    () -> accounting.journal(VIEWER, subsidiaryEntityId, subsidiaryOpeningId));

            assertThrows(SecurityException.class, () -> treasury.createTransfer(VIEWER,
                    ownerEntityId, "QA237-DENIED-TRANSFER", "QA237-DENIED-TRANSFER-KEY",
                    eurBankId, usdBankId, new BigDecimal("5.00"), new BigDecimal("5.50"),
                    new BigDecimal("5.01"), new BigDecimal("5.00"), POSTING_DATE));
            assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-CROSS-ENTITY-TRANSFER", "QA237-CROSS-ENTITY-KEY",
                    eurBankId, subsidiaryBankId, new BigDecimal("5.00"), new BigDecimal("5.00"),
                    new BigDecimal("5.01"), new BigDecimal("5.00"), POSTING_DATE));
            assertEquals(ZERO, treasury.bankAccount(ADMIN, ownerEntityId, eurBankId).bookBalance());
            assertEquals(ZERO, treasury.bankAccount(ADMIN, ownerEntityId, usdBankId).bookBalance());

            long lossId = treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-FX-LOSS", "QA237-FX-LOSS-KEY", eurBankId, usdBankId,
                    new BigDecimal("100.00"), new BigDecimal("110.00"),
                    new BigDecimal("100.01"), new BigDecimal("100.00"), POSTING_DATE);
            assertEquals(lossId, treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-FX-LOSS", "QA237-FX-LOSS-KEY", eurBankId, usdBankId,
                    new BigDecimal("100.00"), new BigDecimal("110.00"),
                    new BigDecimal("100.01"), new BigDecimal("100.00"), POSTING_DATE));
            assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-FX-LOSS", "QA237-FX-LOSS-KEY", eurBankId, usdBankId,
                    new BigDecimal("100.00"), new BigDecimal("110.00"),
                    new BigDecimal("100.01"), new BigDecimal("100.02"), POSTING_DATE));
            BankTransfer loss = treasury.transfer(ADMIN, ownerEntityId, lossId);
            assertEquals("EUR", loss.fromCurrency());
            assertEquals("USD", loss.toCurrency());
            assertEquals(new BigDecimal("100.01"), loss.functionalFrom());
            assertEquals(new BigDecimal("100.00"), loss.functionalTo());
            assertEquals(new BigDecimal("0.01"), loss.fxDifference());
            JournalEntry lossJournal = assertFxJournal(accounting, loss, fxExpenseId, fxCashId,
                    new BigDecimal("0.01"));

            long gainId = treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-FX-GAIN", "QA237-FX-GAIN-KEY", usdBankId, eurBankId,
                    new BigDecimal("10.00"), new BigDecimal("9.00"),
                    new BigDecimal("9.00"), new BigDecimal("9.01"), POSTING_DATE);
            assertEquals(gainId, treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-FX-GAIN", "QA237-FX-GAIN-KEY", usdBankId, eurBankId,
                    new BigDecimal("10.00"), new BigDecimal("9.00"),
                    new BigDecimal("9.00"), new BigDecimal("9.01"), POSTING_DATE));
            assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-FX-GAIN", "QA237-FX-GAIN-KEY", usdBankId, eurBankId,
                    new BigDecimal("10.00"), new BigDecimal("9.00"),
                    new BigDecimal("9.02"), new BigDecimal("9.01"), POSTING_DATE));
            BankTransfer gain = treasury.transfer(ADMIN, ownerEntityId, gainId);
            assertEquals(new BigDecimal("-0.01"), gain.fxDifference());
            JournalEntry gainJournal = assertFxJournal(accounting, gain, fxCashId, fxRevenueId,
                    new BigDecimal("0.01"));
            assertEquals(new BigDecimal("-91.00"),
                    treasury.bankAccount(ADMIN, ownerEntityId, eurBankId).bookBalance());
            assertEquals(new BigDecimal("100.00"),
                    treasury.bankAccount(ADMIN, ownerEntityId, usdBankId).bookBalance());
            assertEquals(2, treasury.fxDifferenceTransfers(ADMIN, ownerEntityId).size());

            long closeBlockerId = accounting.createDraft(ADMIN, ownerEntityId,
                    "QA237-CLOSE-BLOCKER", "MANUAL", "QA237-CLOSE-BLOCKER-SOURCE", POSTING_DATE,
                    "Draft blocks close", balancedLines(reversalCashId, reversalRevenueId,
                            new BigDecimal("1.00"), "Draft blocker"));
            List<PeriodClose> closesBeforeRejectedAttempt = accounting.periodCloses(ADMIN, ownerEntityId);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.closePeriod(ADMIN, ownerEntityId, ownerPeriodId, "Draft still open"));
            assertEquals(closesBeforeRejectedAttempt, accounting.periodCloses(ADMIN, ownerEntityId));
            assertEquals(JournalStatus.DRAFT,
                    accounting.journal(ADMIN, ownerEntityId, closeBlockerId).status());
            accounting.cancelDraft(ADMIN, ownerEntityId, closeBlockerId, "Cancel close blocker");

            long originalId = accounting.postBalanced(ADMIN, ownerEntityId,
                    "QA237-ORIGINAL", "MANUAL", "QA237-ORIGINAL-SOURCE", POSTING_DATE,
                    "Original immutable posting", balancedLines(reversalCashId, reversalRevenueId,
                            new BigDecimal("25.00"), "Original posting"));
            JournalEntry originalBeforeClose = accounting.journal(ADMIN, ownerEntityId, originalId);
            assertEquals(JournalStatus.POSTED, originalBeforeClose.status());
            PeriodClose closedPeriod = accounting.closePeriod(ADMIN, ownerEntityId,
                    ownerPeriodId, "QA period checklist passed");
            assertTrue(closedPeriod.closed());
            assertEquals("QA period checklist passed", accounting.closePeriod(ADMIN, ownerEntityId,
                    ownerPeriodId, "Ignored repeat reason").reason());
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.reopenPeriod(ADMIN, ownerEntityId, nextPeriodId, "Not closed"));
            assertThrows(SecurityException.class,
                    () -> accounting.closePeriod(VIEWER, ownerEntityId, ownerPeriodId, "Unauthorized close"));

            int journalCountAfterClose = journalCount(accounting, ownerEntityId);
            assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, ownerEntityId,
                    "QA237-LATE-POST", "MANUAL", "QA237-LATE-POST-SOURCE", POSTING_DATE.plusDays(1),
                    "Late closed-period journal", balancedLines(reversalCashId, reversalRevenueId,
                            new BigDecimal("1.00"), "Late posting")));
            assertEquals(journalCountAfterClose, journalCount(accounting, ownerEntityId));
            assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN, ownerEntityId,
                    originalId, "QA237-REVERSAL", POSTING_DATE.plusDays(1), "Closed-period correction"));
            assertThrows(SecurityException.class, () -> accounting.reverseJournal(VIEWER, ownerEntityId,
                    originalId, "QA237-DENIED-REVERSAL", OPEN_PERIOD_DATE, "Unauthorized reversal"));
            assertEquals(originalBeforeClose, accounting.journal(ADMIN, ownerEntityId, originalId));
            assertEquals(journalCountAfterClose, journalCount(accounting, ownerEntityId));

            BigDecimal eurBeforeRollback = treasury.bankAccount(ADMIN, ownerEntityId, eurBankId).bookBalance();
            BigDecimal usdBeforeRollback = treasury.bankAccount(ADMIN, ownerEntityId, usdBankId).bookBalance();
            int transferCountBeforeRollback = treasury.fxDifferenceTransfers(ADMIN, ownerEntityId).size();
            int journalCountBeforeRollback = journalCount(accounting, ownerEntityId);
            assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-CLOSED-RETRY", "QA237-CLOSED-RETRY-KEY", eurBankId, usdBankId,
                    new BigDecimal("5.00"), new BigDecimal("5.50"),
                    new BigDecimal("5.01"), new BigDecimal("5.00"), POSTING_DATE));
            assertEquals(eurBeforeRollback,
                    treasury.bankAccount(ADMIN, ownerEntityId, eurBankId).bookBalance());
            assertEquals(usdBeforeRollback,
                    treasury.bankAccount(ADMIN, ownerEntityId, usdBankId).bookBalance());
            assertEquals(transferCountBeforeRollback,
                    treasury.fxDifferenceTransfers(ADMIN, ownerEntityId).size());
            assertEquals(journalCountBeforeRollback, journalCount(accounting, ownerEntityId));
            assertTrue(accounting.searchJournals(ADMIN, ownerEntityId, "QA237-CLOSED-RETRY",
                    null, 0, 10).entries().isEmpty());

            long recoveryTransferId = treasury.createTransfer(ADMIN, ownerEntityId,
                    "QA237-CLOSED-RETRY", "QA237-CLOSED-RETRY-KEY", eurBankId, usdBankId,
                    new BigDecimal("5.00"), new BigDecimal("5.50"),
                    new BigDecimal("5.01"), new BigDecimal("5.00"), OPEN_PERIOD_DATE);
            BankTransfer recoveryTransfer = treasury.transfer(ADMIN, ownerEntityId, recoveryTransferId);
            JournalEntry recoveryJournal = assertFxJournal(accounting, recoveryTransfer, fxExpenseId, fxCashId,
                    new BigDecimal("0.01"));
            assertEquals(new BigDecimal("-96.00"),
                    treasury.bankAccount(ADMIN, ownerEntityId, eurBankId).bookBalance());
            assertEquals(new BigDecimal("105.50"),
                    treasury.bankAccount(ADMIN, ownerEntityId, usdBankId).bookBalance());

            long reversalId = accounting.reverseJournal(ADMIN, ownerEntityId, originalId,
                    "QA237-REVERSAL", OPEN_PERIOD_DATE, "Correction in open period");
            assertEquals(reversalId, accounting.reverseJournal(ADMIN, ownerEntityId, originalId,
                    "QA237-REVERSAL", OPEN_PERIOD_DATE, "Correction in open period"));
            assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN, ownerEntityId,
                    originalId, "QA237-REVERSAL", OPEN_PERIOD_DATE, "Changed reversal reason"));
            JournalEntry reversedOriginal = accounting.journal(ADMIN, ownerEntityId, originalId);
            JournalEntry reversal = accounting.journal(ADMIN, ownerEntityId, reversalId);
            assertEquals(JournalStatus.REVERSED, reversedOriginal.status());
            assertEquals(originalBeforeClose.lines(), reversedOriginal.lines());
            assertEquals(reversalId, reversedOriginal.reversedById());
            assertEquals(originalId, reversal.reversalOfId());
            assertEquals(new BigDecimal("25.00"), reversal.lines().getFirst().credit());
            assertEquals(new BigDecimal("25.00"), reversal.lines().getLast().debit());
            TrialBalanceRow reversalCash = accounting.trialBalance(ADMIN, ownerEntityId,
                            OPEN_PERIOD_DATE).stream()
                    .filter(row -> row.accountId() == reversalCashId).findFirst().orElseThrow();
            assertEquals(ZERO, reversalCash.debitBalance());
            assertEquals(ZERO, reversalCash.creditBalance());

            scenario = new Scenario(ownerEntityId, subsidiaryEntityId, ownerPeriodId,
                    eurBankId, usdBankId, loss, gain, recoveryTransfer, lossJournal, gainJournal,
                    recoveryJournal, worksheetId, worksheet, originalId, reversedOriginal,
                    reversal, closedPeriod, reversalCashId);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            AccountingService accounting = context.getBean(AccountingService.class);
            TreasuryService treasury = context.getBean(TreasuryService.class);

            assertEquals(scenario.loss(), treasury.transfer(ADMIN, scenario.ownerEntityId(), scenario.loss().id()));
            assertEquals(scenario.gain(), treasury.transfer(ADMIN, scenario.ownerEntityId(), scenario.gain().id()));
            assertEquals(scenario.recoveryTransfer(), treasury.transfer(ADMIN,
                    scenario.ownerEntityId(), scenario.recoveryTransfer().id()));
            assertEquals(scenario.lossJournal(), accounting.journal(ADMIN, scenario.ownerEntityId(),
                    scenario.lossJournal().id()));
            assertEquals(scenario.gainJournal(), accounting.journal(ADMIN, scenario.ownerEntityId(),
                    scenario.gainJournal().id()));
            assertEquals(scenario.recoveryJournal(), accounting.journal(ADMIN, scenario.ownerEntityId(),
                    scenario.recoveryJournal().id()));

            BigDecimal eurBalanceBeforeReplay = treasury.bankAccount(ADMIN, scenario.ownerEntityId(),
                    scenario.eurBankId()).bookBalance();
            BigDecimal usdBalanceBeforeReplay = treasury.bankAccount(ADMIN, scenario.ownerEntityId(),
                    scenario.usdBankId()).bookBalance();
            assertEquals(scenario.loss().id(), treasury.createTransfer(ADMIN, scenario.ownerEntityId(),
                    scenario.loss().reference(), scenario.loss().sourceKey(), scenario.loss().fromBankAccountId(),
                    scenario.loss().toBankAccountId(), scenario.loss().fromAmount(), scenario.loss().toAmount(),
                    scenario.loss().functionalFrom(), scenario.loss().functionalTo(), scenario.loss().transferDate()));
            assertEquals(scenario.recoveryTransfer().id(), treasury.createTransfer(ADMIN,
                    scenario.ownerEntityId(), scenario.recoveryTransfer().reference(),
                    scenario.recoveryTransfer().sourceKey(), scenario.recoveryTransfer().fromBankAccountId(),
                    scenario.recoveryTransfer().toBankAccountId(), scenario.recoveryTransfer().fromAmount(),
                    scenario.recoveryTransfer().toAmount(), scenario.recoveryTransfer().functionalFrom(),
                    scenario.recoveryTransfer().functionalTo(), scenario.recoveryTransfer().transferDate()));
            assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN,
                    scenario.ownerEntityId(), scenario.loss().reference(), scenario.loss().sourceKey(),
                    scenario.loss().fromBankAccountId(), scenario.loss().toBankAccountId(),
                    scenario.loss().fromAmount(), scenario.loss().toAmount(), scenario.loss().functionalFrom(),
                    new BigDecimal("100.02"), scenario.loss().transferDate()));
            assertEquals(eurBalanceBeforeReplay, treasury.bankAccount(ADMIN, scenario.ownerEntityId(),
                    scenario.eurBankId()).bookBalance());
            assertEquals(usdBalanceBeforeReplay, treasury.bankAccount(ADMIN, scenario.ownerEntityId(),
                    scenario.usdBankId()).bookBalance());
            assertEquals(new BigDecimal("-96.00"), eurBalanceBeforeReplay);
            assertEquals(new BigDecimal("105.50"), usdBalanceBeforeReplay);
            assertEquals(3, treasury.fxDifferenceTransfers(ADMIN, scenario.ownerEntityId()).size());

            assertEquals(scenario.worksheet(), accounting.consolidationWorksheet(ADMIN,
                    scenario.ownerEntityId(), scenario.worksheetId()));
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.consolidationWorksheet(ADMIN, scenario.subsidiaryEntityId(),
                            scenario.worksheetId()));
            PeriodClose persistedClose = accounting.periodCloses(ADMIN, scenario.ownerEntityId()).stream()
                    .filter(period -> period.fiscalPeriodId() == scenario.ownerPeriodId())
                    .findFirst().orElseThrow();
            assertEquals(scenario.closedPeriod(), persistedClose);
            assertEquals(scenario.closedPeriod(), accounting.closePeriod(ADMIN, scenario.ownerEntityId(),
                    scenario.ownerPeriodId(), "Ignored post-restart reason"));
            assertEquals(scenario.reversedOriginal(), accounting.journal(ADMIN, scenario.ownerEntityId(),
                    scenario.originalId()));
            assertEquals(scenario.reversal(), accounting.journal(ADMIN, scenario.ownerEntityId(),
                    scenario.reversal().id()));
            assertEquals(scenario.reversal().id(), accounting.reverseJournal(ADMIN, scenario.ownerEntityId(),
                    scenario.originalId(), scenario.reversal().reference(), scenario.reversal().journalDate(),
                    "Correction in open period"));
            assertThrows(IllegalArgumentException.class, () -> accounting.reverseJournal(ADMIN,
                    scenario.ownerEntityId(), scenario.originalId(), scenario.reversal().reference(),
                    scenario.reversal().journalDate(), "Changed reversal reason"));
            TrialBalanceRow persistedReversalCash = accounting.trialBalance(ADMIN, scenario.ownerEntityId(),
                            OPEN_PERIOD_DATE).stream()
                    .filter(row -> row.accountId() == scenario.reversalCashId()).findFirst().orElseThrow();
            assertEquals(ZERO, persistedReversalCash.debitBalance());
            assertEquals(ZERO, persistedReversalCash.creditBalance());
        }
    }

    /** Creates a fiscal period and returns its entity-owned identifier. */
    private static long createPeriod(PlatformService platform, long entityId, String name,
                                     LocalDate startsOn, LocalDate endsOn) {
        platform.createFiscalPeriod(ADMIN, entityId, name, startsOn, endsOn);
        return platform.fiscalPeriods(ADMIN, entityId).stream()
                .filter(period -> period.name().equals(name)).findFirst().orElseThrow().id();
    }

    /** Finds a legal entity by its unique code. */
    private static long entityId(PlatformService platform, String code) {
        return platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(code)).findFirst().orElseThrow().id();
    }

    /** Builds a balanced pair of public journal-line requests. */
    private static List<JournalLineRequest> balancedLines(long debitAccountId, long creditAccountId,
                                                          BigDecimal amount, String memo) {
        return List.of(new JournalLineRequest(debitAccountId, amount, ZERO, null, memo),
                new JournalLineRequest(creditAccountId, ZERO, amount, null, memo));
    }

    /** Locates a source or elimination row by its entity-scoped account identity. */
    private static ConsolidationRow consolidationRow(ConsolidationWorksheet worksheet, long sourceEntityId,
                                                      String accountCode, boolean elimination) {
        return worksheet.rows().stream()
                .filter(row -> row.sourceEntityId() == sourceEntityId
                        && row.accountCode().equals(accountCode) && row.elimination() == elimination)
                .findFirst().orElseThrow();
    }

    /** Checks the exact FX journal side effects for a persisted transfer. */
    private static JournalEntry assertFxJournal(AccountingService accounting, BankTransfer transfer,
                                               long debitAccountId, long creditAccountId,
                                               BigDecimal amount) {
        assertNotNull(transfer.fxJournalId());
        JournalEntry journal = accounting.journal(ADMIN, transfer.entityId(), transfer.fxJournalId());
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals("FX-TRANSFER", journal.sourceType());
        assertEquals(transfer.sourceKey(), journal.sourceReference());
        assertEquals(transfer.transferDate(), journal.journalDate());
        assertEquals("EUR", journal.currency());
        assertEquals(2, journal.lines().size());
        JournalLine debit = journal.lines().stream()
                .filter(line -> line.accountId() == debitAccountId).findFirst().orElseThrow();
        JournalLine credit = journal.lines().stream()
                .filter(line -> line.accountId() == creditAccountId).findFirst().orElseThrow();
        assertEquals(amount, debit.debit());
        assertEquals(ZERO, debit.credit());
        assertEquals(ZERO, credit.debit());
        assertEquals(amount, credit.credit());
        return journal;
    }

    /** Counts journals through the public entity-scoped search API. */
    private static int journalCount(AccountingService accounting, long entityId) {
        return accounting.searchJournals(ADMIN, entityId, "", null, 0, 100).entries().size();
    }

    /** Starts the real application on an isolated file-backed H2 database. */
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

    private record Scenario(long ownerEntityId, long subsidiaryEntityId,
                            long ownerPeriodId,
                            long eurBankId, long usdBankId,
                            BankTransfer loss, BankTransfer gain, BankTransfer recoveryTransfer,
                            JournalEntry lossJournal, JournalEntry gainJournal, JournalEntry recoveryJournal,
                            long worksheetId, ConsolidationWorksheet worksheet,
                            long originalId, JournalEntry reversedOriginal, JournalEntry reversal,
                            PeriodClose closedPeriod, long reversalCashId) {}
}