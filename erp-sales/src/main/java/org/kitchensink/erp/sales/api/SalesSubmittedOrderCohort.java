// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One submitted order and its immutable lines and visible post-submission adjustment events. */
public record SalesSubmittedOrderCohort(long orderId, String orderReference, long accountId,
                                        String accountReference, String accountName, String currency,
                                        LocalDate orderDate, Instant firstSubmittedAt, SalesOrderStatus status,
                                        SalesOrderChannelOrigin channelOrigin,
                                        List<SalesSubmittedOrderCohortLine> lines,
                                        List<SalesSubmittedOrderAdjustment> adjustments) {
    /** Defensively copies the immutable order evidence. */
    public SalesSubmittedOrderCohort {
        lines = List.copyOf(lines);
        adjustments = List.copyOf(adjustments);
    }
}