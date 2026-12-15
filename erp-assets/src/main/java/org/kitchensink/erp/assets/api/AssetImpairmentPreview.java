// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Non-posting impairment adjustment preview included prospectively in carrying-value estimates.
 * @param id stable entity-scoped impairment identifier
 * @param entityId owning legal entity
 * @param assetId impaired asset
 * @param effectiveOn first day of effective month
 * @param amount positive exact impairment estimate
 * @param carryingValueAfter estimated carrying value after this impairment preview
 * @param reference entity-unique impairment reference
 * @param reason impairment rationale
 * @param idempotencyKey exact request replay key
 * @param status PREVIEW or APPROVED_PREVIEW; neither posts a journal
 * @param createdAt preview creation instant
 */
public record AssetImpairmentPreview(long id, long entityId, long assetId, LocalDate effectiveOn,
                                     BigDecimal amount, BigDecimal carryingValueAfter,
                                     String reference, String reason, String idempotencyKey,
                                     DepreciationPreviewStatus status, Instant createdAt) {
}