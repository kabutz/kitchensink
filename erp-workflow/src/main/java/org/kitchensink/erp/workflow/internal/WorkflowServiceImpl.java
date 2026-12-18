// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentReversal;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalReservation;
import org.kitchensink.erp.payables.api.PaymentProposalReservationStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatch;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.WorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates Treasury batch state with Payables reservations, payments and reversals in one transaction. */
public class WorkflowServiceImpl implements WorkflowService {
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]*");
    private static final String RESERVATION_PREFIX = "TREASURY-PB-";
    private static final int MAX_SOURCE_KEY = 60;
    private static final int MAX_REVERSAL_REFERENCE = 40;
    private static final int MAX_PROPOSALS = 50;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final PayablesService payables;
    private final TreasuryService treasury;

    /** Creates the payment-batch coordinator.
     * @param jdbc shared transaction-aware JDBC access used only for the entity serialization lock
     * @param platform entity authorization and audit trail
     * @param payables owner of reservations, payments and reversals
     * @param treasury owner of executable batch state and results
     */
    public WorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform, PayablesService payables,
                               TreasuryService treasury) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.payables = Objects.requireNonNull(payables);
        this.treasury = Objects.requireNonNull(treasury);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ExecutablePaymentBatch createExecutablePaymentBatch(Actor actor, long entityId, String reference,
                                                               String sourceKey, LocalDate paymentDate,
                                                               List<Long> paymentProposalIds) {
        begin(actor, entityId);
        String key = normalize(sourceKey, MAX_SOURCE_KEY, "Batch source key");
        List<Long> proposalIds = canonicalProposals(paymentProposalIds);
        if (treasury.executablePaymentBatchBySourceKey(actor, entityId, key).isPresent()) {
            return treasury.createExecutablePaymentBatchDraft(actor, entityId, reference, key, paymentDate,
                    proposalIds);
        }
        String reservationReference = RESERVATION_PREFIX + key;
        for (long proposalId : proposalIds) {
            payables.reservePaymentProposalForBatch(actor, entityId, proposalId, reservationReference);
        }
        for (long proposalId : proposalIds) {
            PaymentProposalReservation reservation = payables.paymentProposalReservation(actor, entityId, proposalId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment proposal reservation is missing."));
            if (reservation.status() != PaymentProposalReservationStatus.RESERVED
                    || !reservationReference.equals(reservation.reservationReference())) {
                throw new IllegalArgumentException("Payment proposal reservation does not match the batch.");
            }
        }
        ExecutablePaymentBatch batch = treasury.createExecutablePaymentBatchDraft(actor, entityId, reference, key,
                paymentDate, proposalIds);
        audit(actor, "Executable payment batch " + batch.id() + " created from " + proposalIds.size()
                + " proposal(s)");
        return batch;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ExecutablePaymentBatch approveExecutablePaymentBatch(Actor actor, long entityId, long batchId) {
        begin(actor, entityId);
        ExecutablePaymentBatch before = batch(actor, entityId, batchId);
        ExecutablePaymentBatch approved = treasury.approveExecutablePaymentBatch(actor, entityId, batchId);
        if (before.status() == ExecutablePaymentBatchStatus.DRAFT) {
            audit(actor, "Executable payment batch " + batchId + " approved");
        }
        return approved;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ExecutablePaymentBatch cancelExecutablePaymentBatch(Actor actor, long entityId, long batchId,
                                                               String reason) {
        begin(actor, entityId);
        ExecutablePaymentBatch before = batch(actor, entityId, batchId);
        ExecutablePaymentBatch cancelled = treasury.cancelExecutablePaymentBatch(actor, entityId, batchId, reason);
        if (before.status() == ExecutablePaymentBatchStatus.CANCELLED) {
            return cancelled;
        }
        for (ExecutablePaymentBatchLine line : sorted(before)) {
            payables.releasePaymentProposalReservation(actor, entityId, line.paymentProposalId(),
                    reservationReference(before), reason);
        }
        audit(actor, "Executable payment batch " + batchId + " cancelled");
        return cancelled;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ExecutablePaymentBatch executeExecutablePaymentBatch(Actor actor, long entityId, long batchId) {
        begin(actor, entityId);
        ExecutablePaymentBatch before = batch(actor, entityId, batchId);
        if (before.status() == ExecutablePaymentBatchStatus.EXECUTED) {
            return before;
        }
        if (before.status() != ExecutablePaymentBatchStatus.APPROVED) {
            throw new IllegalArgumentException("Only an approved executable batch can be executed.");
        }
        List<ExecutablePaymentBatchLine> results = new ArrayList<>();
        for (ExecutablePaymentBatchLine line : sorted(before)) {
            PayablePayment payment = payables.executeReservedPaymentProposal(actor, entityId,
                    line.paymentProposalId(), reservationReference(before), before.paymentDate());
            if (payment.journalId() == null) {
                throw new IllegalStateException("Payables returned an unposted payment for a batch proposal.");
            }
            results.add(new ExecutablePaymentBatchLine(line.paymentProposalId(), line.supplierId(),
                    line.invoiceIds(), line.amount(), line.currency(), payment.id(), payment.journalId(), null));
        }
        ExecutablePaymentBatch executed = treasury.recordExecutablePaymentBatchExecution(actor, entityId,
                batchId, results);
        audit(actor, "Executable payment batch " + batchId + " executed");
        return executed;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ExecutablePaymentBatch reverseExecutablePaymentBatch(Actor actor, long entityId, long batchId,
                                                                String reversalReference, LocalDate reversalDate,
                                                                String reason) {
        begin(actor, entityId);
        String reference = normalize(reversalReference, MAX_REVERSAL_REFERENCE, "Batch reversal reference");
        if (reversalDate == null || reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reversal date and reason are required.");
        }
        ExecutablePaymentBatch before = batch(actor, entityId, batchId);
        if (before.status() == ExecutablePaymentBatchStatus.REVERSED) {
            return treasury.recordExecutablePaymentBatchReversal(actor, entityId, batchId, reference,
                    reversalDate, reason, before.lines());
        }
        if (before.status() != ExecutablePaymentBatchStatus.EXECUTED) {
            throw new IllegalArgumentException("Only an executed executable batch can be reversed.");
        }
        List<ExecutablePaymentBatchLine> results = new ArrayList<>();
        for (ExecutablePaymentBatchLine line : sorted(before)) {
            PayablePaymentReversal reversal = payables.reverseExecutedPaymentProposal(actor, entityId,
                    line.paymentProposalId(), line.payablePaymentId(), reservationReference(before),
                    reversalDate, reason);
            results.add(new ExecutablePaymentBatchLine(line.paymentProposalId(), line.supplierId(),
                    line.invoiceIds(), line.amount(), line.currency(), line.payablePaymentId(),
                    line.paymentJournalId(), reversal.reversalJournalId()));
        }
        ExecutablePaymentBatch reversed = treasury.recordExecutablePaymentBatchReversal(actor, entityId,
                batchId, reference, reversalDate, reason, results);
        audit(actor, "Executable payment batch " + batchId + " reversed");
        return reversed;
    }

    /** Authorizes the administrator and serializes same-entity batch commands on the shared entity row lock. */
    private void begin(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may run executable payment batch commands.");
        }
        if (entityId < 1) {
            throw new IllegalArgumentException("Legal entity identifier must be positive.");
        }
        platform.legalEntity(actor, entityId);
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private ExecutablePaymentBatch batch(Actor actor, long entityId, long batchId) {
        if (batchId < 1) {
            throw new IllegalArgumentException("Executable batch identifier must be positive.");
        }
        return treasury.executablePaymentBatch(actor, entityId, batchId);
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private static String reservationReference(ExecutablePaymentBatch batch) {
        return RESERVATION_PREFIX + batch.sourceKey();
    }

    private static List<ExecutablePaymentBatchLine> sorted(ExecutablePaymentBatch batch) {
        return batch.lines().stream()
                .sorted(Comparator.comparingLong(ExecutablePaymentBatchLine::paymentProposalId)).toList();
    }

    private static List<Long> canonicalProposals(List<Long> proposalIds) {
        if (proposalIds == null || proposalIds.isEmpty() || proposalIds.size() > MAX_PROPOSALS) {
            throw new IllegalArgumentException("A batch requires one to fifty payment proposals.");
        }
        TreeSet<Long> distinct = new TreeSet<>();
        for (Long proposalId : proposalIds) {
            if (proposalId == null || proposalId < 1 || !distinct.add(proposalId)) {
                throw new IllegalArgumentException("Batch proposals must be distinct positive identifiers.");
            }
        }
        return List.copyOf(distinct);
    }

    private static String normalize(String value, int maxLength, String label) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > maxLength || !CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException(label + " must be 1-" + maxLength + " characters of A-Z, 0-9, _ or -.");
        }
        return normalized;
    }
}
