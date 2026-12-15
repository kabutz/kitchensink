// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Effective-dated prospective revision; previously generated depreciation previews remain immutable.
 * @param id stable entity-scoped revision identifier
 * @param entityId owning legal entity
 * @param assetId revised asset
 * @param effectiveOn first effective date
 * @param residualValue revised exact salvage estimate
 * @param usefulLifeMonths revised useful life in months
 * @param method revised depreciation method
 * @param decliningAnnualRate annual percentage for declining balance, null for straight-line
 * @param reason revision rationale
 * @param idempotencyKey exact-request replay key
 * @param createdAt revision creation instant
 */
public record AssetEstimateRevision(long id, long entityId, long assetId, LocalDate effectiveOn,
                                    BigDecimal residualValue, int usefulLifeMonths,
                                    DepreciationMethod method, BigDecimal decliningAnnualRate,
                                    String reason, String idempotencyKey, Instant createdAt) {
}