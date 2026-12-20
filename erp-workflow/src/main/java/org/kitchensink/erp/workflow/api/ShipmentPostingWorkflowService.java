// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Public commands and entity-scoped reads for atomic shipment stock-cost posting. */
public interface ShipmentPostingWorkflowService {
    /** Confirms a packed shipment and posts each nonzero Inventory movement-line cost atomically.
     * Exact retries return the saved run; a changed date is rejected. A previously confirmed shipment without a
     * Workflow run is not recoverable through this command.
     * @param actor current local persona
     * @param entityId owning legal entity
     * @param shipmentId packed Fulfillment shipment
     * @param shippedOn explicit physical shipment business date
     * @return the durable per-line posting outcomes
     * @throws IllegalArgumentException for invalid, already-confirmed, or conflicting requests
     * @throws IllegalStateException when the physical source evidence is inconsistent
     * @throws SecurityException when the actor cannot write or access the entity
     */
    ShipmentCostPostingRun confirmShipmentAndPostCogs(
            Actor actor, long entityId, long shipmentId, LocalDate shippedOn);

    /** Reads one completed run within the requested legal entity.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param runId Workflow run identifier
     * @return durable shipment posting evidence
     * @throws IllegalArgumentException if the run is absent from the requested entity
     * @throws SecurityException if the actor cannot access the entity
     */
    ShipmentCostPostingRun shipmentCostPostingRun(Actor actor, long entityId, long runId);
}