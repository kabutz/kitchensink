// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Locale;
import java.util.Objects;

/** Request to open a Service RMA from an existing diagnostic ticket and exact estimate inputs.
 *
 * @param requestKey entity-scoped idempotency key
 * @param reference entity-unique human-readable RMA reference
 * @param ticketId persisted Service ticket providing customer, equipment and warranty snapshots
 * @param reason reported reason for return
 * @param estimate evidence-referenced exact labor/parts estimate with the ticket's warranty snapshot
 */
public record ServiceRmaRequest(String requestKey, String reference, long ticketId,
                                String reason, ServiceEstimateRequest estimate) {
    /** Normalizes identifiers and validates required RMA opening data.
     *
     * @param requestKey entity-scoped idempotency key
     * @param reference entity-unique human-readable RMA reference
     * @param ticketId persisted Service ticket identifier
     * @param reason reported reason for return
     * @param estimate evidence-referenced exact labor/parts estimate
     * @throws NullPointerException if required values are {@code null}
     * @throws IllegalArgumentException if identifiers or the return reason are invalid
     */
    public ServiceRmaRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(estimate, "estimate");
        requestKey = requestKey.strip();
        reference = reference.strip().toUpperCase(Locale.ROOT);
        reason = reason.strip();
        if (requestKey.isEmpty() || requestKey.length() > 80 || ticketId < 1
                || reference.length() > 80 || !reference.matches("[A-Z0-9][A-Z0-9_-]*")
                || reason.isEmpty() || reason.length() > 240) {
            throw new IllegalArgumentException("Service RMA request is invalid or outside its supported bounds.");
        }
    }
}