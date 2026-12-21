// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.platform.api.LegalEntity;

/** Whole-cohort accepted-quote conversion counts and one bounded detail page.
 * @param entity authorized legal entity
 * @param acceptedFrom inclusive UTC cohort start date
 * @param acceptedThrough inclusive UTC cohort end date
 * @param asOf inclusive observation cutoff instant supplied by the caller
 * @param generatedAt snapshot-start instant for this report query
 * @param acceptedQuoteCount all accepted quotes in the selected cohort, including immature quotes
 * @param maturedQuoteCount denominator of quotes whose full observation window elapsed by {@code asOf}
 * @param convertedQuoteCount numerator of matured quotes with at least one linked Sales order in-window
 * @param immatureQuoteCount accepted quotes with an incomplete observation window at {@code asOf}
 * @param conversionRatePercent converted matured quotes divided by matured quotes, rounded HALF_UP to two decimals;
 *                               null when {@code status} is {@code NO_DATA}
 * @param status {@code NO_DATA} when there are no matured quotes, otherwise {@code CALCULATED}
 * @param page zero-based report page
 * @param size requested page size
 * @param hasNext whether another accepted-quote detail page exists
 * @param rows accepted quote details in deterministic acceptance-time and quote-ID order
 */
public record QuoteConversionReport(LegalEntity entity, LocalDate acceptedFrom, LocalDate acceptedThrough,
                                    Instant asOf, Instant generatedAt, long acceptedQuoteCount,
                                    long maturedQuoteCount, long convertedQuoteCount, long immatureQuoteCount,
                                    BigDecimal conversionRatePercent, QuoteConversionRateStatus status,
                                    int page, int size, boolean hasNext, List<QuoteConversionRow> rows) {
    /** Defensively copies the displayed quote rows. */
    public QuoteConversionReport {
        rows = List.copyOf(rows);
    }
}