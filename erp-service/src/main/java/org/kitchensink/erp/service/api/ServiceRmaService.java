// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped Service RMA records and provisional covered-charge calculations. */
public interface ServiceRmaService {
    /**
     * Opens a persisted RMA from a non-cancelled ticket, captures source/warranty/estimate snapshots, and appends the
     * initial history and Platform audit event atomically. Exact create retries return the original RMA; changed
     * payloads fail. Receipt is only recorded Service custody and does not post Inventory stock.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param request ticket reference and evidence-backed estimate
     * @return persisted RMA and ordered event history
     * @throws IllegalArgumentException for missing/foreign/cancelled tickets, invalid Catalog parts or changed retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceRma openRma(Actor actor, long entityId, ServiceRmaRequest request);

    /** Reads one RMA and its immutable source, estimate and lifecycle snapshots.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param rmaId RMA identifier
     * @return persisted entity-owned RMA
     * @throws IllegalArgumentException if no RMA exists in the selected entity
     * @throws SecurityException if the actor cannot access the entity
     */
    ServiceRma rma(Actor actor, long entityId, long rmaId);

    /** Searches by literal RMA/ticket reference, customer name, SKU or serial with bounded pagination.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring, at most 100 characters
     * @param status optional current RMA state
     * @param page zero-based page, 0 through 1000
     * @param size page size, 1 through 100
     * @return immutable matching page in stable order
     * @throws IllegalArgumentException for invalid filters or page bounds
     * @throws SecurityException if the actor cannot access the entity
     */
    ServiceRmaPage searchRmas(Actor actor, long entityId, String text, ServiceRmaStatus status, int page, int size);

    /** Applies an allowed, idempotent administrator command and appends history/audit in one transaction.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param rmaId RMA identifier
     * @param request command key, action and explanation
     * @return persisted RMA after the command or exact retry
     * @throws IllegalArgumentException for a missing RMA, changed key, or forbidden transition
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceRma transition(Actor actor, long entityId, long rmaId, ServiceRmaTransitionRequest request);
}