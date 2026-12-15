// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.time.LocalDate;
import java.util.List;

/** Complete input for a non-posting, reproducible price simulation. */
public record PricingQuoteRequest(long priceBookId, Long accountId, List<PricingQuoteLineRequest> lines,
                                  String couponCode, String targetCurrency, String countryCode,
                                  LocalDate asOf) {
    /** Defensively copies the requested lines. */
    public PricingQuoteRequest {
        lines = lines == null ? null : List.copyOf(lines);
    }
}
