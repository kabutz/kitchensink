// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/** FIFO remaining quantity and carrying cost by SKU and bin. */
public record InventoryValuationRow(long skuId, String sku, String productName,
                                    String warehouseCode, String binCode,
                                    BigDecimal quantity, BigDecimal value) {}
