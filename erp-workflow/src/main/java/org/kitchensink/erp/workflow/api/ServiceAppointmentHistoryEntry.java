// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import java.util.Objects;

/**
 * Append-only relationship history entry.
 *
 * @param sequence 1-based order within the relationship
 * @param operation {@code SERVICE_APPOINTMENT_CREATE} or {@code SERVICE_APPOINTMENT_CANCEL}
 * @param canonicalKey normalized key that produced the entry
 * @param state relationship state after the operation
 * @param detail cancellation reason, or {@code null} for creation
 * @param actorId administrator who issued the command
 * @param recordedAt time the entry was written
 */
public record ServiceAppointmentHistoryEntry(int sequence, String operation, String canonicalKey,
                                             ServiceAppointmentState state, String detail, String actorId,
                                             Instant recordedAt) {
    /** Validates required history fields. */
    public ServiceAppointmentHistoryEntry {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(canonicalKey, "canonicalKey");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(recordedAt, "recordedAt");
    }
}
