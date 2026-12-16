// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable monthly claim snapshot; an external Accounting journal may be recorded without initiating payment.
 * @param id stable entity-scoped run ID
 * @param entityId owning legal entity
 * @param periodStartsOn first date in the monthly snapshot
 * @param periodEndsOn last date in the monthly snapshot
 * @param totalAmount exact two-decimal sum of included approved claim lines
 * @param currency entity functional currency
 * @param claimCount number of immutable claim lines included
 * @param status preview, external posting/reversal marker, or retained cancellation lifecycle
 * @param idempotencyKey entity-scoped exact-period replay key
 * @param createdBy administrator who created the preview
 * @param createdAt preview creation instant
 * @param approvedBy administrator who approved this preview, null until approval
 * @param approvedAt approval instant, null until approval
 * @param cancelledBy administrator who cancelled this preview, null unless cancelled
 * @param cancellationReason fictional cancellation explanation, null unless cancelled
 * @param cancelledAt cancellation instant, null unless cancelled
 * @param postedJournalId validated same-entity Accounting journal, null until posted
 * @param postedOn journal date, null until posted
 * @param reversalJournalId validated linked Accounting reversal, null unless reversed
 * @param reversedOn reversal journal date, null unless reversed
 * @param reversalReason reason retained with the linked reversal, null unless reversed
 */
public record WorkforceExpenseReimbursementRun(
        long id,
        long entityId,
        LocalDate periodStartsOn,
        LocalDate periodEndsOn,
        BigDecimal totalAmount,
        String currency,
        int claimCount,
        WorkforceExpenseReimbursementStatus status,
        String idempotencyKey,
        String createdBy,
        Instant createdAt,
        String approvedBy,
        Instant approvedAt,
        String cancelledBy,
        String cancellationReason,
        Instant cancelledAt,
        Long postedJournalId,
        LocalDate postedOn,
        Long reversalJournalId,
        LocalDate reversedOn,
        String reversalReason) {
}
