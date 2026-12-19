// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Persisted entity-scoped work order and immutable Catalog/BOM/routing snapshots.
 *
 * @param id stable work-order identifier
 * @param entityId owning legal entity
 * @param reference entity-local human-readable reference
 * @param skuId Catalog finished-SKU identifier
 * @param skuCode Catalog SKU code captured at draft creation
 * @param skuName Catalog SKU name captured at draft creation
 * @param quantity planned output in the captured Catalog base unit
 * @param unitCode captured Catalog base unit
 * @param requiredOn date used to select the BOM revision
 * @param state current persisted state; completion remains outside the production-run slice
 * @param createdAt UTC creation timestamp
 * @param materials immutable path-level BOM explosion snapshot
 * @param operations immutable routing operations frozen at release, or empty before release/without a route
 * @param history immutable creation, release, cancellation and production-start events
 */
public record WorkOrder(long id, long entityId, String reference, long skuId, String skuCode, String skuName,
                        BigDecimal quantity, String unitCode, LocalDate requiredOn, WorkOrderState state,
                        Instant createdAt, List<WorkOrderMaterial> materials, List<WorkOrderOperation> operations,
                        List<WorkOrderHistoryEntry> history) {
    /** Creates a validated immutable aggregate view. */
    public WorkOrder {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(skuName, "skuName");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(requiredOn, "requiredOn");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(materials, "materials");
        Objects.requireNonNull(operations, "operations");
        Objects.requireNonNull(history, "history");
        int expectedHistorySize = switch (state) {
            case DRAFT -> 1;
            case RELEASED, CANCELLED -> 2;
            case IN_PROGRESS -> 3;
            case COMPLETED -> throw new IllegalArgumentException("Completed work orders are outside this slice");
        };
        if (id < 1 || entityId < 1 || skuId < 1 || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Persisted work order is invalid");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        materials = List.copyOf(materials);
        operations = List.copyOf(operations);
        history = List.copyOf(history);
        if (reference.isBlank() || skuCode.isBlank() || skuName.isBlank() || history.isEmpty()
                || history.size() != expectedHistorySize) {
            throw new IllegalArgumentException("Work-order snapshot identity or history is incomplete");
        }
        for (int index = 0; index < materials.size(); index++) {
            if (materials.get(index).lineNumber() != index + 1) {
                throw new IllegalArgumentException("Work-order material lines must be contiguous and ordered");
            }
        }
        int previousOperationSequence = 0;
        for (WorkOrderOperation operation : operations) {
            if (operation.entityId() != entityId || operation.workOrderId() != id
                    || operation.operationSequence() <= previousOperationSequence) {
                throw new IllegalArgumentException("Frozen work-order operations must be owned and ordered");
            }
            previousOperationSequence = operation.operationSequence();
        }
        for (int index = 0; index < history.size(); index++) {
            if (history.get(index).eventNumber() != index + 1) {
                throw new IllegalArgumentException("Work-order history events must be contiguous and ordered");
            }
        }
        if (history.getLast().toState() != state) {
            throw new IllegalArgumentException("Work-order state must match its latest history event");
        }
    }
}