// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Quantity-only first-pass production measures for one captured finished SKU and base unit.
 * @param skuId captured finished Catalog SKU identity
 * @param skuCode captured finished SKU code
 * @param unitCode captured finished base unit
 * @param goodQuantity exact reported {@code GOOD} quantity
 * @param scrapQuantity exact reported {@code SCRAP} quantity
 * @param reworkQuantity exact reported {@code REWORK} quantity, counted once as non-good on the first pass
 */
public record ManufacturingYieldReportRow(long skuId, String skuCode, String unitCode, BigDecimal goodQuantity,
        BigDecimal scrapQuantity, BigDecimal reworkQuantity) {
    /** Validates one exact positive-total output group.
     * @throws IllegalArgumentException if identity or quantity values are invalid
     */
    public ManufacturingYieldReportRow {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(goodQuantity, "goodQuantity");
        Objects.requireNonNull(scrapQuantity, "scrapQuantity");
        Objects.requireNonNull(reworkQuantity, "reworkQuantity");
        if (skuId < 1 || skuCode.isBlank() || skuCode.length() > 40 || unitCode.isBlank() || unitCode.length() > 12
                || goodQuantity.signum() < 0 || scrapQuantity.signum() < 0 || reworkQuantity.signum() < 0
                || goodQuantity.add(scrapQuantity).add(reworkQuantity).signum() <= 0) {
            throw new IllegalArgumentException("Manufacturing yield report row is invalid.");
        }
    }

    /** Returns the exact reported output denominator in this row's captured base unit.
     * @return good plus scrap plus rework quantity, without rounding
     */
    public BigDecimal totalReportedQuantity() {
        return goodQuantity.add(scrapQuantity).add(reworkQuantity);
    }

    /** Returns reported first-pass good quantity as a percentage of all reported output.
     * @return percentage rounded to two decimal places using {@link RoundingMode#HALF_UP}
     */
    public BigDecimal reportedFirstPassGoodYieldPercent() {
        return percentage(goodQuantity);
    }

    /** Returns reported scrap quantity as a percentage of all reported output.
     * @return percentage rounded to two decimal places using {@link RoundingMode#HALF_UP}
     */
    public BigDecimal reportedScrapRatePercent() {
        return percentage(scrapQuantity);
    }

    /** Returns reported rework quantity as a percentage of all reported output.
     * @return percentage rounded to two decimal places using {@link RoundingMode#HALF_UP}
     */
    public BigDecimal reportedReworkRatePercent() {
        return percentage(reworkQuantity);
    }

    private BigDecimal percentage(BigDecimal quantity) {
        return quantity.multiply(BigDecimal.valueOf(100))
                .divide(totalReportedQuantity(), 2, RoundingMode.HALF_UP);
    }
}