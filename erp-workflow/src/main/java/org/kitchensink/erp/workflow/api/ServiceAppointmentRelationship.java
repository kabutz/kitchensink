// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

/**
 * Workflow-owned link between one Service ticket and one Workforce appointment, with immutable history.
 *
 * @param id relationship identifier
 * @param entityId owning legal entity
 * @param ticketId opaque same-entity Service ticket identifier
 * @param appointmentId Workforce appointment identifier
 * @param employeeId booked Workforce employee
 * @param startsAt entity-local start as requested
 * @param startOffset requested start offset, or {@code null}
 * @param endsAt entity-local end as requested
 * @param endOffset requested end offset, or {@code null}
 * @param state active or cancelled
 * @param createKey canonical booking key
 * @param createdBy administrator who booked
 * @param createdAt booking time
 * @param cancelKey canonical cancellation key, or {@code null} while active
 * @param cancelReason cancellation reason, or {@code null} while active
 * @param cancelledBy administrator who cancelled, or {@code null} while active
 * @param cancelledAt cancellation time, or {@code null} while active
 * @param history append-only history in sequence order
 */
public record ServiceAppointmentRelationship(long id, long entityId, long ticketId, long appointmentId,
                                             long employeeId, LocalDateTime startsAt, ZoneOffset startOffset,
                                             LocalDateTime endsAt, ZoneOffset endOffset,
                                             ServiceAppointmentState state, String createKey, String createdBy,
                                             Instant createdAt, String cancelKey, String cancelReason,
                                             String cancelledBy, Instant cancelledAt,
                                             List<ServiceAppointmentHistoryEntry> history) {
    /** Copies history and validates required fields. */
    public ServiceAppointmentRelationship {
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(createKey, "createKey");
        Objects.requireNonNull(createdBy, "createdBy");
        Objects.requireNonNull(createdAt, "createdAt");
        history = List.copyOf(history);
    }
}
