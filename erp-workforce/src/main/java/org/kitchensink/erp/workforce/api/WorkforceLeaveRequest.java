// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Fictional employee leave request measured in weekdays within one calendar year; holidays are not modeled.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param employeeId entity-owned employee
 * @param reference entity-unique leave reference
 * @param startsOn inclusive first leave date
 * @param endsOn inclusive final leave date
 * @param leaveDays counted Monday–Friday weekdays
 * @param reason fictional request reason
 * @param status submitted, approved or rejected
 * @param decidedBy administrator reference, null while submitted
 * @param decisionNote decision explanation, null while submitted
 * @param createdAt submission instant
 */
public record WorkforceLeaveRequest(long id, long entityId, long employeeId, String reference,
                                    LocalDate startsOn, LocalDate endsOn, int leaveDays, String reason,
                                    WorkforceApprovalStatus status, String decidedBy, String decisionNote,
                                    Instant createdAt) {
}