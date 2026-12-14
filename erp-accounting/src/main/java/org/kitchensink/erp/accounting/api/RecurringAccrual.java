// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Fixed-amount monthly accrual template; generated journals remain drafts for review. */
public record RecurringAccrual(long id, long entityId, String code, String description,
                               long debitAccountId, long creditAccountId, BigDecimal amount,
                               int intervalMonths, LocalDate nextDate, boolean active) {}
