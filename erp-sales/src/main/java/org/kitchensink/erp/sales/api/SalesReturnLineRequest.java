// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** Requested quantity to authorize for return on an already-shipped sales line. */
public record SalesReturnLineRequest(int lineNumber, BigDecimal quantity) {}
