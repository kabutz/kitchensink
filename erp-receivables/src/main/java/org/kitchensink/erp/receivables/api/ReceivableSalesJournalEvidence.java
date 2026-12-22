// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import org.kitchensink.erp.accounting.api.JournalStatus;

/** Minimal Accounting posting and reversal header evidence linked to one Sales document. */
public record ReceivableSalesJournalEvidence(long journalId, String journalReference,
                                             String sourceType, String sourceReference,
                                             LocalDate journalDate, String currency, JournalStatus status,
                                             Instant postedAt, Long reversalJournalId,
                                             String reversalJournalReference, LocalDate reversalJournalDate,
                                             JournalStatus reversalJournalStatus, Long reversalOfJournalId,
                                             Instant reversalPostedAt) {
    /** Validates the original posting and optional reciprocal reversal snapshots. */
    public ReceivableSalesJournalEvidence {
        Objects.requireNonNull(journalReference, "journalReference");
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(sourceReference, "sourceReference");
        Objects.requireNonNull(journalDate, "journalDate");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(postedAt, "postedAt");
        if (journalId < 1 || journalReference.isBlank() || sourceType.isBlank() || sourceReference.isBlank()
                || currency.isBlank()) {
            throw new IllegalArgumentException("Accounting source journal identity is required.");
        }
        if (reversalJournalId == null) {
            if (reversalJournalReference != null || reversalJournalDate != null || reversalJournalStatus != null
                    || reversalOfJournalId != null || reversalPostedAt != null || status != JournalStatus.POSTED) {
                throw new IllegalArgumentException("An unreversed source journal must be posted without reversal data.");
            }
        } else if (reversalJournalId < 1 || reversalJournalReference == null
                || reversalJournalReference.isBlank() || reversalJournalDate == null
                || reversalJournalStatus != JournalStatus.POSTED || reversalOfJournalId == null
                || reversalOfJournalId != journalId || reversalPostedAt == null
                || status != JournalStatus.REVERSED) {
            throw new IllegalArgumentException("Accounting reversal evidence must link one posted reversal.");
        }
    }
}