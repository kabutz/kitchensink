// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Atomic group of one through 100 balanced journals for one entity and posting date.
 * The entity/source-type/source-reference key makes the complete ordered request
 * idempotent; all payload values are normalized and validated before persistence.
 *
 * @param reference       unique readable batch reference within the entity
 * @param sourceType      stable source event type
 * @param sourceReference stable source event identifier
 * @param journalDate     common posting date for every child journal
 * @param description     user-visible batch description
 * @param journals        ordered child journal requests; copied on construction
 */
public record PostingBatchRequest(String reference, String sourceType, String sourceReference,
                                  LocalDate journalDate, String description,
                                  List<JournalPostingRequest> journals) {
    /**
     * Copies the ordered journal list to prevent mutation after request creation.
     * Individual journal requests also copy their line lists.
     *
     * @param reference       unique readable batch reference within the entity
     * @param sourceType      stable source event type
     * @param sourceReference stable source event identifier
     * @param journalDate     common posting date for every child journal
     * @param description     user-visible batch description
     * @param journals        ordered child journal requests
     */
    public PostingBatchRequest {
        journals = List.copyOf(journals);
    }
}
