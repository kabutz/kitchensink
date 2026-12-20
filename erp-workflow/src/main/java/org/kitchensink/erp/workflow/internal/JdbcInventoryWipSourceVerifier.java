// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionAuthorization;
import org.kitchensink.erp.inventory.api.InventoryWipSourceClassification;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;

/** Persists Workflow-owned WIP source events and supplies Inventory's fail-closed provenance verifier. */
public final class JdbcInventoryWipSourceVerifier implements InventoryWipSourceVerifier {
    private final JdbcTemplate jdbc;
    private final PlatformService platform;

    /** Creates the Workflow-owned WIP source event store and Inventory verifier. */
    public JdbcInventoryWipSourceVerifier(JdbcTemplate jdbc, PlatformService platform) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
    }

    /** Records one immutable source event for each verified production-run issue line in the caller's transaction. */
    void recordSourceEvents(Actor actor, long entityId, long workOrderId, long productionRunId,
                            List<ProductionRunLine> lines) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requirePositive(workOrderId, "Work order");
        requirePositive(productionRunId, "Production run");
        Objects.requireNonNull(lines, "lines");
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("A production run must have at least one WIP source line.");
        }
        Set<SourceLineKey> seen = new HashSet<>();
        for (ProductionRunLine line : lines) {
            Objects.requireNonNull(line, "production run line");
            SourceLineKey key = new SourceLineKey(line.movementId(), line.movementLineNumber());
            if (!seen.add(key)) {
                throw new IllegalArgumentException("A production run cannot link one Inventory line more than once.");
            }
            SourceEvent existing = sourceEvent(entityId, key.movementId(), key.lineNumber());
            if (existing != null) {
                if (!existing.matches(workOrderId, productionRunId, line.materialLineNumber())) {
                    throw new IllegalStateException("An Inventory issue line already has different Workflow provenance.");
                }
                continue;
            }
            jdbc.update("INSERT INTO workflow_wip_source_event (entity_id, issue_movement_id, issue_line_number, "
                            + "work_order_id, production_run_id, material_line_number, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, key.movementId(), key.lineNumber(), workOrderId, productionRunId,
                    line.materialLineNumber(), actor.id());
        }
    }

    /** {@inheritDoc} */
    @Override
    public InventoryWipSourceResolution resolveWipSourceLink(Actor actor, long entityId,
                                                              long issueMovementId, int issueLineNumber) {
        authorize(actor, entityId, issueMovementId, issueLineNumber);
        SourceEvent event = sourceEvent(entityId, issueMovementId, issueLineNumber);
        if (event == null) {
            return new InventoryWipSourceResolution(InventoryWipSourceClassification.UNKNOWN,
                    null, null, null, null);
        }
        return new InventoryWipSourceResolution(InventoryWipSourceClassification.LINKED,
                event.workOrderId(), event.productionRunId(), event.materialLineNumber(), event.id());
    }

    /** {@inheritDoc} */
    @Override
    public InventoryWipDispositionAuthorization authorizeWipDisposition(Actor actor, long entityId,
                                                                         long workflowEventId,
                                                                         long issueMovementId,
                                                                         int issueLineNumber,
                                                                         String kind, String requestHash) {
        authorize(actor, entityId, issueMovementId, issueLineNumber);
        requirePositive(workflowEventId, "Workflow event");
        SourceEvent event = sourceEvent(entityId, issueMovementId, issueLineNumber);
        if (event == null || event.id() != workflowEventId) {
            throw new IllegalArgumentException("Workflow event does not authorize this WIP source line.");
        }
        return new InventoryWipDispositionAuthorization(InventoryWipSourceClassification.LINKED,
                event.id(), issueMovementId, issueLineNumber, kind, requestHash);
    }

    private SourceEvent sourceEvent(long entityId, long issueMovementId, int issueLineNumber) {
        return jdbc.query("SELECT id, work_order_id, production_run_id, material_line_number "
                        + "FROM workflow_wip_source_event WHERE entity_id = ? AND issue_movement_id = ? "
                        + "AND issue_line_number = ?",
                (rs, row) -> new SourceEvent(rs.getLong("id"), rs.getLong("work_order_id"),
                        rs.getLong("production_run_id"), rs.getInt("material_line_number")),
                entityId, issueMovementId, issueLineNumber).stream().findFirst().orElse(null);
    }

    private static void authorize(Actor actor, long entityId, long issueMovementId, int issueLineNumber) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(issueMovementId, "Inventory movement");
        requirePositive(issueLineNumber, "Inventory movement line");
    }

    private static void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators can verify Workflow WIP source links.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private record SourceEvent(long id, long workOrderId, long productionRunId, int materialLineNumber) {
        boolean matches(long expectedWorkOrderId, long expectedProductionRunId, int expectedMaterialLineNumber) {
            return workOrderId == expectedWorkOrderId && productionRunId == expectedProductionRunId
                    && materialLineNumber == expectedMaterialLineNumber;
        }
    }

    private record SourceLineKey(long movementId, int lineNumber) {}
}