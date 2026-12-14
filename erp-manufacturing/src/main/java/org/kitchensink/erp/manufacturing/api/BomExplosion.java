// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable BOM calculation result containing path detail and SKU-aggregated gross requirements.
 *
 * @param rootSkuId Catalog identifier of the finished SKU
 * @param rootUnitCode Catalog base unit of the finished SKU
 * @param rootQuantity requested finished quantity
 * @param requiredOn effective date used for the calculation
 * @param components deterministic path-level component requirements
 * @param totals SKU-sorted gross requirements aggregated across all levels
 */
public record BomExplosion(long rootSkuId, String rootUnitCode, BigDecimal rootQuantity, LocalDate requiredOn,
                           List<ExplodedComponent> components, List<ComponentTotal> totals) {
    /** Creates a result snapshot and defensively copies its result lists. */
    public BomExplosion {
        Objects.requireNonNull(rootUnitCode, "rootUnitCode");
        Objects.requireNonNull(rootQuantity, "rootQuantity");
        Objects.requireNonNull(requiredOn, "requiredOn");
        Objects.requireNonNull(components, "components");
        Objects.requireNonNull(totals, "totals");
        if (rootSkuId < 1 || rootQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Root SKU and quantity must be positive");
        }
        rootUnitCode = BomComponent.normalizeUnitCode(rootUnitCode);
        components = List.copyOf(components);
        totals = List.copyOf(totals);
    }
}