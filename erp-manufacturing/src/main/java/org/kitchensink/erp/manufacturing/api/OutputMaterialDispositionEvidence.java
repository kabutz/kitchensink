// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/** Immutable Workflow source reference and optional exact Inventory source-cost evidence retained on one report line.
 *
 * @param workflowEventId stable Workflow allocation event
 * @param issueMovementId Inventory issue movement
 * @param issueLineNumber one-based Inventory issue line
 * @param inventorySequence Inventory event sequence, absent when the event is missing
 * @param quantity source base quantity allocated to the output line
 * @param requestHash canonical Workflow allocation hash
 * @param allocatedSourceCost authoritative Inventory amount in functional currency, absent when evidence is missing
 */
public record OutputMaterialDispositionEvidence(long workflowEventId, long issueMovementId,
                                                int issueLineNumber, Optional<Integer> inventorySequence,
                                                BigDecimal quantity,
                                                String requestHash, Optional<BigDecimal> allocatedSourceCost) {
    /** Validates one persisted Workflow source reference and any authoritative Inventory allocation amount. */
    public OutputMaterialDispositionEvidence {
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(requestHash, "requestHash");
        Objects.requireNonNull(inventorySequence, "inventorySequence");
        Objects.requireNonNull(allocatedSourceCost, "allocatedSourceCost");
        if (workflowEventId < 1 || issueMovementId < 1 || issueLineNumber < 1 || quantity.signum() <= 0
                || quantity.scale() > 6 || !requestHash.matches("[0-9a-f]{64}")
                || inventorySequence.filter(sequence -> sequence < 1).isPresent()
                || inventorySequence.isPresent() != allocatedSourceCost.isPresent()
                || allocatedSourceCost.filter(amount -> amount.signum() < 0 || amount.scale() > 2).isPresent()) {
            throw new IllegalArgumentException("Persisted material disposition evidence is invalid");
        }
    }
}