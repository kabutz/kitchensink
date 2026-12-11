// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Requested purchase-order line with price and unit captured at creation. */
public record PurchaseOrderLineRequest(long skuId, BigDecimal quantity, String unitCode,
                                       BigDecimal unitPrice, String description) {}
