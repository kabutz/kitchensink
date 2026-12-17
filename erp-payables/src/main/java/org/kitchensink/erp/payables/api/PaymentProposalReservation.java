// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.time.Instant;
import java.util.List;

/** Entity-scoped reservation snapshot and latest lifecycle event for a payment proposal. */
public record PaymentProposalReservation(long id, long entityId, long proposalId,
                                         List<Long> invoiceIds, String reservationReference,
                                         PaymentProposalReservationStatus status,
                                         String reservedBy, Instant reservedAt,
                                         String changedBy, Instant changedAt) {
    /** Defensively copies the reserved invoice identifiers. */
    public PaymentProposalReservation {
        invoiceIds = List.copyOf(invoiceIds);
    }
}