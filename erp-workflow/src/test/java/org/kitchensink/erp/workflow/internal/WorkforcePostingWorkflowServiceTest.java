// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.WorkflowPostingResult;
import org.kitchensink.erp.workflow.api.WorkflowPostingStatus;
import org.kitchensink.erp.workflow.api.WorkforcePostingSource;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollLine;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Verifies payroll and reimbursement posting through real module APIs and shared file-H2 transactions. */
@SpringBootTest(classes = WorkforcePostingWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkforcePostingWorkflowServiceTest {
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
    @MockitoSpyBean private PlatformService platform;
    @MockitoSpyBean private WorkforceService workforce;

    private final Map<AccountRole, Long> mappedAccounts = new EnumMap<>(AccountRole.class);
    private String suffix;
    private long entityId;
    private long fiscalPeriod2030Id;

    /** Registers an isolated file-H2 database and the source-owner migration locations. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", WorkforcePostingWorkflowServiceTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
        registry.add("spring.thymeleaf.prefix", () -> "classpath:/META-INF/kitchensink/templates/");
    }

    /** Creates the entity periods and explicit per-entity mappings for the accepted Workforce roles. */
    @BeforeEach
    void setUpEntityAndMappedAccounts() {
        suffix = Integer.toString(RUN.incrementAndGet());
        mappedAccounts.clear();
        String entityCode = reference("WFPOST");
        platform.createLegalEntity(ADMIN, entityCode, "Fictional Workforce posting entity " + suffix, "EUR");
        entityId = platform.searchLegalEntities(ADMIN, entityCode, 0, 10).entries().getFirst().id();
        String fiscalPeriodName = reference("FY30");
        platform.createFiscalPeriod(ADMIN, entityId, fiscalPeriodName,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        fiscalPeriod2030Id = platform.fiscalPeriods(ADMIN, entityId).stream()
                .filter(period -> period.name().equals(fiscalPeriodName)).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, entityId, reference("FY31"),
                LocalDate.of(2031, 1, 1), LocalDate.of(2031, 12, 31));

        mapAccount(AccountRole.PAYROLL_EXPENSE, AccountType.EXPENSE);
        mapAccount(AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, AccountType.LIABILITY);
        mapAccount(AccountRole.NET_PAYROLL_PAYABLE, AccountType.LIABILITY);
        mapAccount(AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE, AccountType.EXPENSE);
        mapAccount(AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE, AccountType.LIABILITY);
    }

    /** Posts exact stored payroll values, uses the dedicated roles, and reuses the saved journal on retry. */
    @Test
    void postsPayrollRunOnceUsingMappedRolesAndExactSourceTotals() {
        WorkforcePayrollRun approved = approvedPayroll();

        WorkflowPostingResult result = workflow.postPayrollRun(ADMIN, entityId, approved.id());

        assertEquals(WorkforcePostingSource.PAYROLL, result.sourceKind());
        assertEquals(entityId, result.entityId());
        assertEquals(approved.id(), result.sourceId());
        assertEquals("RUN:" + approved.id(), result.sourceReference());
        assertEquals(PERIOD_END, result.postedOn());
        assertEquals("EUR", result.currency());
        assertEquals(WorkflowPostingStatus.POSTED, result.status());
        assertNull(result.reversalJournalId());

        var journal = accounting.journal(ADMIN, entityId, result.journalId());
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals("WORKFORCE-PAYROLL", journal.sourceType());
        assertEquals("RUN:" + approved.id(), journal.sourceReference());
        assertEquals("WP" + Long.toString(approved.id(), 36).toUpperCase(), journal.reference());
        assertEquals(PERIOD_END, journal.journalDate());
        assertEquals("EUR", journal.currency());
        assertEquals(3, journal.lines().size());
        assertEquals(mappedAccounts.get(AccountRole.PAYROLL_EXPENSE), journal.lines().get(0).accountId());
        assertMoney("160.00", journal.lines().get(0).debit());
        assertMoney("0.00", journal.lines().get(0).credit());
        assertEquals(mappedAccounts.get(AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE),
                journal.lines().get(1).accountId());
        assertMoney("0.00", journal.lines().get(1).debit());
        assertMoney("16.00", journal.lines().get(1).credit());
        assertEquals(mappedAccounts.get(AccountRole.NET_PAYROLL_PAYABLE), journal.lines().get(2).accountId());
        assertMoney("0.00", journal.lines().get(2).debit());
        assertMoney("144.00", journal.lines().get(2).credit());
        assertEquals(1, sourceJournalCount("WORKFORCE-PAYROLL", result.sourceReference()));
        assertEquals(WorkforcePayrollStatus.POSTED,
                workforce.payrollRun(ADMIN, entityId, approved.id()).status());

        int auditCount = platform.audit(ADMIN).size();
        assertEquals(result, workflow.postPayrollRun(ADMIN, entityId, approved.id()));
        assertEquals(auditCount, platform.audit(ADMIN).size());
        assertEquals(1, sourceJournalCount("WORKFORCE-PAYROLL", result.sourceReference()));
    }

    /** Reverses payroll in a later open period without modifying the source or original journal evidence. */
    @Test
    void reversesPayrollInLaterPeriodAfterSourcePeriodCloses() {
        WorkforcePayrollRun approved = approvedPayroll();
        WorkflowPostingResult posted = workflow.postPayrollRun(ADMIN, entityId, approved.id());
        accounting.closePeriod(ADMIN, entityId, fiscalPeriod2030Id, "Fictional payroll-period close");

        WorkflowPostingResult reversed = workflow.reversePayrollRun(ADMIN, entityId, approved.id(), REVERSAL_DATE,
                "Fictional payroll correction");

        assertEquals(WorkflowPostingStatus.REVERSED, reversed.status());
        assertEquals(posted.journalId(), reversed.journalId());
        assertEquals(REVERSAL_DATE, reversed.reversedOn());
        assertEquals("Fictional payroll correction", reversed.reversalReason());
        assertEquals(WorkforcePayrollStatus.REVERSED,
                workforce.payrollRun(ADMIN, entityId, approved.id()).status());
        assertEquals(JournalStatus.REVERSED, accounting.journal(ADMIN, entityId, posted.journalId()).status());
        var reversal = accounting.journal(ADMIN, entityId, reversed.reversalJournalId());
        assertEquals("WX" + Long.toString(posted.journalId(), 36).toUpperCase(), reversal.reference());
        assertEquals(posted.journalId(), reversal.reversalOfId());
        assertEquals(reversed, workflow.reversePayrollRun(ADMIN, entityId, approved.id(), REVERSAL_DATE,
                "Fictional payroll correction"));
        assertEquals(reversed, workflow.postPayrollRun(ADMIN, entityId, approved.id()));
        assertThrows(IllegalStateException.class, () -> workflow.reversePayrollRun(ADMIN, entityId, approved.id(),
                REVERSAL_DATE, "Different correction"));
    }

    /** Concurrent exact reversal requests share Accounting's linked reversal and Workforce marker. */
    @Test
    void concurrentExactPayrollReversalsShareOneReversal() throws Exception {
        WorkforcePayrollRun approved = approvedPayroll();
        WorkflowPostingResult posted = workflow.postPayrollRun(ADMIN, entityId, approved.id());
        accounting.closePeriod(ADMIN, entityId, fiscalPeriod2030Id, "Fictional concurrent reversal close");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<WorkflowPostingResult> first = executor.submit(() -> reverseWhenReleased(ready, start, approved.id()));
            Future<WorkflowPostingResult> second = executor.submit(() -> reverseWhenReleased(ready, start, approved.id()));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            WorkflowPostingResult firstResult = first.get(20, TimeUnit.SECONDS);
            WorkflowPostingResult secondResult = second.get(20, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
            assertEquals(WorkflowPostingStatus.REVERSED, firstResult.status());
            assertEquals(1, sourceJournalCount("REVERSAL", "JOURNAL-" + posted.journalId()));
            int auditCount = platform.audit(ADMIN).size();
            assertEquals(firstResult, workflow.reversePayrollRun(ADMIN, entityId, approved.id(), REVERSAL_DATE,
                    "Fictional concurrent payroll correction"));
            assertEquals(auditCount, platform.audit(ADMIN).size());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    /** Posts one exact reimbursement journal, reverses in a later period, and never releases consumed claims. */
    @Test
    void postsReimbursementOnceAndKeepsClaimsConsumedAfterReversal() {
        long employeeId = employee();
        WorkforceExpenseReimbursementRun approved = approvedReimbursement(employeeId);

        WorkflowPostingResult posted = workflow.postExpenseReimbursementRun(ADMIN, entityId, approved.id());

        assertEquals(WorkforcePostingSource.EXPENSE_REIMBURSEMENT, posted.sourceKind());
        assertEquals("RUN:" + approved.id(), posted.sourceReference());
        assertEquals(PERIOD_END, posted.postedOn());
        assertEquals("EUR", posted.currency());
        assertEquals(WorkflowPostingStatus.POSTED, posted.status());
        var journal = accounting.journal(ADMIN, entityId, posted.journalId());
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals("WF-REIMBURSEMENT", journal.sourceType());
        assertEquals("WR" + Long.toString(approved.id(), 36).toUpperCase(), journal.reference());
        assertEquals(2, journal.lines().size());
        assertEquals(mappedAccounts.get(AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE),
                journal.lines().get(0).accountId());
        assertMoney("37.50", journal.lines().get(0).debit());
        assertMoney("0.00", journal.lines().get(0).credit());
        assertEquals(mappedAccounts.get(AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE),
                journal.lines().get(1).accountId());
        assertMoney("0.00", journal.lines().get(1).debit());
        assertMoney("37.50", journal.lines().get(1).credit());
        assertEquals(1, sourceJournalCount("WF-REIMBURSEMENT", posted.sourceReference()));

        int auditCount = platform.audit(ADMIN).size();
        assertEquals(posted, workflow.postExpenseReimbursementRun(ADMIN, entityId, approved.id()));
        assertEquals(auditCount, platform.audit(ADMIN).size());

        accounting.closePeriod(ADMIN, entityId, fiscalPeriod2030Id, "Fictional source-period close");
        WorkflowPostingResult reversed = workflow.reverseExpenseReimbursementRun(ADMIN, entityId, approved.id(),
                REVERSAL_DATE, "Fictional reimbursement correction");
        assertEquals(WorkflowPostingStatus.REVERSED, reversed.status());
        assertEquals(posted.journalId(), reversed.journalId());
        assertEquals(REVERSAL_DATE, reversed.reversedOn());
        assertEquals("Fictional reimbursement correction", reversed.reversalReason());
        assertTrue(reversed.reversalJournalId() > 0);
        assertEquals(JournalStatus.REVERSED, accounting.journal(ADMIN, entityId, posted.journalId()).status());
        var reversal = accounting.journal(ADMIN, entityId, reversed.reversalJournalId());
        assertEquals(JournalStatus.POSTED, reversal.status());
        assertEquals(posted.journalId(), reversal.reversalOfId());
        assertEquals("WX" + Long.toString(posted.journalId(), 36).toUpperCase(), reversal.reference());
        assertEquals("REVERSAL", reversal.sourceType());
        assertEquals("JOURNAL-" + posted.journalId(), reversal.sourceReference());
        assertEquals(REVERSAL_DATE, reversal.journalDate());
        assertEquals(reversed, workflow.reverseExpenseReimbursementRun(ADMIN, entityId, approved.id(),
                REVERSAL_DATE, "Fictional reimbursement correction"));
        assertEquals(reversed, workflow.postExpenseReimbursementRun(ADMIN, entityId, approved.id()));
        assertThrows(IllegalStateException.class, () -> workflow.reverseExpenseReimbursementRun(ADMIN, entityId,
                approved.id(), REVERSAL_DATE, "Different correction"));

        long replacementClaimId = approvedClaim(employeeId, LocalDate.of(2030, 6, 20), new BigDecimal("7.25"));
        WorkforceExpenseReimbursementRun nextPreview = workforce.generateExpenseReimbursementPreview(ADMIN,
                entityId, PERIOD_START, PERIOD_END, key("next-reimbursement"));
        assertEquals(1, nextPreview.claimCount());
        assertEquals(new BigDecimal("7.25"), nextPreview.totalAmount());
        assertEquals(List.of(replacementClaimId), workforce.expenseReimbursementLines(ADMIN, entityId,
                nextPreview.id()).stream().map(line -> line.expenseClaimId()).toList());
        assertEquals(WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW, nextPreview.status());
    }

    /** Rejects bad actors, draft sources, inconsistent currencies, missing mappings, and closed periods. */
    @Test
    void rejectsUnauthorizedUnapprovedUnmappedAndClosedPeriodPosting() {
        WorkforcePayrollRun draft = payrollPreview();
        assertThrows(SecurityException.class, () -> workflow.postPayrollRun(VIEWER, entityId, draft.id()));
        assertThrows(IllegalStateException.class, () -> workflow.postPayrollRun(ADMIN, entityId, draft.id()));
        assertEquals(0, sourceJournalCount("WORKFORCE-PAYROLL", "RUN:" + draft.id()));

        WorkforcePayrollRun approved = workforce.approvePayrollPreview(ADMIN, entityId, draft.id());
        WorkforcePayrollLine line = workforce.payrollLines(ADMIN, entityId, approved.id()).getFirst();
        WorkforcePayrollLine foreignCurrencyLine = new WorkforcePayrollLine(line.runId(), line.employeeId(),
                line.employeeReference(), line.hours(), line.hourlyRate(), line.grossAmount(),
                line.illustrativeWithholding(), line.netAmount(), "GBP");
        doReturn(List.of(foreignCurrencyLine)).when(workforce).payrollLines(ADMIN, entityId, approved.id());
        assertThrows(IllegalStateException.class, () -> workflow.postPayrollRun(ADMIN, entityId, approved.id()));
        reset(workforce);
        assertEquals(WorkforcePayrollStatus.APPROVED, workforce.payrollRun(ADMIN, entityId, approved.id()).status());
        assertEquals(0, sourceJournalCount("WORKFORCE-PAYROLL", "RUN:" + approved.id()));

        long expenseAccount = mappedAccounts.get(AccountRole.PAYROLL_EXPENSE);
        accounting.clearAccountMapping(ADMIN, entityId, AccountRole.PAYROLL_EXPENSE);
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postPayrollRun(ADMIN, entityId, approved.id()));
        assertEquals(WorkforcePayrollStatus.APPROVED, workforce.payrollRun(ADMIN, entityId, approved.id()).status());
        assertEquals(0, sourceJournalCount("WORKFORCE-PAYROLL", "RUN:" + approved.id()));
        accounting.mapAccount(ADMIN, entityId, AccountRole.PAYROLL_EXPENSE, expenseAccount);

        accounting.closePeriod(ADMIN, entityId, fiscalPeriod2030Id, "Fictional closed posting period");
        int auditCount = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postPayrollRun(ADMIN, entityId, approved.id()));
        assertEquals(auditCount, platform.audit(ADMIN).size());
        assertEquals(WorkforcePayrollStatus.APPROVED, workforce.payrollRun(ADMIN, entityId, approved.id()).status());
        assertEquals(0, sourceJournalCount("WORKFORCE-PAYROLL", "RUN:" + approved.id()));
    }

    /** A failure after the source and claim writes rolls back the full posting transaction. */
    @Test
    void auditFailureRollsBackReimbursementJournalAndClaimConsumption() {
        long employeeId = employee();
        WorkforceExpenseReimbursementRun approved = approvedReimbursement(employeeId);
        List<Long> claimIds = workforce.expenseReimbursementLines(ADMIN, entityId, approved.id()).stream()
                .map(line -> line.expenseClaimId()).toList();
        int auditCount = platform.audit(ADMIN).size();
        doAnswer(invocation -> {
            String description = invocation.getArgument(1);
            if (description.startsWith("Workflow posted reimbursement run " + approved.id() + " ")) {
                throw new IllegalStateException("Fictional failure after source marker and claim consumption.");
            }
            return invocation.callRealMethod();
        }).when(platform).recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(IllegalStateException.class,
                () -> workflow.postExpenseReimbursementRun(ADMIN, entityId, approved.id()));

        assertEquals(auditCount, platform.audit(ADMIN).size());
        assertEquals(WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW,
                workforce.expenseReimbursementRun(ADMIN, entityId, approved.id()).status());
        assertNull(workforce.expenseReimbursementRun(ADMIN, entityId, approved.id()).postedJournalId());
        assertEquals(0, sourceJournalCount("WF-REIMBURSEMENT", "RUN:" + approved.id()));

        workforce.cancelExpenseReimbursementPreview(ADMIN, entityId, approved.id(), "Fictional retry after rollback");
        WorkforceExpenseReimbursementRun retry = workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, key("rollback-retry"));
        assertEquals(claimIds, workforce.expenseReimbursementLines(ADMIN, entityId, retry.id()).stream()
                .map(line -> line.expenseClaimId()).toList());
    }

    /** Concurrent exact requests serialize to one source journal and return the same durable result. */
    @Test
    void concurrentExactPayrollRequestsReturnOneJournal() throws Exception {
        WorkforcePayrollRun approved = approvedPayroll();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<WorkflowPostingResult> first = executor.submit(() -> postWhenReleased(ready, start, approved.id()));
            Future<WorkflowPostingResult> second = executor.submit(() -> postWhenReleased(ready, start, approved.id()));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            WorkflowPostingResult firstResult = first.get(20, TimeUnit.SECONDS);
            WorkflowPostingResult secondResult = second.get(20, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
            assertEquals(1, sourceJournalCount("WORKFORCE-PAYROLL", "RUN:" + approved.id()));
            int auditCount = platform.audit(ADMIN).size();
            assertEquals(firstResult, workflow.postPayrollRun(ADMIN, entityId, approved.id()));
            assertEquals(auditCount, platform.audit(ADMIN).size());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    /** Accounting role references remain valid and untruncated at the maximum positive identifier. */
    @Test
    void stableJournalReferencesFitAccountingLimitAtLongMaximum() {
        assertEquals("WP1Y2P0IJ32E8E7", WorkforcePostingWorkflowServiceImpl.payrollReference(Long.MAX_VALUE));
        assertEquals("WR1Y2P0IJ32E8E7", WorkforcePostingWorkflowServiceImpl.reimbursementReference(Long.MAX_VALUE));
        assertEquals("WX1Y2P0IJ32E8E7", WorkforcePostingWorkflowServiceImpl.reversalReference(Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> WorkforcePostingWorkflowServiceImpl.payrollReference(0));
    }

    private WorkforcePayrollRun approvedPayroll() {
        WorkforcePayrollRun draft = payrollPreview();
        return workforce.approvePayrollPreview(ADMIN, entityId, draft.id());
    }

    private WorkforcePayrollRun payrollPreview() {
        long employeeId = employee();
        var timeEntry = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"),
                LocalDate.of(2030, 6, 17), new BigDecimal("8.00"), null, null, key("time"));
        workforce.decideTimeEntry(ADMIN, entityId, timeEntry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved for payroll posting.");
        return workforce.generatePayrollPreview(ADMIN, entityId, PERIOD_START, PERIOD_END, key("payroll"));
    }

    private WorkforceExpenseReimbursementRun approvedReimbursement(long employeeId) {
        approvedClaim(employeeId, LocalDate.of(2030, 6, 7), new BigDecimal("25.00"));
        approvedClaim(employeeId, LocalDate.of(2030, 6, 8), new BigDecimal("12.50"));
        WorkforceExpenseReimbursementRun draft = workforce.generateExpenseReimbursementPreview(ADMIN, entityId,
                PERIOD_START, PERIOD_END, key("reimbursement"));
        return workforce.approveExpenseReimbursementPreview(ADMIN, entityId, draft.id());
    }

    private long approvedClaim(long employeeId, LocalDate incurredOn, BigDecimal amount) {
        var submitted = workforce.submitExpenseClaim(ADMIN, entityId, employeeId, reference("EXP"), incurredOn,
                "TRAVEL", "Fictional Workforce travel expense", reference("RCPT"), amount, key("claim"));
        return workforce.decideExpenseClaim(ADMIN, entityId, submitted.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional claim approved for reimbursement.").id();
    }

    private long employee() {
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional posting team " + suffix);
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMP"),
                "Fictional posting employee " + suffix, new BigDecimal("20.0000"), 20);
    }

    private void mapAccount(AccountRole role, AccountType type) {
        long accountId = accounting.createAccount(ADMIN, entityId, reference("ACC"),
                "Fictional " + role + " account " + suffix, type, null);
        accounting.mapAccount(ADMIN, entityId, role, accountId);
        mappedAccounts.put(role, accountId);
    }

    private WorkflowPostingResult postWhenReleased(CountDownLatch ready, CountDownLatch start, long payrollRunId) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start concurrent Workflow requests.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to start a Workflow request.", exception);
        }
        return workflow.postPayrollRun(ADMIN, entityId, payrollRunId);
    }

    private WorkflowPostingResult reverseWhenReleased(CountDownLatch ready, CountDownLatch start,
                                                        long payrollRunId) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start concurrent Workflow reversals.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to start a Workflow reversal.", exception);
        }
        return workflow.reversePayrollRun(ADMIN, entityId, payrollRunId, REVERSAL_DATE,
                "Fictional concurrent payroll correction");
    }

    private long sourceJournalCount(String sourceType, String sourceReference) {
        return accounting.sourceJournals(ADMIN, entityId, sourceType, sourceReference, 0, 10).totalJournalCount();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private String reference(String prefix) {
        return prefix + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    private String key(String prefix) {
        return prefix + "-" + suffix + "-" + REFERENCE.incrementAndGet();
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("workforce-posting").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }
}