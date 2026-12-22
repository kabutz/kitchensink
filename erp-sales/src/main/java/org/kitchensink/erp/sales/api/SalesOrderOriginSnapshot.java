// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable order-origin evidence for a Sales order.
 * @param orderId entity-owned Sales order identifier
 * @param channelOrigin immutable creation channel, including {@link SalesOrderChannelOrigin#UNCLASSIFIED} for legacy rows
 * @param firstSubmittedAt original submission instant, or {@code null} if the order has never been submitted
 */
public record SalesOrderOriginSnapshot(long orderId, SalesOrderChannelOrigin channelOrigin,
        Instant firstSubmittedAt) {
    /** Validates the order identity and required immutable origin. */
    public SalesOrderOriginSnapshot {
        Objects.requireNonNull(channelOrigin, "channelOrigin");
        if (orderId < 1) {
            throw new IllegalArgumentException("Sales order ID must be positive.");
        }
    }
}