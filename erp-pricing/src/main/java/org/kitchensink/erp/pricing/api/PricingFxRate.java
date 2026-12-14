// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Explicit source-to-target currency multiplier effective on one date. */
public record PricingFxRate(String sourceCurrency, String targetCurrency, LocalDate asOf, BigDecimal rate) {}
