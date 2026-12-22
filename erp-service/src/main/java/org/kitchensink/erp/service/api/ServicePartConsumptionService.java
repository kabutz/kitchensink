// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped Service part requests that delegate physical stock issues to Inventory. */
public interface ServicePartConsumptionService {
    /**
     * Issues actual stock through {@code InventoryService.issue}, links its movement to the ticket and appends the
     * Service audit/history in the same transaction. An OPEN or WAITING_FOR_PARTS ticket starts/resumes work only
     * after the issue succeeds. Exact retries return the original movement; changed content fails. Inventory owns
     * FIFO cost and stock quantities; Service stores only the link. A later Inventory return is a separate command.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId active Service ticket
     * @param request exact parts and inventory date/bin
     * @return immutable Service link and Inventory movement snapshots
     * @throws IllegalArgumentException for a missing/foreign/terminal ticket, changed retry or invalid issue
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServicePartConsumption consumeParts(Actor actor, long entityId, long ticketId,
                                        ServicePartConsumptionRequest request);

    /** Issues ticket parts through Inventory using the request's explicit consumed-on date.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId active Service ticket identifier
     * @param request exact parts and historical Inventory movement date
     * @return the persisted Service link and Inventory movement
     * @throws IllegalArgumentException if the ticket, date, stock, or idempotent retry is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServicePartConsumption consumePartsAsOf(Actor actor, long entityId, long ticketId,
                                            ServicePartConsumptionRequest request);

    /** Reads one ticket-linked consumption and its Inventory-owned movement.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param ticketId Service ticket identifier
     * @param consumptionId Service consumption identifier
     * @return immutable part consumption link
     * @throws IllegalArgumentException if the link is missing or belongs to another entity/ticket
     */
    ServicePartConsumption consumption(Actor actor, long entityId, long ticketId, long consumptionId);

    /** Pages append-only part consumption history for one ticket.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param ticketId Service ticket identifier
     * @param page zero-based page, 0 through 1000
     * @param size page size, 1 through 100
     * @return stable ordered history page
     * @throws IllegalArgumentException for a missing/foreign ticket or invalid bounds
     */
    ServicePartConsumptionPage history(Actor actor, long entityId, long ticketId, int page, int size);
}