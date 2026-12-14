// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Posted customer payment receipt retaining its original amount and refund state. */
public record ReceivablePayment(long id, long entityId, String reference, String sourceKey,
                                long accountId, String accountReference, String accountName,
                                ReceivablePaymentStatus status, String currency, LocalDate paymentDate,
                                BigDecimal amount, BigDecimal refundedAmount, BigDecimal allocatedAmount,
                                BigDecimal remainingAmount,
                                Long journalId, Instant createdAt,
                                List<ReceivablePaymentAllocation> allocations) {
    /** Defensively copies allocation snapshots. */
    public ReceivablePayment {
        allocations = List.copyOf(allocations);
    }
}
