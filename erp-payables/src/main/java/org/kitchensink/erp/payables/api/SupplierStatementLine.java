// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One supplier statement activity line with running open balance. */
public record SupplierStatementLine(LocalDate date, String documentType, String reference,
                                    BigDecimal debit, BigDecimal credit, BigDecimal runningBalance) {}
