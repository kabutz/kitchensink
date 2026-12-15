// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Scheduled employee shift; the module rejects overlap and less than eleven hours' rest.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param employeeId entity-owned employee
 * @param startsAt local planned start time
 * @param endsAt local planned end time
 * @param status scheduled or cancelled
 * @param createdAt schedule creation instant
 */
public record WorkforceShift(long id, long entityId, long employeeId, LocalDateTime startsAt,
                             LocalDateTime endsAt, WorkforceShiftStatus status, Instant createdAt) {
}