// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** BOM explosion retained for one planned production requirement in an MRP preview.
 *
 * @param productionReference source requirement reference
 * @param explosion path-level and SKU-aggregated component requirements
 */
public record ProductionMaterialBreakdown(String productionReference, BomExplosion explosion) {
    /** Creates a validated, immutable production-to-material result. */
    public ProductionMaterialBreakdown {
        Objects.requireNonNull(productionReference, "productionReference");
        Objects.requireNonNull(explosion, "explosion");
        productionReference = productionReference.trim();
        if (productionReference.isEmpty()) {
            throw new IllegalArgumentException("Production reference must not be blank");
        }
    }
}