// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One-line fictional expense claim with a required receipt reference and approval history.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param employeeId entity-owned employee
 * @param reference entity-unique claim reference
 * @param incurredOn date incurred
 * @param category fictional expense category
 * @param description safe fictional description
 * @param receiptReference fictional receipt lookup reference
 * @param amount positive exact two-decimal amount
 * @param currency entity functional currency
 * @param status submitted, approved or rejected
 * @param decidedBy administrator reference, null while submitted
 * @param decisionNote decision explanation, null while submitted
 * @param createdAt submission instant
 */
public record WorkforceExpenseClaim(long id, long entityId, long employeeId, String reference,
                                    LocalDate incurredOn, String category, String description,
                                    String receiptReference, BigDecimal amount, String currency,
                                    WorkforceApprovalStatus status, String decidedBy, String decisionNote,
                                    Instant createdAt) {
}