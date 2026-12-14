// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Immutable record of a successfully posted batch and its journal identifiers. */
public record PostingBatch(long id, long entityId, String reference, String sourceType,
                           String sourceReference, LocalDate journalDate, String description,
                           String createdBy, Instant createdAt, List<Long> journalIds) {
    /** Copies journal identifiers to prevent caller mutation. */
    public PostingBatch {
        journalIds = List.copyOf(journalIds);
    }
}
