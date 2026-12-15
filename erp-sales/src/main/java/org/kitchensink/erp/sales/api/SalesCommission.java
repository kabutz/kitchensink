// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Non-posting commission estimate captured for a sales representative and order. */
public record SalesCommission(long orderId, String orderReference, String salesRepId,
                              LocalDate orderDate, String currency, BigDecimal netAmount,
                              BigDecimal commissionRate, BigDecimal commissionEstimate) {}
