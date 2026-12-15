// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

/** Non-persisting eligibility result; it is not an authoritative assignment.
 *
 * @param ticketId entity-scoped Service ticket identifier
 * @param startsAt inclusive proposed work start instant
 * @param endsAt exclusive proposed work end instant
 * @param status result from the supplied technician snapshot
 * @param technicianId selected technician ID, or null when no candidate is eligible
 */
public record ServiceDispatchPreview(long ticketId, Instant startsAt, Instant endsAt,
                                     ServiceDispatchStatus status, Long technicianId) {
    /** Validates that a selected technician exists only for an assignable result. */
    public ServiceDispatchPreview {
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        Objects.requireNonNull(status, "status");
        if (ticketId < 1 || !startsAt.isBefore(endsAt)
                || (status == ServiceDispatchStatus.ASSIGNABLE) != (technicianId != null)
                || (technicianId != null && technicianId < 1)) {
            throw new IllegalArgumentException("Dispatch preview result is inconsistent");
        }
    }
}