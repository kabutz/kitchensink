// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Snapshot input for an as-of-date, multi-level BOM explosion.
 *
 * @param rootSkuId Catalog identifier of the finished SKU
 * @param rootUnitCode Catalog base unit of the finished SKU
 * @param requiredQuantity positive finished quantity in its base unit
 * @param requiredOn date used to select each effective BOM revision
 * @param revisions immutable revisions available for this calculation
 */
public record BomExplosionRequest(long rootSkuId, String rootUnitCode, BigDecimal requiredQuantity,
                                  LocalDate requiredOn, List<BomRevision> revisions) {
    /**
     * Creates an explosion request using the base unit and dated revisions supplied by its caller.
     *
     * @throws IllegalArgumentException if the root SKU or required quantity is not positive
     * @throws NullPointerException if a required value is null
     */
    public BomExplosionRequest {
        Objects.requireNonNull(rootUnitCode, "rootUnitCode");
        Objects.requireNonNull(requiredQuantity, "requiredQuantity");
        Objects.requireNonNull(requiredOn, "requiredOn");
        Objects.requireNonNull(revisions, "revisions");
        if (rootSkuId < 1 || requiredQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Root SKU and required quantity must be positive");
        }
        rootUnitCode = BomComponent.normalizeUnitCode(rootUnitCode);
        revisions = List.copyOf(revisions);
    }
}