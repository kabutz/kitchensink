// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Bid line snapshot for one requested SKU. */
public record SupplierBidLine(int lineNumber, long skuId, String skuCode, BigDecimal quantity,
                              String unitCode, BigDecimal unitPrice, BigDecimal lineTotal) {}
