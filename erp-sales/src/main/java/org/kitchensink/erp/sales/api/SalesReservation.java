// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Sales link to one Inventory-owned reservation and its idempotent fulfillment state. */
public record SalesReservation(long id, long orderId, int lineNumber, long inventoryReservationId,
                               String requestKey, BigDecimal quantity, String status,
                               String fulfillmentKey, Long inventoryMovementId, Instant createdAt) {}
