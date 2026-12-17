// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;

/**
 * Immutable line-level source and target commercial amounts with the effective Pricing tax evidence.
 * @param lineNumber checkout line number
 * @param skuId same-entity Catalog SKU identifier
 * @param sku Catalog SKU code snapshot
 * @param itemName Catalog item name snapshot
 * @param unitCode Catalog base sales/stock unit snapshot
 * @param quantity exact quoted quantity in {@code unitCode}
 * @param sourceBaseUnitPrice source-currency Pricing base unit price
 * @param sourceEffectiveUnitPrice source-currency unit price after Pricing tiers/markup
 * @param sourceSubtotal source-currency line subtotal before discounts
 * @param sourcePromotionDiscount applied source-currency promotion amount
 * @param sourceCouponDiscount applied source-currency coupon amount
 * @param sourceDiscount combined source-currency discount returned by Pricing
 * @param sourceNetAmount source-currency line net
 * @param sourceTaxAmount source-currency line tax
 * @param sourceGrossAmount source-currency line gross
 * @param targetBaseUnitPrice once-converted target-currency base unit price
 * @param targetEffectiveUnitPrice once-converted target-currency effective unit price
 * @param targetSubtotal once-converted target-currency subtotal
 * @param targetDiscount once-converted combined target-currency discount
 * @param netAmount target-currency line net returned by Pricing
 * @param taxAmount target-currency line tax returned by Pricing
 * @param grossAmount target-currency line gross returned by Pricing
 * @param taxCategory effective Pricing tax category code
 * @param taxRuleId effective Pricing tax-rule identifier
 * @param taxRatePercent effective Pricing tax percentage
 * @param taxInclusive whether the effective Pricing rule treats the amount as tax-inclusive
 * @param promotionCode applied promotion code, or empty
 * @param couponCode applied coupon code, or empty
 */
public record StorefrontCheckoutSourceLine(
        int lineNumber, long skuId, String sku, String itemName, String unitCode,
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