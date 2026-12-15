// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Aggregated gross requirement for one SKU in its catalog base unit.
 *
 * @param skuId Catalog identifier of the component SKU
 * @param unitCode Catalog base unit of the component SKU
 * @param requiredQuantity positive aggregated gross quantity
 */
public record ComponentTotal(long skuId, String unitCode, BigDecimal requiredQuantity) {
    /** Creates a positive, unit-tagged component requirement. */
    public ComponentTotal {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(requiredQuantity, "requiredQuantity");
        if (skuId < 1 || requiredQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Component SKU and required quantity must be positive");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
    }
}