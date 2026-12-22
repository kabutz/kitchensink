// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Atomically posts an inspected Fulfillment return disposition and its restocked-value COGS reversal. */
public interface CustomerReturnPostingWorkflowService {
    /** Posts the physical disposition and, for positive restocked value, its Inventory/COGS journal.
     * Workflow first verifies every candidate original shipment-line posting and locks its posted journal against
     * reversal. It fails closed for missing Workflow evidence and for legacy physical-only dispositions.
     * Exact retries return the saved result before period or source checks; a changed date or bin is rejected.
     *
     * @param actor administrator performing the disposition
     * @param entityId owning legal entity
     * @param fulfillmentReturnId fully inspected Fulfillment return
     * @param destinationBinId Inventory destination for restocked goods
     * @param dispositionDate date used by Fulfillment and the aggregate Inventory/COGS journal
     * @return the durable Fulfillment, source-line, Inventory and Accounting mapping
     * @throws IllegalArgumentException for an ineligible return, missing/reversed source, closed period,
     *                                  or conflicting retry
     * @throws IllegalStateException when participant evidence is inconsistent
     * @throws SecurityException when the actor cannot write for the entity
     */
    CustomerReturnPostingResult postReturnDispositionAndReverseCogs(Actor actor, long entityId,
            long fulfillmentReturnId, long destinationBinId, LocalDate dispositionDate);

    /** Reads one entity-owned Workflow return-disposition result.
     * @param actor administrator reading the result
     * @param entityId owning legal entity
     * @param fulfillmentReturnId Fulfillment return identifier
     * @return the persisted disposition, source COGS outcomes and any return journal
     * @throws IllegalArgumentException if no Workflow result exists
     * @throws SecurityException when the actor cannot access the entity
     */
    CustomerReturnPostingResult customerReturnPostingResult(Actor actor, long entityId, long fulfillmentReturnId);
}