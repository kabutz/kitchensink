// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped supplier sourcing and purchasing commands and queries. */
public interface ProcurementService {
    /** Sets the entity approval limit and over-receipt percentage; changes are audited. */
    void configure(Actor actor, long entityId, BigDecimal approvalLimit, BigDecimal overReceiptPercent);
    /** Blocks or unblocks a supplier for new sourcing commitments and records the reason. */
    void setSupplierBlocked(Actor actor, long entityId, long supplierId, boolean blocked, String reason);
    /** Reads whether an entity-scoped supplier is currently blocked. */
    boolean supplierBlocked(Actor actor, long entityId, long supplierId);
    /** Reads immutable lifecycle history for an entity-owned document type and identifier. */
    List<ProcurementHistory> history(Actor actor, long entityId, String documentType, long documentId);

    /** Creates a dated supplier contract snapshot. */
    long createSupplierContract(Actor actor, long entityId, long supplierId, String reference,
                                String currency, LocalDate startsOn, LocalDate endsOn);
    /** Searches contracts by supplier name/reference and status. */
    ProcurementPage<SupplierContract> searchSupplierContracts(Actor actor, long entityId, String text,
                                                               String status, int page, int size);
    /** Changes a contract from DRAFT to ACTIVE/CLOSED or ACTIVE to CLOSED. */
    void changeSupplierContractStatus(Actor actor, long entityId, long contractId, String status);

    /**
     * Creates or replaces one supplier's catalog item price and lead-time snapshot.
     * Replacement retains the supplier/SKU record ID. A supplier item code already
     * assigned to another SKU for that entity/supplier rejects with
     * IllegalArgumentException without changing either snapshot or recording audit.
     */
    long setSupplierCatalogItem(Actor actor, long entityId, long supplierId, long skuId,
                                String supplierItemCode, String unitCode, BigDecimal unitPrice,
                                String currency, int leadDays);
    /** Searches supplier catalog items by supplier, SKU and item code/name. */
    ProcurementPage<SupplierCatalogItem> searchSupplierCatalog(Actor actor, long entityId,
                                                                String text, Long supplierId,
                                                                int page, int size);

    /** Creates a draft requisition with Catalog snapshots and planning estimates. */
    long createRequisition(Actor actor, long entityId, String reference, LocalDate requiredBy,
                           String currency, List<ProcurementRequestLine> lines);
    /** Reads one requisition and its lines. */
    PurchaseRequisition requisition(Actor actor, long entityId, long requisitionId);
    /** Searches requisitions by reference, SKU or status. */
    ProcurementPage<PurchaseRequisition> searchRequisitions(Actor actor, long entityId, String text,
                                                            String status, int page, int size);
    /**
     * Submits a draft for approval, snapshotting the calculated estimate and latest
     * explicit FX observation on or before submission date across Pricing's supported
     * pages. Missing dated FX rejects without changing the draft; later observations
     * do not recalculate a submitted approval snapshot.
     */
    void submitRequisition(Actor actor, long entityId, long requisitionId);
    /** Approves a submitted requisition within the configured limit, only when distinct from its creator and submitter. */
    void approveRequisition(Actor actor, long entityId, long requisitionId, String note);
    /** Rejects a submitted requisition with a required reason. */
    void rejectRequisition(Actor actor, long entityId, long requisitionId, String reason);
    /** Cancels a draft or submitted requisition. */
    void cancelRequisition(Actor actor, long entityId, long requisitionId, String reason);

    /** Opens a draft RFQ for an approved requisition and invited same-entity suppliers. */
    long createRequestForQuote(Actor actor, long entityId, String reference, long requisitionId,
                               LocalDate closesOn, List<Long> supplierIds);
    /** Reads an RFQ with requested lines and supplier invitations. */
    RequestForQuote requestForQuote(Actor actor, long entityId, long rfqId);
    /** Searches RFQs by reference, status or supplier. */
    ProcurementPage<RequestForQuote> searchRequestsForQuote(Actor actor, long entityId, String text,
                                                            String status, int page, int size);
    /** Opens an RFQ for bids; the close date must not be in the past. */
    void openRequestForQuote(Actor actor, long entityId, long rfqId);
    /** Closes an unawarded RFQ; still-submitted bids become not selected.
     * The normalized reason (up to 240 characters) is retained verbatim on the RFQ
     * and affected bid histories in the same transaction.
     */
    void closeRequestForQuote(Actor actor, long entityId, long rfqId, String reason);
    /** Records one invited supplier's bid with immutable SKU, quantity and price snapshots. */
    long submitBid(Actor actor, long entityId, long rfqId, long supplierId, String currency,
                   LocalDate validThrough, List<SupplierOfferLine> lines);
    /** Withdraws a submitted bid while its RFQ is open. */
    void withdrawBid(Actor actor, long entityId, long rfqId, long bidId, String reason);
    /** Reads all bids for an RFQ in total-price order. */
    List<SupplierBid> bids(Actor actor, long entityId, long rfqId);
    /** Selects a valid bid, persists the decision and creates an approved award reference.
     * The normalized rationale (up to 240 characters) is retained verbatim on the
     * decision, RFQ and selected-bid history, without changing monetary snapshots.
     */
    SourcingDecision selectBid(Actor actor, long entityId, long rfqId, long bidId, String rationale);

