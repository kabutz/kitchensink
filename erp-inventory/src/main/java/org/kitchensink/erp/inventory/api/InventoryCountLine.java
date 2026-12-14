// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/** Expected and optionally counted quantity for one SKU/batch snapshot. */
public record InventoryCountLine(int lineNumber, long skuId, String sku, String productName,
                                 String unitCode, String batchCode, String serialCode,
                                 BigDecimal expectedQuantity, BigDecimal countedQuantity) {}
