// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import java.util.List;

/** Customer return request; approval is not a stock receipt, refund or credit note. */
public record SalesReturnAuthorization(long id, long orderId, String reference, String sourceKey,
                                       SalesReturnStatus status, String reason, Instant createdAt,
                                       List<SalesReturnLine> lines) {
    /** Defensively copies requested return lines. */
    public SalesReturnAuthorization {
        lines = List.copyOf(lines);
    }
}
