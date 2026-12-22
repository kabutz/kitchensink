// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Durable identity of one approved Storefront checkout settled across Sales, Fulfillment and Receivables.
 * @param entityId owning legal entity
 * @param checkoutId entity-scoped Storefront source identity
 * @param salesOrderId Sales-owned order identifier
 * @param salesOrderReference persisted entity-unique Sales order reference
 * @param shipmentId Fulfillment-owned confirmed shipment identifier
 * @param shipmentReference persisted entity-unique shipment reference
 * @param shipmentPostingRunId Workflow COGS posting run for the shipment
 * @param invoiceId Receivables-owned posted Sales invoice identifier
 * @param invoiceReference persisted entity-unique invoice reference
 * @param paymentId Receivables-owned posted customer payment identifier
 * @param paymentReference persisted entity-unique payment reference
 * @param allocationReference stable Receivables payment-allocation reference
 * @param settlementDate shared shipment, invoice and payment business date
 * @param currency checkout and entity functional currency
 * @param grossAmount captured checkout amount invoiced and fully allocated
 * @param sourceActorId original persona that created the checkout source
 * @param processedByActorId administrator that settled the checkout
 * @param sourceSnapshotVersion complete Storefront source schema version consumed
 * @param settledAt UTC instant the Workflow settlement committed
 */
public record CheckoutSettlementResult(long entityId, long checkoutId,
                                       long salesOrderId, String salesOrderReference,
                                       long shipmentId, String shipmentReference, long shipmentPostingRunId,
                                       long invoiceId, String invoiceReference,
                                       long paymentId, String paymentReference, String allocationReference,
                                       LocalDate settlementDate, String currency, BigDecimal grossAmount,
                                       String sourceActorId, String processedByActorId,
                                       int sourceSnapshotVersion, Instant settledAt) {}