// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Entity-independent MRP sourcing, buffer and lot-sizing snapshot for one SKU.
 *
 * @param skuId Catalog identifier of the planned SKU
 * @param unitCode Catalog base unit for all quantities
 * @param sourcingMethod MAKE or BUY; this is descriptive only
 * @param leadTimeDays non-negative calendar-day lead time
 * @param safetyStock non-negative desired projected balance
 * @param minimumOrderQuantity non-negative minimum suggestion quantity
 * @param orderMultiple positive quantity multiple
 */
public record MrpPolicy(long skuId, String unitCode, MrpSourcingMethod sourcingMethod, int leadTimeDays,
                        BigDecimal safetyStock, BigDecimal minimumOrderQuantity, BigDecimal orderMultiple) {
    /**
     * Creates a policy with non-negative buffer/lot minimum and a positive order multiple.
     *
     * @param skuId Catalog identifier of the planned SKU
     * @param unitCode Catalog base unit for all quantities
     * @param sourcingMethod MAKE or BUY; this is descriptive only
     * @param leadTimeDays non-negative calendar-day lead time
     * @param safetyStock non-negative desired projected balance
     * @param minimumOrderQuantity non-negative minimum suggestion quantity
     * @param orderMultiple positive quantity multiple
     * @throws IllegalArgumentException if an identifier or policy value is invalid
     * @throws NullPointerException if a required value is null
     */
    public MrpPolicy {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(sourcingMethod, "sourcingMethod");
        Objects.requireNonNull(safetyStock, "safetyStock");
        Objects.requireNonNull(minimumOrderQuantity, "minimumOrderQuantity");
        Objects.requireNonNull(orderMultiple, "orderMultiple");
        if (skuId < 1 || leadTimeDays < 0 || safetyStock.signum() < 0
                || minimumOrderQuantity.signum() < 0 || orderMultiple.signum() <= 0) {
            throw new IllegalArgumentException("MRP policy identity, lead time or quantity is invalid");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
    }
}