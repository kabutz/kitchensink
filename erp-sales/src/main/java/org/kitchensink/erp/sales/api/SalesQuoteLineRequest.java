// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** Accepted quotation line and quantity requested for conversion to one sales order. */
public record SalesQuoteLineRequest(int lineNumber, BigDecimal quantity) {}
