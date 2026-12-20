// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Immutable Assets evidence linking one asset event to an Accounting journal.
 * @param id evidence identifier
 * @param entityId owning legal entity
 * @param assetId registered asset
 * @param eventType fixed-asset event
 * @param eventSourceType stable event source type
 * @param eventSourceReference stable event source reference
 * @param workflowPostingId coordinating Workflow posting
 * @param journalId linked Accounting journal
 * @param accountingSourceType actual Accounting source type
 * @param accountingSourceReference actual Accounting source reference
 * @param eventAmount exact event amount or disposal net book value
 * @param currency entity functional currency
 * @param effectiveOn journal effective date
 * @param reversesEvidenceId linked evidence being reversed, when applicable
 * @param reversedJournalId original journal being reversed, when applicable
 * @param reversalReference Accounting reversal reference, when applicable
 * @param reversalReason reversal rationale, when applicable
 * @param recordedBy actor recording the evidence
 * @param recordedAt recording instant
 * @param disposalFacts immutable disposal vector, null for other event types
 */
public record AssetLedgerPosting(long id, long entityId, long assetId, AssetLedgerPostingEventType eventType,
                                 String eventSourceType, String eventSourceReference, long workflowPostingId,
                                 long journalId, String accountingSourceType, String accountingSourceReference,
                                 BigDecimal eventAmount, String currency, LocalDate effectiveOn,
                                 Long reversesEvidenceId, Long reversedJournalId,
                                 String reversalReference, String reversalReason,
                                 String recordedBy, Instant recordedAt, AssetDisposalLedgerFacts disposalFacts) {
    /** Creates evidence with the pre-disposal component list for existing callers. */
    public AssetLedgerPosting(long id, long entityId, long assetId, AssetLedgerPostingEventType eventType,
                              String eventSourceType, String eventSourceReference, long workflowPostingId,
                              long journalId, String accountingSourceType, String accountingSourceReference,
                              BigDecimal eventAmount, String currency, LocalDate effectiveOn,
                              Long reversesEvidenceId, Long reversedJournalId,
                              String reversalReference, String reversalReason, String recordedBy, Instant recordedAt) {
        this(id, entityId, assetId, eventType, eventSourceType, eventSourceReference, workflowPostingId,
                journalId, accountingSourceType, accountingSourceReference, eventAmount, currency, effectiveOn,
                reversesEvidenceId, reversedJournalId, reversalReference, reversalReason, recordedBy, recordedAt, null);
    }
}