// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable date-level capacity scheduling request and caller-supplied daily calendars.
 *
 * @param asOf inclusive first date that may be scheduled
 * @param workOrders draft work-order snapshots to schedule
 * @param capacities daily work-center windows and prior commitments
 */
public record CapacityPlanRequest(LocalDate asOf, List<CapacityWorkOrder> workOrders,
                                  List<WorkCenterCapacity> capacities) {
    /**
     * Creates a request with unique work-order references and work-center/date windows.
     *
     * @param asOf inclusive first date that may be scheduled
     * @param workOrders draft work-order snapshots to schedule
     * @param capacities daily work-center windows and prior commitments
     * @throws IllegalArgumentException if dates or request references are invalid
     * @throws NullPointerException if a required value or list is null
     */
    public CapacityPlanRequest {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(workOrders, "workOrders");
        Objects.requireNonNull(capacities, "capacities");
        workOrders = List.copyOf(workOrders);
        capacities = List.copyOf(capacities);
        Set<String> workOrderReferences = new HashSet<>();
        for (CapacityWorkOrder workOrder : workOrders) {
            if (workOrder.dueDate().isBefore(asOf)) {
                throw new IllegalArgumentException("Work-order due date must be on or after the planning date");
            }
            if (workOrder.releaseOn().isPresent()
                    && (workOrder.releaseOn().orElseThrow().isBefore(asOf)
                    || workOrder.releaseOn().orElseThrow().isAfter(workOrder.dueDate()))) {
                throw new IllegalArgumentException("Work-order release date must be within its planning interval");
            }
            if (!workOrderReferences.add(workOrder.workOrderReference())) {
                throw new IllegalArgumentException("Work-order references must be unique");
            }
        }
        Set<String> capacityWindows = new HashSet<>();
        for (WorkCenterCapacity capacity : capacities) {
            if (capacity.operatingDate().isBefore(asOf)) {
                throw new IllegalArgumentException("Capacity dates must be on or after the planning date");
            }
            String key = capacity.workCenterId() + "\u0000" + capacity.operatingDate();
            if (!capacityWindows.add(key)) {
                throw new IllegalArgumentException("Work-center/date capacity windows must be unique");
            }
        }
    }
}