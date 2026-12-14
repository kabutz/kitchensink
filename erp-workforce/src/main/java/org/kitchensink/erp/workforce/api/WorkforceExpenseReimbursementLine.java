// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Immutable approved-claim data copied into a non-posting monthly reimbursement preview.
 * @param entityId owning legal entity
 * @param reimbursementRunId parent reimbursement preview
 * @param expenseClaimId source approved Workforce expense claim
 * @param employeeId employee who incurred the expense
 * @param claimReference stable source claim reference at snapshot time
 * @param incurredOn original incurred date
 * @param category fictional expense category at snapshot time
 * @param description fictional description at snapshot time
 * @param receiptReference fictional receipt lookup reference at snapshot time
 * @param amount exact positive two-decimal amount
 * @param currency entity functional currency
 */
public record WorkforceExpenseReimbursementLine(
        long entityId,
        long reimbursementRunId,
        long expenseClaimId,
        long employeeId,
        String claimReference,
        LocalDate incurredOn,
        String category,
        String description,
        String receiptReference,
        BigDecimal amount,
        String currency) {
}
