// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Operator input for booking a Service ticket appointment. Required skills are never part of this request:
 * Workflow reads them from the ticket's immutable Service skill snapshot.
 *
 * @param employeeId entity-owned Workforce employee
 * @param externalKey caller retry key; Workflow trims and lower-cases it once with {@code Locale.ROOT}
 * @param startsAt entity-local start
 * @param startOffset optional offset, required only for a repeated local time
 * @param endsAt entity-local end (exclusive)
 * @param endOffset optional offset, required only for a repeated local time
 */
public record ServiceAppointmentBookingRequest(long employeeId, String externalKey, LocalDateTime startsAt,
                                               ZoneOffset startOffset, LocalDateTime endsAt, ZoneOffset endOffset) {
}
