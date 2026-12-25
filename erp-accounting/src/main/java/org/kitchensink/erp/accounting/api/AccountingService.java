// SPDX-License-Identifier: AGPL-3.0-or-later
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

    /**
     * Reads each existing source journal identified by {@code sourceJournalIds} together with its direct linked
     * reversal journals in one bounded owner-module call. Missing source journals are omitted, so callers must
     * compare the returned identifiers with the requested identifiers. The result is ordered by journal ID.
     *
     * @param actor persona allowed to read the entity's accounting records
     * @param entityId owning legal entity
     * @param sourceJournalIds up to 100 unique source journal IDs (an empty list returns no entries)
     * @return matching source journals and linked reversal journals, each with immutable line snapshots
     * @throws IllegalArgumentException if the entity or journal IDs are invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    List<JournalEntry> journalsWithReversals(Actor actor, long entityId, List<Long> sourceJournalIds);

    /**
     * Searches entity-owned reversal links by the reversal journal's inclusive date and source type.
     * Each row exposes both sides of the link so consumers can detect incomplete or inconsistent linkage.
     * Results are ordered by reversal date and journal ID, newest first.
     *
     * @param actor persona allowed to read the entity's accounting records
     * @param entityId owning legal entity
     * @param fromDate inclusive first reversal journal date
     * @param toDate inclusive last reversal journal date
     * @param sourceTypes one through ten exact source types to match on either linked source journal
     * @param page zero-based page index
     * @param size page size from 1 through 100
     * @return bounded page of reversal links
     * @throws IllegalArgumentException if the range, source types or paging bounds are invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    AccountingPage<JournalReversalLink> searchReversalLinks(Actor actor, long entityId,
            LocalDate fromDate, LocalDate toDate, List<String> sourceTypes, int page, int size);

    /**
     * Within an existing caller transaction, locks and returns an entity-owned source journal that is still
     * {@code POSTED} and has neither a reversal origin nor a reversal link. The lock order is legal-entity row
     * followed by journal row, matching {@link #reverseJournal(Actor, long, long, String, LocalDate, String)}.
     * Keep the surrounding transaction open while relying on this currentness check; callers must preserve
     * the same order when acquiring additional Accounting locks.
     *
     * @param actor administrator performing the guarded operation
     * @param entityId owning legal entity
     * @param journalId candidate source journal
     * @return the locked journal snapshot, valid until the surrounding transaction completes
     * @throws IllegalArgumentException if the journal is missing, belongs to another entity, is not posted,
     *         or has a reversal link
     * @throws SecurityException if the actor is not authorized to write
     */
    JournalEntry lockPostedSourceJournal(Actor actor, long entityId, long journalId);

    /** Searches journals by literal reference, source reference or description. */
    AccountingPage<JournalEntry> searchJournals(Actor actor, long entityId, String text,
                                                 JournalStatus status, int page, int size);

    /** Reads one bounded page of journals for an exact entity/source-type/source-reference key.
     * The result contains Accounting records only; it does not infer or query owner-module evidence.
     * @param actor persona allowed to read the entity's accounting records
     * @param entityId owning entity
     * @param sourceType exact source type, normalized to the journal key format
     * @param sourceReference exact source reference
     * @param page zero-based page
     * @param size bounded page size
     * @return matching immutable journal entries and owner-detail availability
     * @throws IllegalArgumentException for invalid filters or paging bounds
     * @throws SecurityException if the actor cannot access the entity
     */
    FinancialSourceDrilldown sourceJournals(Actor actor, long entityId, String sourceType,
                                             String sourceReference, int page, int size);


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
     * Posts one through 100 balanced journals atomically for one entity and date.
     * The entity, normalized source type, and normalized source reference form
     * the batch idempotency key. A retry with the same normalized payload returns
     * the persisted batch and ordered journal identifiers without adding effects;
     * changing any batch or ordered child-journal field for that key is rejected.
     * Any invalid child, closed period, or persistence failure rolls back the
     * batch, child journals, status history, links, and audit events together.
     *
     * @param actor    administrator performing the posting
     * @param entityId legal entity that owns the batch and every child journal
     * @param request  immutable batch envelope and ordered journal requests
     * @return the persisted batch and its ordered journal identifiers
     * @throws IllegalArgumentException when the request is invalid, conflicts
     *                                  with an existing reference/source, or any child cannot post
     * @throws SecurityException        when the actor is not authorized to write
     */
    PostingBatch postBalancedBatch(Actor actor, long entityId, PostingBatchRequest request);

    /**
     * Reads one persisted posting batch and its ordered journal identifiers.
     * The identifier is resolved only within the requested entity.
     *
     * @param actor    persona allowed to read the entity's accounting records
     * @param entityId owning legal entity
     * @param batchId  posting batch identifier
     * @return immutable persisted batch with journal identifiers in posting order
     * @throws IllegalArgumentException when the batch does not belong to the entity
     * @throws SecurityException        when the actor cannot access the entity
     */
    PostingBatch postingBatch(Actor actor, long entityId, long batchId);

    /**
     * Searches entity-owned batches by literal batch reference, source reference,
     * or description, ordered by journal date and identifier descending.
     *
     * @param actor    persona allowed to read the entity's accounting records
     * @param entityId owning legal entity
     * @param text     literal search text
     * @param page     zero-based page index
     * @param size     requested page size, subject to accounting paging bounds
     * @return matching persisted batches and whether another page exists
     * @throws IllegalArgumentException when the search text or page bounds are invalid
     * @throws SecurityException        when the actor cannot access the entity
     */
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
     * Lock order is legal-entity row followed by original journal row, matching
     * {@link #lockPostedSourceJournal(Actor, long, long)}.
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

    /**
     * Reads posted COGS by inclusive journal date using the append-only COGS role mapping history.
     * Reversal journals inherit the mapped account of their linked source journal; standalone source
     * journals use the mapping recorded when posted. History begins at the V05007 migration snapshot,
     * so periods before the first full calendar date it covers return {@link CogsPeriodAvailability#UNAVAILABLE}.
     *
     * @param actor persona allowed to read the entity's accounting records
     * @param entityId selected legal entity
     * @param startsOn inclusive first journal date
     * @param endsOn inclusive last journal date
     * @return a direct period result with mapping, source and reversal evidence, or explicit unavailability
     * @throws IllegalArgumentException when dates are absent or reversed
     * @throws SecurityException when the actor cannot access the entity
     */
    CogsPeriod postedCogsByPeriod(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);

    /**
     * Reads posted revenue in inclusive calendar-day or calendar-month buckets.
     * Month bucket dates are clipped to the requested bounds, empty buckets are
     * returned with zero amounts, and revenue is signed as credits less debits
     * in the entity's functional currency. At most 366 buckets are allowed.
     *
     * @param actor persona allowed to read the entity's accounting records
     * @param entityId owning legal entity
     * @param from inclusive first date
     * @param to inclusive last date
     * @param granularity calendar bucket size
     * @return ordered revenue buckets, including buckets with no posted activity
     * @throws IllegalArgumentException when dates, granularity or bucket bounds are invalid
     * @throws SecurityException when the actor cannot access the entity
     */
    List<PeriodAmount> revenueByPeriod(Actor actor, long entityId, LocalDate from, LocalDate to,
                                       Granularity granularity);

    /** Returns asset, liability and equity balances through an inclusive date. */
    FinancialStatement balanceSheet(Actor actor, long entityId, LocalDate asOf);

    /** Closes an accounting period after its draft-journal checklist passes. */
    PeriodClose closePeriod(Actor actor, long entityId, long fiscalPeriodId, String reason);

    /** Reopens the accounting close overlay with an auditable reason. */
    PeriodClose reopenPeriod(Actor actor, long entityId, long fiscalPeriodId, String reason);

    /** Lists accounting close overlays for the entity's platform fiscal periods. */
    List<PeriodClose> periodCloses(Actor actor, long entityId);

    /**
     * Reads a bounded Accounting-only close checklist for one same-entity Platform fiscal period.
     * It never closes/reopens a period and explicitly reports when cross-module Workflow evidence is unavailable.
     *
     * @param actor persona allowed to read the entity's accounting records
     * @param entityId owning entity
     * @param fiscalPeriodId Platform fiscal period identifier
     * @param page zero-based journal page
     * @param size bounded journal page size
     * @return period and accounting-overlay status, draft/posted counts, and real journal entries
     * @throws IllegalArgumentException if the period or page is invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    PeriodCloseChecklist periodCloseChecklist(Actor actor, long entityId, long fiscalPeriodId, int page, int size);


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
