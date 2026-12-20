// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Complete immutable Storefront-owned checkout financial source. A source is evidence of a local simulation,
 * not a payment, Sales order, stock reservation, shipment, receivable or posting.
 * @param entityId owning legal entity
 * @param checkoutId persistent entity-scoped checkout identity
 * @param sourceActorId original local persona identifier
 * @param requestKey entity/persona checkout creation retry key
 * @param snapshotVersion supported complete-source schema version
 * @param status immutable local simulation outcome; consumers must reject {@link StorefrontCheckoutStatus#DECLINED}
 * @param createdAt persisted UTC checkout event time
 * @param pricedOn Pricing business date
 * @param accountId required CRM customer identifier
 * @param accountReference CRM customer reference snapshot
 * @param accountName CRM customer name snapshot
 * @param priceBookId source Pricing book identifier
 * @param couponCode submitted Pricing coupon, or empty
 * @param sourceCurrency price-book currency for source amounts
 * @param currency target currency for target amounts
 * @param functionalCurrency legal-entity functional currency captured at source creation
 * @param fxRate exact Pricing source-to-target multiplier
 * @param fxAsOf effective date of the captured FX observation, or {@code null} for same-currency quotes
 * @param billTo immutable selected billing address
 * @param shipTo immutable selected shipping address
 * @param shipping selected local option and Pricing shipping estimate
 * @param lines immutable line-level amount and tax snapshots
 * @param sourceMerchandiseNet source-currency merchandise net
 * @param sourceMerchandiseTax source-currency merchandise tax
 * @param sourceMerchandiseGross source-currency merchandise gross
 * @param sourceTotal source-currency merchandise and shipping total
 * @param merchandiseNet target-currency merchandise net
 * @param merchandiseTax target-currency merchandise tax
 * @param merchandiseGross target-currency merchandise gross
 * @param total exact target-currency quote total
 */
public record StorefrontCheckoutSource(
        long entityId, long checkoutId, String sourceActorId, String requestKey,
        int snapshotVersion, StorefrontCheckoutStatus status, Instant createdAt,
        LocalDate pricedOn, long accountId, String accountReference, String accountName,
        long priceBookId, String couponCode, String sourceCurrency, String currency,
        String functionalCurrency, BigDecimal fxRate, LocalDate fxAsOf,
        StorefrontAddressSnapshot billTo, StorefrontAddressSnapshot shipTo,
        StorefrontShippingSnapshot shipping, List<StorefrontCheckoutSourceLine> lines,
        BigDecimal sourceMerchandiseNet, BigDecimal sourceMerchandiseTax,
        BigDecimal sourceMerchandiseGross, BigDecimal sourceTotal,
        BigDecimal merchandiseNet, BigDecimal merchandiseTax,
        BigDecimal merchandiseGross, BigDecimal total) {
    /** Defensively copies the line snapshots. */
    public StorefrontCheckoutSource {
        lines = List.copyOf(lines);
    }
}