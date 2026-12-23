// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.List;

/**
 * One partial physical return, invoice credit and allocated-payment refund for a settled checkout.
 * Return quantities are merchandise-only; shipping is not credited. The refund date is also used for
 * the Fulfillment disposition and the Receivables credit and cash-refund postings.
 *
 * @param salesReturnReference entity-unique Sales authorization reference
 * @param salesReturnSourceKey stable Sales authorization retry key
 * @param reason recorded return and refund explanation
 * @param fulfillmentReturnReference entity-unique Fulfillment receipt reference
 * @param creditNoteReference entity-unique Receivables credit-note reference
 * @param refundReference entity-unique allocated-payment refund and Workflow retry reference
 * @param destinationBinId Inventory bin for restockable items
 * @param refundDate business date shared by disposition, credit and refund
 * @param lines distinct Sales line quantities and their Fulfillment inspection outcomes
 */
public record CheckoutRefundRequest(String salesReturnReference, String salesReturnSourceKey,
                                    String reason, String fulfillmentReturnReference,
                                    String creditNoteReference, String refundReference,
                                    long destinationBinId, LocalDate refundDate,
                                    List<CheckoutRefundLineRequest> lines) {
    /** Defensively copies the requested return lines when present. */
    public CheckoutRefundRequest {
        if (lines != null) {
            lines = List.copyOf(lines);
        }
    }
}