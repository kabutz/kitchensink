// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.Objects;

/** Durable posting evidence assembled from the Workforce source marker and its Accounting journals.
 * @param sourceKind posted Workforce source kind
 * @param entityId owning legal entity
 * @param sourceId entity-owned Workforce run identifier
 * @param sourceReference stable Accounting source reference
 * @param journalId original posted Accounting journal
 * @param postedOn original journal date
 * @param currency entity functional currency
 * @param status current source posting status
 * @param reversalJournalId linked Accounting reversal, null until reversed
 * @param reversedOn reversal date, null until reversed
 * @param reversalReason exact reason retained with the reversal, null until reversed
 */
public record WorkflowPostingResult(WorkforcePostingSource sourceKind, long entityId, long sourceId,
                                    String sourceReference, long journalId, LocalDate postedOn,
                                    String currency, WorkflowPostingStatus status, Long reversalJournalId,
                                    LocalDate reversedOn, String reversalReason) {
    /** Validates the immutable entity-scoped posting outcome. */
    public WorkflowPostingResult {
        Objects.requireNonNull(sourceKind, "sourceKind");
        Objects.requireNonNull(sourceReference, "sourceReference");
        Objects.requireNonNull(postedOn, "postedOn");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(status, "status");
        if (entityId < 1 || sourceId < 1 || journalId < 1 || sourceReference.isBlank() || currency.isBlank()) {
            throw new IllegalArgumentException("Positive source and journal identities are required.");
        }
        if (status == WorkflowPostingStatus.POSTED) {
            if (reversalJournalId != null || reversedOn != null || reversalReason != null) {
                throw new IllegalArgumentException("A posted source cannot include reversal evidence.");
            }
        } else if (reversalJournalId == null || reversalJournalId < 1 || reversedOn == null
                || reversedOn.isBefore(postedOn) || reversalReason == null || reversalReason.isBlank()) {
            throw new IllegalArgumentException("A reversed source requires its linked reversal evidence.");
        }
    }
}