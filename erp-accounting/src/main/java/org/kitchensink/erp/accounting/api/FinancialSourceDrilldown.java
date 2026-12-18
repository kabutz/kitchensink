// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.util.Objects;

/** Exact entity-scoped Accounting journals for one source key.
 * @param entityId selected legal entity
 * @param sourceType exact normalized Accounting source type
 * @param sourceReference exact normalized Accounting source reference
 * @param totalJournalCount total matching Accounting journals for the exact key
 * @param journals bounded journal result page
 * @param ownerEvidenceAvailable whether an owning-module evidence API is registered for this source
 * @param limitationNote explains which source evidence is unavailable
 */
public record FinancialSourceDrilldown(long entityId, String sourceType, String sourceReference,
                                       long totalJournalCount, AccountingPage<JournalEntry> journals,
                                       boolean ownerEvidenceAvailable, String limitationNote) {
    /** Validates the exact source identity and available-evidence explanation. */
    public FinancialSourceDrilldown {
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(sourceReference, "sourceReference");
        Objects.requireNonNull(journals, "journals");
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (entityId < 1 || totalJournalCount < 0 || sourceType.isBlank()
                || sourceReference.isBlank() || limitationNote.isBlank()) {
            throw new IllegalArgumentException("Financial source identity and limitation note are required.");
        }
    }
}