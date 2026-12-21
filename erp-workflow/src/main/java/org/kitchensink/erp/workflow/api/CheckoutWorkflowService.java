// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Coordinates the single-use Storefront checkout-source to Sales order and reservation handoff. */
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
}