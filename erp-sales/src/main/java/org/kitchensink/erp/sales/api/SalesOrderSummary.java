// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/**
 * Per-currency count and full net value of confirmed, nonterminal Sales orders.
 * @param currency ISO 4217 code for the order values
 * @param orderCount number of orders represented
 * @param netAmount sum of full order net amounts before tax, in the specified currency
 */
public record SalesOrderSummary(String currency, long orderCount, BigDecimal netAmount) {
}