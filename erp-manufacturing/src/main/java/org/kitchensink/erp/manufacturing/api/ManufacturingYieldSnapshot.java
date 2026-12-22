// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable entity/date-scoped snapshot of reported first-pass production quantities.
 *
 * @param entityId owning legal entity
 * @param startsOn inclusive first business date
 * @param endsOn inclusive last business date
 * @param generatedAt report-generation cutoff for output-report recording times
 * @param sourceSnapshotAt source-clock time captured for the consistent Manufacturing read
 * @param rows exact totals grouped by captured finished SKU and base unit
 */
public record ManufacturingYieldSnapshot(long entityId, LocalDate startsOn, LocalDate endsOn, Instant generatedAt,
                                         Instant sourceSnapshotAt, List<ManufacturingYieldRow> rows) {
    /** Creates an immutable snapshot, allowing an empty row list when no matching output exists. */
    public ManufacturingYieldSnapshot {
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(sourceSnapshotAt, "sourceSnapshotAt");
        Objects.requireNonNull(rows, "rows");
        rows = List.copyOf(rows);
        if (entityId < 1 || startsOn.isAfter(endsOn) || generatedAt.isAfter(sourceSnapshotAt)) {
            throw new IllegalArgumentException("Manufacturing yield snapshot scope is invalid");
        }
    }
}