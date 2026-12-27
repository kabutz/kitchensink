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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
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
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;

/** Adds DEMO-MFG payroll and workshop expense sources through their owning public APIs. */
public final class ManufacturingSourceCostPart implements DemoPart {
    static final String PART_KEY = "MANUFACTURING-SOURCE-COST";
    static final String OVERHEAD_REFERENCE_PREFIX = "DEMO-MFG-PROD-OH-";
    static final String TIME_REFERENCE_PREFIX = "MFG-SC-TIME-";
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String SUPPLIER_REFERENCE = "DEMO-SUP-1";
    private static final String TAX_CATEGORY = "DEMO-STANDARD";
    private static final BigDecimal LABOR_PER_ORDER = new BigDecimal("78.00");
    private static final BigDecimal OVERHEAD_PER_ORDER = new BigDecimal("17.70");
    private static final BigDecimal SOURCE_MARGIN = new BigDecimal("1.25");
    private static final BigDecimal MINIMUM_HOURLY_RATE = new BigDecimal("18.00");
    private static final BigDecimal DAILY_LIMIT = new BigDecimal("12.00");
    private static final BigDecimal WEEKLY_LIMIT = new BigDecimal("48.00");
    private static final int COVERED_MONTHS = 24;

    private record AccountSpec(AccountRole role, String code, String name, AccountType type) {}

    record MonthBudget(YearMonth month, int orders, BigDecimal minimumPayrollGross,
                       BigDecimal minimumOverheadNet) {}

    private static final List<AccountSpec> ACCOUNT_SPECS = List.of(
            new AccountSpec(AccountRole.PAYROLL_EXPENSE, "5100", "Gross payroll expense", AccountType.EXPENSE),
            new AccountSpec(AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, "2110",
                    "Illustrative payroll withholding payable", AccountType.LIABILITY),
            new AccountSpec(AccountRole.NET_PAYROLL_PAYABLE, "2120", "Net payroll payable", AccountType.LIABILITY),
            new AccountSpec(AccountRole.WORK_IN_PROGRESS, "1210", "Manufacturing work in progress", AccountType.ASSET),
            new AccountSpec(AccountRole.PRODUCTION_SCRAP_EXPENSE, "5800", "Production scrap expense",
                    AccountType.EXPENSE),
            new AccountSpec(AccountRole.EXPENSE, "5900", "Purchase price variance expense", AccountType.EXPENSE),
            new AccountSpec(AccountRole.INPUT_VAT, "1400", "Recoverable input VAT", AccountType.ASSET),
            new AccountSpec(AccountRole.ACCOUNTS_PAYABLE, "2100", "Trade payables", AccountType.LIABILITY));

    private final PlatformService platform;
    private final AccountingService accounting;
    private final CrmService crm;
    private final WorkforceService workforce;
    private final WorkforcePostingWorkflowService payrollPosting;
    private final PayablesService payables;

