// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable monthly calculation preview with exact amounts and no journal effect.
 * @param id stable entity-scoped preview identifier
 * @param entityId owning legal entity
 * @param assetId depreciated asset
 * @param periodStartsOn first day of the month
 * @param periodEndsOn last day of the month
 * @param serviceDays inclusive days eligible for depreciation
 * @param periodDays calendar days in the month
 * @param openingCarryingValue carrying value before this month's impairment/depreciation
 * @param depreciationAmount exact rounded monthly depreciation preview
 * @param accumulatedDepreciation cumulative accepted preview depreciation
 * @param impairmentAmount approved impairment effective at this period start
 * @param closingCarryingValue opening less impairment and depreciation
 * @param residualValue applicable estimate floor
 * @param method applicable depreciation formula
 * @param status PREVIEW or APPROVED_PREVIEW; neither is posted
 * @param idempotencyKey exact request replay key
 * @param createdAt preview creation instant
 */
public record DepreciationPreview(long id, long entityId, long assetId, LocalDate periodStartsOn,
                                  LocalDate periodEndsOn, int serviceDays, int periodDays,
                                  BigDecimal openingCarryingValue, BigDecimal depreciationAmount,
                                  BigDecimal accumulatedDepreciation, BigDecimal impairmentAmount,
                                  BigDecimal closingCarryingValue, BigDecimal residualValue,
                                  DepreciationMethod method, DepreciationPreviewStatus status,
                                  String idempotencyKey, Instant createdAt) {
}