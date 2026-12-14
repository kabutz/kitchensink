// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Validates public routing value-object bounds and defensive-copy behavior. */
class RoutingContractsTest {
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    private static final RoutingOperation OPERATION = new RoutingOperation(1, 1, BigDecimal.ZERO, BigDecimal.ONE);

    @Test
    void normalizesAndRejectsWorkCenterIdentityAndPageBounds() {
        assertEquals(new WorkCenterRequest("CELL-1", "Assembly"),
                new WorkCenterRequest(" cell-1 ", " Assembly "));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenterRequest("bad code", "Assembly"));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenterRequest("CELL", " "));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenterRequest("CELL", "x".repeat(121)));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenterRequest("CELL", "bad\nname"));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenter(0, "CELL", "Assembly"));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenter(1, "cell", "Assembly"));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenter(1, "CELL", " "));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenter(1, "CELL", "x".repeat(121)));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenter(1, "CELL", "bad\nname"));
        assertThrows(NullPointerException.class, () -> new WorkCenterPage(null, 0, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenterPage(List.of(), -1, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkCenterPage(List.of(), 0, 0, false));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkCenterPage(List.of(), 1001, 1, false));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkCenterPage(List.of(new WorkCenter(1, "CELL", "Cell"),
                        new WorkCenter(2, "CELL-2", "Cell 2")), 0, 1, false));
    }

    @Test
    void validatesRoutingRevisionIdentityDatesOperationsAndPageBounds() {
        assertThrows(IllegalArgumentException.class,
                () -> request(" ", 1, "A", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> request("key", 0, "A", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> request("key", 1, "bad code", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> request("key", 1, "A", DATE, DATE.minusDays(1), List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> request("key", 1, "A", DATE, null, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request("key", 1, "A", DATE, null, List.of(OPERATION, OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> request("key", 1, "A", DATE, null, List.of(new RoutingOperation(1, 1,
                        new BigDecimal("9".repeat(121)), BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(0, 1, "EA", "A", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(1, 0, "EA", "A", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(1, 1, "bad unit", "A", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(1, 1, "EA", "bad code", DATE, null, List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(1, 1, "EA", "A", DATE, DATE.minusDays(1), List.of(OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(1, 1, "EA", "A", DATE, null, List.of(OPERATION, OPERATION)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevision(1, 1, "EA", "A", DATE, null, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevisionPage(List.of(), 0, 101, false));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevisionPage(List.of(), 1001, 1, false));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingRevisionPage(List.of(new RoutingRevision(1, 1, "EA", "A", DATE, null,
                        List.of(OPERATION)), new RoutingRevision(2, 1, "EA", "B", DATE, null,
                        List.of(OPERATION))), 0, 1, false));
    }

    @Test
    void validatesScheduleWorkOrderDatesReferencesCapacityWindowsAndDefensiveCopies() {
        RoutingWorkOrderRequest valid = new RoutingWorkOrderRequest("WO-1", 1, BigDecimal.ONE, DATE, DATE);
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingWorkOrderRequest(" ", 1, BigDecimal.ONE, DATE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingWorkOrderRequest("WO\n1", 1, BigDecimal.ONE, DATE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingWorkOrderRequest("WO", 0, BigDecimal.ONE, DATE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingWorkOrderRequest("WO", 1, BigDecimal.ZERO, DATE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingWorkOrderRequest("WO", 1, BigDecimal.ONE, DATE.plusDays(1), DATE));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(valid, valid), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(new RoutingWorkOrderRequest("WO-2", 1,
                        BigDecimal.ONE, DATE.minusDays(2), DATE.minusDays(1))), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(new RoutingWorkOrderRequest("WO-3", 1,
                        BigDecimal.ONE, DATE.minusDays(1), DATE)), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(new RoutingWorkOrderRequest("WO-RELEASE-OLD", 1,
                        BigDecimal.ONE, DATE, DATE.plusDays(1), DATE.minusDays(1))), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(new RoutingWorkOrderRequest("WO-RELEASE-LATE", 1,
                        BigDecimal.ONE, DATE, DATE.plusDays(1), DATE.plusDays(2))), List.of()));
        WorkCenterCapacity capacity = new WorkCenterCapacity(1, DATE, BigDecimal.ONE, BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(), List.of(capacity, capacity)));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(), List.of(new WorkCenterCapacity(1,
                        DATE.minusDays(1), BigDecimal.ONE, BigDecimal.ZERO))));
        RoutingScheduleRequest request = new RoutingScheduleRequest(DATE, List.of(valid), List.of(capacity));
        assertThrows(UnsupportedOperationException.class, () -> request.workOrders().clear());
        assertThrows(UnsupportedOperationException.class, () -> request.capacities().clear());
        assertThrows(NullPointerException.class,
                () -> new RoutingScheduleRequest(DATE, Arrays.asList((RoutingWorkOrderRequest) null), List.of()));
        assertThrows(NullPointerException.class,
                () -> new RoutingScheduleRequest(DATE, List.of(), Arrays.asList((WorkCenterCapacity) null)));
    }

    private RoutingRevisionRequest request(String requestKey, long skuId, String revisionCode,
                                           LocalDate effectiveFrom, LocalDate effectiveThrough,
                                           List<RoutingOperation> operations) {
        return new RoutingRevisionRequest(requestKey, skuId, revisionCode, effectiveFrom, effectiveThrough,
                operations);
    }
}