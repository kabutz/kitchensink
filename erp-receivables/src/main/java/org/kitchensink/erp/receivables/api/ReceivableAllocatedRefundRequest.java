// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Exact Receivables source identities and invoice-line quantities for an allocated-payment refund.
 *
 * @param paymentId same-entity posted payment
 * @param invoiceId posted Sales invoice to credit
 * @param allocationReference exact payment-allocation event to reverse
 * @param salesReturnId approved Sales return authorization
 * @param fulfillmentReturnId inspected or posted Fulfillment return receipt
 * @param creditNoteReference unique credit-note reference
 * @param refundDate business date shared by the credit note and cash refund
 * @param reason required refund explanation
 * @param creditLines exact invoice-line quantities; shipping is not represented
 */
public record ReceivableAllocatedRefundRequest(long paymentId, long invoiceId, String allocationReference,
                                               long salesReturnId, long fulfillmentReturnId,
                                               String creditNoteReference, LocalDate refundDate,
                                               String reason, List<ReceivableCreditLineRequest> creditLines) {
    /** Defensively copies the requested credit lines when present. */
    public ReceivableAllocatedRefundRequest {
        if (creditLines != null) {
            creditLines = List.copyOf(creditLines);
        }
    }
}