// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialSourceDrilldown;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.PeriodClose;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.WorkflowPostingResult;
import org.kitchensink.erp.workflow.api.WorkflowPostingStatus;
import org.kitchensink.erp.workflow.api.WorkforcePostingSource;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementLine;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollLine;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Reconciles approved payroll and reimbursements across period close, file restart and later reversal. */
@SpringBootTest(classes = WorkforcePostingWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QaWorkforcePostingRecoveryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate PERIOD_START = LocalDate.of(2030, 6, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2030, 6, 30);
    private static final LocalDate REVERSAL_DATE = LocalDate.of(2031, 2, 15);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();
    private static final AtomicInteger REFERENCE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private AccountingService accounting;
    @Autowired private WorkforcePostingWorkflowService workflow;
    @Autowired private PlatformService platform;
    @Autowired private WorkforceService workforce;

    private final Map<AccountRole, Long> mappedAccounts = new EnumMap<>(AccountRole.class);
    private String suffix;
    private long entityId;

    /** Registers an isolated file-H2 database with the existing Workflow owner configuration. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", QaWorkforcePostingRecoveryTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
        registry.add("spring.thymeleaf.prefix", () -> "classpath:/META-INF/kitchensink/templates/");
    }

    /** Posts two approved sources, closes their period, and reconciles exact replay and later reversals. */
    @Test
    void reconcilesPayrollAndReimbursementAcrossCloseAndFileRestart() {
        Sources sources = prepareSources();
        assertApprovedSnapshots(workforce, sources);
        assertAccessBoundaries(sources);

        WorkflowPostingResult payrollPosted = workflow.postPayrollRun(ADMIN, entityId, sources.payroll().id());
        WorkflowPostingResult reimbursementPosted = workflow.postExpenseReimbursementRun(
                ADMIN, entityId, sources.reimbursement().id());
        assertPayrollJournal(accounting, sources, payrollPosted);
        assertReimbursementJournal(accounting, sources, reimbursementPosted);
        assertEquals(2, postedJournalCount(accounting, entityId));

        List<TrialBalanceRow> beforeClose = assertTrialBalance(accounting, entityId,
                sources.accounts(), PERIOD_END, false);
        PeriodClose close = accounting.closePeriod(ADMIN, entityId,
                sources.fiscalPeriod2030Id(), "Fictional Workforce month-end close");
        assertTrue(close.closed());
        assertEquals(sources.fiscalPeriod2030Id(), close.fiscalPeriodId());
        assertEquals(beforeClose, assertTrialBalance(accounting, entityId,
                sources.accounts(), PERIOD_END, false));
        assertEquals(close, closeFor(accounting, entityId, sources.fiscalPeriod2030Id()));

        assertEquals(payrollPosted, workflow.postPayrollRun(ADMIN, entityId, sources.payroll().id()));
        assertEquals(reimbursementPosted, workflow.postExpenseReimbursementRun(
                ADMIN, entityId, sources.reimbursement().id()));
        assertEquals(1, sourceJournalCount(accounting, entityId, "WORKFORCE-PAYROLL",
                "RUN:" + sources.payroll().id()));
        assertEquals(1, sourceJournalCount(accounting, entityId, "WF-REIMBURSEMENT",
                "RUN:" + sources.reimbursement().id()));
        List<TrialBalanceRow> closeBalance = accounting.trialBalance(ADMIN, entityId, PERIOD_END);
        assertEquals(beforeClose, closeBalance);

        verifyAfterRestart(new Scenario(sources, close, payrollPosted, reimbursementPosted, closeBalance));
    }

    /** Creates approved source snapshots, account mappings and both fiscal periods through public APIs. */
    private Sources prepareSources() {
        suffix = Integer.toString(RUN.incrementAndGet());
        mappedAccounts.clear();
        String entityCode = reference("WFREC");
        platform.createLegalEntity(ADMIN, entityCode, "Fictional Workforce reconciliation " + suffix, "EUR");
        entityId = platform.searchLegalEntities(ADMIN, entityCode, 0, 10).entries().getFirst().id();

        String period2030Name = reference("FY30");
        platform.createFiscalPeriod(ADMIN, entityId, period2030Name,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long period2030Id = platform.fiscalPeriods(ADMIN, entityId).stream()
                .filter(period -> period.name().equals(period2030Name)).findFirst().orElseThrow().id();
        String period2031Name = reference("FY31");
        platform.createFiscalPeriod(ADMIN, entityId, period2031Name,
                LocalDate.of(2031, 1, 1), LocalDate.of(2031, 12, 31));
        long period2031Id = platform.fiscalPeriods(ADMIN, entityId).stream()
                .filter(period -> period.name().equals(period2031Name)).findFirst().orElseThrow().id();

        mapAccount(AccountRole.PAYROLL_EXPENSE, AccountType.EXPENSE);
        mapAccount(AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, AccountType.LIABILITY);
        mapAccount(AccountRole.NET_PAYROLL_PAYABLE, AccountType.LIABILITY);
        mapAccount(AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE, AccountType.EXPENSE);
        mapAccount(AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE, AccountType.LIABILITY);

        long employeeId = createEmployee();
        WorkforcePayrollRun payroll = approvedPayroll(employeeId);
        long firstClaimId = approvedClaim(workforce, entityId, employeeId,
                LocalDate.of(2030, 6, 7), new BigDecimal("25.00"));
        long secondClaimId = approvedClaim(workforce, entityId, employeeId,
                LocalDate.of(2030, 6, 8), new BigDecimal("12.50"));
        WorkforceExpenseReimbursementRun reimbursement = workforce.approveExpenseReimbursementPreview(
                ADMIN, entityId, workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                        PERIOD_START, PERIOD_END, key("reimbursement")).id());

        String foreignCode = reference("WFFOREIGN");
        platform.createLegalEntity(ADMIN, foreignCode, "Fictional foreign test entity " + suffix, "EUR");
        long foreignEntityId = platform.searchLegalEntities(ADMIN, foreignCode, 0, 10).entries().getFirst().id();
        return new Sources(entityId, foreignEntityId, employeeId, period2030Id, period2031Id,
                payroll, reimbursement, List.of(firstClaimId, secondClaimId), Map.copyOf(mappedAccounts));
    }

    /** Generates and approves the exact simulated payroll source from one approved time entry. */
    private WorkforcePayrollRun approvedPayroll(long employeeId) {
        var timeEntry = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"),
                LocalDate.of(2030, 6, 17), new BigDecimal("8.00"), null, null, key("time"));
        workforce.decideTimeEntry(ADMIN, entityId, timeEntry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved for payroll reconciliation.");
        WorkforcePayrollRun draft = workforce.generatePayrollPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, key("payroll"));
        return workforce.approvePayrollPreview(ADMIN, entityId, draft.id());
    }

    /** Submits and approves one fictional employee expense claim. */
    private long approvedClaim(WorkforceService service, long sourceEntityId, long employeeId,
                               LocalDate incurredOn, BigDecimal amount) {
        var submitted = service.submitExpenseClaim(ADMIN, sourceEntityId, employeeId,
                reference("EXPENSE"), incurredOn,
                "TRAVEL", "Fictional Workforce travel expense", reference("RECEIPT"), amount, key("claim"));
        return service.decideExpenseClaim(ADMIN, sourceEntityId, submitted.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional claim approved for reimbursement reconciliation.").id();
    }

    /** Creates one employee whose approved hours and claims feed the separate source snapshots. */
    private long createEmployee() {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional Workforce team " + suffix);
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMPLOYEE"),
                "Fictional Workforce employee " + suffix, new BigDecimal("20.0000"), 20);
    }

    /** Maps each posting role to a distinct same-entity ledger account. */
    private void mapAccount(AccountRole role, AccountType type) {
        long accountId = accounting.createAccount(ADMIN, entityId, reference("ACCOUNT"),
                "Fictional " + role + " account " + suffix, type, null);
        accounting.mapAccount(ADMIN, entityId, role, accountId);
        mappedAccounts.put(role, accountId);
    }

    /** Verifies snapshots are approved and their immutable source lines sum to their exact totals. */
    private static void assertApprovedSnapshots(WorkforceService service, Sources sources) {
        WorkforcePayrollRun payroll = service.payrollRun(ADMIN, sources.entityId(), sources.payroll().id());
        assertEquals(WorkforcePayrollStatus.APPROVED, payroll.status());
        assertEquals(PERIOD_START, payroll.periodStartsOn());
        assertEquals(PERIOD_END, payroll.periodEndsOn());
        assertEquals(1, payroll.employeeCount());
        assertMoney("160.00", payroll.grossAmount());
        assertMoney("16.00", payroll.illustrativeWithholding());
        assertMoney("144.00", payroll.netAmount());
        assertEquals("EUR", payroll.currency());
        List<WorkforcePayrollLine> payrollLines = service.payrollLines(ADMIN, sources.entityId(), payroll.id());
        assertEquals(1, payrollLines.size());
        assertMoney("8.00", payrollLines.getFirst().hours());
        assertMoney("20.0000", payrollLines.getFirst().hourlyRate());
        assertMoney("160.00", payrollLines.getFirst().grossAmount());
        assertMoney("16.00", payrollLines.getFirst().illustrativeWithholding());
        assertMoney("144.00", payrollLines.getFirst().netAmount());

        WorkforceExpenseReimbursementRun reimbursement = service.expenseReimbursementRun(
                ADMIN, sources.entityId(), sources.reimbursement().id());
        assertEquals(WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW, reimbursement.status());
        assertEquals(PERIOD_START, reimbursement.periodStartsOn());
        assertEquals(PERIOD_END, reimbursement.periodEndsOn());
        assertEquals(2, reimbursement.claimCount());
        assertMoney("37.50", reimbursement.totalAmount());
        assertEquals("EUR", reimbursement.currency());
        List<WorkforceExpenseReimbursementLine> reimbursementLines = service.expenseReimbursementLines(
                ADMIN, sources.entityId(), reimbursement.id());
        assertEquals(sources.claimIds(), reimbursementLines.stream()
                .map(WorkforceExpenseReimbursementLine::expenseClaimId).toList());
        assertMoney("25.00", reimbursementLines.getFirst().amount());
        assertMoney("12.50", reimbursementLines.get(1).amount());
        assertMoney("37.50", reimbursementLines.stream().map(WorkforceExpenseReimbursementLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Denies viewer posting and cross-entity source access without creating either journal. */
    private void assertAccessBoundaries(Sources sources) {
        assertThrows(SecurityException.class,
                () -> workflow.postPayrollRun(VIEWER, sources.entityId(), sources.payroll().id()));
        assertThrows(SecurityException.class,
                () -> workflow.postExpenseReimbursementRun(VIEWER, sources.entityId(), sources.reimbursement().id()));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postPayrollRun(ADMIN, sources.foreignEntityId(), sources.payroll().id()));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postExpenseReimbursementRun(ADMIN, sources.foreignEntityId(),
                        sources.reimbursement().id()));
        assertEquals(0, sourceJournalCount(accounting, sources.entityId(), "WORKFORCE-PAYROLL",
                "RUN:" + sources.payroll().id()));
        assertEquals(0, sourceJournalCount(accounting, sources.entityId(), "WF-REIMBURSEMENT",
                "RUN:" + sources.reimbursement().id()));
        assertEquals(WorkforcePayrollStatus.APPROVED,
                workforce.payrollRun(ADMIN, sources.entityId(), sources.payroll().id()).status());
        assertEquals(WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW,
                workforce.expenseReimbursementRun(ADMIN, sources.entityId(), sources.reimbursement().id()).status());
    }

    /** Verifies the posted payroll journal against the immutable run and mapped account roles. */
    private static JournalEntry assertPayrollJournal(AccountingService ledger, Sources sources,
                                                     WorkflowPostingResult result) {
        assertPostingResult(result, WorkforcePostingSource.PAYROLL, sources.entityId(), sources.payroll().id());
        JournalEntry journal = ledger.journal(ADMIN, sources.entityId(), result.journalId());
        assertJournal(ledger, sources, journal, "WORKFORCE-PAYROLL", "RUN:" + sources.payroll().id(),
                "WP" + base36(sources.payroll().id()), Map.of(
                        AccountRole.PAYROLL_EXPENSE, new ExpectedLine("160.00", "0.00"),
                        AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, new ExpectedLine("0.00", "16.00"),
                        AccountRole.NET_PAYROLL_PAYABLE, new ExpectedLine("0.00", "144.00")));
        assertEquals(1, sourceJournalCount(ledger, sources.entityId(), "WORKFORCE-PAYROLL",
                result.sourceReference()));
        return journal;
    }

    /** Verifies the posted reimbursement journal and exact approved claim source. */
    private static JournalEntry assertReimbursementJournal(AccountingService ledger, Sources sources,
                                                           WorkflowPostingResult result) {
        assertPostingResult(result, WorkforcePostingSource.EXPENSE_REIMBURSEMENT,
                sources.entityId(), sources.reimbursement().id());
        JournalEntry journal = ledger.journal(ADMIN, sources.entityId(), result.journalId());
        assertJournal(ledger, sources, journal, "WF-REIMBURSEMENT", "RUN:" + sources.reimbursement().id(),
                "WR" + base36(sources.reimbursement().id()), Map.of(
                        AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE, new ExpectedLine("37.50", "0.00"),
                        AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE, new ExpectedLine("0.00", "37.50")));
        assertEquals(1, sourceJournalCount(ledger, sources.entityId(), "WF-REIMBURSEMENT",
                result.sourceReference()));
        return journal;
    }

    /** Checks durable source identity and posting period independently of journal amounts. */
    private static void assertPostingResult(WorkflowPostingResult result, WorkforcePostingSource kind,
                                            long entityId, long sourceId) {
        assertEquals(kind, result.sourceKind());
        assertEquals(entityId, result.entityId());
        assertEquals(sourceId, result.sourceId());
        assertEquals("RUN:" + sourceId, result.sourceReference());
        assertEquals(PERIOD_END, result.postedOn());
        assertEquals("EUR", result.currency());
        assertEquals(WorkflowPostingStatus.POSTED, result.status());
        assertNull(result.reversalJournalId());
        assertNull(result.reversedOn());
        assertNull(result.reversalReason());
    }

    /** Verifies source identity, mapped debit/credit lines and exact balance for a posting journal. */
    private static void assertJournal(AccountingService ledger, Sources sources, JournalEntry journal,
                                      String sourceType, String sourceReference, String reference,
                                      Map<AccountRole, ExpectedLine> expectedLines) {
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(sources.entityId(), journal.entityId());
        assertEquals(sourceType, journal.sourceType());
        assertEquals(sourceReference, journal.sourceReference());
        assertEquals(reference, journal.reference());
        assertEquals(PERIOD_END, journal.journalDate());
        assertEquals("EUR", journal.currency());
        assertEquals(expectedLines.size(), journal.lines().size());
        for (Map.Entry<AccountRole, ExpectedLine> expected : expectedLines.entrySet()) {
            long accountId = sources.accounts().get(expected.getKey());
            JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                    .findFirst().orElseThrow();
            assertMoney(expected.getValue().debit(), line.debit());
            assertMoney(expected.getValue().credit(), line.credit());
        }
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(debits.toPlainString(), credits);
    }

    /** Resolves the period's trial balance and checks source totals and closing account balances. */
    private static List<TrialBalanceRow> assertTrialBalance(AccountingService ledger, long entityId,
                                                            Map<AccountRole, Long> accounts, LocalDate asOf,
                                                            boolean reversed) {
        List<TrialBalanceRow> rows = ledger.trialBalance(ADMIN, entityId, asOf);
        if (reversed) {
            assertAccount(rows, accounts, AccountRole.PAYROLL_EXPENSE, "160.00", "160.00", "0.00", "0.00");
            assertAccount(rows, accounts, AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE,
                    "16.00", "16.00", "0.00", "0.00");
            assertAccount(rows, accounts, AccountRole.NET_PAYROLL_PAYABLE, "144.00", "144.00", "0.00", "0.00");
            assertAccount(rows, accounts, AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE,
                    "37.50", "37.50", "0.00", "0.00");
            assertAccount(rows, accounts, AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE,
                    "37.50", "37.50", "0.00", "0.00");
            assertMoney("395.00", debitTotal(rows));
            assertMoney("395.00", creditTotal(rows));
        } else {
            assertAccount(rows, accounts, AccountRole.PAYROLL_EXPENSE, "160.00", "0.00", "160.00", "0.00");
            assertAccount(rows, accounts, AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE,
                    "0.00", "16.00", "0.00", "16.00");
            assertAccount(rows, accounts, AccountRole.NET_PAYROLL_PAYABLE, "0.00", "144.00", "0.00", "144.00");
            assertAccount(rows, accounts, AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE,
                    "37.50", "0.00", "37.50", "0.00");
            assertAccount(rows, accounts, AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE,
                    "0.00", "37.50", "0.00", "37.50");
            assertMoney("197.50", debitTotal(rows));
            assertMoney("197.50", creditTotal(rows));
        }
        return rows;
    }

    /** Asserts exact activity and ending balance for one mapped ledger role. */
    private static void assertAccount(List<TrialBalanceRow> rows, Map<AccountRole, Long> accounts,
                                      AccountRole role, String debitTotal, String creditTotal,
                                      String debitBalance, String creditBalance) {
        long accountId = accounts.get(role);
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        assertMoney(debitTotal, row.debitTotal());
        assertMoney(creditTotal, row.creditTotal());
        assertMoney(debitBalance, row.debitBalance());
        assertMoney(creditBalance, row.creditBalance());
    }

    /** Reopens the same database, checks closed-period replay, reverses in 2031, and verifies claim retention. */
    private void verifyAfterRestart(Scenario scenario) {
        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                WorkforcePostingWorkflowTestApplication.class).web(WebApplicationType.NONE)
                .properties(contextProperties(databaseUrl())).run()) {
            AccountingService reopenedAccounting = reloaded.getBean(AccountingService.class);
            PlatformService reopenedPlatform = reloaded.getBean(PlatformService.class);
            WorkforceService reopenedWorkforce = reloaded.getBean(WorkforceService.class);
            WorkforcePostingWorkflowService reopenedWorkflow = reloaded.getBean(WorkforcePostingWorkflowService.class);
            Sources sources = scenario.sources();

            assertEquals(scenario.closedPeriod(), closeFor(reopenedAccounting,
                    sources.entityId(), sources.fiscalPeriod2030Id()));
            assertApprovedSnapshotAmounts(reopenedWorkforce, sources);
            assertEquals(scenario.payrollPosted(), reopenedWorkflow.postPayrollRun(
                    ADMIN, sources.entityId(), sources.payroll().id()));
            assertEquals(scenario.reimbursementPosted(), reopenedWorkflow.postExpenseReimbursementRun(
                    ADMIN, sources.entityId(), sources.reimbursement().id()));
            assertEquals(scenario.closeBalance(), assertTrialBalance(reopenedAccounting, sources.entityId(),
                    sources.accounts(), PERIOD_END, false));
            assertPayrollJournal(reopenedAccounting, sources, scenario.payrollPosted());
            assertReimbursementJournal(reopenedAccounting, sources, scenario.reimbursementPosted());
            assertEquals(2, postedJournalCount(reopenedAccounting, sources.entityId()));

            assertEquals(sources.fiscalPeriod2031Id(), reopenedPlatform.fiscalPeriodOn(
                    ADMIN, sources.entityId(), REVERSAL_DATE).orElseThrow().id());
            assertFalse(isPeriodClosed(reopenedAccounting, sources.entityId(), sources.fiscalPeriod2031Id()));
            WorkflowPostingResult payrollReversed = reopenedWorkflow.reversePayrollRun(ADMIN,
                    sources.entityId(), sources.payroll().id(), REVERSAL_DATE, "Fictional payroll correction");
            WorkflowPostingResult reimbursementReversed = reopenedWorkflow.reverseExpenseReimbursementRun(ADMIN,
                    sources.entityId(), sources.reimbursement().id(), REVERSAL_DATE,
                    "Fictional reimbursement correction");
            assertReversedResult(payrollReversed, scenario.payrollPosted(), WorkforcePostingSource.PAYROLL,
                    "Fictional payroll correction");
            assertReversedResult(reimbursementReversed, scenario.reimbursementPosted(),
                    WorkforcePostingSource.EXPENSE_REIMBURSEMENT, "Fictional reimbursement correction");

            assertReversalJournal(reopenedAccounting, sources, scenario.payrollPosted(), payrollReversed,
                    Map.of(AccountRole.PAYROLL_EXPENSE, new ExpectedLine("0.00", "160.00"),
                            AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE,
                            new ExpectedLine("16.00", "0.00"),
                            AccountRole.NET_PAYROLL_PAYABLE, new ExpectedLine("144.00", "0.00")));
            assertReversalJournal(reopenedAccounting, sources, scenario.reimbursementPosted(),
                    reimbursementReversed,
                    Map.of(AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE,
                                    new ExpectedLine("0.00", "37.50"),
                            AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE,
                                    new ExpectedLine("37.50", "0.00")));
            assertEquals(scenario.closeBalance(), reopenedAccounting.trialBalance(
                    ADMIN, sources.entityId(), PERIOD_END));
            assertTrialBalance(reopenedAccounting, sources.entityId(), sources.accounts(), REVERSAL_DATE, true);
            assertEquals(1, sourceJournalCount(reopenedAccounting, sources.entityId(), "REVERSAL",
                    "JOURNAL-" + scenario.payrollPosted().journalId()));
            assertEquals(1, sourceJournalCount(reopenedAccounting, sources.entityId(), "REVERSAL",
                    "JOURNAL-" + scenario.reimbursementPosted().journalId()));
            assertEquals(payrollReversed, reopenedWorkflow.reversePayrollRun(ADMIN, sources.entityId(),
                    sources.payroll().id(), REVERSAL_DATE, "Fictional payroll correction"));
            assertEquals(reimbursementReversed, reopenedWorkflow.reverseExpenseReimbursementRun(ADMIN,
                    sources.entityId(), sources.reimbursement().id(), REVERSAL_DATE,
                    "Fictional reimbursement correction"));
            assertEquals(payrollReversed, reopenedWorkflow.postPayrollRun(
                    ADMIN, sources.entityId(), sources.payroll().id()));
            assertEquals(reimbursementReversed, reopenedWorkflow.postExpenseReimbursementRun(
                    ADMIN, sources.entityId(), sources.reimbursement().id()));
            assertEquals(WorkforcePayrollStatus.REVERSED, reopenedWorkforce.payrollRun(
                    ADMIN, sources.entityId(), sources.payroll().id()).status());
            assertEquals(WorkforceExpenseReimbursementStatus.REVERSED, reopenedWorkforce.expenseReimbursementRun(
                    ADMIN, sources.entityId(), sources.reimbursement().id()).status());
            assertEquals(sources.claimIds(), reopenedWorkforce.expenseReimbursementLines(
                    ADMIN, sources.entityId(), sources.reimbursement().id()).stream()
                    .map(WorkforceExpenseReimbursementLine::expenseClaimId).toList());
            assertTrue(isPeriodClosed(reopenedAccounting, sources.entityId(), sources.fiscalPeriod2030Id()));

            long replacementClaimId = approvedClaim(reopenedWorkforce, sources.entityId(), sources.employeeId(),
                    LocalDate.of(2030, 6, 20), new BigDecimal("7.25"));
            WorkforceExpenseReimbursementRun nextPreview = reopenedWorkforce.generateExpenseReimbursementPreview(
                    ADMIN, sources.entityId(), PERIOD_START, PERIOD_END, key("next-reimbursement"));
            List<WorkforceExpenseReimbursementLine> nextLines = reopenedWorkforce.expenseReimbursementLines(
                    ADMIN, sources.entityId(), nextPreview.id());
            assertEquals(1, nextPreview.claimCount());
            assertMoney("7.25", nextPreview.totalAmount());
            assertEquals(List.of(replacementClaimId), nextLines.stream()
                    .map(WorkforceExpenseReimbursementLine::expenseClaimId).toList());
            assertFalse(nextLines.stream().anyMatch(line -> sources.claimIds().contains(line.expenseClaimId())));
            assertEquals(2, postedJournalCount(reopenedAccounting, sources.entityId()));
            assertTrialBalance(reopenedAccounting, sources.entityId(), sources.accounts(), REVERSAL_DATE, true);
        }
    }

    /** Rechecks immutable source amounts and claim lineage after database reload. */
    private static void assertApprovedSnapshotAmounts(WorkforceService service, Sources sources) {
        assertMoney("160.00", service.payrollRun(ADMIN, sources.entityId(), sources.payroll().id()).grossAmount());
        assertMoney("16.00", service.payrollRun(ADMIN, sources.entityId(), sources.payroll().id())
                .illustrativeWithholding());
        assertMoney("144.00", service.payrollRun(ADMIN, sources.entityId(), sources.payroll().id()).netAmount());
        assertMoney("37.50", service.expenseReimbursementRun(ADMIN, sources.entityId(),
                sources.reimbursement().id()).totalAmount());
        assertEquals(sources.claimIds(), service.expenseReimbursementLines(ADMIN,
                sources.entityId(), sources.reimbursement().id()).stream()
                .map(WorkforceExpenseReimbursementLine::expenseClaimId).toList());
    }

    /** Checks reversal source references, dates, linkage and exact opposite mapped lines. */
    private static void assertReversalJournal(AccountingService ledger, Sources sources,
                                              WorkflowPostingResult posted, WorkflowPostingResult reversed,
                                              Map<AccountRole, ExpectedLine> expectedLines) {
        assertEquals(WorkflowPostingStatus.REVERSED, reversed.status());
        assertEquals(posted.journalId(), reversed.journalId());
        assertEquals(REVERSAL_DATE, reversed.reversedOn());
        assertTrue(reversed.reversalJournalId() > 0);
        JournalEntry original = ledger.journal(ADMIN, sources.entityId(), posted.journalId());
        assertEquals(JournalStatus.REVERSED, original.status());
        JournalEntry reversal = ledger.journal(ADMIN, sources.entityId(), reversed.reversalJournalId());
        assertEquals(JournalStatus.POSTED, reversal.status());
        assertEquals(posted.journalId(), reversal.reversalOfId());
        assertEquals("REVERSAL", reversal.sourceType());
        assertEquals("JOURNAL-" + posted.journalId(), reversal.sourceReference());
        assertEquals(REVERSAL_DATE, reversal.journalDate());
        assertEquals("EUR", reversal.currency());
        assertEquals(expectedLines.size(), reversal.lines().size());
        for (Map.Entry<AccountRole, ExpectedLine> expected : expectedLines.entrySet()) {
            long accountId = sources.accounts().get(expected.getKey());
            JournalLine line = reversal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                    .findFirst().orElseThrow();
            assertMoney(expected.getValue().debit(), line.debit());
            assertMoney(expected.getValue().credit(), line.credit());
        }
        assertEquals(1, sourceJournalCount(ledger, sources.entityId(), "REVERSAL",
                "JOURNAL-" + posted.journalId()));
    }

    /** Checks the source marker points to the immutable original and selected later-period reversal. */
    private static void assertReversedResult(WorkflowPostingResult reversed, WorkflowPostingResult posted,
                                             WorkforcePostingSource kind, String reason) {
        assertEquals(kind, reversed.sourceKind());
        assertEquals(posted.entityId(), reversed.entityId());
        assertEquals(posted.sourceId(), reversed.sourceId());
        assertEquals(posted.sourceReference(), reversed.sourceReference());
        assertEquals(posted.journalId(), reversed.journalId());
        assertEquals(posted.postedOn(), reversed.postedOn());
        assertEquals(REVERSAL_DATE, reversed.reversedOn());
        assertEquals(reason, reversed.reversalReason());
        assertEquals(WorkflowPostingStatus.REVERSED, reversed.status());
    }

    /** Counts one exact Accounting source reference. */
    private static long sourceJournalCount(AccountingService service, long entityId,
                                           String sourceType, String sourceReference) {
        FinancialSourceDrilldown source = service.sourceJournals(ADMIN, entityId,
                sourceType, sourceReference, 0, 10);
        return source.totalJournalCount();
    }

    /** Counts posted journals in one entity. */
    private static int postedJournalCount(AccountingService service, long entityId) {
        return service.searchJournals(ADMIN, entityId, "", JournalStatus.POSTED, 0, 100).entries().size();
    }

    /** Finds the persisted close overlay for one period. */
    private static PeriodClose closeFor(AccountingService service, long entityId, long fiscalPeriodId) {
        return service.periodCloses(ADMIN, entityId).stream()
                .filter(close -> close.fiscalPeriodId() == fiscalPeriodId).findFirst().orElseThrow();
    }

    /** Reads whether an accounting period is closed without relying on row order. */
    private static boolean isPeriodClosed(AccountingService service, long entityId, long fiscalPeriodId) {
        return service.periodCloses(ADMIN, entityId).stream()
                .filter(close -> close.fiscalPeriodId() == fiscalPeriodId)
                .anyMatch(PeriodClose::closed);
    }

    /** Sums the trial-balance debit totals. */
    private static BigDecimal debitTotal(List<TrialBalanceRow> rows) {
        return rows.stream().map(TrialBalanceRow::debitTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Sums the trial-balance credit totals. */
    private static BigDecimal creditTotal(List<TrialBalanceRow> rows) {
        return rows.stream().map(TrialBalanceRow::creditTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Compares monetary values numerically without depending on incidental decimal scales. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static String base36(long id) {
        return Long.toString(id, 36).toUpperCase(Locale.ROOT);
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("qa-workforce-posting-recovery")
                .toAbsolutePath().normalize() + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    private static String[] contextProperties(String url) {
        return new String[]{"spring.datasource.url=" + url, "spring.datasource.username=sa",
                "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false", "spring.thymeleaf.prefix="
                + "classpath:/META-INF/kitchensink/templates/", "spring.main.banner-mode=off"};
    }

    private String reference(String prefix) {
        return prefix + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    private String key(String prefix) {
        return prefix + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    private static final class ExpectedLine {
        private final String debit;
        private final String credit;

        private ExpectedLine(String debit, String credit) {
            this.debit = debit;
            this.credit = credit;
        }

        private String debit() {
            return debit;
        }

        private String credit() {
            return credit;
        }
    }

    private record Sources(long entityId, long foreignEntityId, long employeeId,
                           long fiscalPeriod2030Id, long fiscalPeriod2031Id,
                           WorkforcePayrollRun payroll, WorkforceExpenseReimbursementRun reimbursement,
                           List<Long> claimIds, Map<AccountRole, Long> accounts) {
        private Sources {
            claimIds = List.copyOf(claimIds);
            accounts = Map.copyOf(accounts);
        }
    }

    private record Scenario(Sources sources, PeriodClose closedPeriod,
                            WorkflowPostingResult payrollPosted, WorkflowPostingResult reimbursementPosted,
                            List<TrialBalanceRow> closeBalance) {
        private Scenario {
            closeBalance = List.copyOf(closeBalance);
        }
    }
}