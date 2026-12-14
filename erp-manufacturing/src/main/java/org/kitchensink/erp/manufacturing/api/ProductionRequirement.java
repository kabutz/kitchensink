// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Planned finished-SKU output whose dated component requirements should be netted by MRP.
 *
 * @param reference stable unique reference for this production requirement
 * @param skuId Catalog identifier of the finished SKU
 * @param unitCode Catalog base unit of the output quantity
 * @param quantity positive planned output quantity
 * @param componentsRequiredOn date when all exploded components are required
 */
public record ProductionRequirement(String reference, long skuId, String unitCode, BigDecimal quantity,
                                    LocalDate componentsRequiredOn) {
    /** Validates a planned production requirement without creating a work order. */
    public ProductionRequirement {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(componentsRequiredOn, "componentsRequiredOn");
        reference = reference.trim();
        if (reference.isEmpty() || reference.length() > 100
                || reference.codePoints().anyMatch(Character::isISOControl)
                || skuId < 1 || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Production reference, SKU or quantity is invalid");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
    }
}