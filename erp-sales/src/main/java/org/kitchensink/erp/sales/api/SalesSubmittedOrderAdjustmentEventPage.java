// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One bounded page from an immutable, token-bound Sales adjustment-event date snapshot. */
public record SalesSubmittedOrderAdjustmentEventPage(List<SalesSubmittedOrderAdjustmentEvent> entries,
                                                      LocalDate startsOn, LocalDate endsOn,
                                                      String entityTimeZone, Instant generatedAt,
                                                      long snapshotWatermark, String snapshotToken,
                                                      int page, int size, long total, boolean hasNext) {
    /** Defensively copies the event entries. */
    public SalesSubmittedOrderAdjustmentEventPage {
        entries = List.copyOf(entries);
    }
}