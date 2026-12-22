// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** Immutable line identity, quantity and net amount captured at first order submission. */
public record SalesSubmittedOrderCohortLine(int lineNumber, long skuId, String skuCode, String description,
                                            String unitCode, BigDecimal quantity, BigDecimal netAmount) {}