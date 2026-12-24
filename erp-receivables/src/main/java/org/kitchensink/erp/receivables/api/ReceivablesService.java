// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Public receivables commands and queries; GL posting uses Accounting role mappings. */
public interface ReceivablesService {
    /** Reads the entity payment-terms net days, defaulting to 30. */
    int paymentTermsDays(Actor actor, long entityId);

    /** Sets payment-terms net days (0–120) used when posting invoices. */
    void configurePaymentTerms(Actor actor, long entityId, int netDays);

    /**
     * Creates a draft sales-sourced invoice from billable order quantities.
     * The invoice inherits the Sales order currency; posting is allowed only when it matches the
     * entity's functional currency. Idempotent on entity + sourceKey for an identical payload,
     * including the reference.
     */
    long createSalesInvoice(Actor actor, long entityId, String reference, String sourceKey,
                            long salesOrderId, LocalDate invoiceDate,
                            List<ReceivableInvoiceLineRequest> lines);

    /**
     * Creates a Sales invoice with the billable order lines and one caller-supplied captured shipping line.
     * Shipping amounts and tax evidence are retained as snapshots; they are not resolved or recalculated from Pricing.
     * Net, tax and gross must balance, and the shipping currency must equal the Sales order currency.
     * The source key covers the order lines and shipping snapshot together, so changed retries conflict.
     *
     * @param actor administrator creating the invoice draft
     * @param entityId owning legal entity
     * @param reference stable invoice reference
     * @param sourceKey entity-scoped idempotency key shared with Sales invoice creation
     * @param salesOrderId Sales order whose billable quantities are invoiced
     * @param invoiceDate explicit invoice date
     * @param lines billable Sales order lines
     * @param shippingCharge captured shipping amounts, currency and tax evidence
     * @return existing or newly created invoice ID for an identical source payload
     * @throws IllegalArgumentException if the order, currency, captured amounts or tax evidence are invalid,
     *         or the source key is reused with a different payload
     * @throws SecurityException if the actor is not an administrator
     */
    long createSalesInvoiceWithShipping(Actor actor, long entityId, String reference, String sourceKey,
                                        long salesOrderId, LocalDate invoiceDate,
                                        List<ReceivableInvoiceLineRequest> lines,
                                        ReceivableSalesShippingCharge shippingCharge);

    /**
     * Creates a Sales invoice with caller-captured net, tax and gross amounts for each billable order line,
     * plus one captured shipping line. The line amounts are retained as supplied rather than recalculated
     * from Sales prices or Pricing rules. Sales still supplies line identity, tax snapshots and billable
     * quantities. The source key is shared with the other Sales invoice methods and includes every captured
     * line and shipping amount; the combined invoice totals must balance for posting.
     *
     * @param actor administrator creating the invoice draft
     * @param entityId owning legal entity
     * @param reference stable invoice reference
     * @param sourceKey entity-scoped idempotency key shared with Sales invoice creation
     * @param salesOrderId Sales order whose billable quantities are invoiced
     * @param invoiceDate explicit invoice date
     * @param lines billable Sales order lines and their captured transaction-currency amounts
     * @param shippingCharge captured shipping amounts, currency and tax evidence
     * @return existing or newly created invoice ID for an identical source payload
     * @throws IllegalArgumentException if the order, currency, captured amounts or tax evidence are invalid,
     *         or the source key is reused with a different payload
     * @throws SecurityException if the actor is not an administrator
     */
    long createSalesInvoiceWithCapturedLineAmounts(Actor actor, long entityId, String reference, String sourceKey,
                                                   long salesOrderId, LocalDate invoiceDate,
                                                   List<ReceivableSalesInvoiceLine> lines,
                                                   ReceivableSalesShippingCharge shippingCharge);

    /**
     * Creates a draft manual invoice for a CRM customer with Pricing tax resolution.
     * A foreign-currency draft may be retained, but posting requires the entity's functional
     * currency. Idempotent on entity + sourceKey for an identical payload, including the reference.
     */
    long createManualInvoice(Actor actor, long entityId, String reference, String sourceKey,
                             long crmAccountId, String currency, LocalDate invoiceDate,
                             String countryCode, List<ManualInvoiceLineRequest> lines);

