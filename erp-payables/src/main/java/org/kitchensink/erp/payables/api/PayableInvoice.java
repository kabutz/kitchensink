// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Entity-scoped supplier invoice with supplier and amount snapshots. */
public record PayableInvoice(long id, long entityId, String reference, String sourceKey,
                             long supplierId, String supplierReference, String supplierName,
                             String supplierInvoiceNumber, PayableInvoiceKind invoiceKind,
                             Long purchaseOrderId, String purchaseOrderReference,
                             PayableInvoiceStatus status, PayableMatchStatus matchStatus,
                             boolean disputed, String currency, LocalDate invoiceDate,
                             LocalDate dueDate, BigDecimal netAmount, BigDecimal taxAmount,
                             BigDecimal grossAmount, BigDecimal openBalance, Long journalId,
                             String expenseAccountMemo, String cancelReason, Instant createdAt,
                             List<PayableInvoiceLine> lines) {
    /** Defensively copies line snapshots. */
    public PayableInvoice {
        lines = List.copyOf(lines);
    }
}
