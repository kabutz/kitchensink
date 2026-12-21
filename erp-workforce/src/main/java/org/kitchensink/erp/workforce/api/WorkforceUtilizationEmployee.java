// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Administrator-only employee identity and utilization source totals; no pay or payroll fields are exposed.
 * @param employeeId stable Workforce employee identifier
 * @param reference fictional entity-scoped employee reference
 * @param displayName fictional employee display label
 * @param scheduledSeconds wall-clock seconds from scheduled shifts intersecting the range
 * @param approvedLeaveScheduledSeconds scheduled weekday seconds covered by approved leave
 * @param approvedWorkedSeconds approved time-entry seconds less full reversals
 */
public record WorkforceUtilizationEmployee(long employeeId, String reference, String displayName,
                                           long scheduledSeconds, long approvedLeaveScheduledSeconds,
                                           long approvedWorkedSeconds) {
}