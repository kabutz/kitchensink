// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/** Inclusive, entity-wide daily on-hand FIFO valuation result and its evidence status. */
public record InventoryValuationSeries(LocalDate startsOn, LocalDate endsOn, String currency,
                                       InventoryValuationCompleteness completeness,
                                       List<InventoryValuationDay> days) {
    /** Defensively copies daily values and prevents partial values from masquerading as complete. */
    public InventoryValuationSeries {
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(completeness, "completeness");
        days = List.copyOf(days);
        if (startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Valuation series start must not be after its end.");
        }
        if (completeness == InventoryValuationCompleteness.INCOMPLETE && !days.isEmpty()) {
            throw new IllegalArgumentException("An incomplete valuation cannot include unproven daily values.");
        }
        if (completeness == InventoryValuationCompleteness.COMPLETE) {
            long expectedDays = ChronoUnit.DAYS.between(startsOn, endsOn) + 1;
            if (days.size() != expectedDays) {
                throw new IllegalArgumentException("A complete valuation must include every date in its interval.");
            }
            for (int index = 0; index < days.size(); index++) {
                if (!days.get(index).date().equals(startsOn.plusDays(index))) {
                    throw new IllegalArgumentException("Complete valuation dates must be consecutive and ordered.");
                }
            }
        }
    }
}