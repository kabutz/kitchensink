// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Receipt or adjustment item expressed in a Catalog unit.
 * @param skuId entity-owned catalog SKU
 * Quantities and base-unit costs support six decimal places up to 9999999999999.999999.
 * Captured layer/movement-line values after cent rounding must fit 99999999999999999.99.
 *
 * @param quantity positive quantity in unitCode; converted base quantity must fit the bound and serialized quantity must equal serial count
 * @param unitCode catalog unit code
 * @param unitCost cost per base unit, required for positive stock additions
 * @param lotCode required for LOT tracking and rejected for other tracking policies
 * @param expiresOn optional lot expiration date
 * @param serialNumbers one unique serial per base unit for SERIAL tracking
 * @param memo short movement explanation
 */
public record StockItemRequest(long skuId, BigDecimal quantity, String unitCode, BigDecimal unitCost,
                               String lotCode, LocalDate expiresOn, List<String> serialNumbers, String memo) {
    /** Copies serial identifiers and normalizes a missing list to empty. */
    public StockItemRequest {
        serialNumbers = serialNumbers == null ? List.of() : List.copyOf(serialNumbers);
    }
}
