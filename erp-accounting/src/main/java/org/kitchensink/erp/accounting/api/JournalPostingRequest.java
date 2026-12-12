// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.util.List;

/** One balanced journal included in an atomic posting batch. */
public record JournalPostingRequest(String reference, String sourceType, String sourceReference,
                                    String description, List<JournalLineRequest> lines) {
    /** Copies journal lines to prevent mutation after a batch request is created. */
    public JournalPostingRequest {
        lines = List.copyOf(lines);
    }
}
