// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Inclusive, entity-scoped posted COGS read with the history proving its attribution.
 * @param entityId selected legal entity
 * @param startsOn inclusive first journal date
 * @param endsOn inclusive last journal date
 * @param coverageStartsOn first full calendar date supported by the recorded mapping history, or {@code null}
 *                         when no history has been recorded
 * @param currency entity functional currency
 * @param availability whether the requested amount is complete and attributable
 * @param netAmount posted debits less credits, or {@code null} when unavailable
 * @param mappingHistory relevant COGS role-history events, including the mapping in force at period start
 *                       when coverage permits it
 * @param journalSources posted COGS journals with source and reversal links
 * @param limitationNote explanation of availability and history limits
 */
public record CogsPeriod(long entityId, LocalDate startsOn, LocalDate endsOn, LocalDate coverageStartsOn,
                         String currency, CogsPeriodAvailability availability, BigDecimal netAmount,
                         List<AccountMappingHistoryEvent> mappingHistory,
                         List<CogsJournalSource> journalSources, String limitationNote) {
    /** Validates report bounds and makes the evidence collections immutable. */
    public CogsPeriod {
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(availability, "availability");
        Objects.requireNonNull(mappingHistory, "mappingHistory");
        Objects.requireNonNull(journalSources, "journalSources");
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (entityId < 1 || startsOn.isAfter(endsOn) || currency.isBlank() || limitationNote.isBlank()
                || availability == CogsPeriodAvailability.AVAILABLE
                        && (coverageStartsOn == null || coverageStartsOn.isAfter(startsOn) || netAmount == null)
                || availability == CogsPeriodAvailability.UNAVAILABLE && netAmount != null) {
            throw new IllegalArgumentException("COGS period result is inconsistent.");
        }
        mappingHistory = List.copyOf(mappingHistory);
        journalSources = List.copyOf(journalSources);
    }
}