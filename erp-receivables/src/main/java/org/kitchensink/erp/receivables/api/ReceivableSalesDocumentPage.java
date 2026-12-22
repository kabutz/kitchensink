// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Bounded Sales document page with explicit completeness of its linked Accounting evidence. */
public record ReceivableSalesDocumentPage(long entityId, LocalDate fromDate, LocalDate toDate,
                                         int page, int size, Instant generatedAt,
                                         List<ReceivableSalesDocument> entries, long total,
                                         boolean hasNext, EvidenceAvailability evidenceAvailability,
                                         String limitationNote) {
    /** Whether every document on this page has complete reciprocal Accounting posting evidence. */
    public enum EvidenceAvailability {
        /** All source journals and any linked reversals on this page were validated. */
        AVAILABLE,
        /** One or more source journal or reversal links could not be verified. */
        UNAVAILABLE
    }

    /** Validates page bounds, snapshot metadata and completeness reporting. */
    public ReceivableSalesDocumentPage {
        Objects.requireNonNull(fromDate, "fromDate");
        Objects.requireNonNull(toDate, "toDate");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(entries, "entries");
        Objects.requireNonNull(evidenceAvailability, "evidenceAvailability");
        Objects.requireNonNull(limitationNote, "limitationNote");
        entries = List.copyOf(entries);
        if (entityId < 1 || fromDate.isAfter(toDate) || page < 0 || size < 1 || size > 100
                || total < 0 || entries.size() > size
                || hasNext != ((long) page * size + entries.size() < total)
                || evidenceAvailability == EvidenceAvailability.AVAILABLE
                        && (!limitationNote.isEmpty()
                                || entries.stream().anyMatch(entry -> entry.accountingEvidence() == null))
                || evidenceAvailability == EvidenceAvailability.UNAVAILABLE && limitationNote.isBlank()) {
            throw new IllegalArgumentException("Invalid Sales document page or evidence completeness state.");
        }
    }
}