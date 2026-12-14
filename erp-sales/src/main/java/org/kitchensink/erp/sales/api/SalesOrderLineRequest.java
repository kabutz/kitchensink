// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** One direct-order SKU; a null negotiated price selects the active Pricing book result. */
public record SalesOrderLineRequest(long skuId, BigDecimal quantity,
                                   BigDecimal negotiatedUnitPrice, String negotiationReason) {}
