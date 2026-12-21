// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable Workflow result linking a fixed-asset posting to the owner records. For capitalization it identifies the
 * consumed Payables line; for disposal it identifies the Receivables invoice when proceeds are positive.
 * @param id Workflow posting ID, also the {@code workflowPostingId} on the Assets evidence entry
 * @param entityId owning legal entity
 * @param assetId registered asset
 * @param invoiceId source Payables invoice, or disposal Receivables invoice; zero for a zero-proceeds disposal
 * @param lineNumber source invoice line, or zero when no invoice line applies
 * @param amount capitalization amount or disposal net book value
 * @param currency entity functional currency
 * @param postingDate posting journal date
 * @param reason capitalization reason or disposal buyer-obligation reference
 * @param sourceType stable Accounting source type for this fixed-asset event
 * @param sourceReference stable Accounting source reference for this fixed-asset event
 * @param apJournalId source Payables or Receivables invoice journal; zero when no disposal receivable applies
 * @param apPostedByWorkflow whether this operation posted its source invoice
 * @param reclassJournalId Accounting journal for the capitalization or disposal event
 * @param reclassJournalReference unique Accounting journal reference
 * @param assetEvidenceId immutable Assets ledger-posting evidence entry
 * @param recordedBy administrator who committed the posting
 * @param recordedAt commit-time instant
 */
public record FixedAssetPostingResult(long id, long entityId, long assetId, long invoiceId, int lineNumber,
                                     BigDecimal amount, String currency, LocalDate postingDate, String reason,
                                     String sourceType, String sourceReference, long apJournalId,
                                     boolean apPostedByWorkflow, long reclassJournalId,
                                     String reclassJournalReference, long assetEvidenceId, String recordedBy,
                                     Instant recordedAt) {
}
