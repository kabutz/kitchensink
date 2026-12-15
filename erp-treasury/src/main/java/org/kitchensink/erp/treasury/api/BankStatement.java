// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Imported simulated bank statement with line snapshots. */
public record BankStatement(long id, long entityId, long bankAccountId, String bankAccountCode,
                            String statementReference, String sourceKey, LocalDate statementDate,
                            BigDecimal openingBalance, BigDecimal closingBalance,
                            StatementStatus status, int lineCount, Instant createdAt,
                            List<StatementLine> lines) {
    /** Defensively copies line snapshots. */
    public BankStatement {
        lines = List.copyOf(lines);
    }
}
