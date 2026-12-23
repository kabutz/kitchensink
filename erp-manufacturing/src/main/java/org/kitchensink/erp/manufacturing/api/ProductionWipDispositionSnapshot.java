// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Read-only Inventory disposition evidence mapped to a Manufacturing-owned public contract.
 *
 * @param entityId owning legal entity
 * @param issueMovementId Inventory issue movement
 * @param issueLineNumber one-based Inventory issue line
 * @param workflowEventId stable Workflow allocation event
 * @param sequence source-line allocation sequence
 * @param kind Inventory disposition kind
 * @param quantity source base quantity
 * @param allocatedSourceCost authoritative source-cost amount in functional currency
 * @param outcome Inventory disposition outcome
 * @param movementId physical return movement, absent for production allocations
 * @param requestHash canonical Workflow allocation hash
 */
public record ProductionWipDispositionSnapshot(long entityId, long issueMovementId, int issueLineNumber,
                                               long workflowEventId, int sequence,
                                               ProductionWipDispositionKind kind, BigDecimal quantity,
                                               BigDecimal allocatedSourceCost,
                                               ProductionWipDispositionOutcome outcome, Long movementId,
                                               String requestHash) {
    /** Validates one entity-scoped immutable Inventory event snapshot. */
    public ProductionWipDispositionSnapshot {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(allocatedSourceCost, "allocatedSourceCost");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(requestHash, "requestHash");
        if (entityId < 1 || issueMovementId < 1 || issueLineNumber < 1 || workflowEventId < 1 || sequence < 1
                || quantity.signum() <= 0 || quantity.scale() > 6 || allocatedSourceCost.signum() < 0
                || allocatedSourceCost.scale() > 2 || !requestHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Inventory WIP disposition snapshot is invalid");
        }
        if (kind == ProductionWipDispositionKind.PRODUCTION
                && (outcome != ProductionWipDispositionOutcome.ALLOCATED || movementId != null)) {
            throw new IllegalArgumentException("Production disposition snapshot has an invalid outcome");
        }
        if (kind == ProductionWipDispositionKind.RETURN
                && ((outcome != ProductionWipDispositionOutcome.RESTOCKED
                && outcome != ProductionWipDispositionOutcome.SCRAPPED) || movementId == null || movementId < 1)) {
            throw new IllegalArgumentException("Return disposition snapshot has an invalid outcome");
        }
    }
}