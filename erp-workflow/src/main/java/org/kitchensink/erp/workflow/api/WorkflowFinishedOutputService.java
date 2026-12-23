// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Posts finished inventory only from immutable, accepted Manufacturing output evidence. */
public interface WorkflowFinishedOutputService {
    /**
     * Posts every good line in one accepted output report as one Inventory receipt.
     * The report ID is the output event identity; exact retries return the saved Workflow mapping without new
     * Inventory effects. Scrap and rework lines remain outside finished-goods stock.
     *
     * @param actor administrator authorized for the entity
     * @param entityId owning legal entity
     * @param outputEventId immutable Manufacturing output-report identifier
     * @param destinationBinId one active Inventory destination bin
     * @param receiptDate physical receipt date, no earlier than the output report business date
     * @return the durable receipt and source-output-to-movement-line mapping
     * @throws IllegalArgumentException when the event is missing, invalid, unavailable, conflicting, or cannot be
     *         represented by Inventory's quantity, cost, tracking, reference, or line limits
     * @throws IllegalStateException when Inventory returns inconsistent receipt or movement evidence
     * @throws SecurityException when the actor cannot post for the entity
     */
    FinishedOutputPostingResult postAcceptedOutput(Actor actor, long entityId, long outputEventId,
                                                   long destinationBinId, LocalDate receiptDate);
}