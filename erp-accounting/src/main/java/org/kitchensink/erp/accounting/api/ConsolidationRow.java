// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;

/** Consolidated account balance or a draft elimination adjustment. */
public record ConsolidationRow(long sourceEntityId, String accountCode, String accountName,
                               BigDecimal debit, BigDecimal credit, boolean elimination) {}
