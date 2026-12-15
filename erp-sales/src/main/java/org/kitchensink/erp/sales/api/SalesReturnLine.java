// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** Authorized return quantity and item snapshot for one delivered order line. */
public record SalesReturnLine(int lineNumber, String skuCode, String description,
                              BigDecimal authorizedQuantity, BigDecimal shippedQuantity,
                              BigDecimal previouslyAuthorizedQuantity) {}
