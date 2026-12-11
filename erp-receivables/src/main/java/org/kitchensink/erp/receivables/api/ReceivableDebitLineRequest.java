// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Debit note line against one posted invoice line (additional charge). */
public record ReceivableDebitLineRequest(int invoiceLineNumber, BigDecimal quantity) {}
