// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Deterministic preview joining production BOM explosions with dated MRP netting.
 *
 * @param productionBreakdowns source production requirements and their BOM explosions
 * @param materialPlan SKU-sorted projected balances and suggested replenishments
 */
public record BomMrpPlan(List<ProductionMaterialBreakdown> productionBreakdowns, MrpPlan materialPlan) {
    /** Creates a sorted immutable preview; this result does not persist orders or change stock. */
    public BomMrpPlan {
        Objects.requireNonNull(productionBreakdowns, "productionBreakdowns");
        Objects.requireNonNull(materialPlan, "materialPlan");
        List<ProductionMaterialBreakdown> ordered = new ArrayList<>(productionBreakdowns);
        ordered.sort(Comparator.comparing(ProductionMaterialBreakdown::productionReference));
        Set<String> references = new HashSet<>();
        for (ProductionMaterialBreakdown breakdown : ordered) {
            if (!references.add(breakdown.productionReference())) {
                throw new IllegalArgumentException("Production breakdown references must be unique");
            }
        }
        productionBreakdowns = List.copyOf(ordered);
    }
}