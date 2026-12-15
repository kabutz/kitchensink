// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;

/** Historical account and dimension references captured on a journal line. */
public record JournalLine(int lineNumber, long accountId, String accountCode, String accountName,
                          BigDecimal debit, BigDecimal credit, Long costCenterId,
                          String costCenterCode, String memo) {}
