// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.util.List;

/**
 * One balanced journal included in an atomic posting batch.
 *
 * @param reference       unique readable journal reference within the entity
 * @param sourceType      stable source event type for this journal
 * @param sourceReference stable source event identifier for this journal
 * @param description     user-visible journal description
 * @param lines           ordered debit/credit lines, copied on construction
 */
public record JournalPostingRequest(String reference, String sourceType, String sourceReference,
                                    String description, List<JournalLineRequest> lines) {
    /**
     * Copies the ordered line list to prevent mutation after request creation.
     *
     * @param reference       unique readable journal reference within the entity
     * @param sourceType      stable source event type for this journal
     * @param sourceReference stable source event identifier for this journal
     * @param description     user-visible journal description
     * @param lines           ordered debit/credit lines
     */
    public JournalPostingRequest {
        lines = List.copyOf(lines);
    }
}
