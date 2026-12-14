// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Date-effective rate, with explicit tax-inclusive or tax-exclusive treatment. */
public record PricingTaxRule(long id, String categoryCode, BigDecimal ratePercent, boolean inclusive,
                             LocalDate startsOn, LocalDate endsOn) {}
