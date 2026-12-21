// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable FIFO carrying value for one Catalog category.
 *
 * @param categoryCode category code or {@code UNCATEGORIZED} for SKUs without an assignment
 * @param categoryName current Catalog category name or {@code Uncategorized} for unassigned SKUs
 * @param value exact FIFO value in the entity's functional currency
 * @param valueShare category value divided by total FIFO value, rounded to four places HALF_UP
 */
public record InventoryCategoryValue(String categoryCode, String categoryName,
                                     BigDecimal value, BigDecimal valueShare) {
    /** Validates the category identity and the exact/rounded monetary values. */
    public InventoryCategoryValue {
        Objects.requireNonNull(categoryCode, "categoryCode");
        Objects.requireNonNull(categoryName, "categoryName");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(valueShare, "valueShare");
        if (categoryCode.isBlank() || categoryName.isBlank() || value.signum() < 0 || value.scale() > 2
                || valueShare.signum() < 0 || valueShare.compareTo(BigDecimal.ONE) > 0 || valueShare.scale() > 4) {
            throw new IllegalArgumentException("Inventory category value is invalid.");
        }
    }
}