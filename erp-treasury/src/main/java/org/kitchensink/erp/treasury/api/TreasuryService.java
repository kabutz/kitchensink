// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/**
 * Public treasury commands and queries for simulated bank accounts and reconciliation.
 * Never connects to a real bank; statement imports are local CSV paste/upload only.
 * GL cash uses Accounting {@code AccountRole.CASH}; FX policy is documented on
 * {@link #createTransfer}.
 */
public interface TreasuryService {
    /**
     * Creates a simulated bank account with a fictional IBAN-like string.
     * Book balance starts at zero; GL cash uses the mapped CASH role.
     */
    long createBankAccount(Actor actor, long entityId, String code, String name,
                           String currency, String ibanSimulated);

    /** Reads one bank account. */
    BankAccount bankAccount(Actor actor, long entityId, long bankAccountId);

    /** Searches bank accounts by code/name/IBAN with optional active filter. */
    TreasuryPage<BankAccount> searchBankAccounts(Actor actor, long entityId, String text,
                                                 Boolean active, int page, int size);

    /** Enables or disables a bank account for new statements and transfers. */
    void setBankAccountActive(Actor actor, long entityId, long bankAccountId, boolean active);

    /**
     * Imports a simulated bank statement from CSV.
     * CSV header required: {@code bookingDate,valueDate,amount,currency,counterparty,reference,externalId}.
     * Rejects duplicate {@code externalId} values in the CSV or elsewhere in the entity, and
     * duplicate statement {@code sourceKey}s or references. Validation occurs before statement
     * rows are written, so a corrected CSV can retry the same reference and key; imported references
     * and keys remain entity-unique. Validates {@code opening + sum(amounts) == closing} at scale 2.
     * Status becomes IMPORTED.
     */
    long importStatement(Actor actor, long entityId, long bankAccountId, String statementReference,
                         LocalDate statementDate, BigDecimal openingBalance, BigDecimal closingBalance,
                         String csvContent, String sourceKey);

    /**
     * Non-persisting CSV preview for a simulated statement. Reports malformed headers/rows, currency
     * errors, duplicate {@code externalId}s within the CSV or against existing entity lines, and
     * {@code opening + sum(amounts) != closing}. VIEWER may call; nothing is written.
     */
    StatementCsvPreview previewStatementCsv(Actor actor, long entityId, long bankAccountId,
                                            BigDecimal openingBalance, BigDecimal closingBalance,
                                            String csvContent);

    /** Reads one imported statement with lines. */
    BankStatement statement(Actor actor, long entityId, long statementId);

    /** Searches statements by reference for a bank account (or all when bankAccountId is null). */
    TreasuryPage<BankStatement> searchStatements(Actor actor, long entityId, Long bankAccountId,
                                                 String text, int page, int size);

    /** Suggests AR/AP payments, allocated customer refunds, and treasury open items for a statement line. */
    List<MatchSuggestion> suggestMatches(Actor actor, long entityId, long statementLineId);

    /**
     * Reads active match-group identifiers attached to one entity-owned statement line, ordered by ID.
     * Each returned group can be passed to {@link #unmatch(Actor, long, long, String)}.
     * @param actor selected local persona
     * @param entityId owning legal entity
     * @param statementLineId entity-owned statement line
     * @return active match groups for the line, or an empty list when none remain
     * @throws IllegalArgumentException if the line does not belong to the entity
     * @throws SecurityException if the actor cannot read the entity
     */
    List<Long> activeMatchGroupIdsForStatementLine(Actor actor, long entityId, long statementLineId);

    /**
     * Matches one statement line to one or more targets when absolute amounts sum exactly
     * to the unmatched remainder of the line.
     */
    void matchLines(Actor actor, long entityId, long statementLineId, List<MatchTarget> targets);

    /**
     * Matches many unmatched statement lines to one target when absolute line remainders
     * sum exactly to the target amount.
     */
    void matchManyToOne(Actor actor, long entityId, List<Long> statementLineIds, MatchTarget target);

    /** Unmatches an ACTIVE group, reopens lines and records an audit reason. */
    void unmatch(Actor actor, long entityId, long matchGroupId, String reason);

    /**
     * Posts a manual bank charge: Dr EXPENSE / Cr CASH and creates an OPEN treasury item
     * that can be matched to a statement outflow.
     */
    long recordBankCharge(Actor actor, long entityId, long bankAccountId, String reference,
                          String sourceKey, BigDecimal amount, LocalDate chargeDate);

    /** Reads one bank charge. */
    BankCharge bankCharge(Actor actor, long entityId, long chargeId);

    /** Searches bank charges by reference or source key. */
    TreasuryPage<BankCharge> searchBankCharges(Actor actor, long entityId, String text,
                                               int page, int size);

    /**
     * Transfers cash between simulated bank accounts.
     * <p>Educational FX policy: {@code fromAmount}/{@code toAmount} are in each account's
     * currency. {@code functionalFrom}/{@code functionalTo} are the same movements in the
     * entity functional currency. Same-currency transfers require equal amounts and equal
     * functional amounts and do not post to the GL (cash remains in the company). Cross-currency
     * or unequal functional amounts post the difference only: loss Dr EXPENSE / Cr CASH when
     * {@code functionalFrom > functionalTo}; gain Dr CASH / Cr REVENUE when
     * {@code functionalTo > functionalFrom}. The signed FX difference is
     * {@code functionalFrom - functionalTo}; zero posts no FX journal. Exact retries are scoped
     * to entity and source key, while a changed payload rejects. Book balances move by from/to
     * amounts.
     */
    long createTransfer(Actor actor, long entityId, String reference, String sourceKey,
                        long fromBankAccountId, long toBankAccountId,
                        BigDecimal fromAmount, BigDecimal toAmount,
                        BigDecimal functionalFrom, BigDecimal functionalTo, LocalDate transferDate);

    /** Reads one transfer. */
    BankTransfer transfer(Actor actor, long entityId, long transferId);

    /**
     * Transfers whose educational FX difference is non-zero ({@code fxDifference.signum() != 0}).
     * Same-currency transfers with a zero difference are excluded.
     */
    List<BankTransfer> fxDifferenceTransfers(Actor actor, long entityId);

    /**
     * Illustrative cash forecast: opening from latest statement closing for active accounts
     * (fallback: mapped CASH trial-balance debit) plus open AR invoices and open AP invoices
     * due in the window, read from Receivables/Payables public APIs.
     */
    CashForecast forecast(Actor actor, long entityId, LocalDate from, int days);

    /**
     * Bank reconciliation: statement closing vs mapped CASH book balance, unmatched statement
     * lines and date-bounded open AR/AP payments, allocated refunds, charges and transfer legs.
     * Treasury charges and transfer legs are scoped to the requested bank account and currency;
     * partial matches reduce their remaining suggested amount.
     */
    BankReconciliation reconcileReport(Actor actor, long entityId, long bankAccountId, LocalDate asOf);

    /**
     * Records a settlement batch linking already-posted AP payment IDs for reconciliation
     * reference only. Does not re-post GL; Payables already owns supplier payment journals.
     */
    long createPaymentBatch(Actor actor, long entityId, String reference, String sourceKey,
                            List<Long> payablePaymentIds);

    /** Reads one payment batch with linked AP payment IDs. */
    PaymentBatch paymentBatch(Actor actor, long entityId, long batchId);

    /** Searches payment batches by reference or source key. */
    TreasuryPage<PaymentBatch> searchPaymentBatches(Actor actor, long entityId, String text,
                                                    int page, int size);

    /**
     * Creates or returns a separate executable batch for proposals already reserved in Payables.
     * The reservation reference must be {@code TREASURY-PB-<normalized source key>}; this method
     * verifies the matching public Payables reservation but does not reserve sources or post money.
     * An exact source-key retry returns the saved batch, including a terminal batch.
     * Workflow owns the transaction that creates reservations and calls this operation.
     * @param actor administrator creating the draft
     * @param entityId owning legal entity
     * @param reference entity-unique batch reference
     * @param sourceKey entity-unique idempotency key
     * @param paymentDate frozen effective date for every proposal payment
     * @param paymentProposalIds 1–50 distinct, single-supplier proposal identifiers
     * @return the persisted draft or matching prior batch
     * @throws IllegalArgumentException when inputs, proposal snapshots or reservations conflict
     * @throws SecurityException when the actor cannot write to the entity
     */
    ExecutablePaymentBatch createExecutablePaymentBatchDraft(Actor actor, long entityId,
                                                              String reference, String sourceKey,
                                                              LocalDate paymentDate,
                                                              List<Long> paymentProposalIds);

    /**
     * Approves a draft after revalidating its reserved proposals and current invoice balances.
     * @param actor administrator approving the batch
     * @param entityId owning legal entity
     * @param batchId batch to approve
     * @return the approved batch, or the same batch for an exact retry
     * @throws IllegalArgumentException when the state or source snapshot is invalid
     * @throws SecurityException when the actor cannot write to the entity
     */
    ExecutablePaymentBatch approveExecutablePaymentBatch(Actor actor, long entityId, long batchId);

    /**
     * Cancels a draft or approved batch before execution. Workflow must release all Payables
     * reservations in the same transaction; this Treasury operation only records its own state.
     * @param actor administrator cancelling the batch
     * @param entityId owning legal entity
     * @param batchId batch to cancel
     * @param reason required cancellation explanation
     * @return the cancelled batch, or the same batch for an exact reason retry
     * @throws IllegalArgumentException when the state or retry reason conflicts
     * @throws SecurityException when the actor cannot write to the entity
     */
    ExecutablePaymentBatch cancelExecutablePaymentBatch(Actor actor, long entityId,
                                                          long batchId, String reason);

    /**
     * Records a complete set of Payables payment results after Workflow executes every proposal.
     * Verifies each proposal, consumed reservation, payment, allocation and posted journal through
     * public APIs; this method creates no Payables or Accounting effects.
     * @param actor administrator recording verified results
     * @param entityId owning legal entity
     * @param batchId approved batch
     * @param results exactly one verified result per source proposal
     * @return the executed batch, or the saved batch for an exact retry
     * @throws IllegalArgumentException when state, source or public result evidence conflicts
     * @throws SecurityException when the actor cannot write to the entity
     */
    ExecutablePaymentBatch recordExecutablePaymentBatchExecution(Actor actor, long entityId,
                                                                  long batchId,
                                                                  List<ExecutablePaymentBatchLine> results);

    /**
     * Records a complete set of Payables reversal results after Workflow reverses every proposal.
     * Rejects reversal while any generated payment has an active statement match. This method
     * writes no Payables or Accounting effects.
     * @param actor administrator recording verified results
     * @param entityId owning legal entity
     * @param batchId executed batch
     * @param reversalReference normalized entity-unique Treasury reference
     * @param reversalDate effective date frozen for every proposal reversal
     * @param reason required reversal explanation
     * @param results exactly one verified result per source proposal
     * @return the reversed batch, or the saved batch for an exact retry
     * @throws IllegalArgumentException when state, source or public result evidence conflicts
     * @throws SecurityException when the actor cannot write to the entity
     */
    ExecutablePaymentBatch recordExecutablePaymentBatchReversal(Actor actor, long entityId,
                                                                 long batchId,
                                                                 String reversalReference,
                                                                 LocalDate reversalDate,
                                                                 String reason,
                                                                 List<ExecutablePaymentBatchLine> results);

    /** Reads one executable batch, resolved only within the requested entity. */
    ExecutablePaymentBatch executablePaymentBatch(Actor actor, long entityId, long batchId);

    /** Reads an executable batch by its entity-scoped idempotency key. */
    java.util.Optional<ExecutablePaymentBatch> executablePaymentBatchBySourceKey(
            Actor actor, long entityId, String sourceKey);

    /** Searches executable batches by reference/source key and optional state with bounded paging. */
    TreasuryPage<ExecutablePaymentBatch> searchExecutablePaymentBatches(
            Actor actor, long entityId, String text, ExecutablePaymentBatchStatus status,
            int page, int size);

    /** Reads append-only executable-batch state history in persisted order. */
    List<ExecutablePaymentBatchHistory> executablePaymentBatchHistory(
            Actor actor, long entityId, long batchId);
}
