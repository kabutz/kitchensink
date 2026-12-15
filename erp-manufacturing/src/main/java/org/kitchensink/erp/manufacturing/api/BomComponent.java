// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

/** One component line in an immutable BOM revision snapshot.
 *
 * @param lineNumber stable one-based position in the revision
 * @param skuId Catalog identifier of the component SKU
 * @param unitCode Catalog base unit used by the component quantity
 * @param quantityPer component quantity per one parent base unit
 * @param expectedScrapFraction expected loss fraction in the range [0, 1)
 */
public record BomComponent(int lineNumber, long skuId, String unitCode, BigDecimal quantityPer,
                           BigDecimal expectedScrapFraction) {
    /**
     * Creates a component line whose quantity is expressed per one base unit of its parent SKU.
     *
     * @throws IllegalArgumentException if the line, SKU, quantity, unit or scrap fraction is invalid
     * @throws NullPointerException if a required value is null
     */
    public BomComponent {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantityPer, "quantityPer");
        Objects.requireNonNull(expectedScrapFraction, "expectedScrapFraction");
        if (lineNumber < 1 || skuId < 1 || quantityPer.signum() <= 0
                || expectedScrapFraction.signum() < 0
                || expectedScrapFraction.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("BOM line, SKU, quantity and scrap fraction are invalid");
        }
        unitCode = normalizeUnitCode(unitCode);
    }

    static String normalizeUnitCode(String unitCode) {
        String trimmed = Objects.requireNonNull(unitCode, "unitCode").trim();
        if (!trimmed.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,19}")) {
            throw new IllegalArgumentException("Unit code must contain 1 to 20 ASCII letters, digits, dots, underscores or hyphens");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }
}