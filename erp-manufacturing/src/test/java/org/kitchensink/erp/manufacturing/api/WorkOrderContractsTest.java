// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Verifies validation and defensive-copy guarantees on public work-order snapshots. */
class WorkOrderContractsTest {
    private static final Instant NOW = Instant.parse("2026-03-15T10:15:30Z");
    private static final LocalDate REQUIRED_ON = LocalDate.of(2026, 4, 5);
    private static final WorkOrderHistoryEntry CREATED = new WorkOrderHistoryEntry(1, null,
            WorkOrderState.DRAFT, null, "admin", NOW);
    private static final WorkOrderHistoryEntry CANCELLED = new WorkOrderHistoryEntry(2,
            WorkOrderState.DRAFT, WorkOrderState.CANCELLED, "Demand withdrawn", "admin", NOW);
    private static final WorkOrderHistoryEntry RELEASED = new WorkOrderHistoryEntry(2,
            WorkOrderState.DRAFT, WorkOrderState.RELEASED, "Ready for production", "admin", NOW);
    private static final WorkOrderHistoryEntry IN_PROGRESS = new WorkOrderHistoryEntry(3,
            WorkOrderState.RELEASED, WorkOrderState.IN_PROGRESS, "First component issue run", "admin", NOW);
    private static final WorkOrderHistoryEntry COMPLETED = new WorkOrderHistoryEntry(4,
            WorkOrderState.IN_PROGRESS, WorkOrderState.COMPLETED, null, "admin", NOW);
    private static final ExplodedComponent COMPONENT = new ExplodedComponent(2, "EA", BigDecimal.ONE,
            1, List.of(1L, 2L), List.of(3L), List.of(1));

    @Test
    void defensivelyCopiesValidDraftAndPageSnapshots() {
        List<WorkOrderMaterial> materials = new ArrayList<>(List.of(new WorkOrderMaterial(1, COMPONENT)));
        List<WorkOrderHistoryEntry> history = new ArrayList<>(List.of(CREATED));
        WorkOrder workOrder = order(1, 1, 1, "WO-1", "FG", "Finished good", BigDecimal.ONE,
                "EA", WorkOrderState.DRAFT, materials, history);
        materials.clear();
        history.clear();

        assertEquals(1, workOrder.materials().size());
        assertEquals(1, workOrder.history().size());
        assertEquals(List.of(workOrder), new WorkOrderPage(List.of(workOrder), 0, 1, false).entries());
        assertThrows(UnsupportedOperationException.class, () -> workOrder.materials().clear());

        List<WorkOrderOperation> operations = new ArrayList<>(List.of(
                new WorkOrderOperation(11, 1, 1, 10, 21, "Assembly", 31)));
        WorkOrder withOperations = orderWithOperations(1, 1, 1, "WO-OPS", "FG", "Finished", BigDecimal.ONE,
                "EA", WorkOrderState.RELEASED, List.of(), operations, List.of(CREATED, RELEASED));
        operations.clear();
        assertEquals(1, withOperations.operations().size());
        assertThrows(UnsupportedOperationException.class, () -> withOperations.operations().clear());

        WorkOrder released = order(2, 1, 1, "WO-2", "FG", "Finished", BigDecimal.ONE,
                "EA", WorkOrderState.RELEASED, List.of(), List.of(CREATED, RELEASED));
        WorkOrder inProgress = order(3, 1, 1, "WO-3", "FG", "Finished", BigDecimal.ONE,
                "EA", WorkOrderState.IN_PROGRESS, List.of(), List.of(CREATED, RELEASED, IN_PROGRESS));
        WorkOrder completed = orderWithOperations(4, 1, 1, "WO-4", "FG", "Finished", BigDecimal.ONE,
                "EA", WorkOrderState.COMPLETED, List.of(), List.of(
                        new WorkOrderOperation(12, 1, 4, 10, 21, "Assembly", 31)),
                List.of(CREATED, RELEASED, IN_PROGRESS, COMPLETED));
        assertEquals(WorkOrderState.RELEASED, released.state());
        assertEquals(WorkOrderState.IN_PROGRESS, inProgress.state());
        assertEquals(WorkOrderState.COMPLETED, completed.state());
    }

