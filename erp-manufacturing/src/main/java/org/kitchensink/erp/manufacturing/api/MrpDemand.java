// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Dated gross material demand already expressed in the SKU's base unit.
 *
 * @param skuId Catalog identifier of the required SKU
 * @param unitCode Catalog base unit of the quantity
 * @param quantity positive gross requirement
 * @param requiredOn date on which the quantity is needed
 * @param sourceReference stable source-line reference
 */
public record MrpDemand(long skuId, String unitCode, BigDecimal quantity, LocalDate requiredOn,
                        String sourceReference) {
    /**
     * Creates a positive, traceable material requirement.
     *
     * @param skuId Catalog identifier of the required SKU
     * @param unitCode Catalog base unit of the quantity
     * @param quantity positive gross requirement
     * @param requiredOn date on which the quantity is needed
     * @param sourceReference stable source-line reference, unique for this SKU in a planning request
     * @throws IllegalArgumentException if the identity, quantity or source reference is invalid
     * @throws NullPointerException if a required value is null
     */
    public MrpDemand {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(requiredOn, "requiredOn");
        Objects.requireNonNull(sourceReference, "sourceReference");
        if (skuId < 1 || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Demand SKU and quantity must be positive");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        sourceReference = sourceReference.trim();
        if (sourceReference.isEmpty()) {
            throw new IllegalArgumentException("Demand source reference must not be blank");
        }
    }
}