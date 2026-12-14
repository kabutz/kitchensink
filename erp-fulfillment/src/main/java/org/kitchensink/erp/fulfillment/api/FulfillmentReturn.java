// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;
import java.util.List;

/** Physical return receipt tied to an approved Sales authorization. */
public record FulfillmentReturn(long id, long entityId, String reference, long salesReturnId,
                                String salesReturnReference, String status, String reason,
                                Instant receivedAt, List<FulfillmentReturnLine> lines,
                                List<FulfillmentHistory> history) {
    /** Defensively copies receipt details.
     * @param id return-receipt identifier
     * @param entityId owning legal entity
     * @param reference entity-unique receipt reference
     * @param salesReturnId approved Sales return authorization
     * @param salesReturnReference authorization reference snapshot
     * @param status quarantine, inspection or disposition state
     * @param reason receipt reason snapshot
     * @param receivedAt receipt time
     * @param lines authorized quantities and inspection results
     * @param history append-only receipt lifecycle
     */
    public FulfillmentReturn {
        lines = List.copyOf(lines);
        history = List.copyOf(history);
    }
}
