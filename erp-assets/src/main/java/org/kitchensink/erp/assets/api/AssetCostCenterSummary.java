// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;

/** Register-only value snapshot grouped by each non-disposed asset's current cost-center assignment.
 * @param costCenterId current entity-owned cost center, or null for unassigned assets
 * @param registeredAssets number of non-disposed register records, including drafts
 * @param draftAssets number of unactivated acquisition records
 * @param inServiceAssets number of operational assets still in service
 * @param acquisitionCost sum of recorded acquisition cost
 * @param accumulatedDepreciation sum of approved non-posting depreciation previews
 * @param approvedImpairments sum of accepted non-posting impairment previews
 * @param estimatedCarryingValue acquisition cost less accepted depreciation and impairment
 * @param currency legal entity functional currency
 * @param ledgerStatus PREVIEW_ONLY because aggregate register values are estimates, not evidence states
 */
public record AssetCostCenterSummary(Long costCenterId, long registeredAssets, long draftAssets,
                                     long inServiceAssets, BigDecimal acquisitionCost,
                                     BigDecimal accumulatedDepreciation, BigDecimal approvedImpairments,
                                     BigDecimal estimatedCarryingValue, String currency,
                                     AssetLedgerStatus ledgerStatus) {
}
