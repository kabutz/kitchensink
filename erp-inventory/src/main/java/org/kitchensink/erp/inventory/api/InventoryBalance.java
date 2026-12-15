// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/** Current bin stock; available quantity is on-hand less active reservations. */
public record InventoryBalance(long skuId, String sku, String productName, String unitCode,
                               long warehouseId, String warehouseCode, long binId, String binCode,
                               String batchCode, String serialCode, BigDecimal onHand,
                               BigDecimal reserved, BigDecimal available, BigDecimal inTransit,
                               BigDecimal reorderPoint) {}