    /** Creates a draft purchase order for one eligible supplier and line set. */
    long createPurchaseOrder(Actor actor, long entityId, String reference, long supplierId,
                             String currency, LocalDate orderDate, List<PurchaseOrderLineRequest> lines);
    /** Creates a draft purchase order from the selected RFQ bid. */
    long createPurchaseOrderFromAward(Actor actor, long entityId, long rfqId, String reference,
                                      LocalDate orderDate);
    /** Reads one order and its current line snapshots. */
    PurchaseOrder purchaseOrder(Actor actor, long entityId, long purchaseOrderId);
    /** Reads immutable before/after amendment snapshots for one order. */
    List<PurchaseOrderAmendment> purchaseOrderAmendments(Actor actor, long entityId, long purchaseOrderId);
    /** Searches orders by reference, supplier, SKU or status. */
    ProcurementPage<PurchaseOrder> searchPurchaseOrders(Actor actor, long entityId, String text,
                                                        String status, int page, int size);
    /**
     * Reads outstanding net value for approved, acknowledged and partially received orders,
     * grouped by currency. Only positive outstanding line quantities contribute; tax and
     * landed-cost estimates are excluded, and currencies are never converted or combined.
     * Each outstanding line extension is rounded HALF_UP to currency cents before summing.
     *
     * @param actor actor with read access to the entity
     * @param entityId owning legal entity
     * @return immutable currency rows with distinct order counts and remaining net values
     * @throws SecurityException if the actor cannot read the entity
     */
    List<PurchasePipelineLine> purchasePipeline(Actor actor, long entityId);
    /**
     * Submits an order and captures the approval amount using the latest explicit FX
     * observation on or before its order date across Pricing's supported pages.
     * Missing dated FX rejects without changing the draft. Approval uses the captured
     * amount even after later observations are added.
     */
    void submitPurchaseOrder(Actor actor, long entityId, long purchaseOrderId);
    /** Approves a submitted order within the configured limit, only when distinct from its creator and submitter. */
    void approvePurchaseOrder(Actor actor, long entityId, long purchaseOrderId, String note);
    /** Rejects a submitted order with a required reason. */
    void rejectPurchaseOrder(Actor actor, long entityId, long purchaseOrderId, String reason);
    /** Acknowledges an approved order with the supplier's confirmation reference and date. */
    void acknowledgePurchaseOrder(Actor actor, long entityId, long purchaseOrderId,
                                  String supplierReference, LocalDate acknowledgedOn);
    /** Amends only the still-outstanding quantity or price and stores the prior snapshot. */
    void amendPurchaseOrderLine(Actor actor, long entityId, long purchaseOrderId, int lineNumber,
                                BigDecimal newQuantity, BigDecimal newUnitPrice, String reason);
    /** Cancels the remaining open quantity of an acknowledged order. */
    void cancelPurchaseOrderOpenQuantity(Actor actor, long entityId, long purchaseOrderId, String reason);

