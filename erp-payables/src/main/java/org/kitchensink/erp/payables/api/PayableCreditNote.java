// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped supplier credit note against a posted invoice. */
public record PayableCreditNote(long id, long entityId, String reference, String sourceKey,
                                long invoiceId, long supplierId, String supplierReference,
                                String supplierName, PayableCreditStatus status, String currency,
                                LocalDate creditDate, BigDecimal netAmount, BigDecimal taxAmount,
                                BigDecimal grossAmount, Long journalId, String cancelReason,
                                Instant createdAt, List<PayableCreditLine> lines) {
    /** Defensively copies line snapshots. */
    public PayableCreditNote {
        lines = List.copyOf(lines);
    }
}
