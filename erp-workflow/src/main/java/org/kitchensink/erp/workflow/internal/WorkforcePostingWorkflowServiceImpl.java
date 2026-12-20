// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.WorkflowPostingResult;
import org.kitchensink.erp.workflow.api.WorkflowPostingStatus;
import org.kitchensink.erp.workflow.api.WorkforcePostingSource;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementLine;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforcePayrollLine;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates source-owned Workforce markers with Accounting's public journal API. */
public class WorkforcePostingWorkflowServiceImpl implements WorkforcePostingWorkflowService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final String PAYROLL_SOURCE_TYPE = "WORKFORCE-PAYROLL";
    private static final String REIMBURSEMENT_SOURCE_TYPE = "WF-REIMBURSEMENT";

    private final PlatformService platform;
    private final AccountingService accounting;
    private final WorkforceService workforce;

    /** Creates the Workforce posting coordinator.
     * @param platform entity authorization, functional currency and audit contract
     * @param accounting journal and mapped-account owner
     * @param workforce approved snapshots, posting markers and claim-consumption owner
     */
    public WorkforcePostingWorkflowServiceImpl(PlatformService platform, AccountingService accounting,
                                                WorkforceService workforce) {
        this.platform = Objects.requireNonNull(platform);
        this.accounting = Objects.requireNonNull(accounting);
        this.workforce = Objects.requireNonNull(workforce);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public WorkflowPostingResult postPayrollRun(Actor actor, long entityId, long payrollRunId) {
        LegalEntity entity = authorizeWrite(actor, entityId, payrollRunId);
        WorkforcePayrollRun run = workforce.payrollRun(actor, entityId, payrollRunId);
        requirePayrollIdentity(run, entityId, payrollRunId);
        if (run.status() == WorkforcePayrollStatus.POSTED || run.status() == WorkforcePayrollStatus.REVERSED) {
            WorkforcePayrollRun recorded = workforce.recordPayrollPosting(actor, entityId, payrollRunId,
                    requiredMarker(run.postedJournalId(), "Payroll posting journal"),
                    requiredDate(run.postedOn(), "Payroll posting date"));
            return payrollResult(actor, entity, recorded);
        }
        if (run.status() != WorkforcePayrollStatus.APPROVED) {
            throw new IllegalStateException("Only an approved payroll snapshot can be posted.");
        }

        PayrollAmounts amounts = payrollAmounts(run, workforce.payrollLines(actor, entityId, payrollRunId),
                entity.currency());
        AccountingAccount expense = requireAccount(actor, entityId, AccountRole.PAYROLL_EXPENSE,
                AccountType.EXPENSE);
        AccountingAccount withholding = requireAccount(actor, entityId,
                AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, AccountType.LIABILITY);
        AccountingAccount netPayable = requireAccount(actor, entityId, AccountRole.NET_PAYROLL_PAYABLE,
                AccountType.LIABILITY);
        List<JournalLineRequest> lines = payrollJournalLines(amounts, expense, withholding, netPayable);
        String sourceReference = runSourceReference(run.id());
        long journalId = accounting.postBalanced(actor, entityId, payrollReference(run.id()), PAYROLL_SOURCE_TYPE,
                sourceReference, run.periodEndsOn(), "Payroll run " + run.id() + " posting", lines);
        WorkforcePayrollRun current = workforce.payrollRun(actor, entityId, payrollRunId);
        if (current.status() == WorkforcePayrollStatus.POSTED || current.status() == WorkforcePayrollStatus.REVERSED) {
            WorkforcePayrollRun recorded = workforce.recordPayrollPosting(actor, entityId, payrollRunId,
                    journalId, run.periodEndsOn());
            return payrollResult(actor, entity, recorded);
        }
        requireApprovedPayroll(current, entityId, payrollRunId);
        JournalEntry journal = accounting.journal(actor, entityId, journalId);
        validatePostingJournal(journal, entityId, payrollReference(run.id()), PAYROLL_SOURCE_TYPE, sourceReference,
                run.periodEndsOn(), entity.currency(), JournalStatus.POSTED);
        WorkforcePayrollRun posted = workforce.recordPayrollPosting(actor, entityId, payrollRunId,
                journalId, run.periodEndsOn());
        WorkflowPostingResult result = payrollResult(actor, entity, posted);
        platform.recordAuditEvent(actor, "Workflow posted payroll run " + payrollRunId + " to journal " + journalId
                + " for entity " + entityId);
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public WorkflowPostingResult reversePayrollRun(Actor actor, long entityId, long payrollRunId,
                                                    LocalDate reversedOn, String reason) {
        LegalEntity entity = authorizeWrite(actor, entityId, payrollRunId);
        LocalDate reversalDate = requiredDate(reversedOn, "Payroll reversal date");
        String reversalReason = reversalReason(reason);
        WorkforcePayrollRun run = workforce.payrollRun(actor, entityId, payrollRunId);
        requirePayrollIdentity(run, entityId, payrollRunId);
        if (run.status() == WorkforcePayrollStatus.REVERSED) {
            WorkforcePayrollRun recorded = workforce.recordPayrollReversal(actor, entityId, payrollRunId,
                    requiredMarker(run.reversalJournalId(), "Payroll reversal journal"), reversalDate,
                    reversalReason);
            return payrollResult(actor, entity, recorded);
        }
        if (run.status() != WorkforcePayrollStatus.POSTED) {
            throw new IllegalStateException("Only a posted payroll snapshot can be reversed.");
        }

        long originalJournalId = requiredMarker(run.postedJournalId(), "Payroll posting journal");
        LocalDate postedOn = requiredDate(run.postedOn(), "Payroll posting date");
        String sourceReference = runSourceReference(run.id());
        JournalEntry original = accounting.journal(actor, entityId, originalJournalId);
        if (original.status() != JournalStatus.POSTED && original.status() != JournalStatus.REVERSED) {
            throw new IllegalStateException("Accounting payroll journal is not posted or already reversed.");
        }
        validatePostingJournal(original, entityId, payrollReference(run.id()), PAYROLL_SOURCE_TYPE,
                sourceReference, postedOn, entity.currency(), original.status());
        long reversalJournalId = accounting.reverseJournal(actor, entityId, originalJournalId,
                reversalReference(originalJournalId), reversalDate, reversalReason);
        JournalEntry reversedOriginal = accounting.journal(actor, entityId, originalJournalId);
        JournalEntry reversal = accounting.journal(actor, entityId, reversalJournalId);
        validateReversalJournal(reversedOriginal, reversal, reversalDate, reversalReason, entity.currency());

        WorkforcePayrollRun current = workforce.payrollRun(actor, entityId, payrollRunId);
        if (current.status() == WorkforcePayrollStatus.REVERSED) {
            WorkforcePayrollRun recorded = workforce.recordPayrollReversal(actor, entityId, payrollRunId,
                    reversalJournalId, reversalDate, reversalReason);
            return payrollResult(actor, entity, recorded);
        }
        if (current.status() != WorkforcePayrollStatus.POSTED) {
            throw new IllegalStateException("Payroll source changed before its reversal was recorded.");
        }
        WorkforcePayrollRun reversed = workforce.recordPayrollReversal(actor, entityId, payrollRunId,
                reversalJournalId, reversalDate, reversalReason);
        WorkflowPostingResult result = payrollResult(actor, entity, reversed);
        platform.recordAuditEvent(actor, "Workflow reversed payroll run " + payrollRunId + " with journal "
                + reversalJournalId + " for entity " + entityId);
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public WorkflowPostingResult postExpenseReimbursementRun(Actor actor, long entityId, long reimbursementRunId) {
        LegalEntity entity = authorizeWrite(actor, entityId, reimbursementRunId);
        WorkforceExpenseReimbursementRun run = workforce.expenseReimbursementRun(actor, entityId,
                reimbursementRunId);
        requireReimbursementIdentity(run, entityId, reimbursementRunId);
        if (run.status() == WorkforceExpenseReimbursementStatus.POSTED
                || run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            WorkforceExpenseReimbursementRun recorded = workforce.recordExpenseReimbursementPosting(actor,
                    entityId, reimbursementRunId,
                    requiredMarker(run.postedJournalId(), "Reimbursement posting journal"),
                    requiredDate(run.postedOn(), "Reimbursement posting date"));
            return reimbursementResult(actor, entity, recorded);
        }
        if (run.status() != WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW) {
            throw new IllegalStateException("Only an approved reimbursement snapshot can be posted.");
        }

        BigDecimal total = reimbursementAmount(run,
                workforce.expenseReimbursementLines(actor, entityId, reimbursementRunId), entity.currency());
        AccountingAccount expense = requireAccount(actor, entityId,
                AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE, AccountType.EXPENSE);
        AccountingAccount payable = requireAccount(actor, entityId,
                AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE, AccountType.LIABILITY);
        List<JournalLineRequest> lines = List.of(
                new JournalLineRequest(expense.id(), total, ZERO, null, "Employee reimbursement expense"),
                new JournalLineRequest(payable.id(), ZERO, total, null, "Employee reimbursement payable"));
        String sourceReference = runSourceReference(run.id());
        long journalId = accounting.postBalanced(actor, entityId, reimbursementReference(run.id()),
                REIMBURSEMENT_SOURCE_TYPE, sourceReference, run.periodEndsOn(),
                "Expense reimbursement run " + run.id() + " posting", lines);
        WorkforceExpenseReimbursementRun current = workforce.expenseReimbursementRun(actor, entityId,
                reimbursementRunId);
        if (current.status() == WorkforceExpenseReimbursementStatus.POSTED
                || current.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            WorkforceExpenseReimbursementRun recorded = workforce.recordExpenseReimbursementPosting(actor,
                    entityId, reimbursementRunId, journalId, run.periodEndsOn());
            return reimbursementResult(actor, entity, recorded);
        }
        requireApprovedReimbursement(current, entityId, reimbursementRunId);
        JournalEntry journal = accounting.journal(actor, entityId, journalId);
        validatePostingJournal(journal, entityId, reimbursementReference(run.id()), REIMBURSEMENT_SOURCE_TYPE,
                sourceReference, run.periodEndsOn(), entity.currency(), JournalStatus.POSTED);
        WorkforceExpenseReimbursementRun posted = workforce.recordExpenseReimbursementPosting(actor, entityId,
                reimbursementRunId, journalId, run.periodEndsOn());
        WorkflowPostingResult result = reimbursementResult(actor, entity, posted);
        platform.recordAuditEvent(actor, "Workflow posted reimbursement run " + reimbursementRunId
                + " to journal " + journalId + " for entity " + entityId);
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public WorkflowPostingResult reverseExpenseReimbursementRun(Actor actor, long entityId,
                                                                 long reimbursementRunId,
                                                                 LocalDate reversedOn, String reason) {
        LegalEntity entity = authorizeWrite(actor, entityId, reimbursementRunId);
        LocalDate reversalDate = requiredDate(reversedOn, "Reimbursement reversal date");
        String reversalReason = reversalReason(reason);
        WorkforceExpenseReimbursementRun run = workforce.expenseReimbursementRun(actor, entityId,
                reimbursementRunId);
        requireReimbursementIdentity(run, entityId, reimbursementRunId);
        if (run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            WorkforceExpenseReimbursementRun recorded = workforce.recordExpenseReimbursementReversal(actor,
                    entityId, reimbursementRunId,
                    requiredMarker(run.reversalJournalId(), "Reimbursement reversal journal"), reversalDate,
                    reversalReason);
            return reimbursementResult(actor, entity, recorded);
        }
        if (run.status() != WorkforceExpenseReimbursementStatus.POSTED) {
            throw new IllegalStateException("Only a posted reimbursement snapshot can be reversed.");
        }

        long originalJournalId = requiredMarker(run.postedJournalId(), "Reimbursement posting journal");
        LocalDate postedOn = requiredDate(run.postedOn(), "Reimbursement posting date");
        String sourceReference = runSourceReference(run.id());
        JournalEntry original = accounting.journal(actor, entityId, originalJournalId);
        if (original.status() != JournalStatus.POSTED && original.status() != JournalStatus.REVERSED) {
            throw new IllegalStateException("Accounting reimbursement journal is not posted or already reversed.");
        }
        validatePostingJournal(original, entityId, reimbursementReference(run.id()), REIMBURSEMENT_SOURCE_TYPE,
                sourceReference, postedOn, entity.currency(), original.status());
        long reversalJournalId = accounting.reverseJournal(actor, entityId, originalJournalId,
                reversalReference(originalJournalId), reversalDate, reversalReason);
        JournalEntry reversedOriginal = accounting.journal(actor, entityId, originalJournalId);
        JournalEntry reversal = accounting.journal(actor, entityId, reversalJournalId);
        validateReversalJournal(reversedOriginal, reversal, reversalDate, reversalReason, entity.currency());

        WorkforceExpenseReimbursementRun current = workforce.expenseReimbursementRun(actor, entityId,
                reimbursementRunId);
        if (current.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            WorkforceExpenseReimbursementRun recorded = workforce.recordExpenseReimbursementReversal(actor,
                    entityId, reimbursementRunId, reversalJournalId, reversalDate, reversalReason);
            return reimbursementResult(actor, entity, recorded);
        }
        if (current.status() != WorkforceExpenseReimbursementStatus.POSTED) {
            throw new IllegalStateException("Reimbursement source changed before its reversal was recorded.");
        }
        WorkforceExpenseReimbursementRun reversed = workforce.recordExpenseReimbursementReversal(actor,
                entityId, reimbursementRunId, reversalJournalId, reversalDate, reversalReason);
        WorkflowPostingResult result = reimbursementResult(actor, entity, reversed);
        platform.recordAuditEvent(actor, "Workflow reversed reimbursement run " + reimbursementRunId
                + " with journal " + reversalJournalId + " for entity " + entityId);
        return result;
    }

    private LegalEntity authorizeWrite(Actor actor, long entityId, long sourceId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may post Workforce sources.");
        }
        requirePositive(entityId, "Legal entity");
        requirePositive(sourceId, "Workforce source");
        return platform.legalEntity(actor, entityId);
    }

    private AccountingAccount requireAccount(Actor actor, long entityId, AccountRole role, AccountType expectedType) {
        AccountingAccount account = accounting.requireMappedAccount(actor, entityId, role);
        if (account.type() != expectedType) {
            throw new IllegalStateException("Accounting returned an invalid mapped " + role + " account type.");
        }
        return account;
    }

    private PayrollAmounts payrollAmounts(WorkforcePayrollRun run, List<WorkforcePayrollLine> lines,
                                          String currency) {
        if (run.periodEndsOn() == null || run.currency() == null || !run.currency().equals(currency)
                || lines == null || lines.isEmpty() || lines.size() != run.employeeCount()) {
            throw new IllegalStateException("Payroll snapshot is incomplete or does not match the entity currency.");
        }
        BigDecimal gross = ZERO;
        BigDecimal withholding = ZERO;
        BigDecimal net = ZERO;
        for (WorkforcePayrollLine line : lines) {
            if (line == null || line.runId() != run.id() || line.currency() == null
                    || !line.currency().equals(currency)) {
                throw new IllegalStateException("Payroll line is foreign or does not match the entity currency.");
            }
            BigDecimal lineGross = nonnegativeAmount(line.grossAmount(), "Payroll gross amount");
            BigDecimal lineWithholding = nonnegativeAmount(line.illustrativeWithholding(),
                    "Payroll illustrative withholding");
            BigDecimal lineNet = nonnegativeAmount(line.netAmount(), "Payroll net amount");
            if (lineGross.compareTo(lineWithholding.add(lineNet)) != 0) {
                throw new IllegalStateException("Payroll line amounts do not balance.");
            }
            gross = gross.add(lineGross);
            withholding = withholding.add(lineWithholding);
            net = net.add(lineNet);
        }
        if (gross.compareTo(nonnegativeAmount(run.grossAmount(), "Payroll gross amount")) != 0
                || withholding.compareTo(nonnegativeAmount(run.illustrativeWithholding(),
                "Payroll illustrative withholding")) != 0
                || net.compareTo(nonnegativeAmount(run.netAmount(), "Payroll net amount")) != 0
                || gross.compareTo(withholding.add(net)) != 0 || gross.signum() == 0) {
            throw new IllegalStateException("Payroll run totals do not reconcile to its immutable lines.");
        }
        return new PayrollAmounts(gross, withholding, net);
    }

    private BigDecimal reimbursementAmount(WorkforceExpenseReimbursementRun run,
                                          List<WorkforceExpenseReimbursementLine> lines, String currency) {
        if (run.periodEndsOn() == null || run.currency() == null || !run.currency().equals(currency)
                || lines == null || lines.isEmpty() || lines.size() != run.claimCount()) {
            throw new IllegalStateException("Reimbursement snapshot is incomplete or does not match the entity currency.");
        }
        Set<Long> claimIds = new HashSet<>();
        BigDecimal total = ZERO;
        for (WorkforceExpenseReimbursementLine line : lines) {
            if (line == null || line.entityId() != run.entityId() || line.reimbursementRunId() != run.id()
                    || line.expenseClaimId() < 1 || !claimIds.add(line.expenseClaimId())
                    || line.currency() == null || !line.currency().equals(currency)) {
                throw new IllegalStateException("Reimbursement claim line is foreign or inconsistent.");
            }
            BigDecimal amount = nonnegativeAmount(line.amount(), "Reimbursement claim amount");
            if (amount.signum() == 0) {
                throw new IllegalStateException("Reimbursement claim amount must be positive.");
            }
            total = total.add(amount);
        }
        if (total.compareTo(nonnegativeAmount(run.totalAmount(), "Reimbursement run amount")) != 0
                || total.signum() == 0) {
            throw new IllegalStateException("Reimbursement total does not reconcile to its immutable claims.");
        }
        return total;
    }

    private List<JournalLineRequest> payrollJournalLines(PayrollAmounts amounts, AccountingAccount expense,
                                                         AccountingAccount withholding,
                                                         AccountingAccount netPayable) {
        List<JournalLineRequest> lines = new ArrayList<>();
        if (amounts.gross().signum() > 0) {
            lines.add(new JournalLineRequest(expense.id(), amounts.gross(), ZERO, null, "Payroll gross expense"));
        }
        if (amounts.withholding().signum() > 0) {
            lines.add(new JournalLineRequest(withholding.id(), ZERO, amounts.withholding(), null,
                    "Illustrative payroll withholding; not tax"));
        }
        if (amounts.net().signum() > 0) {
            lines.add(new JournalLineRequest(netPayable.id(), ZERO, amounts.net(), null, "Net payroll payable"));
        }
        return List.copyOf(lines);
    }

    private WorkflowPostingResult payrollResult(Actor actor, LegalEntity entity, WorkforcePayrollRun run) {
        requirePayrollIdentity(run, entity.id(), run.id());
        long journalId = requiredMarker(run.postedJournalId(), "Payroll posting journal");
        LocalDate postedOn = requiredDate(run.postedOn(), "Payroll posting date");
        if (!postedOn.equals(run.periodEndsOn())) {
            throw new IllegalStateException("Payroll posting date does not match the source snapshot.");
        }
        String sourceReference = runSourceReference(run.id());
        JournalStatus expectedStatus;
        WorkflowPostingStatus status;
        if (run.status() == WorkforcePayrollStatus.POSTED) {
            expectedStatus = JournalStatus.POSTED;
            status = WorkflowPostingStatus.POSTED;
            if (run.reversalJournalId() != null || run.reversedOn() != null || run.reversalReason() != null) {
                throw new IllegalStateException("Posted payroll source contains incomplete reversal evidence.");
            }
        } else if (run.status() == WorkforcePayrollStatus.REVERSED) {
            expectedStatus = JournalStatus.REVERSED;
            status = WorkflowPostingStatus.REVERSED;
        } else {
            throw new IllegalStateException("Payroll source has no durable posting marker.");
        }
        JournalEntry original = accounting.journal(actor, entity.id(), journalId);
        validatePostingJournal(original, entity.id(), payrollReference(run.id()), PAYROLL_SOURCE_TYPE,
                sourceReference, postedOn, entity.currency(), expectedStatus);
        if (status == WorkflowPostingStatus.POSTED) {
            return new WorkflowPostingResult(WorkforcePostingSource.PAYROLL, entity.id(), run.id(), sourceReference,
                    journalId, postedOn, entity.currency(), status, null, null, null);
        }
        long reversalId = requiredMarker(run.reversalJournalId(), "Payroll reversal journal");
        LocalDate reversedOn = requiredDate(run.reversedOn(), "Payroll reversal date");
        String reason = reversalReason(run.reversalReason());
        JournalEntry reversal = accounting.journal(actor, entity.id(), reversalId);
        validateReversalJournal(original, reversal, reversedOn, reason, entity.currency());
        return new WorkflowPostingResult(WorkforcePostingSource.PAYROLL, entity.id(), run.id(), sourceReference,
                journalId, postedOn, entity.currency(), status, reversalId, reversedOn, reason);
    }

    private WorkflowPostingResult reimbursementResult(Actor actor, LegalEntity entity,
                                                      WorkforceExpenseReimbursementRun run) {
        requireReimbursementIdentity(run, entity.id(), run.id());
        long journalId = requiredMarker(run.postedJournalId(), "Reimbursement posting journal");
        LocalDate postedOn = requiredDate(run.postedOn(), "Reimbursement posting date");
        if (!postedOn.equals(run.periodEndsOn())) {
            throw new IllegalStateException("Reimbursement posting date does not match the source snapshot.");
        }
        String sourceReference = runSourceReference(run.id());
        JournalStatus expectedStatus;
        WorkflowPostingStatus status;
        if (run.status() == WorkforceExpenseReimbursementStatus.POSTED) {
            expectedStatus = JournalStatus.POSTED;
            status = WorkflowPostingStatus.POSTED;
            if (run.reversalJournalId() != null || run.reversedOn() != null || run.reversalReason() != null) {
                throw new IllegalStateException("Posted reimbursement source contains incomplete reversal evidence.");
            }
        } else if (run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            expectedStatus = JournalStatus.REVERSED;
            status = WorkflowPostingStatus.REVERSED;
        } else {
            throw new IllegalStateException("Reimbursement source has no durable posting marker.");
        }
        JournalEntry original = accounting.journal(actor, entity.id(), journalId);
        validatePostingJournal(original, entity.id(), reimbursementReference(run.id()), REIMBURSEMENT_SOURCE_TYPE,
                sourceReference, postedOn, entity.currency(), expectedStatus);
        if (status == WorkflowPostingStatus.POSTED) {
            return new WorkflowPostingResult(WorkforcePostingSource.EXPENSE_REIMBURSEMENT, entity.id(), run.id(),
                    sourceReference, journalId, postedOn, entity.currency(), status, null, null, null);
        }
        long reversalId = requiredMarker(run.reversalJournalId(), "Reimbursement reversal journal");
        LocalDate reversedOn = requiredDate(run.reversedOn(), "Reimbursement reversal date");
        String reason = reversalReason(run.reversalReason());
        JournalEntry reversal = accounting.journal(actor, entity.id(), reversalId);
        validateReversalJournal(original, reversal, reversedOn, reason, entity.currency());
        return new WorkflowPostingResult(WorkforcePostingSource.EXPENSE_REIMBURSEMENT, entity.id(), run.id(),
                sourceReference, journalId, postedOn, entity.currency(), status, reversalId, reversedOn, reason);
    }

    private void validatePostingJournal(JournalEntry journal, long entityId, String reference, String sourceType,
                                       String sourceReference, LocalDate postedOn, String currency,
                                       JournalStatus expectedStatus) {
        if (journal == null || journal.entityId() != entityId || !reference.equals(journal.reference())
                || !sourceType.equals(journal.sourceType())
                || !sourceReference.equals(journal.sourceReference()) || !postedOn.equals(journal.journalDate())
                || !currency.equals(journal.currency()) || journal.status() != expectedStatus) {
            throw new IllegalStateException("Accounting returned a journal that does not match the Workforce source.");
        }
    }

    private void validateReversalJournal(JournalEntry original, JournalEntry reversal, LocalDate reversedOn,
                                         String reason, String currency) {
        if (original == null || reversal == null) {
            throw new IllegalStateException("Accounting did not return both linked reversal journals.");
        }
        String expectedDescription = "Reversal of " + original.reference() + ": " + reason;
        if (original.status() != JournalStatus.REVERSED || !Objects.equals(original.reversedById(), reversal.id())
                || reversal.entityId() != original.entityId() || reversal.status() != JournalStatus.POSTED
                || !Objects.equals(reversal.reversalOfId(), original.id())
                || !reversal.reference().equals(reversalReference(original.id()))
                || !"REVERSAL".equals(reversal.sourceType())
                || !("JOURNAL-" + original.id()).equals(reversal.sourceReference())
                || !reversedOn.equals(reversal.journalDate()) || !expectedDescription.equals(reversal.description())
                || !currency.equals(reversal.currency())) {
            throw new IllegalStateException("Accounting returned a reversal that does not match its Workforce source.");
        }
    }

    private static void requirePayrollIdentity(WorkforcePayrollRun run, long entityId, long payrollRunId) {
        if (run == null || run.id() != payrollRunId || run.entityId() != entityId) {
            throw new IllegalStateException("Workforce returned a foreign payroll source.");
        }
    }

    private static void requireReimbursementIdentity(WorkforceExpenseReimbursementRun run, long entityId,
                                                     long reimbursementRunId) {
        if (run == null || run.id() != reimbursementRunId || run.entityId() != entityId) {
            throw new IllegalStateException("Workforce returned a foreign reimbursement source.");
        }
    }

    private static void requireApprovedPayroll(WorkforcePayrollRun run, long entityId, long payrollRunId) {
        requirePayrollIdentity(run, entityId, payrollRunId);
        if (run.status() != WorkforcePayrollStatus.APPROVED) {
            throw new IllegalStateException("Payroll source changed before its posting was recorded.");
        }
    }

    private static void requireApprovedReimbursement(WorkforceExpenseReimbursementRun run, long entityId,
                                                     long reimbursementRunId) {
        requireReimbursementIdentity(run, entityId, reimbursementRunId);
        if (run.status() != WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW) {
            throw new IllegalStateException("Reimbursement source changed before its posting was recorded.");
        }
    }

    private static BigDecimal nonnegativeAmount(BigDecimal amount, String field) {
        if (amount == null || amount.signum() < 0 || amount.scale() > 2) {
            throw new IllegalStateException(field + " must be a nonnegative two-decimal snapshot amount.");
        }
        return amount;
    }

    private static long requiredMarker(Long value, String field) {
        if (value == null || value < 1) {
            throw new IllegalStateException(field + " is missing from the Workforce source.");
        }
        return value;
    }

    private static LocalDate requiredDate(LocalDate value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required.");
        }
        return value;
    }

    private static String reversalReason(String value) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > 240) {
            throw new IllegalArgumentException("Reversal reason must contain 1 through 240 characters.");
        }
        return normalized;
    }

    private static String runSourceReference(long runId) {
        requirePositive(runId, "Workforce run");
        String reference = "RUN:" + runId;
        if (reference.length() > 80) {
            throw new IllegalArgumentException("Workforce source reference exceeds Accounting's limit.");
        }
        return reference;
    }

    static String payrollReference(long runId) {
        return journalReference("WP", runId);
    }

    static String reimbursementReference(long runId) {
        return journalReference("WR", runId);
    }

    static String reversalReference(long journalId) {
        return journalReference("WX", journalId);
    }

    private static String journalReference(String prefix, long id) {
        requirePositive(id, "Journal reference source");
        String reference = prefix + Long.toString(id, 36).toUpperCase(Locale.ROOT);
        if (reference.length() > 20) {
            throw new IllegalArgumentException("Generated Accounting reference exceeds its 20-character limit.");
        }
        return reference;
    }

    private static void requirePositive(long value, String field) {
        if (value < 1) {
            throw new IllegalArgumentException(field + " identifier must be positive.");
        }
    }

    private record PayrollAmounts(BigDecimal gross, BigDecimal withholding, BigDecimal net) {}
}