    /**
     * Creates a draft with the distinct Service source type and stable {@code SERVICE:<workId>} source key.
     * Workflow must verify the completed Service source and provide its approved lines before calling.
     *
     * @param actor administrator creating the invoice draft
     * @param entityId owning legal entity
     * @param reference stable invoice reference
     * @param serviceBillableWorkId immutable Service source identifier
     * @param crmAccountId approved same-entity customer
     * @param currency transaction currency, which must match the entity for posting
     * @param invoiceDate explicit document and tax-rule effective date
     * @param countryCode approved Service bill-to country snapshot
     * @param lines chargeable source lines with explicit Pricing tax categories
     * @return existing or newly created invoice ID for an identical source payload
     * @throws IllegalArgumentException if the source, customer, amount, tax rule, or idempotent payload is invalid
     * @throws SecurityException if the actor is not an administrator
     */
    long createServiceInvoice(Actor actor, long entityId, String reference, long serviceBillableWorkId,
                              long crmAccountId, String currency, LocalDate invoiceDate,
                              String countryCode, List<ManualInvoiceLineRequest> lines);

    /**
     * Creates a draft receivable for the proceeds of a confirmed fixed-asset disposal. The calling
     * administrator asserts that the customer owes the net proceeds plus the tax resolved from the
     * dated Pricing rule for {@code taxCategoryCode}; Workflow verifies the confirmed disposal
     * through Assets before calling. Idempotent on entity + sourceKey and on entity + disposal ID for
     * an identical payload; any change is rejected. Proceeds must be positive, the currency must be
     * the entity functional currency and the tax rule must exist and be tax-exclusive.
     *
     * @param actor administrator making the assertion
     * @param entityId owning legal entity
     * @param reference stable invoice reference
     * @param sourceKey entity-scoped idempotency key
     * @param confirmedDisposalId confirmed Assets disposal identifier
     * @param buyerObligationReference supporting document or communication reference
     * @param crmAccountId same-entity customer
     * @param netProceeds tax-exclusive consideration in exact cents
     * @param currency entity functional currency
     * @param effectiveDate disposal date and tax-rule effective date
     * @param taxCategoryCode Pricing tax category
     * @return existing or new invoice ID, which is also the evidence ID
     * @throws IllegalArgumentException for invalid, conflicting or foreign-entity input
     * @throws SecurityException if the actor is not an administrator
     */
    long createAssetDisposalReceivable(Actor actor, long entityId, String reference, String sourceKey,
                                       long confirmedDisposalId, String buyerObligationReference,
                                       long crmAccountId, BigDecimal netProceeds, String currency,
                                       LocalDate effectiveDate, String taxCategoryCode);

    /**
     * Posts a draft disposal receivable: Dr receivables for gross, Cr asset-disposal clearing for net
     * proceeds and Cr output VAT for tax. No revenue is recorded.
     *
     * @throws IllegalArgumentException if the invoice is not a draft disposal receivable, the period
     *         is closed or a required account mapping is missing
     */
    void postAssetDisposalReceivable(Actor actor, long entityId, long invoiceId);

    /**
     * Cancels a draft disposal receivable with a reason. A posted receivable cannot be cancelled.
     *
     * @throws IllegalArgumentException if the invoice is not a draft disposal receivable
     */
    void cancelDraftAssetDisposalReceivable(Actor actor, long entityId, long invoiceId, String reason);

    /**
     * Reads a disposal receivable by invoice ID.
     *
     * @throws IllegalArgumentException if it is not an asset-disposal invoice of the entity
     */
    AssetDisposalReceivable assetDisposalReceivable(Actor actor, long entityId, long invoiceId);

    /**
     * Reads the disposal receivable for a confirmed disposal.
     *
     * @throws IllegalArgumentException if none exists for the entity
     */
    AssetDisposalReceivable assetDisposalReceivableForDisposal(Actor actor, long entityId,
                                                               long confirmedDisposalId);

    /**
     * Creates a draft subscription-sourced invoice for a CRM customer. Pricing rules are resolved
     * by entity, category and invoice date; subscription amounts require an exclusive rule. The
     * supplied country code is snapshotted but does not select a country-specific Pricing rule.
     * Idempotent on entity + sourceKey for an identical payload, including the reference.
     */
    long createSubscriptionInvoice(Actor actor, long entityId, String reference, String sourceKey,
                                   long crmAccountId, String currency, LocalDate invoiceDate,
                                   String countryCode, List<ManualInvoiceLineRequest> lines);

