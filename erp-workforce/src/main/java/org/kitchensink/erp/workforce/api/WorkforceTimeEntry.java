// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Workforce-owned submitted/approved time; project identifiers are references, not cross-module foreign keys.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param employeeId entity-owned employee
 * @param reference entity-unique fictional timesheet reference
 * @param workDate date worked
 * @param hours exact decimal hours at two places
 * @param projectReference optional opaque project reference
 * @param taskReference optional opaque task reference
 * @param status submitted, approved or rejected
 * @param decidedBy administrator reference, null while submitted
 * @param decisionNote approval/rejection explanation, null while submitted
 * @param createdAt submission instant
 */
public record WorkforceTimeEntry(long id, long entityId, long employeeId, String reference,
                                 LocalDate workDate, BigDecimal hours, String projectReference,
                                 String taskReference, WorkforceApprovalStatus status, String decidedBy,
                                 String decisionNote,
                                 Instant createdAt) {
}