// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentReversal;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalReservationStatus;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatch;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchHistory;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.WorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Exercises the executable payment-batch lifecycle through the packaged application's Workflow,
 * Treasury, Payables and Accounting public APIs on a file-backed H2 database that is restarted.
 */
class ExecutablePaymentBatchWorkflowIT {
    private static final long ENTITY_ID = 1;
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal GROSS = new BigDecimal("120.00");
    private static final String TAX_CATEGORY = "KSPB2-VAT20";
    private static final String PAID_KEY = "KSPB2-PAID";
    private static final String CANCEL_KEY = "KSPB2-CANCEL";
    private static final String MATCHED_KEY = "KSPB2-MATCHED";
    private static final String REVERSAL_REFERENCE = "KSPB2-REVERSAL";
    private static final String REVERSAL_REASON = "Duplicate supplier settlement";

    /** Runs create/approve/execute, cancellation and matched-reversal rejection, then reverses after restart. */
    @Test
    void paymentBatchLifecycleIsAtomicIdempotentAndDurableAcrossRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("executable-payment-batch").toAbsolutePath();
        ExecutablePaymentBatch paid;
        ExecutablePaymentBatch cancelled;
        ExecutablePaymentBatch matched;
        long cancelledProposalId;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            PricingService pricing = context.getBean(PricingService.class);
            PayablesService payables = context.getBean(PayablesService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            TreasuryService treasury = context.getBean(TreasuryService.class);
            WorkflowService workflow = context.getBean(WorkflowService.class);

            if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("FY30"))) {
                platform.createFiscalPeriod(ADMIN, ENTITY_ID, "FY30", LocalDate.of(2030, 1, 1),
                        LocalDate.of(2030, 12, 31));
            }
            platform.setViewerEntityAccess(ADMIN, ENTITY_ID, true);
            platform.createLegalEntity(ADMIN, "KSPB2-OTHER", "Payment batch isolation entity", "EUR");
            long otherEntityId = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("KSPB2-OTHER")).findFirst().orElseThrow().id();
            pricing.createTaxCategory(ADMIN, ENTITY_ID, TAX_CATEGORY, "Exclusive 20 percent VAT");
            pricing.createTaxRule(ADMIN, ENTITY_ID, TAX_CATEGORY, new BigDecimal("20"), false,
                    LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
            payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
            long firstSupplierId = supplier(crm, "A");
            long secondSupplierId = supplier(crm, "B");

            long firstProposalId = proposal(payables, "P1", firstSupplierId);
            long secondProposalId = proposal(payables, "P2", secondSupplierId);
            cancelledProposalId = proposal(payables, "C1", firstSupplierId);
            long matchedProposalId = proposal(payables, "M1", secondSupplierId);

            assertThrows(SecurityException.class, () -> workflow.createExecutablePaymentBatch(VIEWER, ENTITY_ID,
                    "KSPB2-DENIED", PAID_KEY, DATE, List.of(firstProposalId, secondProposalId)));
            assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(ADMIN,
                    otherEntityId, "KSPB2-FOREIGN", PAID_KEY, DATE, List.of(firstProposalId)));
            assertTrue(payables.paymentProposalReservation(ADMIN, ENTITY_ID, firstProposalId).isEmpty());
            assertTrue(treasury.executablePaymentBatchBySourceKey(ADMIN, ENTITY_ID, PAID_KEY).isEmpty());

            ExecutablePaymentBatch draft = workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID,
                    "KSPB2-PAID-REF", PAID_KEY, DATE, List.of(secondProposalId, firstProposalId));
            assertEquals(ExecutablePaymentBatchStatus.DRAFT, draft.status());
            assertEquals("EUR", draft.currency());
            assertEquals(new BigDecimal("240.00"), draft.totalAmount());
            assertEquals(List.of(firstProposalId, secondProposalId), proposalIds(draft));
            assertEquals(PaymentProposalReservationStatus.RESERVED,
                    reservation(payables, firstProposalId));
            assertEquals(draft, workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID,
                    "KSPB2-PAID-REF", PAID_KEY.toLowerCase(), DATE, List.of(firstProposalId, secondProposalId)));
            assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(ADMIN,
                    ENTITY_ID, "KSPB2-PAID-REF", PAID_KEY, DATE.plusDays(1),
                    List.of(firstProposalId, secondProposalId)));
            assertThrows(IllegalArgumentException.class, () -> workflow.createExecutablePaymentBatch(ADMIN,
                    ENTITY_ID, "KSPB2-STEAL", "KSPB2-STEAL", DATE, List.of(cancelledProposalId, firstProposalId)));
            assertTrue(payables.paymentProposalReservation(ADMIN, ENTITY_ID, cancelledProposalId).isEmpty());

            assertThrows(IllegalArgumentException.class,
                    () -> workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));
            assertThrows(SecurityException.class,
                    () -> workflow.approveExecutablePaymentBatch(VIEWER, ENTITY_ID, draft.id()));
            ExecutablePaymentBatch approved = workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
            assertEquals(ExecutablePaymentBatchStatus.APPROVED, approved.status());
            assertEquals(approved, workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));
            assertThrows(IllegalArgumentException.class,
                    () -> workflow.executeExecutablePaymentBatch(ADMIN, otherEntityId, draft.id()));
            assertEquals(GROSS, payables.invoice(ADMIN, ENTITY_ID, firstInvoice(approved)).openBalance());

            paid = workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id());
            assertEquals(ExecutablePaymentBatchStatus.EXECUTED, paid.status());
            assertEquals(paid, workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, draft.id()));
            assertExecutedEvidence(payables, accounting, paid);

            ExecutablePaymentBatch toCancel = workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID,
                    "KSPB2-CANCEL-REF", CANCEL_KEY, DATE, List.of(cancelledProposalId));
            cancelled = workflow.cancelExecutablePaymentBatch(ADMIN, ENTITY_ID, toCancel.id(), "Supplier on hold");
            assertEquals(ExecutablePaymentBatchStatus.CANCELLED, cancelled.status());
            assertEquals(PaymentProposalReservationStatus.RELEASED,
                    reservation(payables, cancelledProposalId));
            assertEquals(cancelled, workflow.cancelExecutablePaymentBatch(
                    ADMIN, ENTITY_ID, toCancel.id(), "Supplier on hold"));
            assertThrows(IllegalArgumentException.class, () -> workflow.cancelExecutablePaymentBatch(
                    ADMIN, ENTITY_ID, toCancel.id(), "Different reason"));
            assertThrows(IllegalArgumentException.class,
                    () -> workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, toCancel.id()));
            assertThrows(IllegalArgumentException.class, () -> workflow.cancelExecutablePaymentBatch(
                    ADMIN, ENTITY_ID, paid.id(), "Too late"));
            assertEquals(GROSS, payables.invoice(ADMIN, ENTITY_ID, firstInvoice(cancelled)).openBalance());

            ExecutablePaymentBatch matchedDraft = workflow.createExecutablePaymentBatch(ADMIN, ENTITY_ID,
                    "KSPB2-MATCHED-REF", MATCHED_KEY, DATE, List.of(matchedProposalId));
            workflow.approveExecutablePaymentBatch(ADMIN, ENTITY_ID, matchedDraft.id());
            matched = workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, matchedDraft.id());
            ExecutablePaymentBatchLine matchedLine = matched.lines().getFirst();
            long bankId = treasury.createBankAccount(ADMIN, ENTITY_ID, "KSPB2-BANK", "Payment batch bank",
                    "EUR", "SIM00KSPB20000000001");
            String csv = """
                    bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                    %s,%s,-120.00,EUR,Supplier B,KSPB2-MATCHED-PAYMENT,KSPB2-EXT-1
                    """.formatted(DATE, DATE);
            long statementId = treasury.importStatement(ADMIN, ENTITY_ID, bankId, "KSPB2-STATEMENT", DATE,
                    new BigDecimal("1000.00"), new BigDecimal("880.00"), csv, "KSPB2-STATEMENT-KEY");
            long statementLineId = treasury.statement(ADMIN, ENTITY_ID, statementId).lines().getFirst().id();
            treasury.matchLines(ADMIN, ENTITY_ID, statementLineId, List.of(new MatchTarget(
                    MatchTargetType.PAYABLE_PAYMENT, matchedLine.payablePaymentId(), GROSS)));
            assertThrows(IllegalArgumentException.class, () -> workflow.reverseExecutablePaymentBatch(ADMIN,
                    ENTITY_ID, matched.id(), "KSPB2-MATCHED-REV", DATE, "Matched payment"));
            assertEquals(matched, treasury.executablePaymentBatch(ADMIN, ENTITY_ID, matched.id()));
            assertTrue(payables.paymentProposalReversal(ADMIN, ENTITY_ID, matchedProposalId).isEmpty());
            assertEquals(JournalStatus.POSTED,
                    accounting.journal(ADMIN, ENTITY_ID, matchedLine.paymentJournalId()).status());
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            PayablesService payables = context.getBean(PayablesService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            TreasuryService treasury = context.getBean(TreasuryService.class);
            WorkflowService workflow = context.getBean(WorkflowService.class);

            assertEquals(paid, treasury.executablePaymentBatch(VIEWER, ENTITY_ID, paid.id()));
            assertEquals(cancelled, treasury.executablePaymentBatch(VIEWER, ENTITY_ID, cancelled.id()));
            assertEquals(matched, treasury.executablePaymentBatch(VIEWER, ENTITY_ID, matched.id()));
            assertEquals(List.of(ExecutablePaymentBatchStatus.DRAFT, ExecutablePaymentBatchStatus.APPROVED,
                    ExecutablePaymentBatchStatus.EXECUTED), history(treasury, paid));
            assertEquals(List.of(ExecutablePaymentBatchStatus.DRAFT, ExecutablePaymentBatchStatus.CANCELLED),
                    history(treasury, cancelled));
            assertEquals(PaymentProposalReservationStatus.RELEASED,
                    reservation(payables, cancelledProposalId));
            assertExecutedEvidence(payables, accounting, paid);
            assertEquals(paid, workflow.executeExecutablePaymentBatch(ADMIN, ENTITY_ID, paid.id()));

            assertThrows(SecurityException.class, () -> workflow.reverseExecutablePaymentBatch(VIEWER,
                    ENTITY_ID, paid.id(), REVERSAL_REFERENCE, DATE, REVERSAL_REASON));
            ExecutablePaymentBatch reversed = workflow.reverseExecutablePaymentBatch(ADMIN, ENTITY_ID, paid.id(),
                    REVERSAL_REFERENCE, DATE, REVERSAL_REASON);
            assertEquals(ExecutablePaymentBatchStatus.REVERSED, reversed.status());
            assertEquals(REVERSAL_REFERENCE, reversed.reversalReference());
            assertEquals(reversed, workflow.reverseExecutablePaymentBatch(ADMIN, ENTITY_ID, paid.id(),
                    REVERSAL_REFERENCE, DATE, REVERSAL_REASON));
            assertThrows(IllegalArgumentException.class, () -> workflow.reverseExecutablePaymentBatch(ADMIN,
                    ENTITY_ID, paid.id(), REVERSAL_REFERENCE, DATE, "Changed reason"));
            assertReversedEvidence(payables, accounting, paid, reversed);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            PayablesService payables = context.getBean(PayablesService.class);
            AccountingService accounting = context.getBean(AccountingService.class);
            TreasuryService treasury = context.getBean(TreasuryService.class);

            ExecutablePaymentBatch reversed = treasury.executablePaymentBatch(VIEWER, ENTITY_ID, paid.id());
            assertEquals(ExecutablePaymentBatchStatus.REVERSED, reversed.status());
            assertEquals(List.of(ExecutablePaymentBatchStatus.DRAFT, ExecutablePaymentBatchStatus.APPROVED,
                    ExecutablePaymentBatchStatus.EXECUTED, ExecutablePaymentBatchStatus.REVERSED),
                    history(treasury, paid));
            assertReversedEvidence(payables, accounting, paid, reversed);
            assertEquals(matched, treasury.executablePaymentBatch(VIEWER, ENTITY_ID, matched.id()));
        }
    }

    /** Verifies every executed line against its Payables payment, proposal, reservation and posted journal. */
    private static void assertExecutedEvidence(PayablesService payables, AccountingService accounting,
                                               ExecutablePaymentBatch batch) {
        for (ExecutablePaymentBatchLine line : batch.lines()) {
            PayablePayment payment = payables.payment(ADMIN, ENTITY_ID, line.payablePaymentId());
            assertEquals(line.supplierId(), payment.supplierId());
            assertEquals(GROSS, payment.amount());
            assertEquals(GROSS, payment.allocatedAmount());
            assertEquals(DATE, payment.paymentDate());
            assertEquals(line.paymentJournalId(), payment.journalId());
            assertEquals(line.payablePaymentId(),
                    payables.paymentProposal(ADMIN, ENTITY_ID, line.paymentProposalId()).paymentId());
            assertEquals(PaymentProposalReservationStatus.CONSUMED,
                    reservation(payables, line.paymentProposalId()));
            assertNull(line.reversalJournalId());
            assertEquals(ZERO, payables.invoice(ADMIN, ENTITY_ID, line.invoiceIds().getFirst()).openBalance());
            JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, line.paymentJournalId());
            assertEquals(JournalStatus.POSTED, journal.status());
            assertNull(journal.reversedById());
        }
    }

    /** Verifies each reversed line against Payables reversal evidence and linked Accounting journals. */
    private static void assertReversedEvidence(PayablesService payables, AccountingService accounting,
                                               ExecutablePaymentBatch executed, ExecutablePaymentBatch reversed) {
        assertEquals(proposalIds(executed), proposalIds(reversed));
        for (ExecutablePaymentBatchLine line : reversed.lines()) {
            PayablePaymentReversal reversal = payables.paymentProposalReversal(
                    ADMIN, ENTITY_ID, line.paymentProposalId()).orElseThrow();
            assertEquals(line.payablePaymentId(), reversal.payablePaymentId());
            assertEquals(line.paymentJournalId(), reversal.originalJournalId());
            assertEquals(line.reversalJournalId(), reversal.reversalJournalId());
            assertEquals(DATE, reversal.reversalDate());
            assertEquals(PaymentProposalStatus.REVERSED,
                    payables.paymentProposal(ADMIN, ENTITY_ID, line.paymentProposalId()).status());
            assertEquals(GROSS, payables.invoice(ADMIN, ENTITY_ID, line.invoiceIds().getFirst()).openBalance());
            JournalEntry original = accounting.journal(ADMIN, ENTITY_ID, line.paymentJournalId());
            JournalEntry reversalJournal = accounting.journal(ADMIN, ENTITY_ID, line.reversalJournalId());
            assertEquals(JournalStatus.REVERSED, original.status());
            assertEquals(line.reversalJournalId(), original.reversedById());
            assertEquals(line.paymentJournalId(), reversalJournal.reversalOfId());
        }
    }

    private static long supplier(CrmService crm, String code) {
        return crm.createAccount(ADMIN, ENTITY_ID, "KSPB2-SUPPLIER-" + code, "Batch supplier " + code,
                AccountType.ORGANIZATION, null, null, "KSPB2-VENDOR-" + code);
    }

    /** Posts one 100.00 + 20% tax invoice and proposes it for payment. */
    private static long proposal(PayablesService payables, String scenario, long supplierId) {
        String reference = "KSPB2-INV-" + scenario;
        long invoiceId = payables.createExpenseInvoice(ADMIN, ENTITY_ID, reference, reference + "-KEY",
                supplierId, DATE, reference + "-SUP", "EUR", "Payment batch acceptance",
                List.of(new ExpenseLineRequest("Office supplies", new BigDecimal("100.00"), TAX_CATEGORY)));
        payables.submitForApproval(ADMIN, ENTITY_ID, invoiceId, null);
        payables.approve(ADMIN, ENTITY_ID, invoiceId, "Approve payment batch acceptance invoice");
        payables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        return payables.createPaymentProposal(ADMIN, ENTITY_ID, "KSPB2-PROP-" + scenario,
                "KSPB2-PROP-KEY-" + scenario, DATE, supplierId, List.of(invoiceId));
    }

    private static PaymentProposalReservationStatus reservation(PayablesService payables, long proposalId) {
        return payables.paymentProposalReservation(ADMIN, ENTITY_ID, proposalId).orElseThrow().status();
    }

    private static List<Long> proposalIds(ExecutablePaymentBatch batch) {
        return batch.lines().stream().map(ExecutablePaymentBatchLine::paymentProposalId).sorted().toList();
    }

    private static long firstInvoice(ExecutablePaymentBatch batch) {
        return batch.lines().getFirst().invoiceIds().getFirst();
    }

    private static List<ExecutablePaymentBatchStatus> history(TreasuryService treasury,
                                                              ExecutablePaymentBatch batch) {
        return treasury.executablePaymentBatchHistory(VIEWER, ENTITY_ID, batch.id()).stream()
                .map(ExecutablePaymentBatchHistory::toStatus).toList();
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
}
