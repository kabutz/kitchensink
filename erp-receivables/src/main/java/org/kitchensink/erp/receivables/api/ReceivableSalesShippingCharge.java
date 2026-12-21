// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/**
 * Captured shipping amounts in the Sales order currency and their pricing-time tax evidence.
 * Amount components are retained exactly and must balance as net plus tax equals gross. Tax is not
 * recalculated from the target-currency net amount and rate because source-currency tax may have
 * been rounded before currency conversion.
 *
 * @param currency Sales order currency for the captured amounts
 * @param netAmount captured target-currency net amount, in exact cents
 * @param taxAmount captured target-currency tax amount, in exact cents
 * @param grossAmount captured target-currency gross amount, in exact cents
 * @param taxCategory captured Pricing tax category
 * @param taxRuleId captured effective Pricing tax-rule identifier
 * @param taxRatePercent captured effective tax rate as a percentage
 * @param taxInclusive whether the captured Pricing rule treats the amount as tax-inclusive
 */
public record ReceivableSalesShippingCharge(String currency, BigDecimal netAmount, BigDecimal taxAmount,
                                            BigDecimal grossAmount, String taxCategory, long taxRuleId,
                                            BigDecimal taxRatePercent, boolean taxInclusive) {}