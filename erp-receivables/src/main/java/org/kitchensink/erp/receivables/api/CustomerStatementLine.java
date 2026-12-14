// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One statement activity line with running open balance. */
public record CustomerStatementLine(LocalDate date, String documentType, String reference,
                                    BigDecimal debit, BigDecimal credit, BigDecimal runningBalance) {}
