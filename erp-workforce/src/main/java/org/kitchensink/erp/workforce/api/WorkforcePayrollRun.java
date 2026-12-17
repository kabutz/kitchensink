// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable monthly payroll calculation snapshot with illustrative withholding; Workforce never creates journals.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param periodStartsOn first date of the month
 * @param periodEndsOn final date of the month
 * @param grossAmount rounded sum of employee gross calculation lines
 * @param illustrativeWithholding rounded example withholding, not tax
 * @param netAmount gross less illustrative withholding
 * @param currency entity functional currency
 * @param employeeCount number of employee lines
 * @param status draft, approved, externally posted/reversed source, or retained cancelled snapshot
 * @param idempotencyKey monthly preview replay key
 * @param approvedBy approving administrator, null while draft
 * @param createdAt preview creation instant
 * @param reopenedFromRunId cancelled run replaced by this fresh snapshot, if any
 * @param cancelledBy administrator who cancelled this snapshot, null while active
 * @param cancellationReason fictional cancellation explanation, null while active
 * @param cancelledAt cancellation instant, null while active
 * @param postedJournalId validated same-entity Accounting journal, null until posted
 * @param postedOn journal date, null until posted
 * @param reversalJournalId validated linked Accounting reversal, null unless reversed
 * @param reversedOn reversal journal date, null unless reversed
 * @param reversalReason reason retained with the linked reversal, null unless reversed
 * @param replacementForRunId reversed source run replaced by this fresh snapshot, if any
 */
public record WorkforcePayrollRun(long id, long entityId, LocalDate periodStartsOn, LocalDate periodEndsOn,
                                  BigDecimal grossAmount, BigDecimal illustrativeWithholding,
                                  BigDecimal netAmount, String currency, int employeeCount,
                                  WorkforcePayrollStatus status, String idempotencyKey,
                                  String approvedBy, Instant createdAt, Long reopenedFromRunId,
                                  String cancelledBy, String cancellationReason, Instant cancelledAt,
                                  Long postedJournalId, LocalDate postedOn, Long reversalJournalId,
                                  LocalDate reversedOn, String reversalReason, Long replacementForRunId) {
}