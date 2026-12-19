// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Stable, entity-scoped facts for one approved asset event; reading these facts does not authorize or create a journal.
 * @param entityId owning legal entity
 * @param assetId owning asset
 * @param acquisitionReference descriptive registration text, not a verified source identity
 * @param eventType source event category
 * @param eventId persisted entity-scoped source event identifier
 * @param effectiveOn event date used for the cost-center snapshot
 * @param amount exact depreciation or impairment amount; null for a disposal event
 * @param carryingValue closing carrying value for a preview or disposal carrying value
 * @param proceeds confirmed disposal estimate; null except for disposal
 * @param estimatedGainLoss disposal estimate; null except for disposal
 * @param currency legal entity functional currency
 * @param costCenterId cost center effective on the event date, or null if unassigned
 * @param status source approval/confirmation state, not journal status
 * @param accountingSourceType stable proposed Accounting source type
 * @param accountingSourceReference stable proposed Accounting source reference
 */
public record AssetPostingSource(long entityId, long assetId, String acquisitionReference,
                                 AssetPostingSourceType eventType, long eventId,
                                 LocalDate effectiveOn, BigDecimal amount, BigDecimal carryingValue,
                                 BigDecimal proceeds, BigDecimal estimatedGainLoss, String currency,
                                 Long costCenterId, AssetPostingSourceStatus status,
                                 String accountingSourceType, String accountingSourceReference) {
}