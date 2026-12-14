// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable date-level capacity plan ordered by due date and stable work-order reference.
 *
 * @param asOf inclusive first date in the planning window
 * @param workOrders sorted schedule results
 */
public record CapacityPlan(LocalDate asOf, List<WorkOrderSchedule> workOrders) {
    /** Creates a sorted, immutable work-order schedule result. */
    public CapacityPlan {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(workOrders, "workOrders");
        List<WorkOrderSchedule> ordered = new ArrayList<>(workOrders);
        ordered.sort(Comparator.comparing(WorkOrderSchedule::dueDate)
                .thenComparing(WorkOrderSchedule::workOrderReference));
        Set<String> references = new HashSet<>();
        for (WorkOrderSchedule schedule : ordered) {
            if (!references.add(schedule.workOrderReference())) {
                throw new IllegalArgumentException("Capacity plan work-order references must be unique");
            }
        }
        workOrders = List.copyOf(ordered);
    }
}