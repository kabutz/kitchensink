// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;

/** Local estimate rule combining a fixed fee, per-gram amount and optional free-shipping threshold. */
public record PricingShippingRule(PricingChannel channel, String countryCode, String currency,
                                  BigDecimal flatFee, BigDecimal perGram, BigDecimal freeOver,
                                  String taxCategoryCode) {}
