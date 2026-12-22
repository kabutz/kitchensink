// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/**
 * Public payables commands and queries; GL posting uses Accounting role mappings.
 * Procurement owns receipt quantities; this module owns the AP subledger and clearing journals.
 */
public interface PayablesService {
    /** Reads entity match tolerances and auto-approval limit (defaults 0 / 0 / 10000). */
    PayablesSettings settings(Actor actor, long entityId);

    /**
     * Sets quantity and price tolerances (0–100 percent) and the auto-approval limit (&gt;= 0).
     * Invoices whose gross is at or below the limit become APPROVED on a clean match.
     */
    void configure(Actor actor, long entityId, BigDecimal quantityTolerancePercent,
                   BigDecimal priceTolerancePercent, BigDecimal approvalLimit);

    /**
     * Creates a draft supplier invoice against an acknowledged (or later) purchase order.
     * Supplier must have a CRM supplierIdentifier and must not be procurement-blocked.
     * Idempotent on entity + sourceKey for an identical payload, including the document reference;
     * reusing a source key with any changed payload is rejected. Duplicate supplier invoice numbers
     * per entity+supplier are rejected. Match status starts UNMATCHED. A line may identify one receipt
     * line or supply explicit receipt allocations; allocations must belong to this order and PO line.
     * Available values are captured from Procurement's immutable receipt snapshot, while legacy
     * UNAVAILABLE valuation keeps the existing PO-price path.
     */
    long createSupplierInvoice(Actor actor, long entityId, String reference, String sourceKey,
                               long supplierAccountId, long purchaseOrderId, LocalDate invoiceDate,
                               String supplierInvoiceNumber, List<PayableInvoiceLineRequest> lines);

    /** Reads one invoice with line snapshots. */
    PayableInvoice invoice(Actor actor, long entityId, long invoiceId);

    /** Searches invoices by literal reference/supplier/SKU with optional status. */
    PayablesPage<PayableInvoice> searchInvoices(Actor actor, long entityId, String text,
                                                PayableInvoiceStatus status, int page, int size);

    /**
     * Three-way match against PO ordered/received quantities and PO unit prices. For available
     * receipt allocations, matched base quantity is reserved per receipt line and cannot exceed its
     * immutable base quantity; an invoice quantity above the explicitly allocated receipt quantity
     * is an exception. Price variance outside priceTolerancePercent marks EXCEPTION. Clean match sets
     * MATCHED and auto-APPROVED when gross &lt;= approvalLimit.
     */
    void matchInvoice(Actor actor, long entityId, long invoiceId);

    /**
     * Submits DRAFT or MATCHED invoices for approval. EXCEPTION requires a non-blank
     * {@code exceptionOverrideReason}.
     */
    void submitForApproval(Actor actor, long entityId, long invoiceId, String exceptionOverrideReason);

    /** Approves a PENDING_APPROVAL invoice. */
    void approve(Actor actor, long entityId, long invoiceId, String note);

    /** Rejects a PENDING_APPROVAL invoice back to DRAFT with a required reason. */
    void reject(Actor actor, long entityId, long invoiceId, String reason);

    /**
     * Posts an APPROVED invoice to the GL using {@code SUPPLIER-INVOICE} for PO invoices or
     * {@code SUPPLIER-EXPENSE} for expenses, with the invoice reference as the Accounting source
     * reference. PO invoices debit RECEIPT_ACCRUAL for persisted available receipt-source allocations
     * (or quantity × PO unit price when no allocation is available), debit INPUT_VAT, post any
     * invoice-net-to-accrual variance to EXPENSE, and credit AP gross; expense invoices debit EXPENSE and
     * INPUT_VAT and credit AP gross. The invoice retains the Accounting journal ID. Paired
     * receipt-accrual creation remains Workflow/Inventory's job. A generic Accounting journal
     * reversal is ledger-only and does not change this AP invoice or its open balance; use a
     * posted supplier credit note for an AP subledger correction. Posting rejects an invoice
     * whose currency differs from the entity's functional currency; no implicit FX conversion is
     * applied, and the approved invoice remains unchanged.
     */
    void postInvoice(Actor actor, long entityId, long invoiceId);

    /** Cancels a draft / matched / exception invoice that has not been posted. */
    void cancelDraft(Actor actor, long entityId, long invoiceId, String reason);

    /** Reads append-only invoice lifecycle events. */
    List<PayableHistory> invoiceHistory(Actor actor, long entityId, long invoiceId);

