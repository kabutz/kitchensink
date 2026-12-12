// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Objects;

/** Pure recurrence calculation for a caller-supplied preventive-maintenance schedule preview. */
public final class MaintenanceSchedulePlanner {
    /** Creates the stateless maintenance schedule planner. */
    public MaintenanceSchedulePlanner() {}

    /**
     * Calculates every interval date after each plan's last completion through the inclusive horizon.
     * Recurrences remain anchored to that supplied completion date; future completions are not assumed.
     * The preview neither resolves the snapshots nor creates or updates maintenance work.
     *
     * @param request bounded same-entity plan snapshots and inclusive date range
     * @return immutable due-date occurrences sorted by due date, plan reference, then asset identifier
     * @throws NullPointerException if request is null
     * @throws IllegalArgumentException if the expanded schedule exceeds its public result bound
     */
    public MaintenanceSchedulePreview preview(MaintenanceScheduleRequest request) {
        Objects.requireNonNull(request, "request");
        long occurrenceCount = 0;
        for (MaintenancePlanSnapshot plan : request.plans()) {
            long elapsedDays = ChronoUnit.DAYS.between(plan.lastCompletedOn(), request.throughDate());
            long planOccurrences = elapsedDays / plan.intervalDays();
            if (planOccurrences > MaintenanceScheduleRequest.MAX_OCCURRENCES - occurrenceCount) {
                throw new IllegalArgumentException("Maintenance schedule exceeds the supported occurrence limit");
            }
            occurrenceCount += planOccurrences;
        }

        ArrayList<MaintenanceScheduleOccurrence> occurrences = new ArrayList<>((int) occurrenceCount);
        for (MaintenancePlanSnapshot plan : request.plans()) {
            long elapsedDays = ChronoUnit.DAYS.between(plan.lastCompletedOn(), request.throughDate());
            long planOccurrences = elapsedDays / plan.intervalDays();
            for (long occurrence = 1; occurrence <= planOccurrences; occurrence++) {
                LocalDate dueOn = plan.lastCompletedOn().plusDays((long) plan.intervalDays() * occurrence);
                MaintenanceScheduleStatus status = dueOn.isBefore(request.asOf())
                        ? MaintenanceScheduleStatus.OVERDUE
                        : dueOn.isEqual(request.asOf()) ? MaintenanceScheduleStatus.DUE
                        : MaintenanceScheduleStatus.UPCOMING;
                occurrences.add(new MaintenanceScheduleOccurrence(request.entityId(), plan.planReference(),
                        plan.installedAssetId(), dueOn, status));
            }
        }
        return new MaintenanceSchedulePreview(request.entityId(), request.asOf(), request.throughDate(), occurrences);
    }
}
