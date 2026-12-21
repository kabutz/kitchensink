// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Current-state, entity-wide utilization source totals from one Workforce read snapshot.
 * @param entityId owning legal entity
 * @param startsOn inclusive first local date
 * @param endsOn inclusive final local date
 * @param timeZone current entity zone used for local shift boundaries
 * @param generatedAt instant the source snapshot was generated
 * @param scheduledSeconds wall-clock seconds from scheduled shifts intersecting the range
 * @param approvedLeaveScheduledSeconds scheduled weekday seconds covered by approved leave
 * @param approvedWorkedSeconds approved time-entry seconds less full reversals
 */
public record WorkforceUtilizationTotals(long entityId, LocalDate startsOn, LocalDate endsOn, ZoneId timeZone,
                                         Instant generatedAt, long scheduledSeconds,
                                         long approvedLeaveScheduledSeconds, long approvedWorkedSeconds) {
}