    /**
     * Creates a draft pro forma invoice (same args as {@link #createManualInvoice}) with
     * {@code proForma=true}. Idempotent on entity + sourceKey for an identical payload,
     * including the reference.
     * Cannot be posted until {@link #convertProForma}.
     */
    long createProFormaInvoice(Actor actor, long entityId, String reference, String sourceKey,
                               long crmAccountId, String currency, LocalDate invoiceDate,
                               String countryCode, List<ManualInvoiceLineRequest> lines);

    /**
     * Converts a DRAFT pro forma invoice into a normal draft ({@code proForma=false}).
     * Records an invoice history note. Posting remains a separate step.
     */
    void convertProForma(Actor actor, long entityId, long invoiceId);

    /** Reads one invoice with line snapshots. */
    ReceivableInvoice invoice(Actor actor, long entityId, long invoiceId);

    /** Searches invoices by literal reference/customer/SKU with optional status. */
    ReceivablesPage<ReceivableInvoice> searchInvoices(Actor actor, long entityId, String text,
                                                      ReceivableInvoiceStatus status, int page, int size);

    /**
     * Aggregates posted customer invoice gross and posted credit-note gross by their independent document dates.
     * Includes every posted customer invoice source except asset disposals; credits are included only when linked
     * to a posted non-disposal invoice. Totals and counts use the entity's functional currency and do not read
     * payments or current invoice open balances.
     *
     * @param actor persona allowed to read the entity's Receivables records
     * @param entityId owning legal entity
     * @param fromDate inclusive first invoice or credit-note document date
     * @param toDate inclusive last invoice or credit-note document date
     * @return gross posted invoice and credit-note amounts/counts, including zero totals for an empty range
     * @throws IllegalArgumentException if a date is null, the range is reversed, or the entity is invalid
     * @throws SecurityException if the actor cannot read the entity
     */
    ReceivableGrossCreditSalesAggregate aggregatePostedGrossCreditSales(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate);

    /**
     * Posts a draft invoice to the GL (Dr AR / Cr REVENUE / Cr OUTPUT_VAT), records Sales
     * invoiced quantities for sales lines, sets due date from payment terms, and freezes the document.
     * Rejects while {@code proForma=true}; convert first. Also rejects when invoice currency differs
     * from the owning entity's functional currency; no implicit FX conversion occurs, and a rejected
     * invoice, its history, Accounting journals and Sales billed quantities remain unchanged.
     */
    void postInvoice(Actor actor, long entityId, long invoiceId);

    /**
     * Proposed GL lines for a draft invoice using AccountRole mappings. Calls
     * {@code requireMappedAccount}; does not post.
     */
    List<ReceivablePostingPreviewLine> previewInvoicePosting(Actor actor, long entityId, long invoiceId);

    /** Cancels a draft invoice with an auditable reason. */
    void cancelDraft(Actor actor, long entityId, long invoiceId, String reason);

    /** Reads append-only invoice lifecycle events. */
    List<ReceivableHistory> invoiceHistory(Actor actor, long entityId, long invoiceId);

    /**
     * Creates a draft credit note against a posted invoice; quantities cannot exceed remaining
     * uncredited line capacity. Idempotent on entity + sourceKey for an identical payload,
     * including the reference.
     */
    long createCreditNote(Actor actor, long entityId, String reference, String sourceKey,
                          long invoiceId, LocalDate creditDate,
                          List<ReceivableCreditLineRequest> lines);

    /** Reads one credit note with lines. */
    ReceivableCreditNote creditNote(Actor actor, long entityId, long creditId);

    /** Searches credit notes by literal reference or invoice reference. */
    ReceivablesPage<ReceivableCreditNote> searchCreditNotes(Actor actor, long entityId, String text,
                                                            ReceivableCreditStatus status,
                                                            int page, int size);

