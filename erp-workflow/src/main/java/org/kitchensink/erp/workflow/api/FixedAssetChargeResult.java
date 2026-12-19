// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable Workflow result of one posted depreciation or impairment charge. The Accounting journal and the Assets
 * evidence entry are the owners' records; this result links them to the consumed approved Assets preview.
 * @param id Workflow posting ID, also the {@code workflowPostingId} on the Assets evidence entry
 * @param entityId owning legal entity
 * @param assetId charged registered asset
 * @param eventType {@code DEPRECIATION} or {@code IMPAIRMENT}
 * @param previewId approved Assets preview that supplied the amount and date
 * @param amount exact preview amount, posted unchanged
 * @param currency entity functional currency
 * @param postingDate journal date: month end for depreciation, effective date for impairment
 * @param sourceType Accounting source type {@code FA-DEPRECIATION} or {@code FA-IMPAIRMENT}
 * @param sourceReference stable source reference {@code ASSET:<assetId>:PERIOD:<YYYY-MM>} or
 *                        {@code ASSET:<assetId>:IMPAIRMENT:<previewId>}
 * @param journalId Accounting journal debiting the expense role and crediting the accumulated-amount role
 * @param journalReference unique Accounting journal reference
 * @param assetEvidenceId immutable Assets ledger-posting evidence entry
 * @param recordedBy administrator who committed the charge
 * @param recordedAt commit-time instant
 */
public record FixedAssetChargeResult(long id, long entityId, long assetId, String eventType, long previewId,
                                    BigDecimal amount, String currency, LocalDate postingDate, String sourceType,
                                    String sourceReference, long journalId, String journalReference,
                                    long assetEvidenceId, String recordedBy, Instant recordedAt) {
}
