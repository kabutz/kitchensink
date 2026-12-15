// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/** Requested transfer SKU and quantity. */
public record InventoryTransferLine(int lineNumber, long skuId, String sku, String productName,
                                    String unitCode, BigDecimal quantity, BigDecimal baseQuantity,
                                    String lotCode, String serialCode) {}
