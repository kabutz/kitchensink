// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable Workflow result of one fixed-asset posting. This slice produces only AP expense-line capitalization.
 * The Accounting reclassification journal and the Assets evidence entry are the owners' records; this result
 * links them to the consumed Payables invoice line.
 * @param id Workflow posting ID, also the {@code workflowPostingId} on the Assets evidence entry
 * @param entityId owning legal entity
 * @param assetId capitalized registered asset
 * @param invoiceId source Payables {@code EXPENSE} invoice
 * @param lineNumber source invoice line
 * @param amount exact allocated net amount, equal to the asset's registered cost
 * @param currency entity functional currency
 * @param postingDate reclassification journal date
 * @param reason operator reason; required when the invoice was already posted, otherwise optional
 * @param sourceType stable Accounting source type {@code FA-CAPITALIZATION}
 * @param sourceReference stable source reference {@code AP:<invoiceId>:LINE:<lineNumber>:ASSET:<assetId>}
 * @param apJournalId the invoice's single Payables source journal
 * @param apPostedByWorkflow whether this command posted the approved invoice before reclassifying it
 * @param reclassJournalId Accounting journal debiting {@code FIXED_ASSET_COST} and crediting {@code EXPENSE}
 * @param reclassJournalReference unique Accounting journal reference of the reclassification
 * @param assetEvidenceId immutable Assets ledger-posting evidence entry
 * @param recordedBy administrator who committed the capitalization
 * @param recordedAt commit-time instant
 */
public record FixedAssetPostingResult(long id, long entityId, long assetId, long invoiceId, int lineNumber,
                                     BigDecimal amount, String currency, LocalDate postingDate, String reason,
                                     String sourceType, String sourceReference, long apJournalId,
                                     boolean apPostedByWorkflow, long reclassJournalId,
                                     String reclassJournalReference, long assetEvidenceId, String recordedBy,
                                     Instant recordedAt) {
}
