// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/** One bounded, stable-ID-ordered current-state employee detail page.
 * @param entityId selected legal entity
 * @param startsOn inclusive first local date
 * @param endsOn inclusive final local date
 * @param timeZone current entity zone used for local shift boundaries
 * @param generatedAt Workforce source-snapshot generation instant
 * @param page zero-based page index
 * @param pageSize maximum requested employee rows
 * @param hasNext whether another detail page exists
 * @param rows authorized employee details in Workforce stable-ID order
 */
public record WorkforceUtilizationDetailPage(long entityId, LocalDate startsOn, LocalDate endsOn,
        ZoneId timeZone, Instant generatedAt, int page, int pageSize, boolean hasNext,
        List<WorkforceUtilizationDetailRow> rows) {
    /** Copies rows and rejects a page outside the selected entity or source bounds. */
    public WorkforceUtilizationDetailPage {
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        rows = List.copyOf(rows);
        long previousEmployeeId = 0;
        for (WorkforceUtilizationDetailRow row : rows) {
            if (row.employeeId() <= previousEmployeeId) {
                throw new IllegalArgumentException("Workforce utilization rows must use stable employee-ID order.");
            }
            previousEmployeeId = row.employeeId();
        }
        if (entityId < 1 || endsOn.isBefore(startsOn) || page < 0 || page > 1000
                || pageSize < 1 || pageSize > 100 || rows.size() > pageSize) {
            throw new IllegalArgumentException("Invalid workforce utilization detail page.");
        }
    }

    /** @return whether the selected page follows the first page */
    public boolean hasPrevious() {
        return page > 0;
    }
}