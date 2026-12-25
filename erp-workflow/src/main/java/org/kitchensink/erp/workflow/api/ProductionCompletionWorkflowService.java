// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Atomically reconciles final production WIP before completing a Manufacturing work order. */
public interface ProductionCompletionWorkflowService {
    /** Completes one in-progress routed work order after validating all immutable output, return and cost evidence.
     * The entity, sorted Inventory source-line and Manufacturing work-order locks are held in that order. Exact
     * retries return the persisted close result; changed reuse of the entity-local request key is rejected.
     * @param actor administrator completing production
     * @param entityId owning legal entity
     * @param workOrderId persisted Manufacturing work-order identity
     * @param request stable idempotency key
     * @return immutable completion and final-WIP reconciliation result
     * @throws IllegalArgumentException for invalid input, changed key reuse, or inconsistent persisted evidence
     * @throws IllegalStateException when the work order is not eligible for completion
     * @throws SecurityException when the actor cannot complete production for the entity
     */
    ProductionCompletionResult completeWorkOrder(Actor actor, long entityId, long workOrderId,
                                                 ProductionCompletionRequest request);
}