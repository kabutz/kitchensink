// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable, chronologically ordered maintenance due-date preview with no operational effects.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param asOf inclusive planning and classification date
 * @param throughDate inclusive preview horizon
 * @param occurrences due dates calculated from the supplied plan snapshots
 */
public record MaintenanceSchedulePreview(long entityId, LocalDate asOf, LocalDate throughDate,
                                         List<MaintenanceScheduleOccurrence> occurrences) {
    /** Validates and defensively orders the preview results. */
    public MaintenanceSchedulePreview {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(throughDate, "throughDate");
        Objects.requireNonNull(occurrences, "occurrences");
        if (entityId < 1 || throughDate.isBefore(asOf) || occurrences.size() > MaintenanceScheduleRequest.MAX_OCCURRENCES) {
            throw new IllegalArgumentException("Maintenance schedule preview is invalid or outside its bounds");
        }
        ArrayList<MaintenanceScheduleOccurrence> ordered = new ArrayList<>(occurrences);
        Set<OccurrenceKey> keys = new HashSet<>();
        for (MaintenanceScheduleOccurrence occurrence : ordered) {
            Objects.requireNonNull(occurrence, "occurrence");
            MaintenanceScheduleStatus expectedStatus = occurrence.dueOn().isBefore(asOf)
                    ? MaintenanceScheduleStatus.OVERDUE
                    : occurrence.dueOn().isEqual(asOf) ? MaintenanceScheduleStatus.DUE : MaintenanceScheduleStatus.UPCOMING;
            if (occurrence.entityId() != entityId || occurrence.dueOn().isAfter(throughDate)
                    || occurrence.status() != expectedStatus
                    || !keys.add(new OccurrenceKey(occurrence.planReference(), occurrence.dueOn()))) {
                throw new IllegalArgumentException("Maintenance occurrences must be unique and consistent with the preview");
            }
        }
        ordered.sort(Comparator.comparing(MaintenanceScheduleOccurrence::dueOn)
                .thenComparing(MaintenanceScheduleOccurrence::planReference)
                .thenComparingLong(MaintenanceScheduleOccurrence::installedAssetId));
        occurrences = List.copyOf(ordered);
    }

    private record OccurrenceKey(String planReference, LocalDate dueOn) {}
}
