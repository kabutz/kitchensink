// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** A required component occurrence with its path through the selected BOM revisions.
 *
 * @param skuId Catalog identifier of the required component SKU
 * @param unitCode component Catalog base unit
 * @param requiredQuantity positive gross requirement in the base unit
 * @param level one-based depth below the finished SKU
 * @param skuPath root-to-component Catalog identifiers
 * @param revisionPath BOM revision identifiers used to reach the component
 * @param linePath component line numbers from the root to this occurrence
 */
public record ExplodedComponent(long skuId, String unitCode, BigDecimal requiredQuantity, int level,
                                List<Long> skuPath, List<Long> revisionPath, List<Integer> linePath) {
    /** Creates an immutable component occurrence and defensively copies all paths. */
    public ExplodedComponent {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(requiredQuantity, "requiredQuantity");
        Objects.requireNonNull(skuPath, "skuPath");
        Objects.requireNonNull(revisionPath, "revisionPath");
        Objects.requireNonNull(linePath, "linePath");
        if (skuId < 1 || requiredQuantity.signum() <= 0 || level < 1) {
            throw new IllegalArgumentException("Exploded component identity, quantity and level must be positive");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        skuPath = List.copyOf(skuPath);
        revisionPath = List.copyOf(revisionPath);
        linePath = List.copyOf(linePath);
    }
}