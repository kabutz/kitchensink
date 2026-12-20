// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalReservationStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatch;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.WorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies atomic Treasury/Payables/Workflow coordination of executable payment batches. */
@SpringBootTest(classes = ExecutablePaymentBatchTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ExecutablePaymentBatchWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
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
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private PayablesService payables;
    @Autowired private TreasuryService treasury;
    @Autowired private WorkflowService workflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long supplierId;
    private String taxCategory;

    /** Registers an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", ExecutablePaymentBatchWorkflowTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates a supplier, an exclusive tax rule, an open fiscal year and Payables limits. */
    @BeforeEach
    void setUpFixture() {
        ExecutablePaymentBatchTestApplication.clearFault();
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("PB-FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "PB-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        supplierId = supplier("A");
        taxCategory = "PBTAX" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Payment batch tax " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
    }

    /** Never leaves an armed fault for another test. */
    @AfterEach
    void disarmFault() {
        ExecutablePaymentBatchTestApplication.clearFault();
    }

    /** Create, approve, execute and reverse commit exact Treasury/Payables evidence and retry safely. */
    @Test
    void lifecycleCommitsExactEvidenceAndRetriesAreNoOps() {
        String key = "pb-life-" + suffix;
        long first = proposal("L1", supplierId);
        long second = proposal("L2", supplierId);

        ExecutablePaymentBatch draft = workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-REF-" + suffix, key, DATE, List.of(second, first));
        assertEquals(ExecutablePaymentBatchStatus.DRAFT, draft.status());
        assertEquals(key.toUpperCase(), draft.sourceKey());
        assertEquals(new BigDecimal("240.00"), draft.totalAmount());
        assertEquals(List.of(first, second), draft.lines().stream()
                .map(ExecutablePaymentBatchLine::paymentProposalId).sorted().toList());
        assertEquals(PaymentProposalReservationStatus.RESERVED, reservation(first));
        assertEquals(draft, workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-REF-" + suffix, " " + key + " ", DATE, List.of(first, second)));

        ExecutablePaymentBatch approved = workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
        assertEquals(ExecutablePaymentBatchStatus.APPROVED, approved.status());
        assertEquals(approved, workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));

        ExecutablePaymentBatch executed = workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
        assertEquals(ExecutablePaymentBatchStatus.EXECUTED, executed.status());
        assertTrue(executed.lines().stream().allMatch(line -> line.payablePaymentId() != null
                && line.paymentJournalId() != null && line.reversalJournalId() == null));
        assertEquals(PaymentProposalReservationStatus.CONSUMED, reservation(first));
        assertEquals(BigDecimal.ZERO.setScale(2), openBalance(executed.lines().getFirst()));
        assertEquals(executed, workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));
        assertEquals(2, paymentCount(key));

        String reversalReference = "pb-rev-" + suffix;
        ExecutablePaymentBatch reversed = workflow.reverseExecutablePaymentBatch(
                ADMIN, ENTITY_ID, draft.id(), reversalReference, DATE, "Supplier paid twice");
        assertEquals(ExecutablePaymentBatchStatus.REVERSED, reversed.status());
        assertTrue(reversed.lines().stream().allMatch(line -> line.reversalJournalId() != null));
        assertEquals(new BigDecimal("120.00"), openBalance(reversed.lines().getFirst()));
        assertEquals(reversed, workflow.reverseExecutablePaymentBatch(
                ADMIN, ENTITY_ID, draft.id(), reversalReference, DATE, "Supplier paid twice"));
        assertThrows(IllegalArgumentException.class, () -> workflow.reverseExecutablePaymentBatch(
                ADMIN, ENTITY_ID, draft.id(), reversalReference, DATE, "A different reason"));
        assertEquals(List.of(ExecutablePaymentBatchStatus.DRAFT, ExecutablePaymentBatchStatus.APPROVED,
                        ExecutablePaymentBatchStatus.EXECUTED, ExecutablePaymentBatchStatus.REVERSED),
                treasury.executablePaymentBatchHistory(VIEWER, ENTITY_ID, draft.id()).stream()
                        .map(event -> event.toStatus()).toList());
    }

    /** Cancellation releases every reservation atomically, is terminal and retries only with the same reason. */
    @Test
    void cancellationReleasesReservationsAndIsTerminal() {
        String key = "PB-CANCEL-" + suffix;
        long first = proposal("C1", supplierId);
        long second = proposal("C2", supplierId);
        ExecutablePaymentBatch draft = workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-CREF-" + suffix, key, DATE, List.of(first, second));
        workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());

        ExecutablePaymentBatch cancelled = workflow.cancelExecutablePaymentBatch(
                ADMIN, ENTITY_ID, draft.id(), "Payment withdrawn");

        assertEquals(ExecutablePaymentBatchStatus.CANCELLED, cancelled.status());
        assertEquals(PaymentProposalReservationStatus.RELEASED, reservation(first));
        assertEquals(PaymentProposalReservationStatus.RELEASED, reservation(second));
        assertEquals(cancelled, workflow.cancelExecutablePaymentBatch(
                ADMIN, ENTITY_ID, draft.id(), "Payment withdrawn"));
        assertThrows(IllegalArgumentException.class, () -> workflow.cancelExecutablePaymentBatch(
                ADMIN, ENTITY_ID, draft.id(), "Another reason"));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));
        assertEquals(cancelled, workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-CREF-" + suffix, key, DATE, List.of(first, second)));
        assertEquals(PaymentProposalReservationStatus.RELEASED, reservation(first));
        long otherBatch = workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID, "PB-CREF2-" + suffix,
                "PB-CANCEL2-" + suffix, DATE, List.of(first)).id();
        assertTrue(otherBatch > 0);
    }

    /** An executed batch cannot be cancelled. */
    @Test
    void executedBatchCannotBeCancelled() {
        ExecutablePaymentBatch executed = executedBatch("EXECANC");
        assertThrows(IllegalArgumentException.class, () -> workflow.cancelExecutablePaymentBatch(
                ADMIN, ENTITY_ID, executed.id(), "Too late"));
        assertEquals(ExecutablePaymentBatchStatus.EXECUTED,
                treasury.executablePaymentBatch(ADMIN, ENTITY_ID, executed.id()).status());
    }

    /** Changed retries, conflicting reservations and bad inputs leave no orphan reservation. */
    @Test
    void conflictingOrInvalidCreateLeavesNoOrphanReservation() {
        long low = proposal("K1", supplierId);
        long high = proposal("K2", supplierId);
        ExecutablePaymentBatch first = workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K1-" + suffix, "PB-K1-" + suffix, DATE, List.of(high));

        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K2-" + suffix, "PB-K2-" + suffix, DATE, List.of(low, high)));
        assertTrue(payables.paymentProposalReservation(ADMIN, ENTITY_ID, low).isEmpty());
        assertEquals(PaymentProposalReservationStatus.RESERVED, reservation(high));
        assertTrue(treasury.executablePaymentBatchBySourceKey(ADMIN, ENTITY_ID, "PB-K2-" + suffix).isEmpty());

        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K1-" + suffix, "PB-K1-" + suffix, DATE.plusDays(1), List.of(high)));
        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K1-" + suffix, "PB-K1-" + suffix, DATE, List.of(high, low)));
        assertEquals(first, treasury.executablePaymentBatch(ADMIN, ENTITY_ID, first.id()));

        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K4-" + suffix, "PB-K4-" + suffix, DATE, List.of(low, low)));
        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K4-" + suffix, "bad key!", DATE, List.of(low)));
        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-K4-" + suffix, "PB-K4-" + suffix, DATE, List.of()));
    }

    /** A failure after the second reservation, the Treasury draft or the audit write rolls creation back. */
    @Test
    void createFailuresRollBackEveryParticipantThenRetrySucceeds() {
        long first = proposal("F1", supplierId);
        long second = proposal("F2", supplierId);
        String key = "PB-FAULT-" + suffix;
        int auditsBefore = auditCount();
        String[][] faults = {{"reservePaymentProposalForBatch", "2"}, {"createExecutablePaymentBatchDraft", "1"},
                {"recordAuditEvent", "1"}};
        for (String[] fault : faults) {
            ExecutablePaymentBatchTestApplication.failAfter(fault[0], Integer.parseInt(fault[1]));
            assertThrows(IllegalStateException.class, () -> workflow.createExecutablePaymentBatch(
                    ADMIN, ENTITY_ID, "PB-FREF-" + suffix, key, DATE, List.of(first, second)));
            assertTrue(payables.paymentProposalReservation(ADMIN, ENTITY_ID, first).isEmpty(), fault[0]);
            assertTrue(payables.paymentProposalReservation(ADMIN, ENTITY_ID, second).isEmpty(), fault[0]);
            assertTrue(treasury.executablePaymentBatchBySourceKey(ADMIN, ENTITY_ID, key).isEmpty(), fault[0]);
            assertEquals(auditsBefore, auditCount(), fault[0]);
        }
        ExecutablePaymentBatch batch = workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-FREF-" + suffix, key, DATE, List.of(first, second));
        assertEquals(ExecutablePaymentBatchStatus.DRAFT, batch.status());
    }

    /** A failure after any execution participant leaves the batch approved with intact reservations. */
    @Test
    void executionFailuresRollBackEveryParticipantThenRetrySucceeds() {
        long first = proposal("X1", supplierId);
        long second = proposal("X2", supplierId);
        ExecutablePaymentBatch draft = workflow.createExecutablePaymentBatch(
                ADMIN, ENTITY_ID, "PB-XREF-" + suffix, "PB-EXEC-" + suffix, DATE, List.of(first, second));
        workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
        int auditsBefore = auditCount();
        String[][] faults = {{"executeReservedPaymentProposal", "1"}, {"executeReservedPaymentProposal", "2"},
                {"recordExecutablePaymentBatchExecution", "1"}, {"recordAuditEvent", "1"}};
        for (String[] fault : faults) {
            ExecutablePaymentBatchTestApplication.failAfter(fault[0], Integer.parseInt(fault[1]));
            assertThrows(IllegalStateException.class,
                    () -> workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));
            ExecutablePaymentBatch unchanged = treasury.executablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
            assertEquals(ExecutablePaymentBatchStatus.APPROVED, unchanged.status(), fault[0] + fault[1]);
            assertTrue(unchanged.lines().stream().allMatch(line -> line.payablePaymentId() == null));
            assertEquals(PaymentProposalReservationStatus.RESERVED, reservation(first));
            assertEquals(PaymentProposalReservationStatus.RESERVED, reservation(second));
            assertEquals(new BigDecimal("120.00"), openBalance(unchanged.lines().getFirst()));
            assertEquals(0, paymentCount("PB-EXEC-" + suffix));
            assertEquals(auditsBefore, auditCount());
        }
        assertEquals(ExecutablePaymentBatchStatus.EXECUTED,
                workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()).status());
    }

    /** A failure after any reversal participant leaves the batch executed and every payment intact. */
    @Test
    void reversalFailuresRollBackEveryParticipantThenRetrySucceeds() {
        ExecutablePaymentBatch executed = executedBatch("REV", 2);
        String[][] faults = {{"reverseExecutedPaymentProposal", "1"}, {"reverseExecutedPaymentProposal", "2"},
                {"recordExecutablePaymentBatchReversal", "1"}, {"recordAuditEvent", "1"}};
        for (String[] fault : faults) {
            ExecutablePaymentBatchTestApplication.failAfter(fault[0], Integer.parseInt(fault[1]));
            assertThrows(IllegalStateException.class, () -> workflow.reverseExecutablePaymentBatch(
                    ADMIN, ENTITY_ID, executed.id(), "PB-REVF-" + suffix, DATE, "Wrong supplier"));
            ExecutablePaymentBatch unchanged = treasury.executablePaymentBatch(ADMIN, ENTITY_ID, executed.id());
            assertEquals(executed, unchanged, fault[0] + fault[1]);
            assertEquals(BigDecimal.ZERO.setScale(2), openBalance(unchanged.lines().getFirst()));
            assertTrue(payables.paymentProposalReversal(ADMIN, ENTITY_ID,
                    unchanged.lines().getFirst().paymentProposalId()).isEmpty());
        }
        assertEquals(ExecutablePaymentBatchStatus.REVERSED, workflow.reverseExecutablePaymentBatch(
                ADMIN, ENTITY_ID, executed.id(), "PB-REVF-" + suffix, DATE, "Wrong supplier").status());
    }

    /** An active statement match rejects the full reversal and leaves every payment untouched. */
    @Test
    void matchedPaymentBlocksReversalWithoutPartialEffects() {
        ExecutablePaymentBatch executed = executedBatch("MATCH");
        long bankId = treasury.createBankAccount(ADMIN, ENTITY_ID, "PB-BANK-" + suffix, "Batch bank " + suffix,
                "EUR", "SIM00PB" + suffix + "0000000001");
        ExecutablePaymentBatchLine line = executed.lines().getFirst();
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                %s,%s,-120.00,EUR,Supplier,%s,EXT-PB-%s
                """.formatted(DATE, DATE, "PB-PAY-" + line.paymentProposalId(), suffix);
        long statementId = treasury.importStatement(ADMIN, ENTITY_ID, bankId, "PB-STMT-" + suffix, DATE,
                new BigDecimal("1000.00"), new BigDecimal("880.00"), csv, "PB-STMT-KEY-" + suffix);
        long statementLineId = treasury.statement(VIEWER, ENTITY_ID, statementId).lines().getFirst().id();
        treasury.matchLines(ADMIN, ENTITY_ID, statementLineId, List.of(new MatchTarget(
                MatchTargetType.PAYABLE_PAYMENT, line.payablePaymentId(), new BigDecimal("120.00"))));

        assertThrows(IllegalArgumentException.class, () -> workflow.reverseExecutablePaymentBatch(
                ADMIN, ENTITY_ID, executed.id(), "PB-MREV-" + suffix, DATE, "Matched payment"));

        assertEquals(executed, treasury.executablePaymentBatch(ADMIN, ENTITY_ID, executed.id()));
        assertTrue(payables.paymentProposalReversal(ADMIN, ENTITY_ID, line.paymentProposalId()).isEmpty());
        assertEquals(BigDecimal.ZERO.setScale(2), openBalance(line));
    }

    /** Concurrent identical creates and executions converge on one batch and one set of payments. */
    @Test
    void concurrentIdenticalCommandsReturnTheSamePersistedState() throws Exception {
        long first = proposal("P1", supplierId);
        String key = "PB-CONC-" + suffix;
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<ExecutablePaymentBatch> a = CompletableFuture.supplyAsync(() ->
                    workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID, "PB-CNREF-" + suffix, key, DATE,
                            List.of(first)), executor);
            CompletableFuture<ExecutablePaymentBatch> b = CompletableFuture.supplyAsync(() ->
                    workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID, "PB-CNREF-" + suffix, key, DATE,
                            List.of(first)), executor);
            ExecutablePaymentBatch created = a.get(30, TimeUnit.SECONDS);
            assertEquals(created, b.get(30, TimeUnit.SECONDS));
            workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, created.id());
            CountDownLatch start = new CountDownLatch(1);
            CompletableFuture<ExecutablePaymentBatch> c = CompletableFuture.supplyAsync(
                    () -> executeAfter(start, created.id()), executor);
            CompletableFuture<ExecutablePaymentBatch> d = CompletableFuture.supplyAsync(
                    () -> executeAfter(start, created.id()), executor);
            start.countDown();
            assertEquals(c.get(30, TimeUnit.SECONDS), d.get(30, TimeUnit.SECONDS));
            assertEquals(1, paymentCount(key));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** Viewers, foreign entities and invalid identifiers are rejected before any write. */
    @Test
    void deniesViewerForeignEntityAndInvalidIdentifiers() {
        long first = proposal("D1", supplierId);
        platform.setViewerEntityAccess(ADMIN, ENTITY_ID, true);
        String otherCode = "PB-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other batch entity", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherCode)).findFirst().orElseThrow().id();

        assertThrows(SecurityException.class, () -> workflow.createExecutablePaymentBatch(
                VIEWER, ENTITY_ID, "PB-DREF-" + suffix, "PB-DENY-" + suffix, DATE, List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(
                ADMIN, otherEntityId, "PB-DREF-" + suffix, "PB-DENY-" + suffix, DATE, List.of(first)));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, 0));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, 9_999_999L));
        assertTrue(payables.paymentProposalReservation(ADMIN, ENTITY_ID, first).isEmpty());
    }

    /** Committed batch, reservation and reversal evidence survive reopening the file-H2 database. */
    @Test
    void evidenceSurvivesFileDatabaseReload() {
        ExecutablePaymentBatch executed = executedBatch("RELOAD");
        ExecutablePaymentBatch reversed = workflow.reverseExecutablePaymentBatch(
                ADMIN, ENTITY_ID, executed.id(), "PB-RELREV-" + suffix, DATE, "Reload check");

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ExecutablePaymentBatchTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl(), "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off").run()) {
            assertEquals(reversed, reloaded.getBean(TreasuryService.class)
                    .executablePaymentBatch(ADMIN, ENTITY_ID, reversed.id()));
            assertTrue(reloaded.getBean(PayablesService.class).paymentProposalReversal(ADMIN, ENTITY_ID,
                    reversed.lines().getFirst().paymentProposalId()).isPresent());
        }
    }

    private ExecutablePaymentBatch executeAfter(CountDownLatch start, long batchId) {
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release concurrent execution requests.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to execute a batch.", exception);
        }
        return workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, batchId);
    }

    private ExecutablePaymentBatch executedBatch(String scenario) {
        return executedBatch(scenario, 1);
    }

    private ExecutablePaymentBatch executedBatch(String scenario, int proposalCount) {
        List<Long> proposals = new java.util.ArrayList<>();
        for (int index = 0; index < proposalCount; index++) {
            proposals.add(proposal(scenario + index, supplierId));
        }
        ExecutablePaymentBatch draft = workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID,
                "PB-" + scenario + "-" + suffix, "PB-" + scenario + "-" + suffix, DATE, proposals);
        workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
        return workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
    }

    private long supplier(String code) {
        return crm.createAccount(ADMIN, ENTITY_ID, "PB-SUP-" + code + suffix, "Batch supplier " + code + suffix,
                AccountType.ORGANIZATION, null, null, "PB-VENDOR-" + code + suffix);
    }

    private long proposal(String scenario, long proposalSupplierId) {
        String invoiceReference = "PB-INV-" + suffix + "-" + scenario;
        long invoiceId = payables.createExpenseInvoice(ADMIN, ENTITY_ID, invoiceReference,
                invoiceReference + "-KEY", proposalSupplierId, DATE, invoiceReference + "-SUP", "EUR",
                "Payment batch workflow test",
                List.of(new ExpenseLineRequest("Office supplies", new BigDecimal("100.00"), taxCategory)));
        payables.submitForApproval(ADMIN, ENTITY_ID, invoiceId, null);
        payables.approve(ADMIN, ENTITY_ID, invoiceId, "Approve payment batch fixture");
        payables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        return payables.createPaymentProposal(ADMIN, ENTITY_ID, "PB-PROP-" + suffix + "-" + scenario,
                "PB-PROP-KEY-" + suffix + "-" + scenario, DATE, proposalSupplierId, List.of(invoiceId));
    }

    private PaymentProposalReservationStatus reservation(long proposalId) {
        return payables.paymentProposalReservation(ADMIN, ENTITY_ID, proposalId).orElseThrow().status();
    }

    private BigDecimal openBalance(ExecutablePaymentBatchLine line) {
        return payables.invoice(ADMIN, ENTITY_ID, line.invoiceIds().getFirst()).openBalance();
    }

    private int paymentCount(String batchSourceKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM treasury_executable_payment_batch_line l "
                + "JOIN treasury_executable_payment_batch b ON b.entity_id = l.entity_id AND b.id = l.batch_id "
                + "WHERE b.entity_id = ? AND b.source_key = ? AND l.payable_payment_id IS NOT NULL",
                Integer.class, ENTITY_ID, batchSourceKey.toUpperCase());
    }

    private int auditCount() {
        return platform.audit(ADMIN).size();
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("payment-batch-workflow").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }
}
