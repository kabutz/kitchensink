// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped customer invoice with customer and amount snapshots. */
public record ReceivableInvoice(long id, long entityId, String reference, String sourceKey,
                                long accountId, String accountReference, String accountName,
                                ReceivableInvoiceStatus status, ReceivableInvoiceSourceType sourceType,
                                Long salesOrderId, String currency, LocalDate invoiceDate,
                                LocalDate dueDate, String countryCode,
                                BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                BigDecimal openBalance, Long journalId, String cancelReason,
                                boolean proForma, Instant createdAt, List<ReceivableInvoiceLine> lines) {
    /** Defensively copies line snapshots. */
    public ReceivableInvoice {
        lines = List.copyOf(lines);
    }
}
