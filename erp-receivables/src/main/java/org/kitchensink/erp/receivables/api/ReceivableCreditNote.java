// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped credit note against a posted invoice. */
public record ReceivableCreditNote(long id, long entityId, String reference, String sourceKey,
                                   long invoiceId, long accountId, String accountReference,
                                   String accountName, ReceivableCreditStatus status, String currency,
                                   LocalDate creditDate, BigDecimal netAmount, BigDecimal taxAmount,
                                   BigDecimal grossAmount, Long journalId, String cancelReason,
                                   Instant createdAt, List<ReceivableCreditLine> lines) {
    /** Defensively copies line snapshots. */
    public ReceivableCreditNote {
        lines = List.copyOf(lines);
    }
}
