// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceEmployee;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;

import static org.junit.jupiter.api.Assertions.*;

/** Public-owner assertions for the seeded Manufacturing payroll and workshop expense sources. */
final class ManufacturingSourceCostAssertions {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal STANDARD_TAX_RATE = new BigDecimal("0.20");

    private ManufacturingSourceCostAssertions() {}

    /** Verifies payroll, overhead, date, entity, ledger, and Workforce working-time evidence. */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
                                      AccountingService accounting, WorkforceService workforce,
                                      PayablesService payables) {
        LegalEntity manufacturing = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().equals("DEMO-MFG")).findFirst().orElseThrow();
        List<YearMonth> months = ManufacturingSourceCostPart.completeMonths(run.historyStartsOn(), run.endDate());
        List<ManufacturingSourceCostPart.MonthBudget> budgets = ManufacturingSourceCostPart.monthlyBudgets(
                run.profile(), months);
        List<WorkforceEmployee> employees = workforce.employees(actor, manufacturing.id()).stream()
                .filter(WorkforceEmployee::active).toList();
        Map<Long, WorkforceEmployee> employeesById = new HashMap<>();
        employees.forEach(employee -> employeesById.put(employee.id(), employee));
        List<WorkforceTimeEntry> allTimeEntries = workforce.timeEntries(actor, manufacturing.id());
        List<WorkforceTimeEntry> supplementalEntries = allTimeEntries.stream()
                .filter(entry -> entry.reference().startsWith(ManufacturingSourceCostPart.TIME_REFERENCE_PREFIX))
                .toList();
        assertFalse(supplementalEntries.isEmpty(), "Manufacturing source hours supplement approved project time");
        for (WorkforceTimeEntry entry : supplementalEntries) {
            assertEquals(WorkforceApprovalStatus.APPROVED, entry.status());
            assertNull(entry.projectReference(), "production source hours remain separate from project-cost snapshots");
            assertNull(entry.taskReference());
            assertFalse(entry.workDate().isBefore(run.historyStartsOn()));
            assertFalse(entry.workDate().isAfter(run.endDate()));
            assertTrue(entry.hours().compareTo(new BigDecimal("12.00")) <= 0);
            assertValidDailyAndWeeklyHours(entry, allTimeEntries);
            assertTrue(employeesById.containsKey(entry.employeeId()));
        }

        Map<YearMonth, WorkforcePayrollRun> runsByMonth = new HashMap<>();
        List<WorkforcePayrollRun> payrollRuns = workforce.payrollRuns(actor, manufacturing.id());
        assertEquals(months.size(), payrollRuns.size(), "one posted Workforce payroll source per complete month");
        for (WorkforcePayrollRun payrollRun : payrollRuns) {
            assertNull(runsByMonth.put(YearMonth.from(payrollRun.periodStartsOn()), payrollRun),
                    "one payroll run per Manufacturing month");
        }

        var payrollExpense = accounting.requireMappedAccount(actor, manufacturing.id(), AccountRole.PAYROLL_EXPENSE);
        var withholdingPayable = accounting.requireMappedAccount(actor, manufacturing.id(),
                AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE);
        var netPayrollPayable = accounting.requireMappedAccount(actor, manufacturing.id(), AccountRole.NET_PAYROLL_PAYABLE);
        var cash = accounting.requireMappedAccount(actor, manufacturing.id(), AccountRole.CASH);
        assertEquals(AccountType.EXPENSE, payrollExpense.type());
        assertEquals(AccountType.LIABILITY, withholdingPayable.type());
        assertEquals(AccountType.LIABILITY, netPayrollPayable.type());

        BigDecimal totalWithholding = ZERO;
        BigDecimal totalNet = ZERO;
        for (ManufacturingSourceCostPart.MonthBudget budget : budgets) {
            WorkforcePayrollRun payrollRun = runsByMonth.get(budget.month());
            assertNotNull(payrollRun, "payroll source for " + budget.month());
            assertEquals(WorkforcePayrollStatus.POSTED, payrollRun.status());
            assertEquals(budget.month().atDay(1), payrollRun.periodStartsOn());
            assertEquals(budget.month().atEndOfMonth(), payrollRun.periodEndsOn());
            assertEquals(budget.month().atEndOfMonth(), payrollRun.postedOn());
            assertNotNull(payrollRun.postedJournalId());
            assertFalse(payrollRun.postedOn().isBefore(run.historyStartsOn()));
            assertFalse(payrollRun.postedOn().isAfter(run.endDate()));
            assertTrue(payrollRun.grossAmount().compareTo(budget.minimumPayrollGross()) >= 0,
                    "monthly gross payroll funds the 25% labor budget for " + budget.month());
            assertTrue(payrollRun.grossAmount().signum() > 0);

            JournalEntry journal = accounting.journal(actor, manufacturing.id(), payrollRun.postedJournalId());
            assertEquals(JournalStatus.POSTED, journal.status());
            assertEquals(payrollRun.postedOn(), journal.journalDate());
            assertEquals(0, debits(journal.lines(), payrollExpense.id()).compareTo(payrollRun.grossAmount()));
            assertEquals(0, credits(journal.lines(), withholdingPayable.id())
                    .compareTo(payrollRun.illustrativeWithholding()));
            assertEquals(0, credits(journal.lines(), netPayrollPayable.id()).compareTo(payrollRun.netAmount()));
            assertFalse(journal.lines().stream().anyMatch(line -> line.accountId() == cash.id()),
                    "payroll posting does not settle employee cash");

            if (budget.minimumPayrollGross().signum() > 0) {
                TrialBalanceRow row = row(accounting, actor, manufacturing.id(), payrollExpense.id(),
                        budget.month().atEndOfMonth());
                assertTrue(row.debitBalance().compareTo(budget.minimumPayrollGross()) >= 0,
                        "as-of payroll expense balance funds the planned labor allocation");
            }
            totalWithholding = totalWithholding.add(payrollRun.illustrativeWithholding());
            totalNet = totalNet.add(payrollRun.netAmount());
        }
        TrialBalanceRow withholdingRow = row(accounting, actor, manufacturing.id(), withholdingPayable.id(), run.endDate());
        TrialBalanceRow netRow = row(accounting, actor, manufacturing.id(), netPayrollPayable.id(), run.endDate());
        assertEquals(0, withholdingRow.creditBalance().subtract(withholdingRow.debitBalance()).compareTo(totalWithholding),
                "unpaid illustrative withholding remains in its mapped liability");
        assertEquals(0, netRow.creditBalance().subtract(netRow.debitBalance()).compareTo(totalNet),
                "unpaid net payroll remains in its mapped liability");

        List<PayableInvoice> overheadInvoices = postedOverheadInvoices(actor, manufacturing, payables);
        List<ManufacturingSourceCostPart.MonthBudget> invoiceBudgets = budgets.stream()
                .filter(budget -> budget.orders() > 0).toList();
        assertEquals(invoiceBudgets.size(), overheadInvoices.size(), "one non-PO overhead invoice per production month");
        var expenseAccount = accounting.requireMappedAccount(actor, manufacturing.id(), AccountRole.EXPENSE);
        BigDecimal openOverhead = ZERO;
        for (int index = 0; index < invoiceBudgets.size(); index++) {
            ManufacturingSourceCostPart.MonthBudget budget = invoiceBudgets.get(index);
            PayableInvoice invoice = overheadInvoices.get(index);
            String expectedReference = ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX + monthCode(budget.month());
            assertEquals(expectedReference, invoice.reference());
            assertEquals(PayableInvoiceKind.EXPENSE, invoice.invoiceKind());
            assertNull(invoice.purchaseOrderId());
            assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
            assertEquals("DEMO-SUP-1", invoice.supplierReference());
            assertEquals(manufacturing.currency(), invoice.currency());
            assertEquals(budget.month().atEndOfMonth(), invoice.invoiceDate());
            assertFalse(invoice.invoiceDate().isBefore(run.historyStartsOn()));
            assertFalse(invoice.invoiceDate().isAfter(run.endDate()));
            assertNotNull(invoice.journalId());
            assertEquals(1, invoice.lines().size());
            assertTrue(invoice.netAmount().compareTo(budget.minimumOverheadNet()) >= 0,
                    "overhead net amount funds the 25% allocation budget");
            BigDecimal expectedTax = invoice.netAmount().multiply(STANDARD_TAX_RATE).setScale(2, RoundingMode.HALF_UP);
            assertEquals(0, invoice.taxAmount().compareTo(expectedTax));
            assertEquals(0, invoice.grossAmount().compareTo(invoice.netAmount().add(invoice.taxAmount())));
            assertEquals(0, invoice.openBalance().compareTo(invoice.grossAmount()),
                    "production overhead remains unpaid and distinct from receipt-payment proposals");
            TrialBalanceRow row = row(accounting, actor, manufacturing.id(), expenseAccount.id(),
                    budget.month().atEndOfMonth());
            assertTrue(row.debitBalance().compareTo(budget.minimumOverheadNet()) >= 0,
                    "as-of Expense balance funds the planned overhead allocation");
            openOverhead = openOverhead.add(invoice.openBalance());
        }

        for (LegalEntity other : platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().startsWith("DEMO-") && entity.id() != manufacturing.id()).toList()) {
            assertTrue(workforce.payrollRuns(actor, other.id()).isEmpty(), other.code() + " has no MFG payroll source");
            assertTrue(postedOverheadInvoices(actor, other, payables).isEmpty(),
                    other.code() + " has no MFG overhead invoice");
        }
        return List.of("DEMO-MFG: " + payrollRuns.size() + " dated payroll runs, " + supplementalEntries.size()
                + " approved supplemental time entries, " + overheadInvoices.size() + " unpaid overhead invoices; open "
                + openOverhead + " EUR.");
    }

    private static List<PayableInvoice> postedOverheadInvoices(Actor actor, LegalEntity entity,
                                                                PayablesService payables) {
        List<PayableInvoice> invoices = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entity.id(),
                    ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX, PayableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream()
                    .filter(invoice -> invoice.reference().startsWith(
                            ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX))
                    .sorted(java.util.Comparator.comparing(PayableInvoice::invoiceDate)
                            .thenComparing(PayableInvoice::reference)).toList());
            if (!result.hasNext()) {
                return List.copyOf(invoices);
            }
        }
    }

    private static void assertValidDailyAndWeeklyHours(WorkforceTimeEntry checked,
                                                       List<WorkforceTimeEntry> entries) {
        LocalDate workDate = checked.workDate();
        LocalDate monday = workDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        BigDecimal daily = hoursFor(checked.employeeId(), workDate, workDate, entries);
        BigDecimal weekly = hoursFor(checked.employeeId(), monday, sunday, entries);
        assertTrue(daily.compareTo(new BigDecimal("12.00")) <= 0, "approved daily hours remain within Workforce limit");
        assertTrue(weekly.compareTo(new BigDecimal("48.00")) <= 0, "approved weekly hours remain within Workforce limit");
    }

    private static BigDecimal hoursFor(long employeeId, LocalDate startsOn, LocalDate endsOn,
                                       List<WorkforceTimeEntry> entries) {
        return entries.stream().filter(entry -> entry.employeeId() == employeeId
                        && !entry.workDate().isBefore(startsOn) && !entry.workDate().isAfter(endsOn)
                        && (entry.status() == WorkforceApprovalStatus.SUBMITTED
                        || entry.status() == WorkforceApprovalStatus.APPROVED))
                .map(WorkforceTimeEntry::hours).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal debits(List<JournalLine> lines, long accountId) {
        return lines.stream().filter(line -> line.accountId() == accountId)
                .map(JournalLine::debit).reduce(ZERO, BigDecimal::add);
    }

    private static BigDecimal credits(List<JournalLine> lines, long accountId) {
        return lines.stream().filter(line -> line.accountId() == accountId)
                .map(JournalLine::credit).reduce(ZERO, BigDecimal::add);
    }

    private static TrialBalanceRow row(AccountingService accounting, Actor actor, long entityId,
                                       long accountId, LocalDate asOf) {
        return accounting.trialBalance(actor, entityId, asOf).stream()
                .filter(candidate -> candidate.accountId() == accountId).findFirst().orElseThrow();
    }

    private static String monthCode(YearMonth month) {
        return String.format(java.util.Locale.ROOT, "%04d%02d", month.getYear(), month.getMonthValue());
    }
}