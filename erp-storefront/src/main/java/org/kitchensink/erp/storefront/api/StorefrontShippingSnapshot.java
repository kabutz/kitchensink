// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;

/**
 * Immutable selected local shipping estimate and source/target Pricing tax evidence.
 * @param optionCode selected local estimate option
 * @param methodCode local delivery method code
 * @param description local estimate description; it is not shipment evidence
 * @param sourceNet source-currency shipping net returned by Pricing
 * @param sourceTax source-currency shipping tax returned by Pricing
 * @param sourceGross source-currency shipping gross returned by Pricing
 * @param netAmount target-currency shipping net returned by Pricing
 * @param taxAmount target-currency shipping tax returned by Pricing
 * @param grossAmount target-currency shipping gross returned by Pricing
 * @param taxCategory effective Pricing shipping tax category
 * @param taxRuleId effective Pricing shipping tax-rule identifier
 * @param taxRatePercent effective Pricing shipping tax percentage
 * @param taxInclusive whether the effective rule treats the amount as tax-inclusive
 */
public record StorefrontShippingSnapshot(
        String optionCode, String methodCode, String description,
        BigDecimal sourceNet, BigDecimal sourceTax, BigDecimal sourceGross,
        BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
        String taxCategory, long taxRuleId, BigDecimal taxRatePercent,
        boolean taxInclusive) {}