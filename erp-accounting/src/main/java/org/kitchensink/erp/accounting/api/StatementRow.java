// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;

/** Account amount shown on a balance sheet or income statement. */
public record StatementRow(long accountId, String accountCode, String accountName,
                           BigDecimal amount) {}
