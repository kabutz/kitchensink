// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One CSV statement line; amount is signed (positive inflow, negative outflow). */
public record StatementLine(long id, long entityId, long statementId, long bankAccountId,
                            int lineNumber, LocalDate bookingDate, LocalDate valueDate,
                            BigDecimal amount, String currency, String counterparty,
                            String reference, String externalId, StatementLineStatus status,
                            BigDecimal matchedAmount) {}
