// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** SKU-level obsolescence candidate from inventory valuation / movement age. */
public record ObsoleteInventoryLine(long skuId, String skuCode, String productName,
                                    BigDecimal quantity, BigDecimal value,
                                    LocalDate lastMovementDate, Integer daysSinceMovement,
                                    boolean obsolete) {}
