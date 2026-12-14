// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Debit note line against one posted invoice line (additional charge). */
public record ReceivableDebitLineRequest(int invoiceLineNumber, BigDecimal quantity) {}
