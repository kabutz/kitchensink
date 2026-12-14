// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Dated supply snapshot that the caller has confirmed is usable for planning.
 *
 * @param skuId Catalog identifier of the supplied SKU
 * @param unitCode Catalog base unit of the quantity
 * @param quantity positive usable supply quantity
 * @param availableOn date on which the quantity can be used
 * @param type caller-declared supply source
 * @param sourceReference stable source-line reference
 */
public record MrpSupply(long skuId, String unitCode, BigDecimal quantity, LocalDate availableOn,
                        MrpSupplyType type, String sourceReference) {
    /**
     * Creates a positive, traceable supply quantity.
     *
     * @param skuId Catalog identifier of the supplied SKU
     * @param unitCode Catalog base unit of the quantity
     * @param quantity positive usable supply quantity
     * @param availableOn date on which the quantity can be used
     * @param type caller-declared supply source
     * @param sourceReference stable source-line reference, unique for this SKU in a planning request
     * @throws IllegalArgumentException if the identity, quantity or source reference is invalid
     * @throws NullPointerException if a required value is null
     */
    public MrpSupply {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(availableOn, "availableOn");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(sourceReference, "sourceReference");
        if (skuId < 1 || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Supply SKU and quantity must be positive");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        sourceReference = sourceReference.trim();
        if (sourceReference.isEmpty()) {
            throw new IllegalArgumentException("Supply source reference must not be blank");
        }
    }
}