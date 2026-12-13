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
     * Idempotent on entity + sourceKey for an identical payload, including the reference.
     */
    long createSalesInvoice(Actor actor, long entityId, String reference, String sourceKey,
                            long salesOrderId, LocalDate invoiceDate,
                            List<ReceivableInvoiceLineRequest> lines);

    /**
     * Creates a draft manual invoice for a CRM customer with Pricing tax resolution.
     * Idempotent on entity + sourceKey for an identical payload, including the reference.
     */
    long createManualInvoice(Actor actor, long entityId, String reference, String sourceKey,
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
     * Posts a draft invoice to the GL (Dr AR / Cr REVENUE / Cr OUTPUT_VAT), records Sales
     * invoiced quantities for sales lines, sets due date from payment terms, and freezes the document.
     * Rejects while {@code proForma=true}; convert first.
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
     * Status starts UNALLOCATED with remaining equal to amount. Idempotent on sourceKey.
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
     * Partial allocations are allowed; over-allocation is rejected.
     */
    void allocatePayment(Actor actor, long entityId, long paymentId, long invoiceId, BigDecimal amount);

    /**
     * Refunds unallocated payment remaining by posting Dr AR / Cr CASH. The entity-scoped
     * {@code refundReference} is idempotent for an identical amount and reason; conflicting retries reject.
     */
    void refundUnallocated(Actor actor, long entityId, long paymentId, String refundReference,
                           BigDecimal amount, String reason);

    /** Reads append-only payment lifecycle events. */
    List<ReceivableHistory> paymentHistory(Actor actor, long entityId, long paymentId);

    /** Open posted invoice balances bucketed by days past due as of a date. */
    List<AgingBucket> aging(Actor actor, long entityId, LocalDate asOf);

    /** Posted invoices with open balance &gt; 0, overdue first. */
    ReceivablesPage<ReceivableInvoice> collectionsQueue(Actor actor, long entityId, String text,
                                                        int page, int size);

    /**
     * Non-posting dunning simulation: L1 from 1 day overdue, L2 from 30, L3 from 60.
     * Does not persist; use {@link #runDunningSimulation} for an auditable snapshot.
     */
    List<DunningNotice> simulateDunning(Actor actor, long entityId, LocalDate asOf);

    /**
     * Persists a dunning simulation run snapshot (non-posting, no outbound email).
     * Idempotent on entity + sourceKey for the same as-of date.
     */
    long runDunningSimulation(Actor actor, long entityId, LocalDate asOf, String sourceKey);

    /** Reads one persisted dunning simulation run with notices. */
    DunningRun dunningRun(Actor actor, long entityId, long runId);

    /** Customer statement for an inclusive date range. */
    CustomerStatement customerStatement(Actor actor, long entityId, long crmAccountId,
                                        LocalDate from, LocalDate to);

    /** Sum of open posted invoice balances for one customer. */
    BigDecimal customerOpenBalance(Actor actor, long entityId, long crmAccountId);
}
