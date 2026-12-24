// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountMappingHistoryEvent;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingPage;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.CloseChecklistStatus;
import org.kitchensink.erp.accounting.api.ConsolidationRow;
import org.kitchensink.erp.accounting.api.ConsolidationWorksheet;
import org.kitchensink.erp.accounting.api.CogsJournalSource;
import org.kitchensink.erp.accounting.api.CogsPeriod;
import org.kitchensink.erp.accounting.api.CogsPeriodAvailability;
import org.kitchensink.erp.accounting.api.CostCenter;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.FinancialSourceDrilldown;
import org.kitchensink.erp.accounting.api.Granularity;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalPostingRequest;
import org.kitchensink.erp.accounting.api.JournalReversalLink;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.JournalStatusEvent;
import org.kitchensink.erp.accounting.api.PeriodAmount;
import org.kitchensink.erp.accounting.api.PeriodClose;
import org.kitchensink.erp.accounting.api.PeriodCloseChecklist;
import org.kitchensink.erp.accounting.api.PostingBatch;
import org.kitchensink.erp.accounting.api.PostingBatchRequest;
import org.kitchensink.erp.accounting.api.RecurringAccrual;
import org.kitchensink.erp.accounting.api.StatementRow;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional SQL implementation of the entity general ledger and reporting contracts.
 * Posted journals are immutable; the only correction operation creates a linked reversal.
 */
