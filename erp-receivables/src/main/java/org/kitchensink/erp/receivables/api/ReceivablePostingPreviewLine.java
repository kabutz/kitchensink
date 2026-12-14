// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Proposed GL line for a draft invoice posting preview (never posts). */
public record ReceivablePostingPreviewLine(String role, String accountCode, String accountName,
                                           BigDecimal debit, BigDecimal credit, String description) {}
