// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;
import java.util.List;

/** Physical return receipt with the lifecycle state captured by its cohort snapshot. */
public record FulfillmentReceivedReturn(long returnId, String reference, long salesReturnId,
                                        String salesReturnReference, long salesOrderId, String status,
                                        Instant receivedAt, List<FulfillmentReceivedReturnLine> lines) {
    /** Defensively copies physical line evidence.
     * @param returnId Fulfillment receipt identifier
     * @param reference entity-unique receipt reference
     * @param salesReturnId linked Sales authorization identifier
     * @param salesReturnReference authorization reference snapshot
     * @param salesOrderId linked Sales order identifier
     * @param status receipt lifecycle status at the snapshot cutoff
     * @param receivedAt physical receipt time
     * @param lines immutable received quantities with linked Sales-line identities
     */
    public FulfillmentReceivedReturn {
        lines = List.copyOf(lines);
    }
}
