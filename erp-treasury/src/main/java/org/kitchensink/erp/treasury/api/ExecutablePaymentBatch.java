// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped executable payment batch with immutable source and verified result snapshots. */
public record ExecutablePaymentBatch(long id, long entityId, String reference, String sourceKey,
                                     ExecutablePaymentBatchStatus status, LocalDate paymentDate,
                                     String currency, BigDecimal totalAmount, String createdBy,
                                     Instant createdAt, String approvedBy, Instant approvedAt,
                                     String cancelledBy, Instant cancelledAt, String cancellationReason,
                                     String executedBy, Instant executedAt, String reversedBy,
                                     Instant reversedAt, LocalDate reversalDate, String reversalReference,
                                     String reversalReason, long version,
                                     List<ExecutablePaymentBatchLine> lines) {
    /**
     * Creates a batch with an immutable proposal-line snapshot.
     * @param id Treasury batch identifier
     * @param entityId owning legal entity
     * @param reference normalized batch reference
     * @param sourceKey normalized idempotency key
     * @param status current persisted lifecycle state
     * @param paymentDate effective date frozen at creation
     * @param currency functional currency shared by every proposal
     * @param totalAmount exact sum of proposal totals
     * @param createdBy actor who created the draft
     * @param createdAt draft creation time
     * @param approvedBy approving actor, or {@code null} before approval
     * @param approvedAt approval time, or {@code null} before approval
     * @param cancelledBy cancelling actor, or {@code null} unless cancelled
     * @param cancelledAt cancellation time, or {@code null} unless cancelled
     * @param cancellationReason cancellation explanation, or {@code null} unless cancelled
     * @param executedBy actor recording verified execution, or {@code null} before execution
     * @param executedAt execution time, or {@code null} before execution
     * @param reversedBy actor recording verified reversal, or {@code null} before reversal
     * @param reversedAt reversal time, or {@code null} before reversal
     * @param reversalDate effective reversal date, or {@code null} before reversal
     * @param reversalReference entity-unique batch reversal reference, or {@code null} before reversal
     * @param reversalReason reversal explanation, or {@code null} before reversal
     * @param version optimistic lifecycle version
     * @param lines immutable source proposals and any verified result identifiers
     */
    public ExecutablePaymentBatch {
        lines = List.copyOf(lines);
    }
}