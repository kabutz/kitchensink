// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Completed atomic shipment confirmation and COGS posting evidence.
 * @param runId persisted Workflow run identifier
 * @param entityId owning legal entity
 * @param shipmentId confirmed Fulfillment shipment
 * @param shippedOn explicit physical shipment business date
 * @param postings ordered per-movement-line posting outcomes
 */
public record ShipmentCostPostingRun(long runId, long entityId, long shipmentId,
                                     LocalDate shippedOn, List<MovementLineCostPosting> postings) {
    /** Defensively copies the completed posting outcomes.
     * @throws IllegalArgumentException if identifiers are not positive or no physical line is present
     */
    public ShipmentCostPostingRun {
        if (runId < 1 || entityId < 1 || shipmentId < 1) {
            throw new IllegalArgumentException("Positive Workflow, entity, and shipment identifiers are required.");
        }
        Objects.requireNonNull(shippedOn, "Shipment date is required.");
        postings = List.copyOf(postings);
        if (postings.isEmpty()) {
            throw new IllegalArgumentException("A completed shipment run must contain physical movement lines.");
        }
        if (postings.stream().anyMatch(posting -> !shippedOn.equals(posting.movementDate()))) {
            throw new IllegalArgumentException("Every posting date must match the shipment date.");
        }
    }
}