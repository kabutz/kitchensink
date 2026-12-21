// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** One Sales line's quantity in an explicit customer-accepted cancellation.
 * @param lineNumber existing order line number
 * @param cancelledQuantity positive quantity in the order line's captured unit
 */
public record SalesOrderCustomerCancellationLineRequest(int lineNumber, BigDecimal cancelledQuantity) {}