    /**
     * Reads posted credit and debit notes against posted {@code SUBSCRIPTION} invoices, filtered by the
     * inclusive note-document date range. Results are ordered newest first and include Accounting posting
     * evidence; {@code journalPostedAt} is the immutable original posting timestamp, while
     * {@code journalReversed} reflects a later reversal of that posting.
     *
     * @param actor persona allowed to read the entity's Receivables records
     * @param entityId owning legal entity
     * @param fromDate inclusive first note-document date
     * @param toDate inclusive last note-document date
     * @param page zero-based page index
     * @param size page size from 1 through 100
     * @return bounded mixed page of posted Subscription invoice adjustments
     * @throws IllegalArgumentException if the range is null/reversed, page is negative, or size is outside 1–100
     * @throws SecurityException if the actor cannot read the entity
     * @throws IllegalStateException if a posted note has inconsistent Accounting posting evidence
     */
    ReceivablesPage<ReceivableSubscriptionInvoiceAdjustment> searchPostedSubscriptionInvoiceAdjustments(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate, int page, int size);

    /**
     * Reads posted Sales invoices and their posted credit and debit notes when either their own inclusive document
     * date or a linked Accounting reversal date falls in the range. Each document is returned once, ordered by
     * document date, type and ID, and retains customer, Sales order, invoice-line and SKU links; no-SKU lines are
     * classified as non-product. Accounting posting and reciprocal reversal evidence is checked for each page;
     * {@code evidenceAvailability} is {@code UNAVAILABLE} if any selected document has incomplete evidence.
     * {@code generatedAt} identifies this page read only and does not promise a shared snapshot across pages.
     *
     * @param actor persona allowed to read the entity's Receivables records
     * @param entityId owning legal entity
     * @param fromDate inclusive first document or reversal journal date
     * @param toDate inclusive last document or reversal journal date
     * @param page zero-based page index from 0 through 1000
     * @param size page size from 1 through 100
     * @return bounded mixed page with explicit Accounting evidence availability
     * @throws IllegalArgumentException if the date range, entity, page (0–1000) or size is invalid
     * @throws SecurityException if the actor cannot read the entity
     */
    ReceivableSalesDocumentPage searchPostedSalesDocuments(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate, int page, int size);

    /**
     * Posts a draft credit note (Dr REVENUE / Dr OUTPUT_VAT / Cr AR), reduces invoice open balance
     * and credited quantities.
     */
    void postCreditNote(Actor actor, long entityId, long creditId);

    /** Cancels a draft credit note. */
    void cancelCreditDraft(Actor actor, long entityId, long creditId, String reason);

    /** Reads append-only credit-note lifecycle events. */
    List<ReceivableHistory> creditHistory(Actor actor, long entityId, long creditId);

    /**
     * Creates a draft debit note against a posted invoice (additional charge). Idempotent on
     * entity + sourceKey for an identical payload.
     */
    long createDebitNote(Actor actor, long entityId, String reference, String sourceKey,
                         long invoiceId, LocalDate debitDate,
                         List<ReceivableDebitLineRequest> lines);

    /** Reads one debit note with lines. */
    ReceivableDebitNote debitNote(Actor actor, long entityId, long debitId);

    /**
     * Posts a draft debit note (Dr AR / Cr REVENUE / Cr OUTPUT_VAT), increases invoice open balance.
     */
    void postDebitNote(Actor actor, long entityId, long debitId);

    /** Cancels a draft debit note. */
    void cancelDebitDraft(Actor actor, long entityId, long debitId, String reason);

    /** Reads append-only debit-note lifecycle events. */
    List<ReceivableHistory> debitHistory(Actor actor, long entityId, long debitId);

    /**
     * Writes off part or all of a posted invoice open balance (Dr EXPENSE / Cr AR).
     * Idempotent on entity + sourceKey for an identical payload. Status stays POSTED.
     */
    long writeOffInvoice(Actor actor, long entityId, long invoiceId, String reference,
                         String sourceKey, BigDecimal amount, LocalDate writeOffDate, String reason);

    /** Reads one write-off. */
    ReceivableWriteOff writeOff(Actor actor, long entityId, long writeOffId);

    /**
     * Creates and posts a customer payment receipt atomically (Dr CASH / Cr AR).
     * Status starts UNALLOCATED with remaining equal to amount. Idempotent on entity + sourceKey
     * for an exact retry including the reference; conflicting retries reject. A new payment must
     * use the entity's functional currency. Exact persisted retries are resolved before this check;
     * no implicit FX conversion occurs.
     */
    long recordPayment(Actor actor, long entityId, String reference, String sourceKey,
                       long crmAccountId, BigDecimal amount, String currency, LocalDate paymentDate);

