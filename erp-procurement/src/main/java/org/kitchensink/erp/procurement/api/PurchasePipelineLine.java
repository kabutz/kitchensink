// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Net outstanding committed value, with each line rounded HALF_UP to cents, and distinct order count for one currency. */
public record PurchasePipelineLine(String currency, long orderCount, BigDecimal remainingNet) {}