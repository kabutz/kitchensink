// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Posted supplier payment with allocation state. */
public record PayablePayment(long id, long entityId, String reference, String sourceKey,
                             long supplierId, String supplierReference, String supplierName,
                             PayablePaymentStatus status, String currency, LocalDate paymentDate,
                             BigDecimal amount, BigDecimal allocatedAmount, BigDecimal remainingAmount,
                             Long journalId, Instant createdAt,
                             List<PayablePaymentAllocation> allocations) {
    /** Defensively copies allocation snapshots. */
    public PayablePayment {
        allocations = List.copyOf(allocations);
    }
}
