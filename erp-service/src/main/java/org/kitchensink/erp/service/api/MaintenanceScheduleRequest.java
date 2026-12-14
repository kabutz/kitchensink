// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Bounded, caller-supplied snapshots for a non-persisting maintenance calendar preview.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param asOf inclusive date used to classify due occurrences
 * @param throughDate inclusive last date in the preview horizon
 * @param plans same-entity recurring plan and asset snapshots
 */
public record MaintenanceScheduleRequest(long entityId, LocalDate asOf, LocalDate throughDate,
                                         List<MaintenancePlanSnapshot> plans) {
    /** Maximum plan snapshots accepted in a single preview. */
    public static final int MAX_PLANS = 500;
    /** Maximum due occurrences returned by one preview. */
    public static final int MAX_OCCURRENCES = 10_000;

    /** Validates scope and bounds, and takes an immutable copy of the input snapshots. */
    public MaintenanceScheduleRequest {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(throughDate, "throughDate");
        Objects.requireNonNull(plans, "plans");
        if (entityId < 1 || throughDate.isBefore(asOf) || plans.size() > MAX_PLANS) {
            throw new IllegalArgumentException("Maintenance schedule request is invalid or outside its bounds");
        }
        List<MaintenancePlanSnapshot> copy = List.copyOf(plans);
        Set<String> planReferences = new HashSet<>();
        for (MaintenancePlanSnapshot plan : copy) {
            if (plan.entityId() != entityId
                    || !planReferences.add(plan.planReference())) {
                throw new IllegalArgumentException("Maintenance plans must be unique and within the request scope");
            }
        }
        plans = copy;
    }
}
