// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Posted Sales invoice or linked adjustment with immutable customer, line and Accounting evidence. */
public record ReceivableSalesDocument(long id, long entityId, ReceivableSalesDocumentType documentType,
                                      String reference, LocalDate documentDate, String currency,
                                      BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                      long invoiceId, String invoiceReference, Long salesOrderId,
                                      long customerAccountId, String customerReference, String customerName,
                                      List<ReceivableSalesDocumentLine> lines, Long postingJournalId,
                                      ReceivableSalesJournalEvidence accountingEvidence) {
    /** Validates and defensively copies source snapshots. */
    public ReceivableSalesDocument {
        Objects.requireNonNull(documentType, "documentType");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(documentDate, "documentDate");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(netAmount, "netAmount");
        Objects.requireNonNull(taxAmount, "taxAmount");
        Objects.requireNonNull(grossAmount, "grossAmount");
        Objects.requireNonNull(invoiceReference, "invoiceReference");
        Objects.requireNonNull(customerReference, "customerReference");
        Objects.requireNonNull(customerName, "customerName");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (id < 1 || entityId < 1 || reference.isBlank() || currency.isBlank()
                || invoiceId < 1 || invoiceReference.isBlank() || customerAccountId < 1
                || customerReference.isBlank() || customerName.isBlank()
                || salesOrderId != null && salesOrderId < 1
                || netAmount.signum() < 0 || taxAmount.signum() < 0 || grossAmount.signum() < 0
                || netAmount.add(taxAmount).compareTo(grossAmount) != 0
                || postingJournalId != null && postingJournalId < 1
                || accountingEvidence != null && (postingJournalId == null
                        || accountingEvidence.journalId() != postingJournalId)) {
            throw new IllegalArgumentException("Invalid posted Sales document snapshot.");
        }
        if (documentType == ReceivableSalesDocumentType.INVOICE
                && (invoiceId != id || !invoiceReference.equals(reference))) {
            throw new IllegalArgumentException("A Sales invoice document must link to itself.");
        }
    }
}