    /**
     * Records a partial supplier delivery without posting Inventory or journals.
     * Entity/sourceKey retries compare the original normalized payload and return its receipt ID,
     * even if the SKU has retired or the order closed; changed payload fails. Only new keys
     * require current Catalog eligibility and an open acknowledged order. The entity lock and
     * receipt/PO/history/audit writes join the caller transaction; ADMIN/entity access is required.
     */
    long recordReceipt(Actor actor, long entityId, long purchaseOrderId, String sourceKey,
                       String reference, LocalDate receivedOn, List<PurchaseReceiptLineRequest> lines);
    /** Reads a recorded receipt and its SKU snapshots. */
    PurchaseReceipt receipt(Actor actor, long entityId, long receiptId);
    /**
     * Reads immutable receipt-time source-price and Catalog base-quantity evidence for matching; this does
     * not return an Inventory cost or authorize inventory/accounting posting. Only administrators may read it.
     * Legacy receipt lines remain UNAVAILABLE with null price/currency/extension and base quantity; values
     * are never inferred from the current purchase order or Catalog.
     *
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param receiptId recorded receipt
     * @return receipt, supplier/order identity and immutable line snapshots; base quantity is null when it
     *         was not captured at receipt time, and currency is null only when every line is UNAVAILABLE
     * @throws IllegalArgumentException if the receipt is not owned by the entity
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    PurchaseReceiptMatchingSnapshot receiptMatchingSnapshot(Actor actor, long entityId, long receiptId);
    /**
     * Summarizes recorded receipts by supplier, purchase order, snapshotted source currency and valuation status
     * for the inclusive receipt-date interval. Source extensions remain separate by currency and status;
     * unavailable lines have no currency or amount, while held lines remain source-currency evidence only.
     * Return and reversal IDs are included for lines on receipts in the interval, regardless of return date;
     * they are evidence only and are not netted from received quantities or source extensions. This is a
     * historical receipt read, separate from the current open purchase pipeline.
     * Only administrators may read the source-price evidence.
     *
     * @param actor administrator with read access to the entity
     * @param entityId owning legal entity
     * @param fromDate inclusive first receipt date
     * @param toDate inclusive last receipt date
     * @return immutable currency- and valuation-status-separated receipt groups
     * @throws IllegalArgumentException if a date is missing or the interval is reversed
     * @throws SecurityException if the actor is not an administrator or cannot read the entity
     */
    PurchaseReceiptSummary purchaseReceiptSummary(Actor actor, long entityId,
                                                   LocalDate fromDate, LocalDate toDate);
    /** Searches supplier receipts by reference, source key, order or status. */
    ProcurementPage<PurchaseReceipt> searchReceipts(Actor actor, long entityId, String text,
                                                     int page, int size);
    /**
     * Records a bounded purchasing-only return; exact entity/reference retries return the original ID.
     * Changed receipt/line/quantity/date/reason is rejected. New returns cannot precede receipt.
     * This operation joins the caller transaction, requires ADMIN/entity access and writes no stock
     * or journal effect; RECORDED remains pending Workflow integration.
     */
    long returnToSupplier(Actor actor, long entityId, long receiptId, int lineNumber,
                          String reference, BigDecimal quantity, LocalDate returnedOn, String reason);
    /** Reads one entity-owned supplier return, including its durable Workflow financial-posted marker.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param supplierReturnId persisted supplier-return identifier
     * @return immutable return snapshot, including its reversal and financial-posted state
     * @throws IllegalArgumentException when the return does not exist for the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    SupplierReturn supplierReturn(Actor actor, long entityId, long supplierReturnId);
    /** Marks a recorded return as financially posted by Workflow after its map and financial effects are written
     * in the same REQUIRED transaction. This one-way operation is safe to repeat and rejects an already reversed
     * return.
     * @param actor administrator posting the return
     * @param entityId owning legal entity
     * @param supplierReturnId persisted supplier-return identifier
     * @throws IllegalArgumentException when the return does not exist for the entity or has been reversed
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    void markSupplierReturnFinanciallyPosted(Actor actor, long entityId, long supplierReturnId);
    /**
     * Reverses one recorded vendor return without changing Inventory or journals. The entity/reference
     * retry key compares the original return, reversal date and reason; exact retries return the same
     * reversal ID, changed payloads and a second reversal are rejected. Financially posted returns cannot
     * be reversed through this record-only operation. The original return stays in history and its net
     * purchase-order returned quantity is restored transactionally.
     */
    long reverseSupplierReturn(Actor actor, long entityId, long supplierReturnId, String reference,
                               LocalDate reversedOn, String reason);
    /** Searches vendor returns by original/reversal reference or reason and receipt reference. */
    ProcurementPage<SupplierReturn> searchSupplierReturns(Actor actor, long entityId, String text,
                                                           int page, int size);

    /** Adds a landed-cost estimate to one order line without changing its supplier price. */
    void setLandedCostEstimate(Actor actor, long entityId, long purchaseOrderId, int lineNumber,
                               BigDecimal amount, String basis);
    /** Adds a dated supplier performance rating with three bounded component scores. */
    long rateSupplier(Actor actor, long entityId, long supplierId, LocalDate ratedOn,
                      int deliveryScore, int qualityScore, int serviceScore, String note);
    /** Reads the average weighted supplier rating and observation count. */
    SupplierRating supplierRating(Actor actor, long entityId, long supplierId);
}
