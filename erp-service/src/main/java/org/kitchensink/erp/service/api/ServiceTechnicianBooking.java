// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

/** Caller-supplied existing booking interval used only by a dispatch preview.
 *
 * @param reference opaque booking snapshot reference
 * @param startsAt inclusive booking start instant
 * @param endsAt exclusive booking end instant
 */
public record ServiceTechnicianBooking(String reference, Instant startsAt, Instant endsAt) {
    /** Validates an identified, positive-length half-open booking interval. */
    public ServiceTechnicianBooking {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        reference = reference.strip();
        if (reference.isEmpty() || reference.length() > 120 || !startsAt.isBefore(endsAt)) {
            throw new IllegalArgumentException("Technician booking snapshot is invalid");
        }
    }
}