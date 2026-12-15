// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;

/** Specific bin/batch quantity protected by a reservation. */
public record InventoryReservationAllocation(long binId, String binCode, String batchCode,
                                              String serialCode, BigDecimal quantity) {}
