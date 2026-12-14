// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CapacitySchedulerTest {
    private final CapacityScheduler scheduler = new CapacityScheduler();

    @Test
    void schedulesOperationsBackwardUsingSetupRunRateAndExistingCapacity() {
        RoutingSnapshot routing = routing(100, "EA",
                operation(10, 1, "5", "10"), operation(20, 2, "2", "3"));
        CapacityWorkOrder order = order("WO-1", 100, "EA", "2", "2026-04-10", routing);
        CapacityPlan plan = scheduler.schedule(request("2026-04-01", List.of(order), List.of(
                capacity(1, "2026-04-09", "30", "5"), capacity(2, "2026-04-10", "10", "2"))));

        WorkOrderSchedule result = plan.workOrders().getFirst();
        assertTrue(result.scheduled());
        assertEquals(List.of(10, 20), result.operations().stream().map(OperationAllocation::sequence).toList());
        decimal("25", result.operations().get(0).requiredMinutes());
        decimal("8", result.operations().get(1).requiredMinutes());
        assertEquals(LocalDate.parse("2026-04-09"), result.operations().get(0).startOn());
        assertEquals(LocalDate.parse("2026-04-10"), result.operations().get(1).finishOn());
    }

    @Test
    void splitsOperationAcrossDailyWindowsInLatestFirstAllocationOrder() {
        RoutingSnapshot routing = routing(100, "EA", operation(1, 1, "0", "5"));
        CapacityWorkOrder order = order("WO-2", 100, "EA", "2", "2026-04-02", routing);

        WorkOrderSchedule result = scheduler.schedule(request("2026-04-01", List.of(order), List.of(
                capacity(1, "2026-04-01", "5", "0"), capacity(1, "2026-04-02", "5", "0"))))
                .workOrders().getFirst();

        OperationAllocation allocation = result.operations().getFirst();
        assertTrue(result.scheduled());
        decimal("10", allocation.requiredMinutes());
        assertEquals(LocalDate.parse("2026-04-01"), allocation.startOn());
        assertEquals(LocalDate.parse("2026-04-02"), allocation.finishOn());
        assertEquals(List.of(LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-02")),
                allocation.dailyAllocations().stream().map(DailyCapacityAllocation::operatingDate).toList());
        decimal("5", allocation.dailyAllocations().get(0).minutes());
        decimal("5", allocation.dailyAllocations().get(1).minutes());
    }

    @Test
    void doesNotBorrowCapacityFromBeforeItsReleaseDate() {
        RoutingSnapshot routing = routing(100, "EA", operation(1, 1, "0", "5"));
        CapacityWorkOrder order = order("WO-RELEASE", 100, "EA", "2", "2026-04-04",
                "2026-04-03", routing);

        WorkOrderSchedule result = scheduler.schedule(request("2026-04-01", List.of(order), List.of(
                capacity(1, "2026-04-02", "5", "0"), capacity(1, "2026-04-03", "5", "0"))))
                .workOrders().getFirst();

        assertFalse(result.scheduled());
        assertTrue(result.operations().isEmpty());
        decimal("5", result.conflicts().getFirst().availableMinutes());
        decimal("5", result.conflicts().getFirst().shortageMinutes());
    }

    @Test
    void canScheduleUsingCapacityOnTheInclusiveReleaseDate() {
        LocalDate releaseOn = LocalDate.parse("2026-04-03");
        RoutingSnapshot routing = routing(100, "EA", operation(1, 1, "0", "5"));
        CapacityWorkOrder order = order("WO-RELEASE-BOUNDARY", 100, "EA", "2",
                "2026-04-03", "2026-04-03", routing);

        WorkOrderSchedule result = scheduler.schedule(request("2026-04-01", List.of(order), List.of(
                capacity(1, "2026-04-02", "10", "0"), capacity(1, "2026-04-03", "10", "0"))))
                .workOrders().getFirst();

        assertTrue(result.scheduled());
        assertEquals(releaseOn, result.operations().getFirst().startOn());
    }

    @Test
    void enforcesRoutingSequenceDateDeadline() {
        RoutingSnapshot routing = routing(100, "EA",
                operation(1, 1, "0", "5"), operation(2, 2, "0", "5"));
        CapacityWorkOrder order = order("WO-3", 100, "EA", "1", "2026-04-05", routing);

        WorkOrderSchedule result = scheduler.schedule(request("2026-04-01", List.of(order), List.of(
                capacity(1, "2026-04-04", "5", "0"), capacity(2, "2026-04-03", "5", "0"))))
                .workOrders().getFirst();

        assertFalse(result.scheduled());
        assertTrue(result.operations().isEmpty());
        assertEquals(1, result.conflicts().getFirst().sequence());
        decimal("5", result.conflicts().getFirst().shortageMinutes());
    }

    @Test
    void releasesTentativeCapacityWhenAnEarlierOperationCannotFit() {
        RoutingSnapshot blockedRoute = routing(100, "EA",
                operation(1, 1, "0", "5"), operation(2, 2, "0", "10"));
        RoutingSnapshot availableRoute = routing(200, "EA", operation(1, 2, "0", "10"));
        CapacityWorkOrder blocked = order("WO-A", 100, "EA", "1", "2026-04-02", blockedRoute);
        CapacityWorkOrder canUseReleasedSlot = order("WO-B", 200, "EA", "1", "2026-04-02", availableRoute);

        CapacityPlan result = scheduler.schedule(request("2026-04-01",
                List.of(canUseReleasedSlot, blocked), List.of(capacity(2, "2026-04-02", "10", "0"))));

        assertEquals(List.of("WO-A", "WO-B"),
                result.workOrders().stream().map(WorkOrderSchedule::workOrderReference).toList());
        assertFalse(result.workOrders().get(0).scheduled());
        assertTrue(result.workOrders().get(0).operations().isEmpty());
        assertEquals(1, result.workOrders().get(0).conflicts().getFirst().sequence());
        assertTrue(result.workOrders().get(1).scheduled());
        decimal("10", result.workOrders().get(1).operations().getFirst().requiredMinutes());
    }

    @Test
    void reportsCapacityAfterExistingCommitmentsAndOrdersByDueDate() {
        CapacityWorkOrder later = order("WO-LATER", 100, "EA", "1", "2026-04-03",
                routing(100, "EA", operation(1, 1, "0", "8")));
        CapacityWorkOrder earlier = order("WO-EARLIER", 100, "EA", "1", "2026-04-02",
                routing(100, "EA", operation(1, 1, "0", "7")));

        CapacityPlan result = scheduler.schedule(request("2026-04-01", List.of(later, earlier), List.of(
                capacity(1, "2026-04-02", "10", "3"))));

        assertEquals("WO-EARLIER", result.workOrders().getFirst().workOrderReference());
        assertTrue(result.workOrders().getFirst().scheduled());
        assertEquals("WO-LATER", result.workOrders().get(1).workOrderReference());
        assertFalse(result.workOrders().get(1).scheduled());
        decimal("0", result.workOrders().get(1).conflicts().getFirst().availableMinutes());
        decimal("8", result.workOrders().get(1).conflicts().getFirst().shortageMinutes());
    }

    @Test
    void preservesExactFractionalMinuteArithmetic() {
        RoutingSnapshot routing = routing(100, "EA", operation(1, 1, "0.2", "0.1"));
        CapacityWorkOrder order = order("WO-4", 100, "EA", "3", "2026-04-02", routing);

        WorkOrderSchedule result = scheduler.schedule(request("2026-04-01", List.of(order),
                List.of(capacity(1, "2026-04-02", "0.5", "0")))).workOrders().getFirst();

        assertTrue(result.scheduled());
        decimal("0.5", result.operations().getFirst().requiredMinutes());
    }

    @Test
    void rejectsInvalidRoutesWindowsAndScheduleSnapshots() {
        LocalDate date = LocalDate.parse("2026-04-01");
        BigDecimal zero = BigDecimal.ZERO;
        BigDecimal one = BigDecimal.ONE;
        RoutingOperation validOperation = operation(1, 1, "0", "1");
        RoutingSnapshot validRouting = routing(100, "EA", validOperation);
        CapacityWorkOrder validOrder = order("WO-5", 100, "EA", "1", "2026-04-02", validRouting);
        WorkCenterCapacity validWindow = capacity(1, "2026-04-02", "1", "0");
        DailyCapacityAllocation daily = new DailyCapacityAllocation(date, one);
        OperationAllocation allocation = new OperationAllocation(1, 1, one, date, date, List.of(daily));
        CapacityConflict conflict = new CapacityConflict(1, 1, one, zero, one);
        WorkOrderSchedule validSchedule = new WorkOrderSchedule("WO-5", 100,
                LocalDate.parse("2026-04-02"), true, List.of(allocation), List.of());

        assertThrows(IllegalArgumentException.class, () -> operation(0, 1, "0", "1"));
        assertThrows(IllegalArgumentException.class, () -> operation(1, 0, "0", "1"));
        assertThrows(IllegalArgumentException.class, () -> operation(1, 1, "-1", "1"));
        assertThrows(IllegalArgumentException.class, () -> operation(1, 1, "0", "0"));
        assertThrows(IllegalArgumentException.class, () -> routing(0, "EA", validOperation));
        assertThrows(IllegalArgumentException.class, () -> routing(100, "EA", " ", validOperation));
        assertThrows(IllegalArgumentException.class, () -> routing(100, "EA", validOperation,
                operation(1, 2, "0", "1")));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingSnapshot(100, "EA", "R1", List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> order(" ", 100, "EA", "1", "2026-04-02", validRouting));
        assertThrows(IllegalArgumentException.class,
                () -> order("WO-6", 100, "EA", "0", "2026-04-02", validRouting));
        assertThrows(IllegalArgumentException.class, () -> order("WO-6", 200, "EA", "1",
                "2026-04-02", validRouting));
        assertThrows(IllegalArgumentException.class, () -> order("WO-6", 100, "KG", "1",
                "2026-04-02", validRouting));
        assertThrows(IllegalArgumentException.class, () -> capacity(0, "2026-04-02", "1", "0"));
        assertThrows(IllegalArgumentException.class, () -> capacity(1, "2026-04-02", "-1", "0"));
        assertThrows(IllegalArgumentException.class, () -> capacity(1, "2026-04-02", "1", "-1"));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlanRequest(date,
                List.of(order("WO-7", 100, "EA", "1", "2026-04-02", validRouting),
                        order("WO-7", 100, "EA", "1", "2026-04-02", validRouting)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlanRequest(date, List.of(validOrder),
                List.of(validWindow, validWindow)));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlanRequest(date,
                List.of(order("WO-8", 100, "EA", "1", "2026-03-31", validRouting)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlanRequest(date,
                List.of(order("WO-RELEASE-OLD", 100, "EA", "1", "2026-04-02", "2026-03-31", validRouting)),
                List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlanRequest(date,
                List.of(order("WO-RELEASE-LATE", 100, "EA", "1", "2026-04-02", "2026-04-03", validRouting)),
                List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlanRequest(date, List.of(),
                List.of(capacity(1, "2026-03-31", "1", "0"))));
        assertThrows(IllegalArgumentException.class, () -> new DailyCapacityAllocation(date, zero));
        assertThrows(IllegalArgumentException.class, () -> new OperationAllocation(0, 1, one,
                date, date, List.of(daily)));
        assertThrows(IllegalArgumentException.class, () -> new OperationAllocation(1, 1, one,
                date.plusDays(1), date, List.of(daily)));
        assertThrows(IllegalArgumentException.class, () -> new OperationAllocation(1, 1, one,
                date, date, List.of(daily, daily)));
        assertThrows(IllegalArgumentException.class, () -> new OperationAllocation(1, 1, one,
                date, date, List.of(new DailyCapacityAllocation(date, new BigDecimal("0.5")))));
        assertThrows(IllegalArgumentException.class, () -> new CapacityConflict(1, 1, one,
                one, one));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderSchedule("WO-9", 100,
                date, true, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderSchedule("WO-9", 100,
                date, false, List.of(allocation), List.of(conflict)));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderSchedule("WO-9", 100,
                date, false, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new CapacityPlan(date,
                List.of(validSchedule, validSchedule)));
        assertThrows(UnsupportedOperationException.class, () -> validRouting.operations().clear());
    }

    private RoutingOperation operation(int sequence, long workCenterId, String setup, String runPerUnit) {
        return new RoutingOperation(sequence, workCenterId, new BigDecimal(setup), new BigDecimal(runPerUnit));
    }

    private RoutingSnapshot routing(long skuId, String unit, RoutingOperation... operations) {
        return routing(skuId, unit, "R1", operations);
    }

    private RoutingSnapshot routing(long skuId, String unit, String revision, RoutingOperation... operations) {
        return new RoutingSnapshot(skuId, unit, revision, List.of(operations));
    }

    private CapacityWorkOrder order(String reference, long skuId, String unit, String quantity,
                                    String dueDate, RoutingSnapshot routing) {
        return new CapacityWorkOrder(reference, skuId, unit, new BigDecimal(quantity),
                LocalDate.parse(dueDate), routing);
    }

    private CapacityWorkOrder order(String reference, long skuId, String unit, String quantity,
                                    String dueDate, String releaseOn, RoutingSnapshot routing) {
        return new CapacityWorkOrder(reference, skuId, unit, new BigDecimal(quantity),
                LocalDate.parse(dueDate), LocalDate.parse(releaseOn), routing);
    }

    private WorkCenterCapacity capacity(long workCenterId, String date, String minutes, String committed) {
        return new WorkCenterCapacity(workCenterId, LocalDate.parse(date), new BigDecimal(minutes),
                new BigDecimal(committed));
    }

    private CapacityPlanRequest request(String asOf, List<CapacityWorkOrder> workOrders,
                                        List<WorkCenterCapacity> capacities) {
        return new CapacityPlanRequest(LocalDate.parse(asOf), workOrders, capacities);
    }

    private void decimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}