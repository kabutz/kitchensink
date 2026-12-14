// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Draft or executed AP payment proposal with invoice lines. */
public record PaymentProposal(long id, long entityId, String reference, String sourceKey,
                              Long supplierId, PaymentProposalStatus status, String currency,
                              LocalDate asOf, BigDecimal totalAmount, Long paymentId,
                              Instant createdAt, List<PaymentProposalLine> lines) {
    /** Defensively copies proposal lines. */
    public PaymentProposal {
        lines = List.copyOf(lines);
    }
}
