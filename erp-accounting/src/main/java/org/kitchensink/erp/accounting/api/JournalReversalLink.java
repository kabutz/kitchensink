// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.LocalDate;

/** Date-bounded public evidence of an Accounting journal reversal relationship. */
public record JournalReversalLink(long reversalJournalId, LocalDate reversalDate,
                                  Long reversalOfJournalId, Long reversedBySourceJournalId) {
    /** Validates the reversal identity and retains either side of a possibly incomplete link. */
    public JournalReversalLink {
        if (reversalJournalId < 1 || reversalDate == null
                || reversalOfJournalId != null && reversalOfJournalId < 1
                || reversedBySourceJournalId != null && reversedBySourceJournalId < 1
                || reversalOfJournalId == null && reversedBySourceJournalId == null) {
            throw new IllegalArgumentException("Invalid Accounting reversal link.");
        }
    }
}