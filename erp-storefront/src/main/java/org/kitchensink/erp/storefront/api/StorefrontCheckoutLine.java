// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;

/**
 * Immutable priced cart line retained with a checkout simulation.
 * Net, tax and gross amounts use the checkout target currency; discount uses the source price-book currency.
 * @param skuId Catalog SKU identifier
 * @param sku SKU code snapshot
 * @param name product-name snapshot
 * @param quantity accepted cart quantity
 * @param netAmount target-currency net amount
 * @param taxAmount target-currency tax amount
 * @param grossAmount target-currency gross amount
 * @param discount source-currency discount amount
 * @param taxCategory Pricing tax-category snapshot
 */
public record StorefrontCheckoutLine(long skuId, String sku, String name, BigDecimal quantity,
                                     BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                     BigDecimal discount, String taxCategory) {}
