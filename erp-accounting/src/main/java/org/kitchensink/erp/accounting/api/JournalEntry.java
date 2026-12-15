// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Journal header and immutable line snapshots returned by the accounting API. */
public record JournalEntry(long id, long entityId, String reference, String sourceType,
                           String sourceReference, LocalDate journalDate, String description,
                           JournalStatus status, Long reversalOfId, Long reversedById,
                           String currency, String createdBy, Instant createdAt,
                           String postedBy, Instant postedAt, List<JournalLine> lines) {
    /** Creates a defensive copy of the line collection. */
    public JournalEntry {
        lines = List.copyOf(lines);
    }
}
