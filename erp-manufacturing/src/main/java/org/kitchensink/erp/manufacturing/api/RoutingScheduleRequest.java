// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Non-persisting scheduling request with explicit route dates and capacity snapshots.
 *
 * @param asOf inclusive first date that may be scheduled
 * @param workOrders draft output requirements, route-selection dates and optional release dates
 * @param capacities caller-supplied daily work-center capacity and commitment snapshots
 */
public record RoutingScheduleRequest(LocalDate asOf, List<RoutingWorkOrderRequest> workOrders,
                                     List<WorkCenterCapacity> capacities) {
    /** Validates unique references and work-center/date capacity windows. */
    public RoutingScheduleRequest {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(workOrders, "workOrders");
        Objects.requireNonNull(capacities, "capacities");
        workOrders = List.copyOf(workOrders);
        capacities = List.copyOf(capacities);
        Set<String> references = new HashSet<>();
        for (RoutingWorkOrderRequest workOrder : workOrders) {
            Objects.requireNonNull(workOrder, "workOrder");
            if (workOrder.dueDate().isBefore(asOf) || workOrder.routingEffectiveOn().isBefore(asOf)
                    || workOrder.releaseOn().filter(date -> date.isBefore(asOf)
                    || date.isAfter(workOrder.dueDate())).isPresent()
                    || !references.add(workOrder.workOrderReference())) {
                throw new IllegalArgumentException("Schedule work-order dates or references are invalid");
            }
        }
        Set<String> windows = new HashSet<>();
        for (WorkCenterCapacity capacity : capacities) {
            Objects.requireNonNull(capacity, "capacity");
            String key = capacity.workCenterId() + "\u0000" + capacity.operatingDate();
            if (capacity.operatingDate().isBefore(asOf) || !windows.add(key)) {
                throw new IllegalArgumentException("Schedule capacity dates or work-center windows are invalid");
            }
        }
    }
}