    /** Reads one payment with allocations. */
    ReceivablePayment payment(Actor actor, long entityId, long paymentId);

    /** Searches payments by literal reference or customer. */
    ReceivablesPage<ReceivablePayment> searchPayments(Actor actor, long entityId, String text,
                                                      ReceivablePaymentStatus status, int page, int size);

    /**
     * Allocates part or all of a payment's remaining amount to a posted invoice open balance.
     * Partial allocations are allowed; over-allocation is rejected. Every call applies its
     * amount, including repeated calls with the same arguments.
     */
    void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId, BigDecimal amount);

    /**
     * Allocates part or all of a payment's remaining amount using an entity-scoped retry reference.
     * The reference is trimmed and uppercased with {@link java.util.Locale#ROOT}; exact retries are
     * no-ops, while reusing the reference with another payment, invoice, amount or currency rejects.
     * Distinct references remain additive, including when their amounts are equal.
     * @param actor selected local persona
     * @param entityId owning legal entity
     * @param paymentId posted payment receipt
     * @param invoiceId posted invoice to allocate against
     * @param allocationReference entity-scoped idempotency reference
     * @param amount positive allocation amount with at most two decimals
     * @throws IllegalArgumentException for invalid references, conflicting retries, invalid
     *                                  invoice/payment relationships, or exceeded balances
     * @throws SecurityException if the actor cannot write to the entity
     */
    void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId,
                         String allocationReference, BigDecimal amount);

    /**
     * Refunds unallocated payment remaining by posting Dr AR / Cr CASH. The entity-scoped
     * {@code refundReference} is idempotent for an identical amount and reason; conflicting retries reject.
     */
    void refundUnallocated(Actor actor, long entityId, long paymentId, String refundReference,
                           BigDecimal amount, String reason);

    /**
     * Atomically credits exact invoice-line quantities from an inspected Sales return, reverses the
     * selected referenced payment allocation, and refunds the resulting cash amount. Credit cents
     * are allocated cumulatively from the posted invoice line's saved net and tax snapshots; current
     * Pricing is not consulted. This operation does not accept or prorate shipping. The credit note
     * and refund use {@code refundDate} and commit together with their allocation and source evidence.
     * Exact entity/reference retries return the saved result; changed requests reject.
     * @param actor selected administrator
     * @param entityId owning legal entity
     * @param refundReference entity-scoped idempotency reference
     * @param request exact payment, invoice, return, allocation and credit-line identities
     * @return the immutable posted credit and allocated-refund result
     * @throws IllegalArgumentException for missing, foreign, mismatched, uninspected or over-allocated
     *                                  source records, or a conflicting retry
     * @throws SecurityException if the actor cannot write to the entity
     */
    ReceivableAllocatedPaymentRefund refundAllocatedPayment(
            Actor actor, long entityId, String refundReference, ReceivableAllocatedRefundRequest request);

    /**
     * Reads one committed allocated-payment refund by its entity-scoped reference.
     * @param actor selected local persona
     * @param entityId owning legal entity
     * @param refundReference entity-scoped refund reference
     * @return the saved allocated-refund evidence
     * @throws IllegalArgumentException if no refund exists for the reference
     * @throws SecurityException if the actor cannot read the entity
     */
    ReceivableAllocatedPaymentRefund allocatedPaymentRefund(Actor actor, long entityId,
                                                             String refundReference);

    /**
     * Reads one committed allocated-payment refund by its entity-scoped identifier.
     * @param actor selected local persona
     * @param entityId owning legal entity
     * @param refundId entity-owned refund evidence identifier
     * @return the saved allocated-refund evidence
     * @throws IllegalArgumentException if {@code refundId} is not positive or no refund exists in the entity
     * @throws SecurityException if the actor cannot read the entity
     */
    ReceivableAllocatedPaymentRefund allocatedPaymentRefund(Actor actor, long entityId, long refundId);

    /**
     * Searches allocated refunds in an inclusive refund-date range or, when supplied, by a literal
     * case-insensitive refund-reference substring outside that range. Currency must match exactly;
     * results are newest first and bounded by {@code limit}. Amounts are the original refund amounts,
     * so consumers calculate any unmatched amount within their own reconciliation boundary.
     * @param actor selected local persona
     * @param entityId owning legal entity
     * @param fromDate inclusive start of the refund-date range
     * @param toDate inclusive end of the refund-date range
     * @param reference optional literal refund-reference substring
     * @param currency ISO currency code to match
     * @param limit maximum result count from 1 to 100
     * @return matching refund evidence ordered by refund date descending, then ID descending
     * @throws IllegalArgumentException if the dates, currency, date range, or result limit is invalid
     * @throws SecurityException if the actor cannot read the entity
     */
    List<ReceivableAllocatedPaymentRefund> searchAllocatedPaymentRefunds(
            Actor actor, long entityId, LocalDate fromDate, LocalDate toDate,
            String reference, String currency, int limit);

    /** Reads append-only payment lifecycle events. */
    List<ReceivableHistory> paymentHistory(Actor actor, long entityId, long paymentId);

    /**
     * Buckets positive open balances for posted invoices as of a date. A due date on or after
     * {@code asOf} is current; overdue buckets are 1–30, 31–60, 61–90, and over 90 days.
     * @param actor selected local persona
     * @param entityId owning entity
     * @param asOf inclusive business date for aging
     * @return all aging buckets in {@link AgingBucketCode} order, including empty buckets
     * @throws IllegalArgumentException if the as-of date is null
     * @throws SecurityException if the actor cannot read the entity
     */
    List<AgingBucket> aging(Actor actor, long entityId, LocalDate asOf);

    /**
     * Searches posted invoices with a positive open balance, including invoices not yet due.
     * Results are ordered by due date ascending, then invoice ID; pages are zero-based and bounded.
     * @param actor selected local persona
     * @param entityId owning entity
     * @param text optional literal, case-insensitive reference or customer-name substring
     * @param page zero-based page index
     * @param size page size from 1 to 100
     * @return one page of open posted invoices and whether another page exists
     * @throws IllegalArgumentException for invalid paging
     * @throws SecurityException if the actor cannot read the entity
     */
    ReceivablesPage<ReceivableInvoice> collectionsQueue(Actor actor, long entityId, String text,
                                                        int page, int size);

    /**
     * Simulates notices for posted invoices with a positive open balance that are overdue as of the date.
     * L1 starts at 1 day overdue, L2 at 30, and L3 at 60. This does not persist or send notices.
     * @param actor selected local persona
     * @param entityId owning entity
     * @param asOf inclusive business date for overdue calculation
     * @return notices ordered by days overdue descending, then invoice reference
     * @throws IllegalArgumentException if the as-of date is null
     * @throws SecurityException if the actor cannot read the entity
     */
    List<DunningNotice> simulateDunning(Actor actor, long entityId, LocalDate asOf);

    /**
     * Persists an auditable, non-posting dunning snapshot; no outbound notice is sent.
     * An entity + source-key retry on the same as-of date returns the original snapshot; a different
     * date with that key is rejected.
     * @param actor local administrator
     * @param entityId owning entity
     * @param asOf inclusive business date for overdue calculation
     * @param sourceKey entity-scoped idempotency key
     * @return persisted run identifier
     * @throws IllegalArgumentException for invalid date/key or a conflicting retry
     * @throws SecurityException if the actor cannot write to the entity
     */
    long runDunningSimulation(Actor actor, long entityId, LocalDate asOf, String sourceKey);

    /**
     * Reads one entity-owned, persisted dunning simulation snapshot with its notices.
     * @param actor selected local persona
     * @param entityId owning entity
     * @param runId persisted run identifier
     * @return stored run and notices, unchanged by later invoice balance changes
     * @throws IllegalArgumentException if the run is not in the entity
     * @throws SecurityException if the actor cannot read the entity
     */
    DunningRun dunningRun(Actor actor, long entityId, long runId);

    /** Customer statement for an inclusive date range. */
    CustomerStatement customerStatement(Actor actor, long entityId, long crmAccountId,
                                        LocalDate from, LocalDate to);

    /** Sum of open posted invoice balances for one customer. */
    BigDecimal customerOpenBalance(Actor actor, long entityId, long crmAccountId);
}
