// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Complete immutable checkout source passed across the accepted Workflow-to-Sales boundary.
 * Target amounts are already in the entity's functional currency and must never be converted again.
 * @param sourceCheckoutId persistent entity-scoped Storefront checkout identity
 * @param sourceActorId original local persona that created the source
 * @param sourceSnapshotVersion complete supported source schema version
 * @param accountId same-entity CRM customer identifier
 * @param accountReference CRM customer reference captured by the source
 * @param accountName CRM customer name captured by the source
 * @param priceBookId source Pricing book identifier
 * @param pricedOn Pricing business date
 * @param sourceCurrency price-book currency for source amounts
 * @param currency target currency for all target amounts
 * @param functionalCurrency legal-entity functional currency captured by Storefront
 * @param fxRate exact captured source-to-target multiplier
 * @param fxAsOf effective source-to-target Pricing observation date, or {@code null} for same currency
 * @param billTo immutable captured billing address
 * @param shipTo immutable captured shipping address
 * @param shipping immutable selected shipping estimate and tax evidence
 * @param lines immutable line-level source and target amounts
 * @param sourceMerchandiseNet source-currency merchandise net
 * @param sourceMerchandiseTax source-currency merchandise tax
 * @param sourceMerchandiseGross source-currency merchandise gross
 * @param sourceTotal source-currency merchandise and shipping total
 * @param merchandiseNet target-currency merchandise net
 * @param merchandiseTax target-currency merchandise tax
 * @param merchandiseGross target-currency merchandise gross
 * @param total exact target-currency quote total
 */
public record SalesCheckoutOrderRequest(
        long sourceCheckoutId, String sourceActorId, int sourceSnapshotVersion,
        long accountId, String accountReference, String accountName,
        long priceBookId, LocalDate pricedOn, String sourceCurrency, String currency,
        String functionalCurrency,
        BigDecimal fxRate, LocalDate fxAsOf,
        SalesOrderAddressSnapshot billTo, SalesOrderAddressSnapshot shipTo,
        SalesShippingSnapshot shipping, List<SalesCheckoutOrderLineRequest> lines,
        BigDecimal sourceMerchandiseNet, BigDecimal sourceMerchandiseTax,
        BigDecimal sourceMerchandiseGross, BigDecimal sourceTotal,
        BigDecimal merchandiseNet, BigDecimal merchandiseTax,
        BigDecimal merchandiseGross, BigDecimal total) {
    /** Defensively copies the line snapshots. */
    public SalesCheckoutOrderRequest {
        lines = List.copyOf(lines);
    }
}