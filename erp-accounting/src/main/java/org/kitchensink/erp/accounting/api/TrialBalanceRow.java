// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;

/** Posted activity and ending balance for one account in functional currency. */
public record TrialBalanceRow(long accountId, String accountCode, String accountName,
                              AccountType type, BigDecimal debitTotal, BigDecimal creditTotal,
                              BigDecimal debitBalance, BigDecimal creditBalance) {}
