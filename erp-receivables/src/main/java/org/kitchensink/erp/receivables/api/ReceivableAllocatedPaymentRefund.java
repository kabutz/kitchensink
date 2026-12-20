// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable Receivables evidence linking an approved return credit to one allocated cash refund.
 *
 * @param id entity-scoped refund evidence identifier
 * @param entityId owning legal entity
 * @param reference entity-scoped refund retry reference
 * @param paymentId refunded payment
 * @param invoiceId credited invoice
 * @param allocationReference exact allocation event partially or fully reversed
 * @param salesReturnId approved Sales return authorization
 * @param fulfillmentReturnId inspected Fulfillment return receipt
 * @param creditNoteId posted credit note
 * @param creditNoteReference credit-note reference
 * @param amount refund amount in {@code currency}
 * @param currency payment and invoice currency
 * @param refundDate business date shared by the credit note and cash refund
 * @param reason recorded refund explanation
 * @param creditJournalId Accounting journal for the posted credit note
 * @param refundJournalId simulated Accounting cash-refund journal
 * @param createdAt persisted creation timestamp
 */
public record ReceivableAllocatedPaymentRefund(long id, long entityId, String reference,
                                               long paymentId, long invoiceId, String allocationReference,
                                               long salesReturnId, long fulfillmentReturnId,
                                               long creditNoteId, String creditNoteReference,
                                               BigDecimal amount, String currency, LocalDate refundDate,
                                               String reason, long creditJournalId, long refundJournalId,
                                               Instant createdAt) {}