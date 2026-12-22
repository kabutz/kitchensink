// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Entity-wide quantity-only first-pass yield from immutable Manufacturing output reports.
 * @param entityId selected legal entity identifier
 * @param entityCode selected legal entity code
 * @param entityName selected legal entity display name
 * @param startsOn inclusive first Manufacturing business date
 * @param endsOn inclusive last Manufacturing business date
 * @param timeZone current entity zone used for date defaults and display, not to reinterpret business dates
 * @param generatedAt report cutoff passed to the Manufacturing owner read
 * @param sourceSnapshotAt Manufacturing source snapshot time
 * @param rows exact per-SKU/base-unit quantities and their independently calculated percentages
 * @param status calculated or explicitly empty period state
 * @param limitationNote explains the current-state snapshot limitation
 */
public record ManufacturingYieldReport(long entityId, String entityCode, String entityName,
        LocalDate startsOn, LocalDate endsOn, ZoneId timeZone, Instant generatedAt, Instant sourceSnapshotAt,
        List<ManufacturingYieldReportRow> rows, ManufacturingYieldReportStatus status, String limitationNote) {
    private record GroupKey(long skuId, String skuCode, String unitCode) {}

    /** Validates the selected range, source snapshot, and one-row-per-group contract. */
    public ManufacturingYieldReport {
        Objects.requireNonNull(entityCode, "entityCode");
        Objects.requireNonNull(entityName, "entityName");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(sourceSnapshotAt, "sourceSnapshotAt");
        Objects.requireNonNull(rows, "rows");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(limitationNote, "limitationNote");
        rows = List.copyOf(rows);
        Set<GroupKey> groups = new HashSet<>();
        for (ManufacturingYieldReportRow row : rows) {
            if (!groups.add(new GroupKey(row.skuId(), row.skuCode(), row.unitCode()))) {
                throw new IllegalArgumentException("Manufacturing yield report contains a duplicate SKU/unit group.");
            }
        }
        if (entityId < 1 || entityCode.isBlank() || entityName.isBlank() || startsOn.isAfter(endsOn)
                || ChronoUnit.DAYS.between(startsOn, endsOn) > 365
                || endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))
                || generatedAt.isAfter(sourceSnapshotAt) || limitationNote.isBlank()
                || rows.isEmpty() != (status == ManufacturingYieldReportStatus.NO_REPORTED_OUTPUT)) {
            throw new IllegalArgumentException("Manufacturing yield report values are invalid.");
        }
    }
}