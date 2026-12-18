// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Immutable request to book an employee for an opaque, same-entity service ticket.
 * @param externalKey caller-canonical replay key, 1–100 characters matching {@code [a-z0-9][a-z0-9:_.-]{0,99}};
 *                    Workforce preserves it without further normalization
 * @param serviceTicketId opaque source reference; Workforce does not read or validate Service data
 * @param employeeId employee in the same entity
 * @param skillMappingRevision caller's revision of the immutable skill mapping used for the requirements
 * @param requiredSkills required skills; empty only for an explicitly mapped no-skill classification
 * @param startsAt entity-local appointment start
 * @param startOffset optional offset, mandatory when the local start is repeated by a DST transition
 * @param endsAt entity-local appointment end, strictly after the start once resolved
 * @param endOffset optional offset, mandatory when the local end is repeated by a DST transition
 */
public record WorkforceServiceAppointmentRequest(String externalKey, long serviceTicketId, long employeeId,
                                                  String skillMappingRevision,
                                                  List<WorkforceServiceAppointmentSkillRequirement> requiredSkills,
                                                  LocalDateTime startsAt, ZoneOffset startOffset,
                                                  LocalDateTime endsAt, ZoneOffset endOffset) {
}
