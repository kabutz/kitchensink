// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One simulated dunning notice for an overdue open posted invoice. */
public record DunningNotice(long invoiceId, String invoiceReference, long accountId,
                            String accountName, LocalDate dueDate, int daysOverdue,
                            DunningLevel level, BigDecimal openBalance, String currency) {}
