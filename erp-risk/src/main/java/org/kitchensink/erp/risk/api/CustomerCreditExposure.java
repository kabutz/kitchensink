// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Customer credit exposure in entity functional currency.
 * <p>Policy: {@code exposure = openAR + uninvoicedOrderNet}. Open AR comes from
 * Receivables posted invoice open balances. Uninvoiced order net is the sum over
 * sales order lines of {@code max(0, ordered - cancelled - invoiced) * unitPrice}
 * (HALF_UP scale 2). Amounts already on open invoices are never added again via
 * the order side.
 */
public record CustomerCreditExposure(long entityId, long crmAccountId, String accountReference,
                                     String accountName, String creditStatus, String functionalCurrency,
                                     LocalDate asOf, BigDecimal openArFunctional,
                                     BigDecimal uninvoicedOrderNetFunctional, BigDecimal exposureFunctional,
                                     BigDecimal creditLimitFunctional, boolean overLimit,
                                     boolean missingFx, List<String> missingFxCurrencies,
                                     String policyNote) {
    /** Defensively copies FX-missing currency codes. */
    public CustomerCreditExposure {
        missingFxCurrencies = List.copyOf(missingFxCurrencies);
    }
}
