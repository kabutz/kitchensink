// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** One Sales line's promised quantity in a complete customer-accepted commitment amendment.
 * @param lineNumber existing order line number
 * @param promisedQuantity non-negative quantity in the order line's captured unit
 */
public record SalesOrderPromiseLineRequest(int lineNumber, BigDecimal promisedQuantity) {}