    @Test
    void rejectsInvalidDraftRequestIdentityQuantityAndDates() {
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("bad key", "WO-1", 1, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("request", "bad reference", 1, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", 0, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", 1, new BigDecimal("9".repeat(121)), REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", 1, new BigDecimal("1e-121"), REQUIRED_ON));
        assertThrows(NullPointerException.class,
                () -> new WorkOrderDraftRequest(null, "WO-1", 1, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(NullPointerException.class,
                () -> new WorkOrderDraftRequest("request", null, 1, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(NullPointerException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", 1, null, REQUIRED_ON));
        assertThrows(NullPointerException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", 1, BigDecimal.ONE, null));
    }

    @Test
    void rejectsInvalidHistoryTransitionsAndActorIds() {
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(0, null, WorkOrderState.DRAFT, null, "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(1, WorkOrderState.DRAFT, WorkOrderState.DRAFT, null, "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(1, null, WorkOrderState.CANCELLED, null, "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(1, null, WorkOrderState.DRAFT, "unexpected", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(2, null, WorkOrderState.DRAFT, "reason", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(2, WorkOrderState.DRAFT, WorkOrderState.CANCELLED,
                        " ", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(2, WorkOrderState.DRAFT, WorkOrderState.CANCELLED,
                        "x".repeat(241), "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(2, WorkOrderState.DRAFT, WorkOrderState.CANCELLED,
                        "bad\nreason", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(3, WorkOrderState.DRAFT, WorkOrderState.CANCELLED,
                        "reason", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(4, WorkOrderState.RELEASED, WorkOrderState.COMPLETED,
                        null, "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(3, WorkOrderState.DRAFT, WorkOrderState.IN_PROGRESS,
                        "reason", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(1, null, WorkOrderState.DRAFT, null, " ", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderHistoryEntry(1, null, WorkOrderState.DRAFT, null, "a".repeat(81), NOW));
    }

    @Test
    void rejectsInvalidWorkOrderAggregateAndMaterialLineSnapshots() {
        assertThrows(IllegalArgumentException.class,
                () -> order(0, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 0, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 0, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ZERO,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.RELEASED, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "éA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, " ", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", " ", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", " ", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.CANCELLED, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.COMPLETED, List.of(), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.DRAFT, List.of(new WorkOrderMaterial(2, COMPONENT)), List.of(CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                        "EA", WorkOrderState.CANCELLED, List.of(), List.of(CANCELLED, CREATED)));
        assertThrows(IllegalArgumentException.class,
                () -> orderWithOperations(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE, "EA",
                        WorkOrderState.RELEASED, List.of(),
                        List.of(new WorkOrderOperation(11, 1, 2, 10, 21, "Assembly", 31)),
                        List.of(CREATED, RELEASED)));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderOperation(0, 1, 1, 10, 21, "Assembly", 31));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderMaterial(0, COMPONENT));
    }

    @Test
    void rejectsWorkOrderPageBoundsAndOversizedEntries() {
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderPage(List.of(), -1, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderPage(List.of(), 1001, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderPage(List.of(), 0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkOrderPage(List.of(), 0, 101, false));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderPage(List.of(validDraft()), 0, 0, false));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderPage(List.of(validDraft(), validDraft()), 0, 1, false));
        assertThrows(NullPointerException.class, () -> new WorkOrderPage(null, 0, 1, false));
    }

    private WorkOrder validDraft() {
        return order(1, 1, 1, "WO-1", "FG", "Finished", BigDecimal.ONE,
                "EA", WorkOrderState.DRAFT, List.of(), List.of(CREATED));
    }

    private WorkOrder order(long id, long entityId, long skuId, String reference, String skuCode, String skuName,
                            BigDecimal quantity, String unitCode, WorkOrderState state,
                            List<WorkOrderMaterial> materials, List<WorkOrderHistoryEntry> history) {
        return orderWithOperations(id, entityId, skuId, reference, skuCode, skuName, quantity, unitCode, state,
                materials, List.of(), history);
    }

    private WorkOrder orderWithOperations(long id, long entityId, long skuId, String reference, String skuCode,
                                          String skuName, BigDecimal quantity, String unitCode, WorkOrderState state,
                                          List<WorkOrderMaterial> materials, List<WorkOrderOperation> operations,
                                          List<WorkOrderHistoryEntry> history) {
        return new WorkOrder(id, entityId, reference, skuId, skuCode, skuName, quantity, unitCode,
                REQUIRED_ON, state, NOW, materials, operations, history);
    }
}