    /** Creates the source-cost part with public owner APIs.
     * @param platform legal-entity directory
     * @param accounting account mappings and as-of ledger reads
     * @param crm existing DEMO-MFG supplier lookup
     * @param workforce employee and payroll snapshot owner
     * @param payrollPosting Workflow payroll posting owner
     * @param payables non-PO overhead invoice owner
     */
    public ManufacturingSourceCostPart(PlatformService platform, AccountingService accounting, CrmService crm,
                                       WorkforceService workforce, WorkforcePostingWorkflowService payrollPosting,
                                       PayablesService payables) {
        this.platform = platform;
        this.accounting = accounting;
        this.crm = crm;
        this.workforce = workforce;
        this.payrollPosting = payrollPosting;
        this.payables = payables;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return PART_KEY;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Manufacturing payroll and overhead source costs";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(row -> row.code().equals(ENTITY_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + ENTITY_CODE));
        List<WorkforceEmployee> employees = workforce.employees(actor, entity.id()).stream()
                .filter(WorkforceEmployee::active).sorted(Comparator.comparing(WorkforceEmployee::reference)).toList();
        if (employees.isEmpty()) {
            throw new IllegalStateException("Demo Manufacturing employees are missing.");
        }

        int records = ensureAccounts(actor, entity.id());
        long supplierId = demoSupplierId(actor, entity.id());
        List<MonthBudget> budgets = monthlyBudgets(context.profile(),
                completeMonths(context.historyStartsOn(), context.endDate()));
        List<WorkforceTimeEntry> timeEntries = new ArrayList<>(workforce.timeEntries(actor, entity.id()));
        int payrollRuns = 0;
        for (MonthBudget budget : budgets) {
            records += addPayrollHours(actor, context, entity, employees, budget, timeEntries);
            WorkforcePayrollRun run = postPayroll(actor, entity.id(), budget.month());
            if (run.grossAmount().compareTo(budget.minimumPayrollGross()) < 0 || run.grossAmount().signum() <= 0) {
                throw new IllegalStateException("Posted demo payroll does not fund its Manufacturing period: "
                        + budget.month());
            }
            if (budget.minimumPayrollGross().signum() > 0) {
                verifyDebitBalance(actor, entity.id(), AccountRole.PAYROLL_EXPENSE,
                        budget.minimumPayrollGross(), budget.month().atEndOfMonth());
            }
            records++;
            payrollRuns++;

            if (budget.orders() > 0) {
                PayableInvoice invoice = postOverheadInvoice(actor, entity, supplierId, budget);
                if (invoice.netAmount().compareTo(budget.minimumOverheadNet()) < 0) {
                    throw new IllegalStateException("Posted demo workshop overhead does not fund its Manufacturing period: "
                            + budget.month());
                }
                verifyDebitBalance(actor, entity.id(), AccountRole.EXPENSE,
                        budget.minimumOverheadNet(), budget.month().atEndOfMonth());
                records++;
            }
        }
        if (payrollRuns != budgets.size()) {
            throw new IllegalStateException("Demo Manufacturing payroll history is incomplete.");
        }
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, records);
    }

    static List<YearMonth> completeMonths(LocalDate startsOn, LocalDate endsOn) {
        List<YearMonth> months = new ArrayList<>();
        for (YearMonth month = YearMonth.from(startsOn); !month.atDay(1).isAfter(endsOn); month = month.plusMonths(1)) {
            LocalDate monthEnd = month.atEndOfMonth();
            if (!monthEnd.isBefore(startsOn) && !monthEnd.isAfter(endsOn)) {
                months.add(month);
            }
        }
        if (months.size() != COVERED_MONTHS) {
            throw new IllegalStateException("The Manufacturing source-cost window must contain 24 complete payroll months.");
        }
        return List.copyOf(months);
    }

    static List<MonthBudget> monthlyBudgets(DemoProfile profile, List<YearMonth> months) {
        if (profile == null || months == null || months.size() != COVERED_MONTHS) {
            throw new IllegalArgumentException("Manufacturing source-cost budgets require 24 payroll months.");
        }
        int orders = profile.targets().productionOrders();
        int evenShare = orders / months.size();
        int remainder = orders % months.size();
        List<MonthBudget> budgets = new ArrayList<>(months.size());
        for (int index = 0; index < months.size(); index++) {
            int monthOrders = evenShare + (index < remainder ? 1 : 0);
            BigDecimal labor = LABOR_PER_ORDER.multiply(BigDecimal.valueOf(monthOrders)).multiply(SOURCE_MARGIN)
                    .setScale(2, RoundingMode.UNNECESSARY);
            BigDecimal overhead = OVERHEAD_PER_ORDER.multiply(BigDecimal.valueOf(monthOrders)).multiply(SOURCE_MARGIN)
                    .setScale(2, RoundingMode.CEILING);
            budgets.add(new MonthBudget(months.get(index), monthOrders, labor, overhead));
        }
        return List.copyOf(budgets);
    }

    static int minimumSupplementalHours(int orders) {
        BigDecimal gap = minimumPayrollGross(orders).subtract(new BigDecimal("72.00"));
        if (gap.signum() <= 0) {
            return 0;
        }
        return gap.divide(MINIMUM_HOURLY_RATE, 0, RoundingMode.CEILING).intValueExact();
    }

    private static BigDecimal minimumPayrollGross(int orders) {
        return LABOR_PER_ORDER.multiply(BigDecimal.valueOf(orders)).multiply(SOURCE_MARGIN)
                .setScale(2, RoundingMode.UNNECESSARY);
    }

    private int ensureAccounts(Actor actor, long entityId) {
        List<AccountingAccount> accounts = accounting.accounts(actor, entityId, false);
        List<AccountMapping> mappings = accounting.accountMappings(actor, entityId);
        Set<AccountRole> mappedRoles = new HashSet<>();
        mappings.forEach(mapping -> mappedRoles.add(mapping.role()));
        int records = 0;
        for (AccountSpec spec : ACCOUNT_SPECS) {
            AccountMapping mapping = mappings.stream().filter(row -> row.role() == spec.role()).findFirst().orElse(null);
            if (mapping != null) {
                AccountingAccount account = accounts.stream().filter(row -> row.id() == mapping.accountId())
                        .findFirst().orElse(null);
                requireActiveAccount(mapping, account, spec);
                continue;
            }
            AccountingAccount account = accounts.stream().filter(row -> row.code().equals(spec.code()))
                    .findFirst().orElse(null);
            long accountId;
            if (account == null) {
                accountId = accounting.createAccount(actor, entityId, spec.code(), spec.name(), spec.type(), null);
                records++;
            } else {
                if (!account.active() || account.type() != spec.type()) {
                    throw new IllegalStateException("Demo source-cost account is inactive or has the wrong type: "
                            + spec.code());
                }
                accountId = account.id();
            }
            accounting.mapAccount(actor, entityId, spec.role(), accountId);
            mappedRoles.add(spec.role());
            records++;
        }
        if (!mappedRoles.containsAll(ACCOUNT_SPECS.stream().map(AccountSpec::role).toList())) {
            throw new IllegalStateException("Demo source-cost account roles are incomplete.");
        }
        return records;
    }

    private static void requireActiveAccount(AccountMapping mapping, AccountingAccount account, AccountSpec spec) {
        if (mapping.accountType() != spec.type() || account == null || !account.active() || account.type() != spec.type()) {
            throw new IllegalStateException("Demo source-cost account mapping is inactive or has the wrong type: "
                    + spec.role());
        }
    }

    private int addPayrollHours(Actor actor, DemoLoadContext context, LegalEntity entity,
                                List<WorkforceEmployee> employees, MonthBudget budget,
                                List<WorkforceTimeEntry> timeEntries) {
        YearMonth month = budget.month();
        BigDecimal requiredGross = budget.minimumPayrollGross();
        BigDecimal currentGross = payrollGross(timeEntries, employees, month);
        if (requiredGross.signum() == 0 && currentGross.signum() == 0) {
            requiredGross = employees.stream().map(WorkforceEmployee::hourlyRate).min(BigDecimal::compareTo)
                    .orElseThrow().setScale(2, RoundingMode.HALF_UP);
        }
        if (currentGross.compareTo(requiredGross) >= 0) {
            return 0;
        }

        BigDecimal minimumRate = employees.stream().map(WorkforceEmployee::hourlyRate)
                .min(BigDecimal::compareTo).orElseThrow();
        if (minimumRate.signum() <= 0) {
            throw new IllegalStateException("Demo Manufacturing employees must have positive hourly rates.");
        }
        int maximumHours = requiredGross.subtract(currentGross).divide(minimumRate, 0, RoundingMode.CEILING)
                .intValueExact();
        int[] assignedHours = new int[employees.size()];
        BigDecimal projectedGross = currentGross;
        int hoursAssigned = 0;
        while (projectedGross.compareTo(requiredGross) < 0) {
            if (hoursAssigned >= maximumHours) {
                throw new IllegalStateException("Selected employee rates cannot meet the planned payroll source budget.");
            }
            int employeeIndex = hoursAssigned % employees.size();
            WorkforceEmployee employee = employees.get(employeeIndex);
            assignedHours[employeeIndex]++;
            projectedGross = projectedGross.add(employee.hourlyRate().setScale(2, RoundingMode.HALF_UP));
            hoursAssigned++;
        }

        List<LocalDate> workdays = workingDays(month, context.historyStartsOn(), context.endDate());
        if (workdays.isEmpty()) {
            throw new IllegalStateException("No in-window workday is available for demo Manufacturing payroll: " + month);
        }
        int entriesAdded = 0;
        for (int employeeIndex = 0; employeeIndex < assignedHours.length; employeeIndex++) {
            int hours = assignedHours[employeeIndex];
            if (hours == 0) {
                continue;
            }
            WorkforceEmployee employee = employees.get(employeeIndex);
            BigDecimal amount = BigDecimal.valueOf(hours).setScale(2);
            LocalDate workDate = availableWorkday(employee, employeeIndex, month, workdays, amount, timeEntries);
            String reference = TIME_REFERENCE_PREFIX + monthCode(month) + "-" + employee.reference();
            WorkforceTimeEntry entry = workforce.recordTimeEntry(actor, entity.id(), employee.id(), reference,
                    workDate, amount, null, null, reference + "-KEY");
            if (entry.status() == WorkforceApprovalStatus.SUBMITTED) {
                entry = workforce.decideTimeEntry(actor, entity.id(), entry.id(), WorkforceApprovalStatus.APPROVED,
                        "Approved deterministic Manufacturing source-cost hours.");
            }
            if (entry.status() != WorkforceApprovalStatus.APPROVED) {
                throw new IllegalStateException("Manufacturing source-cost hours were not approved: " + reference);
            }
            WorkforceTimeEntry approvedEntry = entry;
            if (timeEntries.stream().noneMatch(existing -> existing.id() == approvedEntry.id())) {
                timeEntries.add(approvedEntry);
                entriesAdded++;
            }
        }
        if (payrollGross(timeEntries, employees, month).compareTo(requiredGross) < 0) {
            throw new IllegalStateException("Approved Manufacturing time does not meet the planned payroll source budget: "
                    + month);
        }
        return entriesAdded;
    }

    private WorkforcePayrollRun postPayroll(Actor actor, long entityId, YearMonth month) {
        LocalDate startsOn = month.atDay(1);
        LocalDate endsOn = month.atEndOfMonth();
        String key = "DEMO-MFG-PROD-PAYROLL-" + monthCode(month);
        WorkforcePayrollRun run = workforce.generatePayrollPreview(actor, entityId, startsOn, endsOn, key);
        if (run.status() == WorkforcePayrollStatus.DRAFT) {
            run = workforce.approvePayrollPreview(actor, entityId, run.id());
        }
        if (run.status() == WorkforcePayrollStatus.APPROVED) {
            payrollPosting.postPayrollRun(actor, entityId, run.id());
            run = workforce.payrollRun(actor, entityId, run.id());
        }
        if (run.status() != WorkforcePayrollStatus.POSTED || run.postedJournalId() == null
                || !endsOn.equals(run.postedOn())) {
            throw new IllegalStateException("Demo Manufacturing payroll did not post on its month end: " + month);
        }
        return run;
    }

    private PayableInvoice postOverheadInvoice(Actor actor, LegalEntity entity, long supplierId, MonthBudget budget) {
        LocalDate invoiceDate = budget.month().atEndOfMonth();
        String reference = OVERHEAD_REFERENCE_PREFIX + monthCode(budget.month());
        long invoiceId = payables.createExpenseInvoice(actor, entity.id(), reference, reference + "-KEY", supplierId,
                invoiceDate, reference + "-SUPPLIER", entity.currency(), "Fictional workshop overhead",
                List.of(new ExpenseLineRequest("Fictional Manufacturing workshop overhead",
                        budget.minimumOverheadNet(), TAX_CATEGORY)));
        PayableInvoice invoice = payables.invoice(actor, entity.id(), invoiceId);
        if (invoice.status() == PayableInvoiceStatus.DRAFT || invoice.status() == PayableInvoiceStatus.MATCHED) {
            payables.submitForApproval(actor, entity.id(), invoiceId, null);
            invoice = payables.invoice(actor, entity.id(), invoiceId);
        }
        if (invoice.status() == PayableInvoiceStatus.PENDING_APPROVAL) {
            payables.approve(actor, entity.id(), invoiceId, "Approve deterministic demo Manufacturing overhead.");
            invoice = payables.invoice(actor, entity.id(), invoiceId);
        }
        if (invoice.status() == PayableInvoiceStatus.APPROVED) {
            payables.postInvoice(actor, entity.id(), invoiceId);
            invoice = payables.invoice(actor, entity.id(), invoiceId);
        }
        if (invoice.status() != PayableInvoiceStatus.POSTED || invoice.purchaseOrderId() != null
                || invoice.journalId() == null || !invoiceDate.equals(invoice.invoiceDate())
                || !entity.currency().equals(invoice.currency())
                || invoice.netAmount().compareTo(budget.minimumOverheadNet()) < 0) {
            throw new IllegalStateException("Demo Manufacturing overhead invoice did not post as a date-bounded expense: "
                    + reference);
        }
        return invoice;
    }

    private void verifyDebitBalance(Actor actor, long entityId, AccountRole role, BigDecimal minimum, LocalDate asOf) {
        AccountingAccount account = accounting.requireMappedAccount(actor, entityId, role);
        TrialBalanceRow row = accounting.trialBalance(actor, entityId, asOf).stream()
                .filter(candidate -> candidate.accountId() == account.id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo source-cost account is missing from the trial balance: "
                        + role));
        if (row.debitBalance().compareTo(minimum) < 0) {
            throw new IllegalStateException("Recognized demo source-cost debit balance is below its planned budget: "
                    + role + " on " + asOf);
        }
    }

    private long demoSupplierId(Actor actor, long entityId) {
        return crm.searchAccounts(actor, entityId, SUPPLIER_REFERENCE, 0, 100).entries().stream()
                .filter(account -> account.reference().equals(SUPPLIER_REFERENCE)
                        && account.supplierIdentifier() != null)
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo Manufacturing overhead supplier is missing."))
                .id();
    }

    private static BigDecimal payrollGross(List<WorkforceTimeEntry> entries, List<WorkforceEmployee> employees,
                                           YearMonth month) {
        Map<Long, WorkforceEmployee> employeesById = new HashMap<>();
        employees.forEach(employee -> employeesById.put(employee.id(), employee));
        Map<Long, BigDecimal> hoursByEmployee = new HashMap<>();
        for (WorkforceTimeEntry entry : entries) {
            if (entry.status() == WorkforceApprovalStatus.APPROVED && YearMonth.from(entry.workDate()).equals(month)) {
                hoursByEmployee.merge(entry.employeeId(), entry.hours(), BigDecimal::add);
            }
        }
        BigDecimal gross = BigDecimal.ZERO.setScale(2);
        for (Map.Entry<Long, BigDecimal> hours : hoursByEmployee.entrySet()) {
            WorkforceEmployee employee = employeesById.get(hours.getKey());
            if (employee == null) {
                throw new IllegalStateException("Approved Manufacturing time has no active employee rate.");
            }
            gross = gross.add(employee.hourlyRate().multiply(hours.getValue()).setScale(2, RoundingMode.HALF_UP));
        }
        return gross;
    }

    private static LocalDate availableWorkday(WorkforceEmployee employee, int employeeIndex, YearMonth month,
                                              List<LocalDate> workdays, BigDecimal hours,
                                              List<WorkforceTimeEntry> entries) {
        int first = Math.floorMod(month.getMonthValue() + employeeIndex, workdays.size());
        for (int offset = 0; offset < workdays.size(); offset++) {
            LocalDate candidate = workdays.get((first + offset) % workdays.size());
            LocalDate monday = candidate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate sunday = monday.plusDays(6);
            BigDecimal daily = hoursFor(employee.id(), candidate, candidate, entries);
            BigDecimal weekly = hoursFor(employee.id(), monday, sunday, entries);
            if (daily.add(hours).compareTo(DAILY_LIMIT) <= 0 && weekly.add(hours).compareTo(WEEKLY_LIMIT) <= 0) {
                return candidate;
            }
        }
        throw new IllegalStateException("No valid in-window workday can hold the demo Manufacturing hours for "
                + employee.reference() + " in " + month);
    }

    private static BigDecimal hoursFor(long employeeId, LocalDate startsOn, LocalDate endsOn,
                                       List<WorkforceTimeEntry> entries) {
        return entries.stream().filter(entry -> entry.employeeId() == employeeId
                        && !entry.workDate().isBefore(startsOn) && !entry.workDate().isAfter(endsOn)
                        && (entry.status() == WorkforceApprovalStatus.SUBMITTED
                        || entry.status() == WorkforceApprovalStatus.APPROVED))
                .map(WorkforceTimeEntry::hours).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<LocalDate> workingDays(YearMonth month, LocalDate startsOn, LocalDate endsOn) {
        LocalDate first = month.atDay(1).isBefore(startsOn) ? startsOn : month.atDay(1);
        LocalDate last = month.atEndOfMonth().isAfter(endsOn) ? endsOn : month.atEndOfMonth();
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY) {
                days.add(day);
            }
        }
        return List.copyOf(days);
    }

    private static String monthCode(YearMonth month) {
        return String.format(Locale.ROOT, "%04d%02d", month.getYear(), month.getMonthValue());
    }
}