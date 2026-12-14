// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lot/batch traceability and current remaining quantity. */
public record InventoryLot(long skuId, String sku, String productName, String lotCode,
                           LocalDate expiresOn, BigDecimal quantity, String binCode) {}
