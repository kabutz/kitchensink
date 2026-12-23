// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Immutable Workflow mapping from one settled checkout through its partial return, credit and cash refund.
 * @param entityId owning legal entity
 * @param checkoutId source Storefront checkout
 * @param salesOrderId consumed Sales order
 * @param salesOrderReference Sales order reference snapshot
 * @param shipmentId confirmed Fulfillment shipment
 * @param shipmentReference shipment reference snapshot
 * @param invoiceId posted Receivables invoice
 * @param invoiceReference invoice reference snapshot
 * @param paymentId settled Receivables payment
 * @param paymentReference payment reference snapshot
 * @param allocationReference exact payment-allocation event refunded
 * @param salesReturnId approved Sales return authorization
 * @param salesReturnReference Sales return reference snapshot
 * @param salesReturnSourceKey idempotency key used for the Sales return request
 * @param fulfillmentReturnId inspected and physically disposed Fulfillment receipt
 * @param fulfillmentReturnReference Fulfillment return reference snapshot
 * @param creditNoteId posted invoice credit
 * @param creditNoteReference credit-note reference snapshot
 * @param refundId posted allocated-payment refund
 * @param refundReference entity-scoped Workflow and Receivables retry reference
 * @param creditJournalId posted credit journal
 * @param refundJournalId simulated cash-refund journal
 * @param returnCogsJournalId return inventory/COGS journal, or {@code null} for zero-value disposition
 * @param destinationBinId Inventory destination used for restockable return lines
 * @param refundDate business date shared by disposition, credit and refund
 * @param currency invoice and refund currency
 * @param refundAmount amount calculated from the posted invoice snapshots
 * @param inventoryValueRestored source-layer value restored by the physical disposition
 * @param sourceActorId original Storefront checkout persona
 * @param processedByActorId authorized persona that executed the refund
 * @param sourceSnapshotVersion immutable checkout source version used by the settlement
 * @param recordedAt Workflow result persistence instant
 */
public record CheckoutRefundResult(long entityId, long checkoutId,
                                   long salesOrderId, String salesOrderReference,
                                   long shipmentId, String shipmentReference,
                                   long invoiceId, String invoiceReference,
                                   long paymentId, String paymentReference, String allocationReference,
                                   long salesReturnId, String salesReturnReference, String salesReturnSourceKey,
                                   long fulfillmentReturnId, String fulfillmentReturnReference,
                                   long creditNoteId, String creditNoteReference,
                                   long refundId, String refundReference,
                                   long creditJournalId, long refundJournalId, Long returnCogsJournalId,
                                   long destinationBinId, LocalDate refundDate, String currency,
                                   BigDecimal refundAmount, BigDecimal inventoryValueRestored,
                                   String sourceActorId, String processedByActorId,
                                   int sourceSnapshotVersion, Instant recordedAt) {}