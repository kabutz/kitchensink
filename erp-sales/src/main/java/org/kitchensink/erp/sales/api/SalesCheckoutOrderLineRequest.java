// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/**
 * Immutable Pricing source and target evidence for one checkout order line.
 * @param lineNumber positive contiguous source line number
 * @param skuId entity-scoped Catalog SKU identifier
 * @param skuCode captured Catalog SKU code
 * @param description captured item description
 * @param unitCode captured Catalog base sales/stock unit
 * @param quantity exact source quantity in {@code unitCode}
 * @param sourceBaseUnitPrice source-currency Pricing base unit price
 * @param sourceEffectiveUnitPrice source-currency effective unit price
 * @param sourceSubtotal source-currency line subtotal before discounts
 * @param sourcePromotionDiscount applied source-currency promotion amount
 * @param sourceCouponDiscount applied source-currency coupon amount
 * @param sourceDiscount combined source-currency discount from Pricing
 * @param sourceNetAmount source-currency line net
 * @param sourceTaxAmount source-currency line tax
 * @param sourceGrossAmount source-currency line gross
 * @param targetBaseUnitPrice once-converted target-currency base unit price
 * @param targetEffectiveUnitPrice once-converted target-currency effective unit price
 * @param targetSubtotal once-converted target-currency line subtotal
 * @param targetDiscount once-converted combined target-currency discount
 * @param netAmount target-currency line net returned by Pricing
 * @param taxAmount target-currency line tax returned by Pricing
 * @param grossAmount target-currency line gross returned by Pricing
 * @param taxCategory captured effective Pricing tax category
 * @param taxRuleId captured effective Pricing tax-rule identifier
 * @param taxRatePercent captured effective Pricing tax percentage
 * @param taxInclusive whether the effective Pricing rule treats the amount as tax-inclusive
 * @param promotionCode applied promotion code, or empty
 * @param couponCode applied coupon code, or empty
 */
public record SalesCheckoutOrderLineRequest(
        int lineNumber, long skuId, String skuCode, String description, String unitCode,
        BigDecimal quantity,
        BigDecimal sourceBaseUnitPrice, BigDecimal sourceEffectiveUnitPrice,
        BigDecimal sourceSubtotal, BigDecimal sourcePromotionDiscount,
        BigDecimal sourceCouponDiscount, BigDecimal sourceDiscount,
        BigDecimal sourceNetAmount, BigDecimal sourceTaxAmount, BigDecimal sourceGrossAmount,
        BigDecimal targetBaseUnitPrice, BigDecimal targetEffectiveUnitPrice,
        BigDecimal targetSubtotal, BigDecimal targetDiscount,
        BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
        String taxCategory, long taxRuleId, BigDecimal taxRatePercent,
        boolean taxInclusive, String promotionCode, String couponCode) {}