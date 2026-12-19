// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Persists work-order release and verified component-issue runs without completing production or receiving output. */
public interface WorkOrderProductionService {
    /** Releases a draft work order and appends its state history and audit event.
     * An exact reason retry returns the prior released snapshot without another event or audit.
     * @param actor administrator releasing the order
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param reason required release explanation
     * @return released immutable work-order snapshot
     * @throws IllegalArgumentException for a missing order, invalid reason, changed retry, or non-draft state
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkOrder release(Actor actor, long entityId, long workOrderId, String reason);

    /** Records a verified issue run, moving the first released order to in-progress atomically.
     * An exact retry returns the stored run unchanged without another event or audit.
     * @param actor administrator recording the run
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param request complete idempotent component selection
     * @return immutable run with verified Inventory evidence
     * @throws IllegalArgumentException for missing, foreign, invalid or conflicting evidence or changed key reuse
     * @throws IllegalStateException when the evidence port is unavailable
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProductionRun recordComponentIssueRun(Actor actor, long entityId, long workOrderId,
                                          ComponentIssueRunRequest request);

    /** Confirms actual minutes for one frozen operation and persists its labor and overhead evidence atomically.
     * An exact retry returns the prior confirmation and allocation identifiers without another audit event.
     * @param actor administrator confirming the operation
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param request operation, actual minutes, date, and stable retry key
     * @return immutable confirmation and its two cost allocations
     * @throws IllegalArgumentException for an invalid, missing, or conflicting confirmation or absent effective rate
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    OperationConfirmation confirmOperation(Actor actor, long entityId, long workOrderId,
                                           OperationConfirmationRequest request);

    /** Reads one entity-owned confirmation, including the immutable applied rates and generated allocations.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param confirmationId persisted confirmation identifier
     * @return immutable confirmation snapshot
     * @throws IllegalArgumentException when the confirmation does not exist for the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    OperationConfirmation confirmation(Actor actor, long entityId, long confirmationId);

    /** Reads all labor and overhead allocation evidence for one work order in allocation-identifier order.
     * Future reversal and Workflow-mark fields are included but are not changed by this service slice.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @return immutable entity-scoped allocation snapshots
     * @throws IllegalArgumentException when the work order does not exist for the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    List<ProductionCostAllocation> costAllocations(Actor actor, long entityId, long workOrderId);

    /** Reads one persisted run after checking same-entity authorization.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param productionRunId persisted run identifier
     * @return immutable run and line snapshots
     * @throws IllegalArgumentException when the entity-owned run does not exist
     * @throws SecurityException when the actor cannot access the entity
     */
    ProductionRun productionRun(Actor actor, long entityId, long productionRunId);

    /** Searches one work order's runs with bounded pagination.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param page zero-based page, from 0 through 1000
     * @param size page size, from 1 through 100
     * @return immutable page ordered by run sequence
     * @throws IllegalArgumentException for a missing order or invalid bounds
     * @throws SecurityException when the actor cannot access the entity
     */
    ProductionRunPage searchProductionRuns(Actor actor, long entityId, long workOrderId, int page, int size);
}