public class JdbcAccountingService implements AccountingService {
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,19}");
    private static final Set<String> CURRENCIES = Set.of("EUR", "GBP", "USD");
    private static final int MAX_REVENUE_BUCKETS = 366;
    private static final int MAX_SOURCE_JOURNAL_IDS = 100;
    private static final String SOURCE_EVIDENCE_NOTE = "Accounting journal entries are shown from this owner only. "
            + "No Workflow close/job evidence adapter is available; this checklist does not attest cross-module completeness.";
    private static final String COGS_HISTORY_UNAVAILABLE_NOTE = "COGS mapping or posting history cannot prove complete attribution for this period.";
    private static final String COGS_PREHISTORY_NOTE = "The requested period begins before the first full date covered by COGS mapping history.";
    private static final String COGS_UNMAPPED_NOTE = "The COGS role was not mapped throughout the requested period.";
    private static final RowMapper<AccountingAccount> ACCOUNT_ROW = (rs, row) ->
            new AccountingAccount(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"),
                    rs.getString("name"), AccountType.valueOf(rs.getString("account_type")),
                    rs.getObject("parent_id", Long.class), rs.getBoolean("active"));
    private static final RowMapper<CostCenter> COST_CENTER_ROW = (rs, row) ->
            new CostCenter(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"),
                    rs.getString("name"), rs.getBoolean("active"));
    private static final RowMapper<JournalLine> LINE_ROW = (rs, row) -> new JournalLine(
            rs.getInt("line_number"), rs.getLong("account_id"), rs.getString("account_code"),
            rs.getString("account_name"), rs.getBigDecimal("debit"), rs.getBigDecimal("credit"),
            rs.getObject("cost_center_id", Long.class), rs.getString("cost_center_code"), rs.getString("memo"));
    private static final RowMapper<AccountMappingHistoryEvent> ACCOUNT_MAPPING_HISTORY_ROW = (rs, row) ->
            new AccountMappingHistoryEvent(rs.getLong("history_id"), rs.getLong("entity_id"),
                    AccountRole.valueOf(rs.getString("role")), rs.getObject("account_id", Long.class),
                    rs.getDate("effective_on").toLocalDate(), rs.getTimestamp("changed_at").toInstant());

    private final JdbcTemplate jdbc;
    private final PlatformService platform;

    /** Creates the accounting service. */
    public JdbcAccountingService(JdbcTemplate jdbc, PlatformService platform) {
        this.jdbc = jdbc;
        this.platform = platform;
    }

    @Override
    @Transactional
    public long createAccount(Actor actor, long entityId, String code, String name,
                              AccountType type, Long parentId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = code(code, "account code");
        String normalizedName = required(name, 120, "account name");
        if (type == null) {
            throw new IllegalArgumentException("Account type is required.");
        }
        if (parentId != null) {
            AccountingAccount parent = requireAccount(actor, entityId, parentId, false);
            if (!parent.active()) {
                throw new IllegalArgumentException("An inactive account cannot be a new parent.");
            }
        }
        try {
            long id = insertId("INSERT INTO accounting_account "
                            + "(entity_id, code, name, account_type, parent_id, created_by) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, type.name(), parentId, actor.id());
            audit(actor, "Accounting account created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Account code already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public void setAccountActive(Actor actor, long entityId, long accountId, boolean active) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        AccountingAccount account = requireAccount(actor, entityId, accountId, true);
        if (account.active() == active) {
            return;
        }
        jdbc.update("UPDATE accounting_account SET active = ? WHERE entity_id = ? AND id = ?",
                active, entityId, accountId);
        audit(actor, "Accounting account " + account.code() + " active set to " + active);
    }

    @Override
    public List<AccountingAccount> accounts(Actor actor, long entityId, boolean activeOnly) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT * FROM accounting_account WHERE entity_id = ? "
                        + (activeOnly ? "AND active = TRUE " : "") + "ORDER BY code",
                ACCOUNT_ROW, entityId));
    }

    @Override
    public AccountingPage<AccountingAccount> searchAccounts(Actor actor, long entityId, String text,
                                                              AccountType type, boolean activeOnly,
                                                              int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String typeFilter = type == null ? "" : " AND account_type = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text));
        if (activeOnly) {
            typeFilter += " AND active = TRUE";
        }
        if (type != null) {
            args.add(type.name());
        }
        args.add(size + 1);
        args.add((long) page * size);
        List<AccountingAccount> results = jdbc.query("SELECT * FROM accounting_account WHERE entity_id = ? "
                        + "AND (LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + typeFilter + " ORDER BY code LIMIT ? OFFSET ?",
                ACCOUNT_ROW, args.toArray());
        boolean hasNext = results.size() > size && page < 1000;
        return new AccountingPage<>(hasNext ? results.subList(0, size) : results, hasNext);
    }

    @Override
    @Transactional
    public long createCostCenter(Actor actor, long entityId, String code, String name) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = code(code, "cost center code");
        String normalizedName = required(name, 120, "cost center name");
        try {
            long id = insertId("INSERT INTO accounting_cost_center "
                            + "(entity_id, code, name, created_by) VALUES (?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, actor.id());
            audit(actor, "Accounting cost center created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Cost-center code already exists in this entity.", ex);
        }
    }

    @Override
    public List<CostCenter> costCenters(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT * FROM accounting_cost_center WHERE entity_id = ? ORDER BY code",
                COST_CENTER_ROW, entityId));
    }

    @Override
    @Transactional
    public void setCostCenterActive(Actor actor, long entityId, long costCenterId, boolean active) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CostCenter center = requireCostCenter(entityId, costCenterId);
        if (center.active() == active) {
            return;
        }
        jdbc.update("UPDATE accounting_cost_center SET active = ? WHERE entity_id = ? AND id = ?",
                active, entityId, costCenterId);
        audit(actor, "Accounting cost center " + center.code() + " active set to " + active);
    }

    @Override
    @Transactional
    public long createDraft(Actor actor, long entityId, String reference, String sourceType,
                            String sourceReference, LocalDate date, String description,
                            List<JournalLineRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        return createJournal(actor, entityId, reference, sourceType, sourceReference, date, description,
                lines, null);
    }

    @Override
    public JournalEntry journal(Actor actor, long entityId, long journalId) {
        authorizeRead(actor, entityId);
        return requireJournal(actor, entityId, journalId);
    }

    @Override
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public List<JournalEntry> journalsWithReversals(Actor actor, long entityId, List<Long> sourceJournalIds) {
        authorizeRead(actor, entityId);
        if (sourceJournalIds == null || sourceJournalIds.size() > MAX_SOURCE_JOURNAL_IDS) {
            throw new IllegalArgumentException("Provide at most 100 source journal IDs.");
        }
        Set<Long> requestedIds = new HashSet<>();
        for (Long journalId : sourceJournalIds) {
            if (journalId == null || journalId < 1 || !requestedIds.add(journalId)) {
                throw new IllegalArgumentException("Source journal IDs must be positive and unique.");
            }
        }
        if (sourceJournalIds.isEmpty()) {
            return List.of();
        }

        String placeholders = String.join(",", sourceJournalIds.stream().map(id -> "?").toList());
        List<Object> headerArguments = new ArrayList<>();
        headerArguments.add(entityId);
        headerArguments.addAll(sourceJournalIds);
        headerArguments.addAll(sourceJournalIds);
        List<JournalHeader> headers = jdbc.query("SELECT * FROM accounting_journal WHERE entity_id = ? AND "
                        + "(id IN (" + placeholders + ") OR reversal_of_id IN (" + placeholders + ")) ORDER BY id",
                (rs, row) -> new JournalHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("source_type"), rs.getString("source_reference"),
                        rs.getDate("journal_date").toLocalDate(), rs.getString("description"),
                        rs.getString("currency"), JournalStatus.valueOf(rs.getString("status")),
                        rs.getObject("reversal_of_id", Long.class), rs.getObject("reversed_by_id", Long.class),
                        rs.getString("created_by"), rs.getTimestamp("created_at").toInstant(),
                        rs.getString("posted_by"), rs.getTimestamp("posted_at") == null
                                ? null : rs.getTimestamp("posted_at").toInstant()), headerArguments.toArray());
        if (headers.isEmpty()) {
            return List.of();
        }

        List<Long> foundIds = headers.stream().map(JournalHeader::id).toList();
        String foundPlaceholders = String.join(",", foundIds.stream().map(id -> "?").toList());
        List<Object> lineArguments = new ArrayList<>();
        lineArguments.add(entityId);
        lineArguments.addAll(foundIds);
        List<JournalLineRead> lineRows = jdbc.query("SELECT * FROM accounting_journal_line WHERE entity_id = ? "
                        + "AND journal_id IN (" + foundPlaceholders + ") ORDER BY journal_id, line_number",
                (rs, row) -> new JournalLineRead(rs.getLong("journal_id"), LINE_ROW.mapRow(rs, row)),
                lineArguments.toArray());
        Map<Long, List<JournalLine>> linesByJournal = new HashMap<>();
        for (JournalLineRead lineRow : lineRows) {
            linesByJournal.computeIfAbsent(lineRow.journalId(), ignored -> new ArrayList<>()).add(lineRow.line());
        }
        return headers.stream().map(header -> new JournalEntry(header.id(), entityId, header.reference(),
                header.sourceType(), header.sourceReference(), header.date(), header.description(), header.status(),
                header.reversalOf(), header.reversedBy(), header.currency(), header.createdBy(), header.createdAt(),
                header.postedBy(), header.postedAt(), linesByJournal.getOrDefault(header.id(), List.of()))).toList();
    }

    @Override
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public AccountingPage<JournalReversalLink> searchReversalLinks(Actor actor, long entityId,
            LocalDate fromDate, LocalDate toDate, List<String> sourceTypes, int page, int size) {
        authorizeRead(actor, entityId);
        LocalDate from = validateDate(fromDate, "reversal start date");
        LocalDate to = validateDate(toDate, "reversal end date");
        if (from.isAfter(to) || sourceTypes == null || sourceTypes.isEmpty() || sourceTypes.size() > 10
                || page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid Accounting reversal search filters.");
        }
        List<String> normalizedTypes = sourceTypes.stream().map(type -> code(type, "source type")).toList();
        if (new HashSet<>(normalizedTypes).size() != normalizedTypes.size()) {
            throw new IllegalArgumentException("Accounting reversal source types must be unique.");
        }
        String typePlaceholders = String.join(",", normalizedTypes.stream().map(type -> "?").toList());
        List<Object> arguments = new ArrayList<>(List.of(entityId, from, to));
        arguments.addAll(normalizedTypes);
        arguments.addAll(normalizedTypes);
        arguments.add(size + 1);
        arguments.add((long) page * size);
        List<JournalReversalLink> links = jdbc.query("SELECT reversal.id AS reversal_journal_id, "
                        + "reversal.journal_date AS reversal_date, reversal.reversal_of_id AS reversal_of_id, "
                        + "reciprocal_source.id AS reversed_by_source_id "
                        + "FROM accounting_journal reversal "
                        + "LEFT JOIN accounting_journal reversal_source ON reversal_source.entity_id = reversal.entity_id "
                        + "AND reversal_source.id = reversal.reversal_of_id "
                        + "LEFT JOIN accounting_journal reciprocal_source ON reciprocal_source.entity_id = reversal.entity_id "
                        + "AND reciprocal_source.reversed_by_id = reversal.id "
                        + "WHERE reversal.entity_id = ? AND reversal.journal_date >= ? AND reversal.journal_date <= ? "
                        + "AND (reversal_source.source_type IN (" + typePlaceholders + ") "
                        + "OR reciprocal_source.source_type IN (" + typePlaceholders + ")) "
                        + "ORDER BY reversal.journal_date DESC, reversal.id DESC, reciprocal_source.id DESC "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> new JournalReversalLink(rs.getLong("reversal_journal_id"),
                        rs.getDate("reversal_date").toLocalDate(),
                        rs.getObject("reversal_of_id", Long.class),
                        rs.getObject("reversed_by_source_id", Long.class)), arguments.toArray());
        boolean hasNext = links.size() > size;
        return new AccountingPage<>(hasNext ? links.subList(0, size) : links, hasNext);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public JournalEntry lockPostedSourceJournal(Actor actor, long entityId, long journalId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        JournalEntry source = requireJournal(actor, entityId, journalId, true);
        if (source.status() != JournalStatus.POSTED
                || source.reversalOfId() != null || source.reversedById() != null) {
            throw new IllegalArgumentException(
                    "Only a posted source journal without reversal links can be locked.");
        }
        return source;
    }

    @Override
    public AccountingPage<JournalEntry> searchJournals(Actor actor, long entityId, String text,
                                                        JournalStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String statusFilter = status == null ? "" : " AND status = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text, text));
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add((long) page * size);
        List<Long> ids = jdbc.query("SELECT id FROM accounting_journal WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(source_reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(description)) > 0)" + statusFilter
                        + " ORDER BY journal_date DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), args.toArray());
        boolean hasNext = ids.size() > size && page < 1000;
        List<JournalEntry> entries = (hasNext ? ids.subList(0, size) : ids).stream()
                .map(id -> requireJournal(actor, entityId, id)).toList();
        return new AccountingPage<>(entries, hasNext);
    }

    @Override
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ,
            propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public FinancialSourceDrilldown sourceJournals(Actor actor, long entityId, String sourceType,
                                                    String sourceReference, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(sourceType, page, size);
        String normalizedType = code(sourceType, "source type");
        String normalizedReference = required(sourceReference, 80, "source reference");
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                        + "AND source_type = ? AND source_reference = ?",
                Long.class, entityId, normalizedType, normalizedReference);
        List<Long> ids = jdbc.query("SELECT id FROM accounting_journal WHERE entity_id = ? "
                        + "AND source_type = ? AND source_reference = ? "
                        + "ORDER BY journal_date DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, normalizedType, normalizedReference,
                size + 1, (long) page * size);
        boolean hasNext = ids.size() > size && page < 1000;
        List<JournalEntry> entries = (hasNext ? ids.subList(0, size) : ids).stream()
                .map(id -> requireJournal(actor, entityId, id)).toList();
        return new FinancialSourceDrilldown(entityId, normalizedType, normalizedReference,
                count == null ? 0 : count, new AccountingPage<>(entries, hasNext),
                false, SOURCE_EVIDENCE_NOTE);
    }

    @Override
    public List<JournalStatusEvent> journalHistory(Actor actor, long entityId, long journalId) {
        authorizeRead(actor, entityId);
        requireJournal(actor, entityId, journalId);
        return List.copyOf(jdbc.query("SELECT revision, from_status, to_status, changed_by, changed_at, reason "
                        + "FROM accounting_journal_status_history WHERE entity_id = ? AND journal_id = ? "
                        + "ORDER BY revision",
                (rs, row) -> new JournalStatusEvent(rs.getInt("revision"),
                        rs.getString("from_status") == null ? null : JournalStatus.valueOf(rs.getString("from_status")),
                        JournalStatus.valueOf(rs.getString("to_status")), rs.getString("changed_by"),
                        rs.getTimestamp("changed_at").toInstant(), rs.getString("reason")),
                entityId, journalId));
    }

    @Override
    @Transactional
    public void postDraft(Actor actor, long entityId, long journalId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        JournalEntry entry = requireJournal(actor, entityId, journalId, true);
        if (entry.status() != JournalStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft journal can be posted.");
        }
        requirePostingPeriod(actor, entityId, entry.journalDate());
        jdbc.update("UPDATE accounting_journal SET status = 'POSTED', posted_by = ?, posted_at = CURRENT_TIMESTAMP "
                + "WHERE entity_id = ? AND id = ?", actor.id(), entityId, journalId);
        status(actor, entityId, journalId, JournalStatus.DRAFT, JournalStatus.POSTED, "Posted");
        audit(actor, "Accounting journal posted: " + entry.reference() + " for entity " + entityId);
    }

    @Override
    @Transactional
    public long postBalanced(Actor actor, long entityId, String reference, String sourceType,
                             String sourceReference, LocalDate date, String description,
                             List<JournalLineRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedType = code(sourceType, "source type");
        String normalizedSource = required(sourceReference, 80, "source reference");
        Long existing = jdbc.query("SELECT id FROM accounting_journal WHERE entity_id = ? "
                        + "AND source_type = ? AND source_reference = ?",
                (rs, row) -> rs.getLong(1), entityId, normalizedType, normalizedSource).stream().findFirst().orElse(null);
        if (existing != null) {
            JournalEntry prior = requireJournal(actor, entityId, existing);
            if (!samePayload(prior, reference, date, description, lines)) {
                throw new IllegalArgumentException("The source reference already exists with different journal data.");
            }
            if (prior.status() == JournalStatus.DRAFT) {
                postDraft(actor, entityId, existing);
            } else if (prior.status() != JournalStatus.POSTED && prior.status() != JournalStatus.REVERSED) {
                throw new IllegalArgumentException("The source reference belongs to a cancelled journal.");
            }
            return existing;
        }
        long id = createJournal(actor, entityId, reference, normalizedType, normalizedSource,
                date, description, lines, null);
        postDraft(actor, entityId, id);
        return id;
    }

    @Override
    public long postOpeningBalances(Actor actor, long entityId, String reference, String sourceReference,
                                    LocalDate date, String description, List<JournalLineRequest> lines) {
        return postBalanced(actor, entityId, reference, "OPENING", sourceReference, date, description, lines);
    }

    @Override
    @Transactional
    public PostingBatch postBalancedBatch(Actor actor, long entityId, PostingBatchRequest request) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PostingBatchRequest normalized = normalizeBatchRequest(request);
        String hash = postingBatchHash(normalized);
        Long existingId = jdbc.query("SELECT id FROM accounting_posting_batch "
                        + "WHERE entity_id = ? AND source_type = ? AND source_reference = ?",
                (rs, row) -> rs.getLong(1), entityId, normalized.sourceType(), normalized.sourceReference())
                .stream().findFirst().orElse(null);
        if (existingId != null) {
            String existingHash = jdbc.queryForObject("SELECT payload_hash FROM accounting_posting_batch "
                    + "WHERE entity_id = ? AND id = ?", String.class, entityId, existingId);
            if (!hash.equals(existingHash)) {
                throw new IllegalArgumentException("The batch source reference already exists with different content.");
            }
            return requirePostingBatch(entityId, existingId);
        }

        Long existingReferenceId = jdbc.query("SELECT id FROM accounting_posting_batch "
                        + "WHERE entity_id = ? AND reference = ?",
                (rs, row) -> rs.getLong(1), entityId, normalized.reference()).stream().findFirst().orElse(null);
        if (existingReferenceId != null) {
            throw new IllegalArgumentException("The posting batch reference already exists in this entity.");
        }

        long batchId = insertId("INSERT INTO accounting_posting_batch "
                        + "(entity_id, reference, source_type, source_reference, journal_date, description, "
                        + "payload_hash, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, normalized.reference(), normalized.sourceType(), normalized.sourceReference(),
                normalized.journalDate(), normalized.description(), hash, actor.id());
        int sequence = 0;
        for (JournalPostingRequest journal : normalized.journals()) {
            Long referencedJournal = jdbc.query("SELECT id FROM accounting_journal "
                            + "WHERE entity_id = ? AND reference = ?",
                    (rs, row) -> rs.getLong(1), entityId, journal.reference()).stream().findFirst().orElse(null);
            if (referencedJournal != null) {
                JournalEntry prior = requireJournal(actor, entityId, referencedJournal);
                if (!prior.sourceType().equals(journal.sourceType())
                        || !prior.sourceReference().equals(journal.sourceReference())) {
                    throw new IllegalArgumentException("A journal reference already belongs to a different source.");
                }
            }
            long journalId = postBalanced(actor, entityId, journal.reference(), journal.sourceType(),
                    journal.sourceReference(), normalized.journalDate(), journal.description(), journal.lines());
            Long priorBatchId = jdbc.query("SELECT batch_id FROM accounting_posting_batch_journal "
                            + "WHERE entity_id = ? AND journal_id = ?",
                    (rs, row) -> rs.getLong(1), entityId, journalId).stream().findFirst().orElse(null);
            if (priorBatchId != null) {
                throw new IllegalArgumentException("A journal cannot belong to more than one posting batch.");
            }
            jdbc.update("INSERT INTO accounting_posting_batch_journal "
                            + "(entity_id, batch_id, journal_id, sequence_number) VALUES (?, ?, ?, ?)",
                    entityId, batchId, journalId, ++sequence);
        }
        audit(actor, "Accounting posting batch posted: " + normalized.reference()
                + " for entity " + entityId + " (" + sequence + " journals)");
        return requirePostingBatch(entityId, batchId);
    }

    @Override
    public PostingBatch postingBatch(Actor actor, long entityId, long batchId) {
        authorizeRead(actor, entityId);
        return requirePostingBatch(entityId, batchId);
    }

    @Override
    public AccountingPage<PostingBatch> searchPostingBatches(Actor actor, long entityId, String text,
                                                              int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        List<Long> ids = jdbc.query("SELECT id FROM accounting_posting_batch WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(source_reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(description)) > 0) "
                        + "ORDER BY journal_date DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, text, text, text, size + 1, (long) page * size);
        boolean hasNext = ids.size() > size && page < 1000;
        List<PostingBatch> entries = (hasNext ? ids.subList(0, size) : ids).stream()
                .map(id -> requirePostingBatch(entityId, id)).toList();
        return new AccountingPage<>(entries, hasNext);
    }

    @Override
    @Transactional
    public void cancelDraft(Actor actor, long entityId, long journalId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        JournalEntry entry = requireJournal(actor, entityId, journalId, true);
        if (entry.status() != JournalStatus.DRAFT) {
            throw new IllegalArgumentException("Only an unposted draft can be cancelled.");
        }
        String text = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE accounting_journal SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, journalId);
        status(actor, entityId, journalId, JournalStatus.DRAFT, JournalStatus.CANCELLED, text);
        audit(actor, "Accounting journal cancelled: " + entry.reference() + " (" + text + ")");
    }

    @Override
    @Transactional
    public long reverseJournal(Actor actor, long entityId, long journalId, String reference,
                               LocalDate reversalDate, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        JournalEntry original = requireJournal(actor, entityId, journalId, true);
        String text = required(reason, 240, "reversal reason");
        if (original.status() == JournalStatus.REVERSED && original.reversedById() != null) {
            JournalEntry prior = requireJournal(actor, entityId, original.reversedById());
            if (prior.reference().equals(code(reference, "journal reference"))
                    && prior.journalDate().equals(reversalDate)
                    && prior.description().equals("Reversal of " + original.reference() + ": " + text)) {
                return prior.id();
            }
            throw new IllegalArgumentException("The journal already has a reversal.");
        }
        if (original.status() != JournalStatus.POSTED) {
            throw new IllegalArgumentException("Only a posted journal can be reversed.");
        }
        validateDate(reversalDate, "reversal date");
        if (reversalDate.isBefore(original.journalDate())) {
            throw new IllegalArgumentException("The reversal date cannot precede the original journal date.");
        }
        List<JournalLineRequest> reversedLines = original.lines().stream()
                .map(line -> new JournalLineRequest(line.accountId(), line.credit(), line.debit(),
                        line.costCenterId(), "Reversal: " + text))
                .toList();
        String source = "JOURNAL-" + original.id();
        long reversalId = createJournal(actor, entityId, reference, "REVERSAL", source,
                reversalDate, "Reversal of " + original.reference() + ": " + text, reversedLines, original.id());
        postDraft(actor, entityId, reversalId);
        jdbc.update("UPDATE accounting_journal SET status = 'REVERSED', reversed_by_id = ? "
                + "WHERE entity_id = ? AND id = ?", reversalId, entityId, original.id());
        status(actor, entityId, original.id(), JournalStatus.POSTED, JournalStatus.REVERSED, text);
        audit(actor, "Accounting journal reversed: " + original.reference() + " by " + reference);
        return reversalId;
    }

    @Override
    public List<TrialBalanceRow> trialBalance(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        validateDate(asOf, "trial-balance date");
        return jdbc.query("SELECT a.id, a.code, a.name, a.account_type, "
                        + "COALESCE(SUM(CASE WHEN j.id IS NOT NULL THEN l.debit ELSE 0 END), 0) AS debit_total, "
                        + "COALESCE(SUM(CASE WHEN j.id IS NOT NULL THEN l.credit ELSE 0 END), 0) AS credit_total "
                        + "FROM accounting_account a LEFT JOIN accounting_journal_line l "
                        + "ON l.entity_id = a.entity_id AND l.account_id = a.id "
                        + "LEFT JOIN accounting_journal j ON j.entity_id = l.entity_id AND j.id = l.journal_id "
                        + "AND j.status IN ('POSTED', 'REVERSED') AND j.journal_date <= ? "
                        + "WHERE a.entity_id = ? GROUP BY a.id, a.code, a.name, a.account_type "
                        + "ORDER BY a.code",
                (rs, row) -> {
                    BigDecimal debit = money(rs.getBigDecimal("debit_total"));
                    BigDecimal credit = money(rs.getBigDecimal("credit_total"));
                    BigDecimal net = debit.subtract(credit);
                    return new TrialBalanceRow(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                            AccountType.valueOf(rs.getString("account_type")), debit, credit,
                            net.max(BigDecimal.ZERO), net.negate().max(BigDecimal.ZERO));
                }, asOf, entityId);
    }

    @Override
    public FinancialStatement profitAndLoss(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn) {
        return statement(actor, entityId, startsOn, endsOn, false);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CogsPeriod postedCogsByPeriod(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn) {
        authorizeRead(actor, entityId);
        validateDate(startsOn, "COGS start date");
        validateDate(endsOn, "COGS end date");
        if (startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("COGS start date must not follow its end date.");
        }
        LegalEntity entity = platform.legalEntity(actor, entityId);
        List<AccountMappingHistoryEvent> history = jdbc.query("SELECT history_id, entity_id, role, account_id, "
                        + "effective_on, changed_at FROM accounting_account_mapping_history "
                        + "WHERE entity_id = ? AND role = 'COGS' ORDER BY changed_at, history_id",
                ACCOUNT_MAPPING_HISTORY_ROW, entityId);
        LocalDate coverageStartsOn = history.isEmpty() ? null : history.getFirst().effectiveOn().plusDays(1);
        List<AccountMappingHistoryEvent> periodHistory = cogsHistoryForPeriod(entityId, startsOn, endsOn);
        if (coverageStartsOn == null) {
            return unavailableCogsPeriod(entityId, startsOn, endsOn, null, entity.currency(), periodHistory,
                    COGS_HISTORY_UNAVAILABLE_NOTE);
        }
        if (startsOn.isBefore(coverageStartsOn)) {
            return unavailableCogsPeriod(entityId, startsOn, endsOn, coverageStartsOn, entity.currency(),
                    periodHistory, COGS_PREHISTORY_NOTE);
        }

        java.sql.Timestamp startAt = java.sql.Timestamp.valueOf(startsOn.atStartOfDay());
        java.sql.Timestamp endAt = historyEndBoundary(endsOn);
        List<MappingState> startState = jdbc.query("SELECT history_id, account_id FROM accounting_account_mapping_history "
                        + "WHERE entity_id = ? AND role = 'COGS' AND changed_at <= ? "
                        + "ORDER BY changed_at DESC, history_id DESC LIMIT 1",
                (rs, row) -> new MappingState(rs.getLong("history_id"), rs.getObject("account_id", Long.class)),
                entityId, startAt);
        if (startState.isEmpty() || startState.getFirst().accountId() == null) {
            return unavailableCogsPeriod(entityId, startsOn, endsOn, coverageStartsOn, entity.currency(),
                    periodHistory, COGS_UNMAPPED_NOTE);
        }
        Integer ambiguousStartState = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping_history h "
                        + "WHERE h.entity_id = ? AND h.role = 'COGS' AND h.changed_at = ("
                        + "SELECT MAX(prior.changed_at) FROM accounting_account_mapping_history prior "
                        + "WHERE prior.entity_id = h.entity_id AND prior.role = h.role AND prior.changed_at <= ?)",
                Integer.class, entityId, startAt);
        Integer unmappedChanges = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping_history "
                        + "WHERE entity_id = ? AND role = 'COGS' AND account_id IS NULL "
                        + "AND changed_at > ? AND changed_at < ?",
                Integer.class, entityId, startAt, endAt);
        Integer mappingTimeCollisions = jdbc.queryForObject("SELECT COUNT(*) FROM ("
                        + "SELECT changed_at FROM accounting_account_mapping_history "
                        + "WHERE entity_id = ? AND role = 'COGS' AND changed_at >= ? AND changed_at < ? "
                        + "GROUP BY changed_at HAVING COUNT(*) > 1) collisions",
                Integer.class, entityId, startAt, endAt);
        Integer legacyJournals = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal j "
                        + "WHERE j.entity_id = ? AND j.status IN ('POSTED', 'REVERSED') "
                        + "AND j.journal_date BETWEEN ? AND ? AND j.posted_at < ("
                        + "SELECT MIN(h.changed_at) FROM accounting_account_mapping_history h "
                        + "WHERE h.entity_id = j.entity_id AND h.role = 'COGS')",
                Integer.class, entityId, startsOn, endsOn);
        Integer unknownPostingMappings = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal j "
                        + "LEFT JOIN accounting_journal source ON source.entity_id = j.entity_id "
                        + "AND source.id = j.reversal_of_id "
                        + "WHERE j.entity_id = ? AND j.status IN ('POSTED', 'REVERSED') "
                        + "AND j.journal_date BETWEEN ? AND ? AND ("
                        + "SELECT h.account_id FROM accounting_account_mapping_history h "
                        + "WHERE h.entity_id = j.entity_id AND h.role = 'COGS' AND h.changed_at <= "
                        + "CASE WHEN j.reversal_of_id IS NULL THEN j.posted_at ELSE source.posted_at END "
                        + "ORDER BY h.changed_at DESC, h.history_id DESC LIMIT 1) IS NULL",
                Integer.class, entityId, startsOn, endsOn);
        Integer ambiguousPostingTimestamps = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal j "
                        + "LEFT JOIN accounting_journal source ON source.entity_id = j.entity_id "
                        + "AND source.id = j.reversal_of_id "
                        + "JOIN accounting_account_mapping_history h ON h.entity_id = j.entity_id "
                        + "AND h.role = 'COGS' AND h.changed_at = CASE WHEN j.reversal_of_id IS NULL "
                        + "THEN j.posted_at ELSE source.posted_at END "
                        + "WHERE j.entity_id = ? AND j.status IN ('POSTED', 'REVERSED') "
                        + "AND j.journal_date BETWEEN ? AND ?",
                Integer.class, entityId, startsOn, endsOn);
        if (ambiguousStartState != null && ambiguousStartState > 1
                || unmappedChanges != null && unmappedChanges > 0
                || mappingTimeCollisions != null && mappingTimeCollisions > 0
                || legacyJournals != null && legacyJournals > 0
                || unknownPostingMappings != null && unknownPostingMappings > 0
                || ambiguousPostingTimestamps != null && ambiguousPostingTimestamps > 0) {
            String note = unmappedChanges != null && unmappedChanges > 0
                    ? COGS_UNMAPPED_NOTE : COGS_HISTORY_UNAVAILABLE_NOTE;
            return unavailableCogsPeriod(entityId, startsOn, endsOn, coverageStartsOn, entity.currency(),
                    periodHistory, note);
        }

        List<CogsJournalSource> sources = jdbc.query("SELECT j.id, j.journal_date, mapping.account_id, "
                        + "mapping.history_id, mapping.changed_at, j.source_type, j.source_reference, "
                        + "j.reversal_of_id, j.reversed_by_id, SUM(line.debit) AS debit, "
                        + "SUM(line.credit) AS credit FROM accounting_journal j "
                        + "LEFT JOIN accounting_journal source ON source.entity_id = j.entity_id "
                        + "AND source.id = j.reversal_of_id "
                        + "LEFT JOIN accounting_account_mapping_history mapping ON mapping.history_id = ("
                        + "SELECT h.history_id FROM accounting_account_mapping_history h "
                        + "WHERE h.entity_id = j.entity_id AND h.role = 'COGS' AND h.changed_at <= "
                        + "CASE WHEN j.reversal_of_id IS NULL THEN j.posted_at ELSE source.posted_at END "
                        + "ORDER BY h.changed_at DESC, h.history_id DESC LIMIT 1) "
                        + "JOIN accounting_journal_line line ON line.entity_id = j.entity_id "
                        + "AND line.journal_id = j.id AND line.account_id = mapping.account_id "
                        + "WHERE j.entity_id = ? AND j.status IN ('POSTED', 'REVERSED') "
                        + "AND j.journal_date BETWEEN ? AND ? "
                        + "GROUP BY j.id, j.journal_date, mapping.account_id, mapping.history_id, mapping.changed_at, "
                        + "j.source_type, j.source_reference, j.reversal_of_id, j.reversed_by_id "
                        + "ORDER BY j.journal_date, j.id",
                (rs, row) -> new CogsJournalSource(rs.getLong("id"), rs.getDate("journal_date").toLocalDate(),
                        rs.getLong("account_id"), rs.getLong("history_id"),
                        rs.getTimestamp("changed_at").toInstant(), rs.getString("source_type"),
                        rs.getString("source_reference"), rs.getObject("reversal_of_id", Long.class),
                        rs.getObject("reversed_by_id", Long.class), money(rs.getBigDecimal("debit")),
                        money(rs.getBigDecimal("credit"))), entityId, startsOn, endsOn);
        BigDecimal netAmount = money(sources.stream().map(CogsJournalSource::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return new CogsPeriod(entityId, startsOn, endsOn, coverageStartsOn, entity.currency(),
                CogsPeriodAvailability.AVAILABLE, netAmount, periodHistory, sources,
                "COGS uses the role mapping recorded when each journal was posted; linked reversals retain their source account.");
    }

    private List<AccountMappingHistoryEvent> cogsHistoryForPeriod(long entityId, LocalDate startsOn,
                                                                   LocalDate endsOn) {
        java.sql.Timestamp startAt = java.sql.Timestamp.valueOf(startsOn.atStartOfDay());
        java.sql.Timestamp endAt = historyEndBoundary(endsOn);
        List<AccountMappingHistoryEvent> history = jdbc.query("SELECT history_id, entity_id, role, account_id, "
                        + "effective_on, changed_at FROM accounting_account_mapping_history "
                        + "WHERE entity_id = ? AND role = 'COGS' AND changed_at <= ? "
                        + "ORDER BY changed_at DESC, history_id DESC LIMIT 1",
                ACCOUNT_MAPPING_HISTORY_ROW, entityId, startAt);
        history.addAll(jdbc.query("SELECT history_id, entity_id, role, account_id, effective_on, changed_at "
                        + "FROM accounting_account_mapping_history WHERE entity_id = ? AND role = 'COGS' "
                        + "AND changed_at > ? AND changed_at < ? ORDER BY changed_at, history_id",
                ACCOUNT_MAPPING_HISTORY_ROW, entityId, startAt, endAt));
        return List.copyOf(history);
    }

    private CogsPeriod unavailableCogsPeriod(long entityId, LocalDate startsOn, LocalDate endsOn,
                                              LocalDate coverageStartsOn, String currency,
                                              List<AccountMappingHistoryEvent> history, String note) {
        return new CogsPeriod(entityId, startsOn, endsOn, coverageStartsOn, currency,
                CogsPeriodAvailability.UNAVAILABLE, null, history, List.of(), note);
    }

    private static java.sql.Timestamp historyEndBoundary(LocalDate endsOn) {
        return java.sql.Timestamp.valueOf(endsOn.equals(LocalDate.MAX)
                ? endsOn.atTime(java.time.LocalTime.MAX) : endsOn.plusDays(1).atStartOfDay());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PeriodAmount> revenueByPeriod(Actor actor, long entityId, LocalDate from, LocalDate to,
                                               Granularity granularity) {
        authorizeRead(actor, entityId);
        validateDate(from, "revenue start date");
        validateDate(to, "revenue end date");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Revenue start date must not follow its end date.");
        }
        if (granularity == null) {
            throw new IllegalArgumentException("Revenue bucket granularity is required.");
        }
        long bucketCount = switch (granularity) {
            case DAY -> ChronoUnit.DAYS.between(from, to) + 1;
            case MONTH -> ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to)) + 1;
        };
        if (bucketCount > MAX_REVENUE_BUCKETS) {
            throw new IllegalArgumentException("Revenue reports support at most "
                    + MAX_REVENUE_BUCKETS + " buckets.");
        }

        Map<LocalDate, BigDecimal> amounts = new HashMap<>();
        jdbc.query("SELECT j.journal_date, SUM(l.credit - l.debit) AS amount "
                        + "FROM accounting_journal j "
                        + "JOIN accounting_journal_line l ON l.entity_id = j.entity_id AND l.journal_id = j.id "
                        + "JOIN accounting_account a ON a.entity_id = l.entity_id AND a.id = l.account_id "
                        + "WHERE j.entity_id = ? AND a.account_type = 'REVENUE' "
                        + "AND j.status IN ('POSTED', 'REVERSED') AND j.journal_date BETWEEN ? AND ? "
                        + "GROUP BY j.journal_date ORDER BY j.journal_date",
                rs -> {
                    while (rs.next()) {
                        LocalDate journalDate = rs.getDate("journal_date").toLocalDate();
                        LocalDate bucket = granularity == Granularity.DAY
                                ? journalDate : journalDate.withDayOfMonth(1);
                        amounts.merge(bucket, rs.getBigDecimal("amount"), BigDecimal::add);
                    }
                    return null;
                }, entityId, from, to);

        List<PeriodAmount> periods = new ArrayList<>((int) bucketCount);
        LocalDate bucketFrom = from;
        while (!bucketFrom.isAfter(to)) {
            LocalDate bucketTo = switch (granularity) {
                case DAY -> bucketFrom;
                case MONTH -> {
                    LocalDate monthEnd = YearMonth.from(bucketFrom).atEndOfMonth();
                    yield monthEnd.isAfter(to) ? to : monthEnd;
                }
            };
            LocalDate bucket = granularity == Granularity.DAY
                    ? bucketFrom : bucketFrom.withDayOfMonth(1);
            periods.add(new PeriodAmount(bucketFrom, bucketTo,
                    money(amounts.getOrDefault(bucket, BigDecimal.ZERO))));
            if (bucketTo.equals(to)) {
                break;
            }
            bucketFrom = bucketTo.plusDays(1);
        }
        return List.copyOf(periods);
    }

    @Override
    public FinancialStatement balanceSheet(Actor actor, long entityId, LocalDate asOf) {
        validateDate(asOf, "balance-sheet date");
        FinancialStatement balances = statement(actor, entityId, null, asOf, true);
        FinancialStatement currentEarnings = statement(actor, entityId, null, asOf, false);
        Map<Long, AccountType> types = new java.util.HashMap<>();
        accounts(actor, entityId, false).forEach(account -> types.put(account.id(), account.type()));
        BigDecimal balanceCheck = balances.rows().stream().map(row ->
                        types.get(row.accountId()) == AccountType.ASSET ? row.amount() : row.amount().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .subtract(currentEarnings.total());
        List<StatementRow> rows = new ArrayList<>(balances.rows());
        rows.add(new StatementRow(0, "CURRENT-RESULT", "Current period earnings", currentEarnings.total()));
        return new FinancialStatement(entityId, balances.currency(), null, asOf, rows, money(balanceCheck));
    }

    @Override
    @Transactional
    public PeriodClose closePeriod(Actor actor, long entityId, long fiscalPeriodId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        FiscalPeriod period = requireFiscalPeriod(actor, entityId, fiscalPeriodId);
        String text = required(reason, 240, "close reason");
        Integer drafts = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                        + "WHERE entity_id = ? AND status = 'DRAFT' AND journal_date BETWEEN ? AND ?",
                Integer.class, entityId, period.startsOn(), period.endsOn());
        if (drafts != null && drafts > 0) {
            throw new IllegalArgumentException("The period has unposted draft journals.");
        }
        PeriodClose current = closeRecord(entityId, fiscalPeriodId);
        if (current != null && current.closed()) {
            return current;
        }
        jdbc.update("MERGE INTO accounting_period_close (entity_id, fiscal_period_id, closed, reason, changed_by) "
                        + "KEY (entity_id, fiscal_period_id) VALUES (?, ?, TRUE, ?, ?)",
                entityId, fiscalPeriodId, text, actor.id());
        recordCloseHistory(entityId, fiscalPeriodId, true, text, actor.id());
        audit(actor, "Accounting period closed: " + period.name() + " (" + text + ")");
        return closeRecord(entityId, fiscalPeriodId);
    }

    @Override
    @Transactional
    public PeriodClose reopenPeriod(Actor actor, long entityId, long fiscalPeriodId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        FiscalPeriod period = requireFiscalPeriod(actor, entityId, fiscalPeriodId);
        String text = required(reason, 240, "reopen reason");
        PeriodClose current = closeRecord(entityId, fiscalPeriodId);
        if (current == null || !current.closed()) {
            throw new IllegalArgumentException("The accounting period is not closed.");
        }
        jdbc.update("UPDATE accounting_period_close SET closed = FALSE, reason = ?, changed_by = ?, "
                + "changed_at = CURRENT_TIMESTAMP WHERE entity_id = ? AND fiscal_period_id = ?",
                text, actor.id(), entityId, fiscalPeriodId);
        recordCloseHistory(entityId, fiscalPeriodId, false, text, actor.id());
        audit(actor, "Accounting period reopened: " + period.name() + " (" + text + ")");
        return closeRecord(entityId, fiscalPeriodId);
    }

    @Override
    public List<PeriodClose> periodCloses(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT c.entity_id, c.fiscal_period_id, p.name, c.closed, c.reason, "
                        + "c.changed_by, c.changed_at FROM accounting_period_close c "
                        + "JOIN fiscal_period p ON p.id = c.fiscal_period_id AND p.entity_id = c.entity_id "
                        + "WHERE c.entity_id = ? ORDER BY p.starts_on DESC",
                (rs, row) -> new PeriodClose(rs.getLong("entity_id"), rs.getLong("fiscal_period_id"),
                        rs.getString("name"), rs.getBoolean("closed"), rs.getString("reason"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()), entityId));
    }

    @Override
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ,
            propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public PeriodCloseChecklist periodCloseChecklist(Actor actor, long entityId, long fiscalPeriodId,
                                                      int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch("period-close", page, size);
        FiscalPeriod period = requireFiscalPeriod(actor, entityId, fiscalPeriodId);
        Long draftCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                        + "AND status = 'DRAFT' AND journal_date BETWEEN ? AND ?",
                Long.class, entityId, period.startsOn(), period.endsOn());
        Long postedCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                        + "AND status IN ('POSTED', 'REVERSED') AND journal_date BETWEEN ? AND ?",
                Long.class, entityId, period.startsOn(), period.endsOn());
        List<Long> ids = jdbc.query("SELECT id FROM accounting_journal WHERE entity_id = ? "
                        + "AND journal_date BETWEEN ? AND ? ORDER BY journal_date DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, period.startsOn(), period.endsOn(),
                size + 1, (long) page * size);
        boolean hasNext = ids.size() > size && page < 1000;
        List<JournalEntry> entries = (hasNext ? ids.subList(0, size) : ids).stream()
                .map(id -> requireJournal(actor, entityId, id)).toList();
        PeriodClose accountingClose = closeRecord(entityId, fiscalPeriodId);
        CloseChecklistStatus status = period.closed() ? CloseChecklistStatus.PLATFORM_PERIOD_CLOSED
                : accountingClose != null && accountingClose.closed()
                ? CloseChecklistStatus.ACCOUNTING_OVERLAY_CLOSED
                : draftCount != null && draftCount > 0 ? CloseChecklistStatus.DRAFT_JOURNALS_REMAIN
                : CloseChecklistStatus.ACCOUNTING_CHECKS_CLEAR;
        return new PeriodCloseChecklist(entityId, period, accountingClose,
                draftCount == null ? 0 : draftCount, postedCount == null ? 0 : postedCount,
                new AccountingPage<>(entries, hasNext), status, false, SOURCE_EVIDENCE_NOTE);
    }

    @Override
    @Transactional
    public long createRecurringAccrual(Actor actor, long entityId, String code, String description,
                                       long debitAccountId, long creditAccountId, BigDecimal amount,
                                       int intervalMonths, LocalDate firstDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = code(code, "accrual code");
        String normalizedDescription = required(description, 240, "accrual description");
        requireAccount(actor, entityId, debitAccountId, false);
        requireAccount(actor, entityId, creditAccountId, false);
        if (debitAccountId == creditAccountId) {
            throw new IllegalArgumentException("Accrual debit and credit accounts must differ.");
        }
        BigDecimal value = positiveMoney(amount, "accrual amount");
        if (intervalMonths != 1 && intervalMonths != 3) {
            throw new IllegalArgumentException("Accrual interval must be monthly or quarterly.");
        }
        validateDate(firstDate, "first accrual date");
        try {
            long id = insertId("INSERT INTO accounting_recurring_accrual "
                            + "(entity_id, code, description, debit_account_id, credit_account_id, amount, "
                            + "interval_months, next_date, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedDescription, debitAccountId, creditAccountId,
                    value, intervalMonths, firstDate, actor.id());
            audit(actor, "Recurring accounting accrual created: " + normalizedCode);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Accrual code already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public long generateRecurringAccrual(Actor actor, long entityId, long accrualId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RecurringAccrual accrual = accrual(entityId, accrualId, true);
        if (!accrual.active()) {
            throw new IllegalArgumentException("The recurring accrual is inactive.");
        }
        LocalDate date = accrual.nextDate();
        String source = accrual.id() + ":" + date;
        Long existing = jdbc.query("SELECT id FROM accounting_journal WHERE entity_id = ? "
                        + "AND source_type = 'ACCRUAL' AND source_reference = ?",
                (rs, row) -> rs.getLong(1), entityId, source).stream().findFirst().orElse(null);
        if (existing != null) {
            return existing;
        }
        List<JournalLineRequest> lines = List.of(
                new JournalLineRequest(accrual.debitAccountId(), accrual.amount(), BigDecimal.ZERO,
                        null, accrual.description()),
                new JournalLineRequest(accrual.creditAccountId(), BigDecimal.ZERO, accrual.amount(),
                        null, accrual.description()));
        long journalId = createJournal(actor, entityId, "ACCR-" + accrual.id() + "-" + date,
                "ACCRUAL", source, date, accrual.description(), lines, null);
        jdbc.update("UPDATE accounting_recurring_accrual SET next_date = ? WHERE entity_id = ? AND id = ?",
                date.plusMonths(accrual.intervalMonths()), entityId, accrualId);
        audit(actor, "Recurring accrual draft generated: " + accrual.code() + " for " + date);
        return journalId;
    }

    @Override
    public List<RecurringAccrual> recurringAccruals(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT * FROM accounting_recurring_accrual "
                        + "WHERE entity_id = ? ORDER BY code",
                (rs, row) -> new RecurringAccrual(rs.getLong("id"), entityId, rs.getString("code"),
                        rs.getString("description"), rs.getLong("debit_account_id"),
                        rs.getLong("credit_account_id"), rs.getBigDecimal("amount"),
                        rs.getInt("interval_months"), rs.getDate("next_date").toLocalDate(),
                        rs.getBoolean("active")), entityId));
    }

    @Override
    @Transactional
    public long createConsolidationWorksheet(Actor actor, long ownerEntityId, List<Long> entityIds,
                                             String groupCurrency, LocalDate asOf,
                                             Map<Long, BigDecimal> ratesToGroupCurrency) {
        authorizeWrite(actor, ownerEntityId);
        lockEntity(ownerEntityId);
        String currency = currency(groupCurrency);
        validateDate(asOf, "consolidation date");
        if (entityIds == null || entityIds.isEmpty() || entityIds.size() > 25
                || entityIds.stream().anyMatch(Objects::isNull)
                || new HashSet<>(entityIds).size() != entityIds.size()) {
            throw new IllegalArgumentException("Select one to twenty-five distinct legal entities.");
        }
        if (!entityIds.contains(ownerEntityId)) {
            throw new IllegalArgumentException("The worksheet owner must be included in consolidation.");
        }
        Map<Long, BigDecimal> rates = ratesToGroupCurrency == null ? Map.of() : ratesToGroupCurrency;
        List<ConsolidationSource> sources = new ArrayList<>();
        for (Long sourceEntityId : entityIds) {
            LegalEntity entity = platform.legalEntity(actor, sourceEntityId);
            BigDecimal rate = entity.currency().equals(currency) ? BigDecimal.ONE
                    : positiveRate(rates.get(sourceEntityId));
            sources.add(new ConsolidationSource(entity, rate, trialBalance(actor, sourceEntityId, asOf)));
        }
        long worksheetId = insertId("INSERT INTO accounting_consolidation_worksheet "
                        + "(owner_entity_id, group_currency, as_of, created_by) VALUES (?, ?, ?, ?)",
                ownerEntityId, currency, asOf, actor.id());
        int lineNumber = 0;
        for (ConsolidationSource source : sources) {
            LegalEntity entity = source.entity();
            BigDecimal rate = source.rate();
            long sourceEntityId = entity.id();
            jdbc.update("INSERT INTO accounting_consolidation_member "
                            + "(owner_entity_id, worksheet_id, source_entity_id, rate_to_group, source_currency) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    ownerEntityId, worksheetId, sourceEntityId, rate, entity.currency());
            for (TrialBalanceRow row : source.rows()) {
                BigDecimal debit = row.debitBalance().multiply(rate).setScale(2, RoundingMode.HALF_UP);
                BigDecimal credit = row.creditBalance().multiply(rate).setScale(2, RoundingMode.HALF_UP);
                if (debit.signum() == 0 && credit.signum() == 0) {
                    continue;
                }
                jdbc.update("INSERT INTO accounting_consolidation_line "
                                + "(owner_entity_id, worksheet_id, line_number, source_entity_id, account_code, "
                                + "account_name, debit, credit, elimination, memo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, FALSE, '')",
                        ownerEntityId, worksheetId, ++lineNumber, sourceEntityId, row.accountCode(),
                        row.accountName(), debit, credit);
            }
        }
        audit(actor, "Accounting consolidation worksheet created: " + worksheetId);
        return worksheetId;
    }

    private record ConsolidationSource(LegalEntity entity, BigDecimal rate, List<TrialBalanceRow> rows) {}

    @Override
    public ConsolidationWorksheet consolidationWorksheet(Actor actor, long ownerEntityId, long worksheetId) {
        authorizeRead(actor, ownerEntityId);
        WorksheetHeader header = jdbc.query("SELECT group_currency, as_of FROM accounting_consolidation_worksheet "
                        + "WHERE owner_entity_id = ? AND id = ?",
                (rs, row) -> new WorksheetHeader(rs.getString(1), rs.getDate(2).toLocalDate()),
                ownerEntityId, worksheetId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Consolidation worksheet not found."));
        List<ConsolidationRow> rows = jdbc.query("SELECT source_entity_id, account_code, account_name, debit, "
                        + "credit, elimination FROM accounting_consolidation_line WHERE owner_entity_id = ? "
                        + "AND worksheet_id = ? ORDER BY line_number",
                (rs, row) -> new ConsolidationRow(rs.getLong("source_entity_id"), rs.getString("account_code"),
                        rs.getString("account_name"), rs.getBigDecimal("debit"), rs.getBigDecimal("credit"),
                        rs.getBoolean("elimination")), ownerEntityId, worksheetId);
        BigDecimal debit = rows.stream().map(ConsolidationRow::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = rows.stream().map(ConsolidationRow::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ConsolidationWorksheet(worksheetId, ownerEntityId, header.currency(), header.asOf(),
                rows, money(debit), money(credit));
    }

    @Override
    @Transactional
    public void addEliminationPair(Actor actor, long ownerEntityId, long worksheetId,
                                   String debitAccountCode, String creditAccountCode,
                                   BigDecimal amount, String memo) {
        authorizeWrite(actor, ownerEntityId);
        lockEntity(ownerEntityId);
        ConsolidationWorksheet worksheet = consolidationWorksheet(actor, ownerEntityId, worksheetId);
        if (worksheet.rows().stream().anyMatch(ConsolidationRow::elimination)) {
            // Existing rows are expected; each new pair is still added as a balanced adjustment.
        }
        String debitCode = code(debitAccountCode, "elimination debit account");
        String creditCode = code(creditAccountCode, "elimination credit account");
        if (debitCode.equals(creditCode)) {
            throw new IllegalArgumentException("Elimination accounts must differ.");
        }
        AccountingAccount debitAccount = accountByCode(ownerEntityId, debitCode);
        AccountingAccount creditAccount = accountByCode(ownerEntityId, creditCode);
        BigDecimal value = positiveMoney(amount, "elimination amount");
        String note = required(memo, 240, "elimination memo");
        int next = jdbc.queryForObject("SELECT COALESCE(MAX(line_number), 0) + 1 "
                + "FROM accounting_consolidation_line WHERE owner_entity_id = ? AND worksheet_id = ?",
                Integer.class, ownerEntityId, worksheetId);
        jdbc.update("INSERT INTO accounting_consolidation_line "
                        + "(owner_entity_id, worksheet_id, line_number, source_entity_id, account_code, "
                        + "account_name, debit, credit, elimination, memo) VALUES (?, ?, ?, ?, ?, ?, ?, 0, TRUE, ?)",
                ownerEntityId, worksheetId, next++, ownerEntityId, debitAccount.code(), debitAccount.name(), value, note);
        jdbc.update("INSERT INTO accounting_consolidation_line "
                        + "(owner_entity_id, worksheet_id, line_number, source_entity_id, account_code, "
                        + "account_name, debit, credit, elimination, memo) VALUES (?, ?, ?, ?, ?, ?, 0, ?, TRUE, ?)",
                ownerEntityId, worksheetId, next, ownerEntityId, creditAccount.code(), creditAccount.name(), value, note);
        audit(actor, "Accounting consolidation elimination added to worksheet " + worksheetId);
    }

    @Override
    @Transactional
    public void mapAccount(Actor actor, long entityId, AccountRole role, long accountId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (role == null) {
            throw new IllegalArgumentException("Account role is required.");
        }
        AccountingAccount account = requireAccount(actor, entityId, accountId, false);
        if (!account.active()) {
            throw new IllegalArgumentException("Inactive accounts cannot be mapped for posting.");
        }
        validateRoleType(role, account.type());
        Long priorAccountId = jdbc.query("SELECT account_id FROM accounting_account_mapping "
                        + "WHERE entity_id = ? AND role = ?",
                (rs, row) -> rs.getLong("account_id"), entityId, role.name()).stream().findFirst().orElse(null);
        int updated = jdbc.update("UPDATE accounting_account_mapping SET account_id = ?, changed_by = ?, "
                        + "changed_at = CURRENT_TIMESTAMP WHERE entity_id = ? AND role = ?",
                accountId, actor.id(), entityId, role.name());
        if (updated == 0) {
            jdbc.update("INSERT INTO accounting_account_mapping (entity_id, role, account_id, changed_by) "
                            + "VALUES (?, ?, ?, ?)",
                    entityId, role.name(), accountId, actor.id());
        }
        if (!Objects.equals(priorAccountId, accountId)) {
            recordAccountMappingHistory(entityId, role, accountId, actor.id());
        }
        audit(actor, "Accounting mapped " + role.name() + " to " + account.code()
                + " for entity " + entityId);
    }

    @Override
    @Transactional
    public void clearAccountMapping(Actor actor, long entityId, AccountRole role) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (role == null) {
            throw new IllegalArgumentException("Account role is required.");
        }
        int removed = jdbc.update("DELETE FROM accounting_account_mapping WHERE entity_id = ? AND role = ?",
                entityId, role.name());
        if (removed == 0) {
            throw new IllegalArgumentException("Account mapping not found for role " + role.name() + ".");
        }
        recordAccountMappingHistory(entityId, role, null, actor.id());
        audit(actor, "Accounting cleared mapping " + role.name() + " for entity " + entityId);
    }

    private void recordAccountMappingHistory(long entityId, AccountRole role, Long accountId, String changedBy) {
        jdbc.update("INSERT INTO accounting_account_mapping_history "
                        + "(entity_id, role, account_id, changed_by) VALUES (?, ?, ?, ?)",
                entityId, role.name(), accountId, changedBy);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountMapping> accountMappings(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT m.entity_id, m.role, m.account_id, a.code, a.name, a.account_type "
                        + "FROM accounting_account_mapping m "
                        + "JOIN accounting_account a ON a.entity_id = m.entity_id AND a.id = m.account_id "
                        + "WHERE m.entity_id = ? ORDER BY m.role",
                (rs, row) -> new AccountMapping(rs.getLong("entity_id"),
                        AccountRole.valueOf(rs.getString("role")), rs.getLong("account_id"),
                        rs.getString("code"), rs.getString("name"),
                        AccountType.valueOf(rs.getString("account_type"))), entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public AccountingAccount requireMappedAccount(Actor actor, long entityId, AccountRole role) {
        authorizeRead(actor, entityId);
        if (role == null) {
            throw new IllegalArgumentException("Account role is required.");
        }
        Long accountId = jdbc.query("SELECT account_id FROM accounting_account_mapping "
                        + "WHERE entity_id = ? AND role = ?",
                (rs, row) -> rs.getLong("account_id"), entityId, role.name()).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "No account mapping configured for role " + role.name() + "."));
        AccountingAccount account = requireAccount(actor, entityId, accountId, false);
        if (!account.active()) {
            throw new IllegalArgumentException("Mapped account for role " + role.name() + " is inactive.");
        }
        return account;
    }

    private static void validateRoleType(AccountRole role, AccountType type) {
        boolean ok = switch (role) {
            case CASH, ACCOUNTS_RECEIVABLE, INVENTORY, WORK_IN_PROGRESS, INPUT_VAT, FIXED_ASSET_COST,
                    ACCUMULATED_DEPRECIATION, ACCUMULATED_IMPAIRMENT, ASSET_DISPOSAL_CLEARING ->
                    type == AccountType.ASSET;
            case ACCOUNTS_PAYABLE, RECEIPT_ACCRUAL, OUTPUT_VAT -> type == AccountType.LIABILITY;
            case REVENUE, ASSET_DISPOSAL_GAIN -> type == AccountType.REVENUE;
            case COGS, EXPENSE, PAYROLL_EXPENSE, PRODUCTION_SCRAP_EXPENSE, EMPLOYEE_REIMBURSEMENT_EXPENSE,
                    DEPRECIATION_EXPENSE, IMPAIRMENT_LOSS, ASSET_DISPOSAL_LOSS -> type == AccountType.EXPENSE;
            case ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, NET_PAYROLL_PAYABLE,
                    EMPLOYEE_REIMBURSEMENT_PAYABLE -> type == AccountType.LIABILITY;
        };
        if (!ok) {
            throw new IllegalArgumentException("Role " + role.name() + " requires a " + expectedType(role)
                    + " account.");
        }
    }

    private static AccountType expectedType(AccountRole role) {
        return switch (role) {
            case CASH, ACCOUNTS_RECEIVABLE, INVENTORY, WORK_IN_PROGRESS, INPUT_VAT, FIXED_ASSET_COST,
                    ACCUMULATED_DEPRECIATION, ACCUMULATED_IMPAIRMENT, ASSET_DISPOSAL_CLEARING -> AccountType.ASSET;
            case ACCOUNTS_PAYABLE, RECEIPT_ACCRUAL, OUTPUT_VAT -> AccountType.LIABILITY;
            case REVENUE, ASSET_DISPOSAL_GAIN -> AccountType.REVENUE;
            case COGS, EXPENSE, PAYROLL_EXPENSE, PRODUCTION_SCRAP_EXPENSE, EMPLOYEE_REIMBURSEMENT_EXPENSE,
                    DEPRECIATION_EXPENSE, IMPAIRMENT_LOSS, ASSET_DISPOSAL_LOSS -> AccountType.EXPENSE;
            case ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE, NET_PAYROLL_PAYABLE,
                    EMPLOYEE_REIMBURSEMENT_PAYABLE -> AccountType.LIABILITY;
        };
    }

    private long createJournal(Actor actor, long entityId, String reference, String sourceType,
                               String sourceReference, LocalDate date, String description,
                               List<JournalLineRequest> lines, Long reversalOfId) {
        String normalizedReference = code(reference, "journal reference");
        String normalizedSourceType = code(sourceType, "source type");
        String normalizedSourceReference = required(sourceReference, 80, "source reference");
        LocalDate journalDate = validateDate(date, "journal date");
        String memo = required(description, 240, "journal description");
        List<ValidatedLine> validated = validateLines(actor, entityId, lines, reversalOfId != null);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        try {
            long id = insertId("INSERT INTO accounting_journal "
                            + "(entity_id, reference, source_type, source_reference, journal_date, description, "
                            + "currency, reversal_of_id, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedReference, normalizedSourceType, normalizedSourceReference,
                    journalDate, memo, entity.currency(), reversalOfId, actor.id());
            int lineNumber = 0;
            for (ValidatedLine line : validated) {
                jdbc.update("INSERT INTO accounting_journal_line "
                                + "(entity_id, journal_id, line_number, account_id, account_code, account_name, "
                                + "debit, credit, cost_center_id, cost_center_code, memo) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, id, ++lineNumber, line.account().id(), line.account().code(), line.account().name(),
                        line.debit(), line.credit(), line.costCenter() == null ? null : line.costCenter().id(),
                        line.costCenter() == null ? null : line.costCenter().code(), line.memo());
            }
            status(actor, entityId, id, null, JournalStatus.DRAFT, "Draft created");
            audit(actor, "Accounting journal draft created: " + normalizedReference);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Journal reference or source reference already exists.", ex);
        }
    }

    private List<ValidatedLine> validateLines(Actor actor, long entityId, List<JournalLineRequest> lines,
                                             boolean allowInactiveReferences) {
        if (lines == null || lines.size() < 2 || lines.size() > 200) {
            throw new IllegalArgumentException("A journal requires two to two hundred lines.");
        }
        List<ValidatedLine> result = new ArrayList<>();
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (JournalLineRequest line : lines) {
            if (line == null) {
                throw new IllegalArgumentException("Journal lines cannot be missing.");
            }
            AccountingAccount account = requireAccount(actor, entityId, line.accountId(), false);
            if (!allowInactiveReferences && !account.active()) {
                throw new IllegalArgumentException("Inactive accounts cannot be used for new journals.");
            }
            BigDecimal debit = moneyInput(line.debit(), "debit");
            BigDecimal credit = moneyInput(line.credit(), "credit");
            if ((debit.signum() > 0) == (credit.signum() > 0)) {
                throw new IllegalArgumentException("Each journal line must have exactly one positive side.");
            }
            CostCenter center = line.costCenterId() == null ? null : requireCostCenter(entityId, line.costCenterId());
            if (!allowInactiveReferences && center != null && !center.active()) {
                throw new IllegalArgumentException("Inactive cost centers cannot be used for new journals.");
            }
            String memo = line.memo() == null ? "" : line.memo().strip();
            if (memo.length() > 240) {
                throw new IllegalArgumentException("Invalid line memo.");
            }
            result.add(new ValidatedLine(account, debit, credit, center, memo));
            debits = debits.add(debit);
            credits = credits.add(credit);
        }
        if (debits.compareTo(credits) != 0) {
            throw new IllegalArgumentException("Journal debits must equal credits in functional currency.");
        }
        return List.copyOf(result);
    }

    private boolean samePayload(JournalEntry prior, String reference, LocalDate date, String description,
                                List<JournalLineRequest> lines) {
        if (!prior.reference().equalsIgnoreCase(reference == null ? "" : reference.strip())
                || !Objects.equals(prior.journalDate(), date)
                || !prior.description().equals(description == null ? "" : description.strip())
                || lines == null || prior.lines().size() != lines.size()) {
            return false;
        }
        for (int i = 0; i < lines.size(); i++) {
            JournalLineRequest request = lines.get(i);
            JournalLine line = prior.lines().get(i);
            if (request == null || request.accountId() != line.accountId()
                    || request.costCenterId() == null != (line.costCenterId() == null)
                    || request.costCenterId() != null && !request.costCenterId().equals(line.costCenterId())
                    || compareMoney(request.debit(), line.debit()) != 0
                    || compareMoney(request.credit(), line.credit()) != 0
                    || !Objects.equals(request.memo() == null ? "" : request.memo().strip(), line.memo())) {
                return false;
            }
        }
        return true;
    }

    private JournalEntry requireJournal(Actor actor, long entityId, long id) {
        return requireJournal(actor, entityId, id, false);
    }

    private JournalEntry requireJournal(Actor actor, long entityId, long id, boolean lock) {
        String query = "SELECT * FROM accounting_journal WHERE entity_id = ? AND id = ?" + (lock ? " FOR UPDATE" : "");
        JournalHeader header = jdbc.query(query, (rs, row) -> new JournalHeader(
                        rs.getLong("id"), rs.getString("reference"), rs.getString("source_type"),
                        rs.getString("source_reference"), rs.getDate("journal_date").toLocalDate(),
                        rs.getString("description"), rs.getString("currency"),
                        JournalStatus.valueOf(rs.getString("status")), rs.getObject("reversal_of_id", Long.class),
                        rs.getObject("reversed_by_id", Long.class), rs.getString("created_by"),
                        rs.getTimestamp("created_at").toInstant(), rs.getString("posted_by"),
                        rs.getTimestamp("posted_at") == null ? null : rs.getTimestamp("posted_at").toInstant()),
                entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Journal not found in this entity."));
        List<JournalLine> lines = jdbc.query("SELECT * FROM accounting_journal_line "
                        + "WHERE entity_id = ? AND journal_id = ? ORDER BY line_number",
                LINE_ROW, entityId, id);
        return new JournalEntry(header.id(), entityId, header.reference(), header.sourceType(),
                header.sourceReference(), header.date(), header.description(), header.status(),
                header.reversalOf(), header.reversedBy(), header.currency(), header.createdBy(),
                header.createdAt(), header.postedBy(), header.postedAt(), lines);
    }

    private PostingBatch requirePostingBatch(long entityId, long id) {
        PostingBatchHeader header = jdbc.query("SELECT id, reference, source_type, source_reference, journal_date, "
                        + "description, created_by, created_at FROM accounting_posting_batch "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> new PostingBatchHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("source_type"), rs.getString("source_reference"),
                        rs.getDate("journal_date").toLocalDate(), rs.getString("description"),
                        rs.getString("created_by"), rs.getTimestamp("created_at").toInstant()),
                entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Posting batch not found in this entity."));
        List<Long> journalIds = jdbc.query("SELECT journal_id FROM accounting_posting_batch_journal "
                        + "WHERE entity_id = ? AND batch_id = ? ORDER BY sequence_number",
                (rs, row) -> rs.getLong(1), entityId, id);
        return new PostingBatch(header.id(), entityId, header.reference(), header.sourceType(),
                header.sourceReference(), header.journalDate(), header.description(), header.createdBy(),
                header.createdAt(), journalIds);
    }

    private PostingBatchRequest normalizeBatchRequest(PostingBatchRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("A posting batch is required.");
        }
        String reference = code(request.reference(), "batch reference");
        String sourceType = code(request.sourceType(), "batch source type");
        String sourceReference = required(request.sourceReference(), 80, "batch source reference");
        LocalDate date = request.journalDate();
        validateDate(date, "batch journal date");
        String description = required(request.description(), 240, "batch description");
        if (request.journals().isEmpty() || request.journals().size() > 100) {
            throw new IllegalArgumentException("A posting batch must contain between 1 and 100 journals.");
        }
        Set<String> journalReferences = new HashSet<>();
        Set<String> journalSources = new HashSet<>();
        List<JournalPostingRequest> journals = new ArrayList<>();
        for (JournalPostingRequest journal : request.journals()) {
            if (journal == null) {
                throw new IllegalArgumentException("A posting batch cannot contain a missing journal.");
            }
            String journalReference = code(journal.reference(), "journal reference");
            String journalSourceType = code(journal.sourceType(), "journal source type");
            String journalSourceReference = required(journal.sourceReference(), 80, "journal source reference");
            if (!journalReferences.add(journalReference)
                    || !journalSources.add(journalSourceType + "\u0000" + journalSourceReference)) {
                throw new IllegalArgumentException("A posting batch cannot repeat a journal reference or source.");
            }
            String journalDescription = required(journal.description(), 240, "journal description");
            List<JournalLineRequest> lines = new ArrayList<>();
            for (JournalLineRequest line : journal.lines()) {
                if (line == null) {
                    throw new IllegalArgumentException("A posting batch cannot contain a missing journal line.");
                }
                String memo = line.memo() == null ? "" : line.memo().strip();
                if (memo.length() > 240) {
                    throw new IllegalArgumentException("Invalid line memo.");
                }
                lines.add(new JournalLineRequest(line.accountId(), moneyInput(line.debit(), "Debit"),
                        moneyInput(line.credit(), "Credit"), line.costCenterId(), memo));
            }
            journals.add(new JournalPostingRequest(journalReference, journalSourceType,
                    journalSourceReference, journalDescription, lines));
        }
        return new PostingBatchRequest(reference, sourceType, sourceReference, date, description, journals);
    }

    private String postingBatchHash(PostingBatchRequest request) {
        StringBuilder payload = new StringBuilder();
        appendHashField(payload, request.reference());
        appendHashField(payload, request.sourceType());
        appendHashField(payload, request.sourceReference());
        appendHashField(payload, request.journalDate().toString());
        appendHashField(payload, request.description());
        appendHashField(payload, Integer.toString(request.journals().size()));
        for (JournalPostingRequest journal : request.journals()) {
            appendHashField(payload, journal.reference());
            appendHashField(payload, journal.sourceType());
            appendHashField(payload, journal.sourceReference());
            appendHashField(payload, journal.description());
            appendHashField(payload, Integer.toString(journal.lines().size()));
            for (JournalLineRequest line : journal.lines()) {
                appendHashField(payload, Long.toString(line.accountId()));
                appendHashField(payload, line.debit().toPlainString());
                appendHashField(payload, line.credit().toPlainString());
                appendHashField(payload, line.costCenterId() == null ? null : line.costCenterId().toString());
                appendHashField(payload, line.memo());
            }
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(payload.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", ex);
        }
    }

    private static void appendHashField(StringBuilder payload, String value) {
        if (value == null) {
            payload.append("-1:");
        } else {
            payload.append(value.length()).append(':').append(value);
        }
    }

    private AccountingAccount requireAccount(Actor actor, long entityId, long id, boolean lock) {
        if (id < 1) {
            throw new IllegalArgumentException("Invalid ledger account identifier.");
        }
        return jdbc.query("SELECT * FROM accounting_account WHERE entity_id = ? AND id = ?"
                        + (lock ? " FOR UPDATE" : ""), ACCOUNT_ROW, entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Ledger account not found in this entity."));
    }

    private CostCenter requireCostCenter(long entityId, long id) {
        if (id < 1) {
            throw new IllegalArgumentException("Invalid cost-center identifier.");
        }
        return jdbc.query("SELECT * FROM accounting_cost_center WHERE entity_id = ? AND id = ?",
                        COST_CENTER_ROW, entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Cost center not found in this entity."));
    }

    private void requirePostingPeriod(Actor actor, long entityId, LocalDate date) {
        FiscalPeriod period = platform.requireOpenFiscalPeriodForPosting(actor, entityId, date);
        PeriodClose close = closeRecord(entityId, period.id());
        if (close != null && close.closed()) {
            throw new IllegalArgumentException("The accounting period is closed.");
        }
    }

    private PeriodClose closeRecord(long entityId, long periodId) {
        return jdbc.query("SELECT c.entity_id, c.fiscal_period_id, p.name, c.closed, c.reason, "
                        + "c.changed_by, c.changed_at FROM accounting_period_close c "
                        + "JOIN fiscal_period p ON p.id = c.fiscal_period_id AND p.entity_id = c.entity_id "
                        + "WHERE c.entity_id = ? AND c.fiscal_period_id = ?",
                (rs, row) -> new PeriodClose(rs.getLong("entity_id"), rs.getLong("fiscal_period_id"),
                        rs.getString("name"), rs.getBoolean("closed"), rs.getString("reason"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()),
                entityId, periodId).stream().findFirst().orElse(null);
    }

    private FiscalPeriod requireFiscalPeriod(Actor actor, long entityId, long periodId) {
        return platform.fiscalPeriods(actor, entityId).stream().filter(period -> period.id() == periodId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Fiscal period not found in this entity."));
    }

    private void recordCloseHistory(long entityId, long periodId, boolean closed, String reason, String actorId) {
        Integer revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                + "FROM accounting_period_close_history WHERE entity_id = ? AND fiscal_period_id = ?",
                Integer.class, entityId, periodId);
        jdbc.update("INSERT INTO accounting_period_close_history "
                        + "(entity_id, fiscal_period_id, revision, closed, reason, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, periodId, revision, closed, reason, actorId);
    }

    private void status(Actor actor, long entityId, long journalId, JournalStatus from,
                        JournalStatus to, String reason) {
        Integer revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                + "FROM accounting_journal_status_history WHERE entity_id = ? AND journal_id = ?",
                Integer.class, entityId, journalId);
        jdbc.update("INSERT INTO accounting_journal_status_history "
                        + "(entity_id, journal_id, revision, from_status, to_status, changed_by, reason) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, journalId, revision, from == null ? null : from.name(), to.name(), actor.id(), reason);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change accounting records.");
        }
        authorizeRead(actor, entityId);
    }

    private void audit(Actor actor, String message) {
        platform.recordAuditEvent(actor, message);
    }

    private long insertId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        Object value = keyHolder.getKeyList().stream().findFirst().map(keys -> keys.get("ID")).orElse(null);
        if (!(value instanceof Number key)) {
            throw new IllegalStateException("The database did not return an accounting identifier.");
        }
        return key.longValue();
    }

    private FinancialStatement statement(Actor actor, long entityId, LocalDate startsOn,
                                         LocalDate endsOn, boolean balanceSheet) {
        authorizeRead(actor, entityId);
        validateDate(endsOn, "statement end date");
        if (startsOn != null && startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Statement start date must not follow its end date.");
        }
        LegalEntity entity = platform.legalEntity(actor, entityId);
        List<StatementRow> rows = jdbc.query("SELECT a.id, a.code, a.name, a.account_type, "
                        + "COALESCE(SUM(CASE WHEN j.id IS NOT NULL THEN l.debit ELSE 0 END), 0) AS debits, "
                        + "COALESCE(SUM(CASE WHEN j.id IS NOT NULL THEN l.credit ELSE 0 END), 0) AS credits "
                        + "FROM accounting_account a LEFT JOIN accounting_journal_line l "
                        + "ON l.entity_id = a.entity_id AND l.account_id = a.id "
                        + "LEFT JOIN accounting_journal j ON j.entity_id = l.entity_id AND j.id = l.journal_id "
                        + "AND j.status IN ('POSTED', 'REVERSED') AND j.journal_date <= ? "
                        + "AND (? IS NULL OR j.journal_date >= ?) WHERE a.entity_id = ? "
                        + "GROUP BY a.id, a.code, a.name, a.account_type ORDER BY a.code",
                (rs, row) -> {
                    AccountType type = AccountType.valueOf(rs.getString("account_type"));
                    if (balanceSheet && type != AccountType.ASSET && type != AccountType.LIABILITY
                            && type != AccountType.EQUITY
                            || !balanceSheet && type != AccountType.REVENUE && type != AccountType.EXPENSE) {
                        return null;
                    }
                    BigDecimal net = rs.getBigDecimal("debits").subtract(rs.getBigDecimal("credits"));
                    BigDecimal amount = switch (type) {
                        case ASSET, EXPENSE -> net;
                        case LIABILITY, EQUITY, REVENUE -> net.negate();
                    };
                    if (!balanceSheet && type == AccountType.EXPENSE) {
                        amount = amount.negate();
                    }
                    return new StatementRow(rs.getLong("id"), rs.getString("code"), rs.getString("name"), money(amount));
                }, endsOn, startsOn, startsOn, entityId).stream().filter(Objects::nonNull).toList();
        BigDecimal total = rows.stream().map(StatementRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new FinancialStatement(entityId, entity.currency(), startsOn, endsOn, rows, money(total));
    }

    private RecurringAccrual accrual(long entityId, long id, boolean lock) {
        return jdbc.query("SELECT * FROM accounting_recurring_accrual WHERE entity_id = ? AND id = ?"
                        + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> new RecurringAccrual(rs.getLong("id"), entityId, rs.getString("code"),
                        rs.getString("description"), rs.getLong("debit_account_id"), rs.getLong("credit_account_id"),
                        rs.getBigDecimal("amount"), rs.getInt("interval_months"),
                        rs.getDate("next_date").toLocalDate(), rs.getBoolean("active")), entityId, id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Recurring accrual not found."));
    }

    private AccountingAccount accountByCode(long entityId, String code) {
        return jdbc.query("SELECT * FROM accounting_account WHERE entity_id = ? AND code = ? AND active = TRUE",
                        ACCOUNT_ROW, entityId, code).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Active elimination account not found."));
    }

    private static LocalDate validateDate(LocalDate value, String label) {
        if (value == null) {
            throw new IllegalArgumentException("Enter " + label + ".");
        }
        return value;
    }

    private static String code(String value, String label) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String required(String value, int max, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > max) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static BigDecimal moneyInput(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must be nonnegative and present.");
        }
        try {
            BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new IllegalArgumentException(label + " exceeds supported precision.");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " must have at most two decimal places.", ex);
        }
    }

    private static BigDecimal positiveMoney(BigDecimal value, String label) {
        BigDecimal normalized = moneyInput(value, label);
        if (normalized.signum() <= 0) {
            throw new IllegalArgumentException(label + " must be positive.");
        }
        return normalized;
    }

    private static BigDecimal positiveRate(BigDecimal rate) {
        if (rate == null || rate.signum() <= 0) {
            throw new IllegalArgumentException("A positive conversion rate is required for each foreign entity.");
        }
        try {
            return rate.setScale(8, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Consolidation rates allow at most eight decimal places.", ex);
        }
    }

    private static String currency(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CURRENCIES.contains(normalized)) {
            throw new IllegalArgumentException("Currency must be EUR, GBP or USD.");
        }
        return normalized;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static int compareMoney(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == right ? 0 : 1;
        }
        return left.compareTo(right);
    }

    private static void validateSearch(String text, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid accounting search filters.");
        }
    }

    private record ValidatedLine(AccountingAccount account, BigDecimal debit, BigDecimal credit,
                                 CostCenter costCenter, String memo) {}
    private record JournalHeader(long id, String reference, String sourceType, String sourceReference,
                                 LocalDate date, String description, String currency, JournalStatus status,
                                 Long reversalOf, Long reversedBy, String createdBy, Instant createdAt,
                                 String postedBy, Instant postedAt) {}
    private record JournalLineRead(long journalId, JournalLine line) {}
    private record WorksheetHeader(String currency, LocalDate asOf) {}
    private record MappingState(long historyId, Long accountId) {}
    private record PostingBatchHeader(long id, String reference, String sourceType, String sourceReference,
                                      LocalDate journalDate, String description, String createdBy,
                                      Instant createdAt) {}
}
