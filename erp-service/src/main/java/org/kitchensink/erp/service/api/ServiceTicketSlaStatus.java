// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

/** Deterministic SLA measurement for a persisted ticket at an explicit instant.
 *
 * @param ticketId persisted Service ticket identifier
 * @param measuredAt measurement instant
 * @param evaluation elapsed/remaining business time and strict-after-boundary breach result
 */
public record ServiceTicketSlaStatus(long ticketId, Instant measuredAt, ServiceSlaEvaluation evaluation) {
    /** Creates an immutable SLA status result. */
    public ServiceTicketSlaStatus {
        Objects.requireNonNull(measuredAt, "measuredAt");
        Objects.requireNonNull(evaluation, "evaluation");
        if (ticketId < 1) {
            throw new IllegalArgumentException("Service ticket identifier must be positive");
        }
    }
}