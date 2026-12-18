// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/**
 * Current bin stock. Available quantity is on-hand less active reservations and quality holds,
 * so {@code 0 <= reserved + qualityHeld <= onHand}.
 */
public record InventoryBalance(long skuId, String sku, String productName, String unitCode,
                               long warehouseId, String warehouseCode, long binId, String binCode,
                               String batchCode, String serialCode, BigDecimal onHand,
                               BigDecimal reserved, BigDecimal qualityHeld, BigDecimal available,
                               BigDecimal inTransit, BigDecimal reorderPoint) {}
