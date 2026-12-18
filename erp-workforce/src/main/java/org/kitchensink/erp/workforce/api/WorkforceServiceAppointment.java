// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Immutable snapshot of a persisted fictional service appointment.
 * @param id Workforce-owned appointment ID
 * @param entityId owning legal entity
 * @param employeeId booked employee
 * @param serviceTicketId opaque same-entity source reference
 * @param skillMappingRevision caller's skill mapping revision at booking
 * @param requiredSkills skill requirements captured at booking, in caller order
 * @param startsAt original entity-local start input
 * @param startOffsetInput original optional start offset input
 * @param endsAt original entity-local end input
 * @param endOffsetInput original optional end offset input
 * @param zoneId entity time zone used at booking; later zone changes never move the appointment
 * @param startOffset resolved start offset
 * @param endOffset resolved end offset
 * @param startInstant resolved start instant (inclusive)
 * @param endInstant resolved end instant (exclusive)
 * @param status {@code BOOKED} or {@code CANCELLED}
 * @param createKey key used to create the appointment
 * @param createdBy administrator who booked it
 * @param createdAt creation time
 * @param cancelKey key used to cancel, or null while booked
 * @param cancelReason cancellation reason, or null while booked
 * @param cancelledBy administrator who cancelled it, or null while booked
 * @param cancelledAt cancellation time, or null while booked
 */
public record WorkforceServiceAppointment(long id, long entityId, long employeeId, long serviceTicketId,
                                           String skillMappingRevision,
                                           List<WorkforceServiceAppointmentSkillRequirement> requiredSkills,
                                           LocalDateTime startsAt, ZoneOffset startOffsetInput,
                                           LocalDateTime endsAt, ZoneOffset endOffsetInput, ZoneId zoneId,
                                           ZoneOffset startOffset, ZoneOffset endOffset,
                                           Instant startInstant, Instant endInstant,
                                           WorkforceServiceAppointmentStatus status, String createKey,
                                           String createdBy, Instant createdAt, String cancelKey,
                                           String cancelReason, String cancelledBy, Instant cancelledAt) {
    /** Copies the skill list so the snapshot cannot be altered. */
    public WorkforceServiceAppointment {
        requiredSkills = List.copyOf(requiredSkills);
    }
}
