// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped debit note increasing AR against a posted invoice. */
public record ReceivableDebitNote(long id, long entityId, String reference, String sourceKey,
                                  long invoiceId, long accountId, String accountReference,
                                  String accountName, ReceivableDebitStatus status, String currency,
                                  LocalDate debitDate, BigDecimal netAmount, BigDecimal taxAmount,
                                  BigDecimal grossAmount, Long journalId, String cancelReason,
                                  Instant createdAt, List<ReceivableDebitLine> lines) {
    /** Defensively copies line snapshots. */
    public ReceivableDebitNote {
        lines = List.copyOf(lines);
    }
}
