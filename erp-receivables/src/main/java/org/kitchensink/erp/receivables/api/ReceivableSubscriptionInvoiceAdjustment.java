// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Posted Receivables adjustment against a Subscription invoice with its Accounting posting evidence.
 *
 * @param id Receivables credit or debit note identifier
 * @param entityId owning legal entity
 * @param documentType credit or debit note kind
 * @param reference adjustment document reference
 * @param invoiceId linked posted Subscription invoice identifier
 * @param invoiceReference linked invoice reference
 * @param documentDate credit or debit document date used for range filtering
 * @param currency transaction currency
 * @param netAmount adjustment net amount
 * @param taxAmount adjustment tax amount
 * @param grossAmount adjustment gross amount
 * @param journalId linked original Accounting journal identifier
 * @param journalReference linked journal reference
 * @param journalDate original journal date
 * @param journalReversed true if the original journal has since been reversed
 * @param journalPostedAt immutable original journal posting timestamp
 */
public record ReceivableSubscriptionInvoiceAdjustment(long id, long entityId, DocumentType documentType,
                                                      String reference, long invoiceId, String invoiceReference,
                                                      LocalDate documentDate, String currency,
                                                      BigDecimal netAmount, BigDecimal taxAmount,
                                                      BigDecimal grossAmount, long journalId,
                                                      String journalReference, LocalDate journalDate,
                                                      boolean journalReversed, Instant journalPostedAt) {
    /** Kind of posted Receivables adjustment document. */
    public enum DocumentType {
        /** Posted credit note reducing a Subscription invoice balance. */
        CREDIT_NOTE,
        /** Posted debit note increasing a Subscription invoice balance. */
        DEBIT_NOTE
    }
}