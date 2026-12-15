// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.LocalDate;

/** Serial identity and latest physical lifecycle/location. */
public record InventorySerial(long skuId, String sku, String productName, String serialCode,
                              String status, String binCode, LocalDate lastMovementDate,
                              String reference) {}
