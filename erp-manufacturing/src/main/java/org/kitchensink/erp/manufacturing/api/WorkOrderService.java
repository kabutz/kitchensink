// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped work-order creation, snapshot reads, search and cancellation without stock or accounting effects. */
public interface WorkOrderService {
    /**
     * Creates a draft with the current effective BOM explosion frozen as material lineage.
     * Exact request-key retries return the original order; changed retries fail.
     * @param actor administrator creating the draft
     * @param entityId owning legal entity
     * @param request stable request key and planned finished output
     * @return persisted draft work order
     * @throws IllegalArgumentException for invalid Catalog/BOM data, duplicates or changed retries
     * @throws SecurityException when the actor is not an administrator
     */
    WorkOrder createDraft(Actor actor, long entityId, WorkOrderDraftRequest request);

    /** Reads one persisted work order without allowing cross-entity access.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param workOrderId persisted order identifier
     * @return immutable work-order, material, frozen-operation and history snapshot
     * @throws IllegalArgumentException if no entity-owned order has this identifier
     */
    WorkOrder workOrder(Actor actor, long entityId, long workOrderId);

    /** Searches by literal work-order reference, SKU code or SKU name with bounded pagination.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring
     * @param state optional persisted state name
     * @param page zero-based page, from 0 through 1000
     * @param size page size, from 1 through 100
     * @return bounded immutable page
     * @throws IllegalArgumentException for an unknown state or invalid search bounds
     */
    WorkOrderPage searchWorkOrders(Actor actor, long entityId, String text, String state, int page, int size);

    /** Cancels a draft without physical effects; an exact reason retry returns the prior result.
     * @param actor administrator cancelling the draft
     * @param entityId owning legal entity
     * @param workOrderId persisted order identifier
     * @param reason required cancellation explanation
     * @return persisted cancelled work order
     * @throws IllegalArgumentException if the order is absent, reason differs on retry, or state is not DRAFT
     * @throws SecurityException when the actor is not an administrator
     */
    WorkOrder cancelDraft(Actor actor, long entityId, long workOrderId, String reason);
}