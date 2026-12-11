// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Credit note line against one posted invoice line quantity. */
public record ReceivableCreditLineRequest(int invoiceLineNumber, BigDecimal quantity) {}
