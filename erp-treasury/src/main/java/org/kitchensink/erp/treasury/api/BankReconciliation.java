// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Statement versus book reconciliation snapshot for one simulated bank account. */
public record BankReconciliation(long entityId, long bankAccountId, String bankAccountCode,
                                 LocalDate asOf, BigDecimal statementBalance, BigDecimal bookBalance,
                                 BigDecimal difference, List<StatementLine> unmatchedStatementLines,
                                 List<MatchSuggestion> unmatchedBookItems) {
    /** Defensively copies lists. */
    public BankReconciliation {
        unmatchedStatementLines = List.copyOf(unmatchedStatementLines);
        unmatchedBookItems = List.copyOf(unmatchedBookItems);
    }
}
