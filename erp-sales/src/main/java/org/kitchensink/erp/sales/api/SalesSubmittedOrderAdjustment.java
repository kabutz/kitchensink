// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One typed, line-level change after first submission, with signed quantity and exact net-amount deltas.
 * Cancellation deltas allocate the line's event-time net pro rata by quantity and round once to Sales' two-decimal
 * amount scale.
 */
public record SalesSubmittedOrderAdjustment(long eventId, SalesSubmittedOrderAdjustmentType type,
                                             Instant occurredAt, int lineNumber, BigDecimal quantityDelta,
                                             BigDecimal netAmountDelta) {}