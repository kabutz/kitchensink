// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;

/** Input line in functional currency; exactly one of debit or credit must be positive. */
public record JournalLineRequest(long accountId, BigDecimal debit, BigDecimal credit,
                                 Long costCenterId, String memo) {}
