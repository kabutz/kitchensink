// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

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