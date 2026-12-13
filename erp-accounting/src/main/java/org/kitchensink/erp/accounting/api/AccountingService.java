// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.foundation.api.Actor;

/** Public commands and queries for the entity-scoped general ledger. */
public interface AccountingService {
    /** Creates a ledger account in the entity's chart. */
    long createAccount(Actor actor, long entityId, String code, String name, AccountType type, Long parentId);

    /** Changes account availability; accounts referenced by posted lines remain historical. */
    void setAccountActive(Actor actor, long entityId, long accountId, boolean active);

    /** Lists accounts ordered by code. */
    List<AccountingAccount> accounts(Actor actor, long entityId, boolean activeOnly);

    /** Searches the entity chart with optional type/availability filters and bounded paging. */
    AccountingPage<AccountingAccount> searchAccounts(Actor actor, long entityId, String text,
                                                       AccountType type, boolean activeOnly, int page, int size);

    /** Creates an optional journal-line cost-center dimension. */
    long createCostCenter(Actor actor, long entityId, String code, String name);

    /** Lists active and inactive cost centers ordered by code. */
    List<CostCenter> costCenters(Actor actor, long entityId);

    /** Enables or disables a cost center for newly created journal lines. */
    void setCostCenterActive(Actor actor, long entityId, long costCenterId, boolean active);

    /**
     * Creates a balanced editable journal draft with account and cost-center snapshots.
     * @return the new journal identifier
     */
    long createDraft(Actor actor, long entityId, String reference, String sourceType,
                     String sourceReference, LocalDate date, String description,
                     List<JournalLineRequest> lines);

    /** Reads one entity-owned journal with its immutable account and dimension snapshots. */
    JournalEntry journal(Actor actor, long entityId, long journalId);

    /** Searches journals by literal reference, source reference or description. */
    AccountingPage<JournalEntry> searchJournals(Actor actor, long entityId, String text,
                                                 JournalStatus status, int page, int size);

    /** Reads immutable journal lifecycle history. */
    List<JournalStatusEvent> journalHistory(Actor actor, long entityId, long journalId);

    /** Posts a balanced journal draft after checking both accounting and platform periods. */
    void postDraft(Actor actor, long entityId, long journalId);

    /**
     * Accepts and posts a balanced source event using a stable idempotency reference.
     * Repeating an identical source returns the original identifier; a conflicting
     * payload for the same source is rejected.
     */
    long postBalanced(Actor actor, long entityId, String reference, String sourceType,
                      String sourceReference, LocalDate date, String description,
                      List<JournalLineRequest> lines);

    /** Posts a balanced opening-balance journal; a repeated source is idempotent. */
    long postOpeningBalances(Actor actor, long entityId, String reference, String sourceReference,
                             LocalDate date, String description, List<JournalLineRequest> lines);

    /**
     * Posts a batch of balanced journals atomically for one entity and date.
     * An identical retry of the batch source returns the persisted batch; changed
     * batch content or any invalid journal rejects the whole transaction.
     */
    PostingBatch postBalancedBatch(Actor actor, long entityId, PostingBatchRequest request);

    /** Reads one persisted posting batch and its ordered journal identifiers. */
    PostingBatch postingBatch(Actor actor, long entityId, long batchId);

    /** Searches posting batches by batch reference, source reference or description. */
    AccountingPage<PostingBatch> searchPostingBatches(Actor actor, long entityId, String text,
                                                       int page, int size);

    /** Cancels an unposted draft; posted journals are never deleted or edited. */
    void cancelDraft(Actor actor, long entityId, long journalId, String reason);

    /**
     * Posts exact opposite lines and links the reversal to the original journal.
     * A new reversal date must be on or after the original journal date and fall
     * in an open Platform fiscal period and accounting close overlay. A journal
     * in a closed period may be reversed in a later open period without reopening
     * the original period. An identical retry returns the saved reversal.
     *
     * @param actor        administrator requesting the correction
     * @param entityId     legal entity owning the original and reversal
     * @param journalId    posted journal to reverse
     * @param reference    unique journal reference for the reversal
     * @param reversalDate effective date of the reversal
     * @param reason       explanation included in the reversal and history
     * @return the persisted reversal journal identifier, including on an identical retry
     * @throws IllegalArgumentException when the original is not posted, the
     *                                  reversal date is invalid or precedes the original,
     *                                  or a new reversal's period is closed
     * @throws SecurityException when the actor is not authorized to write
     */
    long reverseJournal(Actor actor, long entityId, long journalId, String reference,
                        LocalDate reversalDate, String reason);

    /** Returns the entity trial balance through an inclusive date. */
    List<TrialBalanceRow> trialBalance(Actor actor, long entityId, LocalDate asOf);

    /** Returns revenue and expense activity for an inclusive date range. */
    FinancialStatement profitAndLoss(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);

    /** Returns asset, liability and equity balances through an inclusive date. */
    FinancialStatement balanceSheet(Actor actor, long entityId, LocalDate asOf);

    /** Closes an accounting period after its draft-journal checklist passes. */
    PeriodClose closePeriod(Actor actor, long entityId, long fiscalPeriodId, String reason);

    /** Reopens the accounting close overlay with an auditable reason. */
    PeriodClose reopenPeriod(Actor actor, long entityId, long fiscalPeriodId, String reason);

    /** Lists accounting close overlays for the entity's platform fiscal periods. */
    List<PeriodClose> periodCloses(Actor actor, long entityId);

    /** Creates a fixed-amount accrual template with monthly or quarterly cadence. */
    long createRecurringAccrual(Actor actor, long entityId, String code, String description,
                                long debitAccountId, long creditAccountId, BigDecimal amount,
                                int intervalMonths, LocalDate firstDate);

    /** Creates a balanced draft for the next accrual date and advances its schedule atomically. */
    long generateRecurringAccrual(Actor actor, long entityId, long accrualId);

    /** Lists recurring accrual schedules by code. */
    List<RecurringAccrual> recurringAccruals(Actor actor, long entityId);

    /** Creates a non-posting multi-entity snapshot using explicit per-entity conversion rates. */
    long createConsolidationWorksheet(Actor actor, long ownerEntityId, List<Long> entityIds,
                                      String groupCurrency, LocalDate asOf,
                                      Map<Long, BigDecimal> ratesToGroupCurrency);

    /** Reads a consolidation snapshot with any balanced elimination adjustments. */
    ConsolidationWorksheet consolidationWorksheet(Actor actor, long ownerEntityId, long worksheetId);

    /** Adds a balanced pair of non-posting intercompany elimination lines. */
    void addEliminationPair(Actor actor, long ownerEntityId, long worksheetId,
                            String debitAccountCode, String creditAccountCode,
                            BigDecimal amount, String memo);

    /**
     * Maps a posting role to an active same-entity ledger account.
     * Consumers must resolve accounts through roles rather than hard-coded IDs.
     */
    void mapAccount(Actor actor, long entityId, AccountRole role, long accountId);

    /** Removes a role mapping so posting consumers fail closed until remapped. */
    void clearAccountMapping(Actor actor, long entityId, AccountRole role);

    /** Lists configured role mappings ordered by role name. */
    List<AccountMapping> accountMappings(Actor actor, long entityId);

    /**
     * Resolves the active account currently mapped to a role.
     * @throws IllegalArgumentException when the role is unmapped or the account is inactive
     */
    AccountingAccount requireMappedAccount(Actor actor, long entityId, AccountRole role);
}
