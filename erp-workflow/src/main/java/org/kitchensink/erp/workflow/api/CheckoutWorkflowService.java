// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Coordinates Storefront checkout consumption, settlement and transactional return/refund handoffs. */
public interface CheckoutWorkflowService {
    /**
     * Consumes one complete approved checkout source into one Sales order and its line reservations atomically.
     * The original source persona must make the call. Exact retries return the durable result; a changed order
     * reference, source version or caller rejects. This operation does not settle payment or create an invoice.
     * @param actor original administrator persona that created the checkout source
     * @param entityId owning legal entity
     * @param checkoutId entity-scoped Storefront checkout identifier
     * @param salesOrderReference entity-unique Sales order reference
     * @return the persisted checkout consumption and Sales order identity
     * @throws IllegalArgumentException if the source is missing, declined, incomplete, currency-incompatible or
     *         already consumed with different data
     * @throws SecurityException if the actor is not the original authorized administrator persona
     */
    CheckoutConsumptionResult consumeApprovedCheckout(
            Actor actor, long entityId, long checkoutId, String salesOrderReference);

    /**
     * Settles an approved checkout by creating its Sales order, confirming one locally packed shipment with COGS,
     * posting an invoice from captured merchandise-line and shipping amounts, and recording and fully allocating a
     * simulated customer payment.
     * Every owner call and the durable Workflow result join one REQUIRED transaction. The original source persona
     * must make the call. Exact retries return the saved identity; changed references or date reject without effects.
     * No payment gateway, carrier or other external service is contacted.
     * @param actor original administrator persona that created the checkout source
     * @param entityId owning legal entity
     * @param checkoutId entity-scoped Storefront checkout identifier
     * @param salesOrderReference entity-unique Sales order reference
     * @param shipmentReference entity-unique Fulfillment shipment reference
     * @param invoiceReference entity-unique Receivables invoice reference
     * @param paymentReference entity-unique Receivables payment reference
     * @param allocationReference entity-unique Receivables allocation reference
     * @param settlementDate shared physical shipment, invoice and payment business date
     * @return the durable source-to-order, shipment, invoice and payment settlement identity
     * @throws IllegalArgumentException if the source is declined, incomplete, zero-value, conflicting or cannot post
     * @throws SecurityException if the actor is not the original authorized administrator persona
     */
    CheckoutSettlementResult settleApprovedCheckout(
            Actor actor, long entityId, long checkoutId, String salesOrderReference,
            String shipmentReference, String invoiceReference, String paymentReference,
            String allocationReference, LocalDate settlementDate);

    /**
     * Executes one partial return and allocated-payment refund for a previously settled checkout.
     * Workflow approves the Sales return, receives and inspects its Fulfillment lines, posts the physical
     * disposition and any COGS reversal, then lets Receivables calculate a credit from posted invoice-line
     * snapshots and refund the matching payment allocation. The requested date is shared by the physical
     * disposition, credit and cash refund; shipping is not prorated. All owner calls and Workflow evidence
     * join one REQUIRED transaction. The original checkout persona must make the call.
     *
     * @param actor original administrator persona that created the checkout source
     * @param entityId owning legal entity
     * @param checkoutId entity-scoped Storefront checkout identifier
     * @param request exact return inspection, disposition and refund request
     * @return the durable checkout-to-order, return, credit and refund identity
     * @throws IllegalArgumentException if the checkout is not settled, the request is invalid, a quantity or
     *         source is inconsistent, or a retry changes its payload
     * @throws SecurityException if the actor lacks administrator authority or source-actor validation fails
     */
    CheckoutRefundResult returnAndRefundCheckout(
            Actor actor, long entityId, long checkoutId, CheckoutRefundRequest request);
}