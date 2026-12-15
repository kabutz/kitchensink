// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped order with customer, credit, currency and commission snapshots. */
public record SalesOrder(long id, long entityId, String reference, long accountId, String accountName,
                         SalesOrderStatus status, String currency, LocalDate orderDate, long priceBookId,
                         Long quotationId, Integer quotationRevision, Long quotationConversionId,
                         String creditStatus, String holdReason, String salesRepId,
                         BigDecimal commissionRate, BigDecimal commissionEstimate,
                         BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                         Instant createdAt, List<SalesOrderLine> lines) {
    /** Defensively copies line snapshots. */
    public SalesOrder {
        lines = List.copyOf(lines);
    }
}
