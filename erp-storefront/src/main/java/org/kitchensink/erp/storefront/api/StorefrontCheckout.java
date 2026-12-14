// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Immutable historical, non-posting checkout snapshot. Exact retries return the same record; changing terms or
 * payment outcome with the same entity/persona request key is rejected. A later payment attempt after a decline
 * requires a new request key and creates a separate snapshot.
 * @param id persistent entity-scoped identifier
 * @param requestKey caller-supplied retry key scoped to entity and persona
 * @param accountId optional CRM customer identifier
 * @param status immutable simulation outcome
 * @param paymentMessage explanation that no real payment or order was posted
 * @param priceBookId source Pricing book identifier
 * @param asOf calculation business date
 * @param sourceCurrency price-book currency used for source discounts
 * @param currency target currency used by persisted line and total amounts
 * @param couponCode submitted Pricing coupon, or empty
 * @param countryCode destination country
 * @param merchandiseNet target-currency merchandise net amount
 * @param merchandiseTax target-currency merchandise tax
 * @param shippingGross target-currency shipping total including tax
 * @param total target-currency total
 * @param createdAt persisted UTC event time
 * @param lines immutable line-level amount snapshots
 */
public record StorefrontCheckout(long id, String requestKey, Long accountId,
                                 StorefrontCheckoutStatus status, String paymentMessage,
                                 long priceBookId, LocalDate asOf, String sourceCurrency, String currency,
                                 String couponCode, String countryCode,
                                 BigDecimal merchandiseNet, BigDecimal merchandiseTax,
                                 BigDecimal shippingGross, BigDecimal total,
                                 Instant createdAt, List<StorefrontCheckoutLine> lines) {
    /** Copies line snapshots to keep checkout history immutable. */
    public StorefrontCheckout {
        lines = List.copyOf(lines);
    }
}
