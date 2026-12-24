// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** One posted COGS journal's immutable source and reversal evidence.
 * @param journalId posted journal identifier
 * @param journalDate inclusive-period date used to select the journal
 * @param accountId account identified as COGS by the recorded role history
 * @param mappingHistoryId role-history event used to attribute the journal
 * @param mappingChangedAt timestamp of that role-history event
 * @param sourceType immutable journal source type
 * @param sourceReference immutable journal source reference
 * @param reversalOfJournalId linked source journal when this journal is a reversal
 * @param reversedByJournalId linked reversal when this journal has been reversed
 * @param debit total debit on the mapped COGS account in functional currency
 * @param credit total credit on the mapped COGS account in functional currency
 */
public record CogsJournalSource(long journalId, LocalDate journalDate, long accountId, long mappingHistoryId,
                                Instant mappingChangedAt, String sourceType, String sourceReference,
                                Long reversalOfJournalId, Long reversedByJournalId,
                                BigDecimal debit, BigDecimal credit) {
    /** Validates and retains the immutable journal evidence. */
    public CogsJournalSource {
        Objects.requireNonNull(journalDate, "journalDate");
        Objects.requireNonNull(mappingChangedAt, "mappingChangedAt");
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(sourceReference, "sourceReference");
        Objects.requireNonNull(debit, "debit");
        Objects.requireNonNull(credit, "credit");
        if (journalId < 1 || accountId < 1 || mappingHistoryId < 1
                || sourceType.isBlank() || sourceReference.isBlank()
                || debit.signum() < 0 || credit.signum() < 0) {
            throw new IllegalArgumentException("COGS journal source evidence is invalid.");
        }
    }

    /** Returns debit less credit, so posted credits and reversals remain negative. */
    public BigDecimal netAmount() {
        return debit.subtract(credit);
    }
}