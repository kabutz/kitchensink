// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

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
}