// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;

/**
 * Register-only carrying value and disposal estimate; not a balance-sheet reconciliation.
 * @param acquisitionCost sum of recorded asset costs
 * @param accumulatedDepreciation accepted preview depreciation
 * @param impairmentPreviews accepted impairment previews
 * @param estimatedCarryingValue current non-disposed register carrying value
 * @param disposalProceeds sum of non-posting proceeds estimates
 * @param estimatedDisposalGainLoss sum of non-posting disposal estimates
 * @param activeAssets number of IN_SERVICE records
 * @param disposedAssets number of DISPOSED records
 * @param currency entity functional currency
 * @param ledgerStatus PREVIEW_ONLY because summary values are estimates, not evidence states
 */
public record AssetRegisterSummary(BigDecimal acquisitionCost, BigDecimal accumulatedDepreciation,
                                   BigDecimal impairmentPreviews, BigDecimal estimatedCarryingValue,
                                   BigDecimal disposalProceeds, BigDecimal estimatedDisposalGainLoss,
                                   long activeAssets, long disposedAssets, String currency,
                                   AssetLedgerStatus ledgerStatus) {
}