// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Historical SKU and planning-value snapshot captured on a requisition line. */
public record PurchaseRequisitionLine(int lineNumber, long skuId, String skuCode, String description,
                                     BigDecimal quantity, String unitCode, BigDecimal estimatedUnitPrice,
                                     BigDecimal approvedQuantity) {}
