// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One educational installment due date for a supplier invoice. */
public record PayablePaymentScheduleEntry(int installmentNumber, LocalDate dueDate,
                                          BigDecimal amount) {}
