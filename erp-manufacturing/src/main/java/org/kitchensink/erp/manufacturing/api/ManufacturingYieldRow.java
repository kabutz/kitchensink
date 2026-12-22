// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Exact reported output quantities for one captured finished-SKU and base-unit group.
 *
 * @param skuId captured finished Catalog SKU identity
 * @param skuCode captured finished SKU code
 * @param unitCode captured finished base unit
 * @param goodQuantity total reported {@link OutputDisposition#GOOD} quantity
 * @param scrapQuantity total reported {@link OutputDisposition#SCRAP} quantity
 * @param reworkQuantity total reported {@link OutputDisposition#REWORK} quantity
 */
public record ManufacturingYieldRow(long skuId, String skuCode, String unitCode, BigDecimal goodQuantity,
                                    BigDecimal scrapQuantity, BigDecimal reworkQuantity) {
    /** Creates one immutable exact-quantity aggregate row. */
    public ManufacturingYieldRow {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(goodQuantity, "goodQuantity");
        Objects.requireNonNull(scrapQuantity, "scrapQuantity");
        Objects.requireNonNull(reworkQuantity, "reworkQuantity");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        if (skuId < 1 || skuCode.isBlank() || skuCode.length() > 40 || unitCode.length() > 12
                || goodQuantity.signum() < 0 || scrapQuantity.signum() < 0 || reworkQuantity.signum() < 0
                || goodQuantity.add(scrapQuantity).add(reworkQuantity).signum() <= 0) {
            throw new IllegalArgumentException("Manufacturing yield row is invalid");
        }
    }
}