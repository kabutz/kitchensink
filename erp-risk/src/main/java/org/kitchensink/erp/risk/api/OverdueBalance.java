// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/** One aging bucket from Receivables or Payables public aging APIs. */
public record OverdueBalance(String ledger, String bucketCode, BigDecimal amount,
                             int documentCount) {}
