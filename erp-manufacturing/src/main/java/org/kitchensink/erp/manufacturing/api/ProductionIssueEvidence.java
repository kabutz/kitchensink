// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;

/** Read-only Manufacturing-owned port for authoritative, entity-scoped Inventory movement evidence. */
public interface ProductionIssueEvidence {
    /** Reads one movement scoped to the authorized entity.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param movementId Inventory movement identifier
     * @return the movement snapshot, or empty when no entity-owned movement exists
     * @throws IllegalArgumentException for an invalid identifier or missing entity
     * @throws SecurityException when the actor cannot read the entity
     */
    Optional<ProductionIssueSnapshot> issueMovement(Actor actor, long entityId, long movementId);

    /** Reads one persisted Inventory WIP disposition through the Workflow-supplied evidence port.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workflowEventId stable Workflow allocation event
     * @param issueMovementId Inventory issue movement
     * @param issueLineNumber one-based Inventory issue line
     * @return the matching disposition, or empty when no exact event exists
     */
    default Optional<ProductionWipDispositionSnapshot> wipDispositionEvent(Actor actor, long entityId,
                                                                           long workflowEventId,
                                                                           long issueMovementId,
                                                                           int issueLineNumber) {
        return Optional.empty();
    }
}