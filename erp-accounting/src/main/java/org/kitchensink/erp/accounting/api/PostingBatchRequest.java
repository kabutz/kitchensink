// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Atomic group of balanced journals for one entity and posting date.
 * The batch source key makes the complete request idempotent.
 */
public record PostingBatchRequest(String reference, String sourceType, String sourceReference,
                                  LocalDate journalDate, String description,
                                  List<JournalPostingRequest> journals) {
    /** Copies journals to prevent mutation after a batch request is created. */
    public PostingBatchRequest {
        journals = List.copyOf(journals);
    }
}
