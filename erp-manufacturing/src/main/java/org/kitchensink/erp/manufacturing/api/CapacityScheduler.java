// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Deterministic backward scheduler over caller-supplied daily work-center capacity snapshots. */
public final class CapacityScheduler {
    /** Creates a stateless date-level capacity scheduler. */
    public CapacityScheduler() {
    }

    /**
     * Schedules draft work orders by due date and stable reference, without persisting or reserving capacity.
     *
     * <p>Each order is tentatively allocated in reverse routing sequence, latest-first within each operation.
     * Operations use {@code setup minutes + run minutes per unit × order quantity}. If any operation cannot
     * fit by its latest allowed date, all tentative allocations for that work order are discarded, and the
     * conflict reports its total required, available and short minutes. Same-day operation precedence is
     * date-level only; this calculation does not assign intra-day start times.</p>
     *
     * @param request planning date, draft work orders, routes and daily capacity snapshots
     * @return deterministic schedules or unscheduled capacity conflicts, ordered by due date/reference
     * @throws IllegalArgumentException if route requests or work-center capacity windows are inconsistent
     * @throws NullPointerException if the request or any row is null
     */
    public CapacityPlan schedule(CapacityPlanRequest request) {
        Objects.requireNonNull(request, "request");
        Map<CapacityKey, WorkCenterCapacity> capacities = indexCapacities(request.capacities());
        List<CapacityWorkOrder> orderedOrders = request.workOrders().stream()
                .sorted(Comparator.comparing(CapacityWorkOrder::dueDate)
                        .thenComparing(CapacityWorkOrder::workOrderReference))
                .toList();
        Map<CapacityKey, BigDecimal> acceptedLoad = new HashMap<>();
        List<WorkOrderSchedule> schedules = new ArrayList<>();

        for (CapacityWorkOrder workOrder : orderedOrders) {
            Map<CapacityKey, BigDecimal> tentativeLoad = new HashMap<>();
            List<OperationAllocation> operationAllocations = new ArrayList<>();
            LocalDate latestFinish = workOrder.dueDate();
            LocalDate earliestStart = workOrder.releaseOn().orElse(request.asOf());
            CapacityConflict conflict = null;
            List<RoutingOperation> operations = workOrder.routing().operations();
            for (int index = operations.size() - 1; index >= 0; index--) {
                RoutingOperation operation = operations.get(index);
                BigDecimal requiredMinutes = operation.setupMinutes()
                        .add(operation.runMinutesPerUnit().multiply(workOrder.quantity()));
                conflict = allocateOperation(earliestStart, operation, requiredMinutes, latestFinish,
                        capacities, acceptedLoad, tentativeLoad, operationAllocations);
                if (conflict != null) {
                    break;
                }
                latestFinish = operationAllocations.getLast().startOn();
            }

            if (conflict == null) {
                tentativeLoad.forEach((key, minutes) -> acceptedLoad.merge(key, minutes, BigDecimal::add));
                operationAllocations.sort(Comparator.comparingInt(OperationAllocation::sequence));
                schedules.add(new WorkOrderSchedule(workOrder.workOrderReference(), workOrder.skuId(),
                        workOrder.dueDate(), true, operationAllocations, List.of()));
            } else {
                schedules.add(new WorkOrderSchedule(workOrder.workOrderReference(), workOrder.skuId(),
                        workOrder.dueDate(), false, List.of(), List.of(conflict)));
            }
        }
        return new CapacityPlan(request.asOf(), schedules);
    }

    private Map<CapacityKey, WorkCenterCapacity> indexCapacities(List<WorkCenterCapacity> windows) {
        Map<CapacityKey, WorkCenterCapacity> indexed = new HashMap<>();
        for (WorkCenterCapacity window : windows) {
            Objects.requireNonNull(window, "capacity window");
            CapacityKey key = new CapacityKey(window.workCenterId(), window.operatingDate());
            if (indexed.putIfAbsent(key, window) != null) {
                throw new IllegalArgumentException("Work-center/date capacity windows must be unique");
            }
        }
        return indexed;
    }

    private CapacityConflict allocateOperation(LocalDate earliestStart, RoutingOperation operation,
                                               BigDecimal requiredMinutes, LocalDate latestFinish,
                                               Map<CapacityKey, WorkCenterCapacity> capacities,
                                               Map<CapacityKey, BigDecimal> acceptedLoad,
                                               Map<CapacityKey, BigDecimal> tentativeLoad,
                                               List<OperationAllocation> operationAllocations) {
        List<WorkCenterCapacity> candidateWindows = capacities.values().stream()
                .filter(window -> window.workCenterId() == operation.workCenterId())
                .filter(window -> !window.operatingDate().isBefore(earliestStart)
                        && !window.operatingDate().isAfter(latestFinish))
                .sorted(Comparator.comparing(WorkCenterCapacity::operatingDate).reversed())
                .toList();
        BigDecimal availableMinutes = candidateWindows.stream()
                .map(window -> freeMinutes(window, acceptedLoad, tentativeLoad))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (availableMinutes.compareTo(requiredMinutes) < 0) {
            return new CapacityConflict(operation.sequence(), operation.workCenterId(), requiredMinutes,
                    availableMinutes, requiredMinutes.subtract(availableMinutes));
        }

        BigDecimal remainingMinutes = requiredMinutes;
        List<DailyCapacityAllocation> dailyAllocations = new ArrayList<>();
        for (WorkCenterCapacity window : candidateWindows) {
            BigDecimal freeMinutes = freeMinutes(window, acceptedLoad, tentativeLoad);
            BigDecimal allocatedMinutes = freeMinutes.min(remainingMinutes);
            if (allocatedMinutes.signum() > 0) {
                CapacityKey key = new CapacityKey(window.workCenterId(), window.operatingDate());
                tentativeLoad.merge(key, allocatedMinutes, BigDecimal::add);
                dailyAllocations.add(new DailyCapacityAllocation(window.operatingDate(), allocatedMinutes));
                remainingMinutes = remainingMinutes.subtract(allocatedMinutes);
            }
            if (remainingMinutes.signum() == 0) {
                break;
            }
        }
        LocalDate startOn = dailyAllocations.stream().map(DailyCapacityAllocation::operatingDate)
                .min(LocalDate::compareTo).orElseThrow();
        LocalDate finishOn = dailyAllocations.stream().map(DailyCapacityAllocation::operatingDate)
                .max(LocalDate::compareTo).orElseThrow();
        operationAllocations.add(new OperationAllocation(operation.sequence(), operation.workCenterId(),
                requiredMinutes, startOn, finishOn, dailyAllocations));
        return null;
    }

    private BigDecimal freeMinutes(WorkCenterCapacity window, Map<CapacityKey, BigDecimal> acceptedLoad,
                                   Map<CapacityKey, BigDecimal> tentativeLoad) {
        CapacityKey key = new CapacityKey(window.workCenterId(), window.operatingDate());
        BigDecimal free = window.capacityMinutes().subtract(window.committedMinutes())
                .subtract(acceptedLoad.getOrDefault(key, BigDecimal.ZERO))
                .subtract(tentativeLoad.getOrDefault(key, BigDecimal.ZERO));
        return free.max(BigDecimal.ZERO);
    }

    private record CapacityKey(long workCenterId, LocalDate operatingDate) {
    }
}