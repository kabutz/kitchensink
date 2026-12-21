// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** One bounded, stable-ID-ordered current-state employee page from a Workforce read snapshot. */
public record WorkforceUtilizationEmployeePage(long entityId, LocalDate startsOn, LocalDate endsOn, ZoneId timeZone,
                                              Instant generatedAt, int page, int size, boolean hasNext,
                                              List<WorkforceUtilizationEmployee> rows) {
    /**
     * Copies the rows so callers cannot mutate the returned page.
     * @param entityId owning legal entity
     * @param startsOn inclusive report start date
     * @param endsOn inclusive report end date
     * @param timeZone current entity time zone used for local shift boundaries
     * @param generatedAt instant the source snapshot was generated
     * @param page zero-based page index
     * @param size requested page size
     * @param hasNext whether another employee page exists
     * @param rows bounded employee rows in stable ID order
     */
    public WorkforceUtilizationEmployeePage {
        rows = List.copyOf(rows);
    }
}