    /**
     * Creates a draft credit note against a posted invoice; quantities cannot exceed remaining
     * uncredited line capacity. Idempotent on entity + sourceKey for an identical payload,
     * including the document reference; changed payloads are rejected.
     */
    long createCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                          long invoiceId, LocalDate creditDate,
                          List<PayableCreditLineRequest> lines);

    /**
     * Creates a draft credit note explicitly linked to recorded supplier returns. Each return must match an
     * allocation on the posted PO invoice line; receipt-time source accrual is snapshotted from that allocation,
     * not the mutable PO price. Each valued receipt line resolves its journal by exact Accounting source identity
     * and guards it through Accounting. Existing generic credit notes remain available through
     * {@link #createCreditNote(Actor, long, String, String, long, LocalDate, List)}. The request payload, including
     * every return ID, participates in entity/source-key idempotency.
     *
     * @param actor administrator creating the draft
     * @param entityId owning legal entity
     * @param reference stable credit-note reference
     * @param sourceKey entity-scoped idempotency key
     * @param invoiceId posted PO invoice being credited
     * @param creditDate explicit credit document date
     * @param lines return-linked invoice lines and quantities in the invoice unit
     * @return existing or newly created credit-note ID for an identical request
     * @throws IllegalArgumentException if a return is reversed, already financially posted, mismatched, already
     *         linked, not covered by the invoice receipt allocation, or missing a current receipt/AP source journal
     * @throws SecurityException if the actor is not an administrator
     */
    long createReturnCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                                long invoiceId, LocalDate creditDate,
                                List<PayableReturnCreditLineRequest> lines);

    /** Reads one credit note with lines. */
    PayableCreditNote creditNote(Actor actor, long entityId, long creditId);

    /** Searches credit notes by literal reference or invoice reference. */
    PayablesPage<PayableCreditNote> searchCreditNotes(Actor actor, long entityId, String text,
                                                      PayableCreditStatus status, int page, int size);

    /**
     * Reads bounded supplier spend grouped by PO or non-PO expense type and currency. The historical method name
     * is retained for compatibility; {@link PurchaseOrderSpendAggregate.SpendType} identifies the two row types,
     * and non-PO rows have no purchase-order ID or receipt-allocation coverage. Invoice dates and credit dates are
     * filtered independently and inclusively; a credit-only group may have negative net spend. Counts and amounts
     * are document snapshots, not cash paid, receipt value or ledger-reconciled totals. No currency conversion occurs.
     *
     * @param actor persona allowed to read the entity's Payables records
     * @param entityId owning legal entity
     * @param fromDate inclusive first invoice or credit document date
     * @param toDate inclusive last invoice or credit document date
     * @param page zero-based page index
     * @param size page size from 1 through 100
     * @return bounded supplier/PO/currency aggregate page
     * @throws IllegalArgumentException if the range is null/reversed, page is negative, or size is outside 1–100
     * @throws SecurityException if the actor cannot read the entity
     */
    PayablesPage<PurchaseOrderSpendAggregate> searchPostedPurchaseOrderSpend(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate, int page, int size);

    /**
     * Posts a draft credit note through Accounting as {@code SUPPLIER-CREDIT}, using the credit
     * reference as source reference (Dr AP / Cr RECEIPT_ACCRUAL / Cr INPUT_VAT / variance), and
     * reduces the linked invoice's open balance and credited quantities. Return-linked credits revalidate the
     * supplier return, lock the posted AP-invoice source journal against reversal, and use the persisted receipt
     * source accrual amount to calculate the invoice variance reversal.
     */
    void postCreditNote(Actor actor, long entityId, long creditId);

    /** Cancels a draft credit note. */
    void cancelCreditDraft(Actor actor, long entityId, long creditId, String reason);

    /** Reads append-only credit-note lifecycle events. */
    List<PayableHistory> creditHistory(Actor actor, long entityId, long creditId);

    /**
     * Creates and posts a supplier payment atomically (Dr AP / Cr CASH).
     * Status starts UNALLOCATED with remaining equal to amount. Idempotent on sourceKey. A new
     * payment must use the entity's functional currency; exact retries of existing source keys are
     * returned before this new-posting check. No implicit FX conversion is applied.
     */
    long recordPayment(Actor actor, long entityId, String reference, String sourceKey,
                       long supplierAccountId, BigDecimal amount, String currency,
                       LocalDate paymentDate);

    /** Reads one payment with allocations. */
    PayablePayment payment(Actor actor, long entityId, long paymentId);

    /** Searches payments by literal reference or supplier. */
    PayablesPage<PayablePayment> searchPayments(Actor actor, long entityId, String text,
                                                PayablePaymentStatus status, int page, int size);

    /**
     * Allocates part or all of a payment's remaining amount to a posted invoice open balance.
     * Partial allocations are allowed; over-allocation is rejected.
     */
    void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId, BigDecimal amount);

    /** Reads append-only payment lifecycle events. */
    List<PayableHistory> paymentHistory(Actor actor, long entityId, long paymentId);

    /**
     * Creates equal educational installment due dates for a posted (or approved) invoice.
     * Replaces any prior schedule for the invoice. Amounts sum to gross (last installment absorbs
     * rounding).
     */
    void createPaymentSchedule(Actor actor, long entityId, long invoiceId, int installments,
                               LocalDate firstDueDate, int daysBetween);

    /** Reads payment schedule installments for an invoice. */
    List<PayablePaymentScheduleEntry> paymentSchedule(Actor actor, long entityId, long invoiceId);

    /** Open posted invoice balances bucketed by days past due as of a date. */
    List<AgingBucket> aging(Actor actor, long entityId, LocalDate asOf);

    /** Sum of open posted invoice balances for one supplier. */
    BigDecimal supplierOpenBalance(Actor actor, long entityId, long supplierAccountId);

    /**
     * Opens a dispute on a MATCHED / EXCEPTION / PENDING_APPROVAL / APPROVED / POSTED invoice.
     * Sets the invoice {@code disputed} flag; disputed invoices cannot be allocated or paid.
     */
    long openDispute(Actor actor, long entityId, long invoiceId, String reason);

    /**
     * Resolves an open dispute and clears the invoice disputed flag when no other open disputes
     * remain. When {@code clearExceptionToMatched} is true and the invoice is EXCEPTION, sets
     * match MATCHED and status APPROVED when gross ≤ approval limit else PENDING_APPROVAL.
     */
    void resolveDispute(Actor actor, long entityId, long disputeId, String resolutionNote,
                        boolean clearExceptionToMatched);

    /** Reads one dispute. */
    PayableDispute dispute(Actor actor, long entityId, long disputeId);

    /** Searches disputes by optional invoice and status. */
    PayablesPage<PayableDispute> searchDisputes(Actor actor, long entityId, Long invoiceId,
                                                PayableDisputeStatus status, int page, int size);

    /**
     * Creates a non-PO expense invoice (DRAFT, match MATCHED). Lines are exclusive net amounts
     * with Pricing tax. Post path: Dr EXPENSE / Dr INPUT_VAT / Cr AP (no receipt accrual).
     * Idempotent on entity + sourceKey for an identical payload, including the document reference;
     * changed payloads are rejected. A foreign-currency draft may be retained, but posting requires
     * the entity's functional currency.
     */
    long createExpenseInvoice(Actor actor, long entityId, String reference, String sourceKey,
                              long supplierId, LocalDate invoiceDate, String supplierInvoiceNumber,
                              String currency, String expenseAccountMemo,
                              List<ExpenseLineRequest> lines);

    /**
     * Selects posted open non-disputed invoices into a DRAFT payment proposal.
     * Amounts snapshot current open balances. Idempotent on sourceKey.
     */
    long createPaymentProposal(Actor actor, long entityId, String reference, String sourceKey,
                               LocalDate asOf, Long supplierIdOrNull, List<Long> invoiceIds);

    /** Cancels a DRAFT payment proposal. */
    void cancelPaymentProposal(Actor actor, long entityId, long proposalId);

    /**
     * Executes a DRAFT proposal: recordPayment(s) for line totals and allocatePayment each line.
     * Blocked when any invoice is disputed or open balance changed since proposal creation. A
     * proposal in a currency different from the entity's functional currency is rejected without
     * changing the proposal or creating payment, allocation, or journal effects.
     */
    long executePaymentProposal(Actor actor, long entityId, long proposalId,
                                String paymentReference, String paymentSourceKey,
                                LocalDate paymentDate);

    /**
     * Reserves a valid draft proposal and all its posted invoice balances for one executable batch.
     * The reservation reference is opaque to Payables; an exact retry while active returns the
     * existing reservation, while another active reference for the proposal or any invoice rejects.
     * @param actor administrator making the reservation
     * @param entityId owning legal entity
     * @param proposalId draft proposal to reserve
     * @param reservationReference opaque source reference supplied by the owning workflow
     * @return the persisted reservation and its invoice IDs
     * @throws IllegalArgumentException when the proposal or any invoice is invalid, stale, reserved,
     *                                  or not in the entity's functional currency
     * @throws SecurityException when the actor cannot write to the entity
     */
    PaymentProposalReservation reservePaymentProposalForBatch(Actor actor, long entityId,
                                                               long proposalId,
                                                               String reservationReference);

    /**
     * Releases an active reservation and returns its proposal to the ordinary Payables path.
     * An identical retry is a no-op; a changed reason or reference conflicts.
     * @param actor administrator making the release
     * @param entityId owning legal entity
     * @param proposalId reserved proposal
     * @param reservationReference exact opaque reference used to reserve the proposal
     * @param reason required release explanation
     * @throws IllegalArgumentException when no matching active reservation exists or the release
     *                                  conflicts with a prior terminal event
     * @throws SecurityException when the actor cannot write to the entity
     */
    void releasePaymentProposalReservation(Actor actor, long entityId, long proposalId,
                                           String reservationReference, String reason);

    /**
     * Reads the current reservation or most recent terminal reservation state for a proposal.
     * @param actor persona allowed to read the entity's Payables records
     * @param entityId owning legal entity
     * @param proposalId proposal whose reservation state is requested
     * @return current or most recent reservation state, or empty when never reserved
     * @throws IllegalArgumentException when the proposal does not belong to the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    java.util.Optional<PaymentProposalReservation> paymentProposalReservation(Actor actor,
                                                                               long entityId,
                                                                               long proposalId);

    /**
     * Executes a single-supplier proposal under its matching active batch reservation.
     * Exact retries of a committed execution return the saved Payables payment without new effects.
     * @param actor administrator executing the reserved proposal
     * @param entityId owning legal entity
     * @param proposalId reserved draft proposal
     * @param reservationReference exact opaque reservation reference
     * @param paymentDate effective payment date
     * @return the existing or newly posted Payables payment
     * @throws IllegalArgumentException when the reservation, proposal, supplier, currency, invoice
     *                                  balance, or retry payload is invalid
     * @throws SecurityException when the actor cannot write to the entity
     */
    PayablePayment executeReservedPaymentProposal(Actor actor, long entityId, long proposalId,
                                                  String reservationReference, LocalDate paymentDate);

    /**
     * Reverses the complete payment created by a consumed proposal reservation, preserving all
     * original posted rows and appending exact invoice-allocation reversal evidence.
     * The Accounting reversal reference is deterministically Payables-owned from the proposal ID.
     * @param actor administrator requesting the reversal
     * @param entityId owning legal entity
     * @param proposalId executed proposal
     * @param payablePaymentId original payment ID retained on the proposal
     * @param reservationReference exact opaque reference consumed during execution
     * @param reversalDate effective reversal date, subject to Accounting open-period rules
     * @param reason required reversal explanation
     * @return saved or newly persisted reversal evidence
     * @throws IllegalArgumentException when the proposal, payment, consumed reservation, or retry
     *                                  payload does not match, or Accounting rejects the reversal
     * @throws SecurityException when the actor cannot write to the entity
     */
    PayablePaymentReversal reverseExecutedPaymentProposal(Actor actor, long entityId,
                                                          long proposalId, long payablePaymentId,
                                                          String reservationReference,
                                                          LocalDate reversalDate, String reason);

    /**
     * Reads immutable full-reversal evidence for one payment proposal.
     * @param actor persona allowed to read the entity's Payables records
     * @param entityId owning legal entity
     * @param proposalId proposal whose reversal is requested
     * @return reversal evidence when the proposal has been fully reversed
     * @throws IllegalArgumentException when the proposal does not belong to the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    java.util.Optional<PayablePaymentReversal> paymentProposalReversal(Actor actor, long entityId,
                                                                        long proposalId);

    /** Reads one payment proposal with lines. */
    PaymentProposal paymentProposal(Actor actor, long entityId, long proposalId);

    /** Searches payment proposals by literal reference. */
    PayablesPage<PaymentProposal> searchPaymentProposals(Actor actor, long entityId, String text,
                                                         PaymentProposalStatus status,
                                                         int page, int size);

    /** Supplier statement for an inclusive date range (invoices, credits, payment allocations). */
    SupplierStatement supplierStatement(Actor actor, long entityId, long supplierId,
                                        LocalDate from, LocalDate to);
}
