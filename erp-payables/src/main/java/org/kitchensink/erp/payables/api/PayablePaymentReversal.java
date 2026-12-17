// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Immutable Payables evidence linking a proposal payment to its Accounting reversal. */
public record PayablePaymentReversal(long id, long entityId, long proposalId,
                                     long payablePaymentId, long originalJournalId,
                                     long reversalJournalId, LocalDate reversalDate,
                                     String reference, String reason, String reversedBy,
                                     Instant reversedAt,
                                     List<PayablePaymentAllocationReversal> allocationReversals) {
    /** Defensively copies the reversed allocation details. */
    public PayablePaymentReversal {
        allocationReversals = List.copyOf(allocationReversals);
    }
}