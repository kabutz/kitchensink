// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/** One physical quantity change with catalog, bin, batch and FIFO cost snapshots. */
public record InventoryMovementLine(int lineNumber, long skuId, String sku, String productName,
                                    String unitCode, Long fromBinId, String fromBinCode,
                                    Long toBinId, String toBinCode, String batchCode, String serialCode,
                                    BigDecimal quantity, BigDecimal unitCost, BigDecimal extendedCost,
                                    String memo) {}
