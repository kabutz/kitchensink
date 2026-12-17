// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.time.LocalDate;

/**
 * Customer, pricing and address selections for creating a complete checkout source.
 * The selected address revisions must still be current at creation time. The only supported local
 * {@code shippingOptionCode} is {@code STANDARD_DELIVERY}; its amounts and tax still come from Pricing.
 * @param accountId required same-entity CRM customer
 * @param priceBookId active B2C Pricing book
 * @param couponCode optional Pricing coupon, or blank
 * @param targetCurrency ISO target currency; it must equal the entity's functional currency
 * @param asOf Pricing business date
 * @param billToAddressId selected current CRM billing address
 * @param billToRevision selected billing address revision
 * @param shipToAddressId selected current CRM shipping address
 * @param shipToRevision selected shipping address revision
 * @param shippingOptionCode local delivery estimate option
 */
public record StorefrontCheckoutRequest(long accountId, long priceBookId, String couponCode,
                                        String targetCurrency, LocalDate asOf,
                                        long billToAddressId, int billToRevision,
                                        long shipToAddressId, int shipToRevision,
                                        String shippingOptionCode) {}