// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentAllocation;
import org.kitchensink.erp.payables.api.PayablePaymentReversal;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposal;
import org.kitchensink.erp.payables.api.PaymentProposalLine;
import org.kitchensink.erp.payables.api.PaymentProposalReservation;
import org.kitchensink.erp.payables.api.PaymentProposalReservationStatus;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.treasury.api.BankAccount;
import org.kitchensink.erp.treasury.api.BankCharge;
import org.kitchensink.erp.treasury.api.BankChargeStatus;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.BankStatement;
import org.kitchensink.erp.treasury.api.BankTransfer;
import org.kitchensink.erp.treasury.api.CashForecast;
import org.kitchensink.erp.treasury.api.CashForecastLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatch;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchHistory;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus;
import org.kitchensink.erp.treasury.api.MatchSuggestion;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.PaymentBatch;
import org.kitchensink.erp.treasury.api.StatementCsvPreview;
import org.kitchensink.erp.treasury.api.StatementCsvPreviewLine;
import org.kitchensink.erp.treasury.api.StatementLine;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.StatementStatus;
import org.kitchensink.erp.treasury.api.TreasuryPage;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * JDBC implementation for simulated bank accounts, CSV import, matching, transfers and forecast.
 * Never connects to a real bank.
 */
public final class JdbcTreasuryService implements TreasuryService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final int MAX_SIZE = 100;
    private static final int MATCH_DATE_TOLERANCE_DAYS = 3;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final AccountingService accounting;
    private final ReceivablesService receivables;
    private final PayablesService payables;

    /**
     * Creates the JDBC service with public cross-module contracts.
     * @param jdbc transaction-aware SQL access
     * @param platform entity authorization and audit
     * @param accounting role-mapped GL posting
     * @param receivables customer payments and open invoices
     * @param payables supplier payments and open invoices
     */
    public JdbcTreasuryService(JdbcTemplate jdbc, PlatformService platform,
                               AccountingService accounting, ReceivablesService receivables,
                               PayablesService payables) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.accounting = accounting;
        this.receivables = receivables;
        this.payables = payables;
    }

    @Override
    @Transactional
    public long createBankAccount(Actor actor, long entityId, String code, String name,
                                  String currency, String ibanSimulated) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String accountCode = code(code, 40, "bank account code");
        String accountName = text(name, 120, "bank account name");
        String curr = currencyCode(currency);
        String iban = code(ibanSimulated, 40, "simulated IBAN");
        long id = insertId("INSERT INTO treasury_bank_account (entity_id, code, name, currency, "
                        + "iban_simulated, active, book_balance, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, TRUE, 0.00, ?)",
                entityId, accountCode, accountName, curr, iban, actor.id());
        audit(actor, "Treasury bank account " + accountCode + " created for entity " + entityId);
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public BankAccount bankAccount(Actor actor, long entityId, long bankAccountId) {
        authorizeRead(actor, entityId);
        return loadBankAccount(entityId, bankAccountId);
    }

    @Override
    @Transactional(readOnly = true)
    public TreasuryPage<BankAccount> searchBankAccounts(Actor actor, long entityId, String text,
                                                        Boolean active, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM treasury_bank_account WHERE entity_id = ? ");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        if (active != null) {
            sql.append("AND active = ? ");
            args.add(active);
        }
        if (!needle.isEmpty()) {
            sql.append("AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ? OR LOWER(iban_simulated) LIKE ?) ");
            args.add(needle);
            args.add(needle);
            args.add(needle);
        }
        sql.append("ORDER BY code, id LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<BankAccount> rows = jdbc.query(sql.toString(), (rs, row) -> mapBankAccount(rs),
                args.toArray());
        boolean hasNext = rows.size() > pageSize;
        if (hasNext) {
            rows = rows.subList(0, pageSize);
        }
        return new TreasuryPage<>(rows, page, pageSize, hasNext);
    }

    @Override
    @Transactional
    public void setBankAccountActive(Actor actor, long entityId, long bankAccountId, boolean active) {
        authorizeWrite(actor, entityId);
        lockBankAccount(entityId, bankAccountId);
        jdbc.update(
                "UPDATE treasury_bank_account SET active = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                active, entityId, bankAccountId);
        audit(actor, "Treasury bank account " + bankAccountId + " active=" + active);
    }

    @Override
    @Transactional
    public long importStatement(Actor actor, long entityId, long bankAccountId,
                                String statementReference, LocalDate statementDate,
                                BigDecimal openingBalance, BigDecimal closingBalance,
                                String csvContent, String sourceKey) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        BankAccount bank = loadBankAccount(entityId, bankAccountId);
        if (!bank.active()) {
            throw new IllegalArgumentException("Inactive bank accounts cannot import statements.");
        }
        String reference = code(statementReference, 60, "statement reference");
        String key = code(sourceKey, 60, "statement source key");
        LocalDate date = requiredDate(statementDate, "statement date");
        BigDecimal opening = moneyExact(openingBalance, "opening balance");
        BigDecimal closing = moneyExact(closingBalance, "closing balance");
        if (csvContent == null || csvContent.isBlank()) {
            throw new IllegalArgumentException("CSV content is required.");
        }
        Long existingKey = jdbc.query(
                "SELECT id FROM treasury_statement WHERE entity_id = ? AND source_key = ?",
                rs -> rs.next() ? rs.getLong(1) : null, entityId, key);
        if (existingKey != null) {
            throw new IllegalArgumentException("Duplicate statement source key.");
        }
        List<ParsedLine> parsed = parseCsv(csvContent, bank.currency());
        BigDecimal sum = ZERO;
        for (ParsedLine line : parsed) {
            sum = money(sum.add(line.amount()));
            Integer dup = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM treasury_statement_line WHERE entity_id = ? AND external_id = ?",
                    Integer.class, entityId, line.externalId());
            if (dup > 0) {
                throw new IllegalArgumentException(
                        "Duplicate statement externalId within entity: " + line.externalId());
            }
        }
        BigDecimal expected = money(opening.add(sum));
        if (expected.compareTo(closing) != 0) {
            throw new IllegalArgumentException(
                    "Statement balance imbalance: opening + sum(amounts)=" + expected
                            + " but closing=" + closing + ".");
        }
        long statementId = insertId(
                "INSERT INTO treasury_statement (entity_id, bank_account_id, statement_reference, "
                        + "source_key, statement_date, opening_balance, closing_balance, status, "
                        + "line_count, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, 'IMPORTED', ?, ?)",
                entityId, bankAccountId, reference, key, date, opening, closing, parsed.size(),
                actor.id());
        int lineNumber = 1;
        for (ParsedLine line : parsed) {
            insertId("INSERT INTO treasury_statement_line (entity_id, statement_id, bank_account_id, "
                            + "line_number, booking_date, value_date, amount, currency, counterparty, "
                            + "reference, external_id, status, matched_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'UNMATCHED', 0.00)",
                    entityId, statementId, bankAccountId, lineNumber++, line.bookingDate(),
                    line.valueDate(), line.amount(), line.currency(), line.counterparty(),
                    line.reference(), line.externalId());
        }
        audit(actor, "Treasury statement " + reference + " imported with " + parsed.size() + " lines");
        return statementId;
    }

    @Override
    @Transactional(readOnly = true)
    public StatementCsvPreview previewStatementCsv(Actor actor, long entityId, long bankAccountId,
                                                   BigDecimal openingBalance, BigDecimal closingBalance,
                                                   String csvContent) {
        authorizeRead(actor, entityId);
        BankAccount bank = loadBankAccount(entityId, bankAccountId);
        List<String> problems = new ArrayList<>();
        BigDecimal opening = ZERO;
        BigDecimal closing = ZERO;
        try {
            opening = moneyExact(openingBalance, "opening balance");
        } catch (IllegalArgumentException ex) {
            problems.add(ex.getMessage());
        }
        try {
            closing = moneyExact(closingBalance, "closing balance");
        } catch (IllegalArgumentException ex) {
            problems.add(ex.getMessage());
        }
        if (csvContent == null || csvContent.isBlank()) {
            problems.add("CSV content is required.");
            return new StatementCsvPreview(false, opening, opening, closing, ZERO, 0, List.of(), problems);
        }
        CsvParseResult parsed = parseCsvCollecting(csvContent, bank.currency());
        problems.addAll(parsed.problems());
        BigDecimal sum = ZERO;
        List<StatementCsvPreviewLine> previewLines = new ArrayList<>();
        int lineNumber = 1;
        for (ParsedLine line : parsed.lines()) {
            sum = money(sum.add(line.amount()));
            Integer dup = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM treasury_statement_line WHERE entity_id = ? AND external_id = ?",
                    Integer.class, entityId, line.externalId());
            if (dup > 0) {
                problems.add("Duplicate statement externalId within entity: " + line.externalId());
            }
            previewLines.add(new StatementCsvPreviewLine(lineNumber++, line.bookingDate(),
                    line.valueDate(), line.amount(), line.currency(), line.counterparty(),
                    line.reference(), line.externalId()));
        }
        BigDecimal computedClosing = money(opening.add(sum));
        boolean balanced = computedClosing.compareTo(closing) == 0;
        if (!balanced) {
            problems.add("Statement balance imbalance: opening + sum(amounts)=" + computedClosing
                    + " but closing=" + closing + ".");
        }
        return new StatementCsvPreview(balanced, opening, computedClosing, closing, sum,
                previewLines.size(), previewLines, problems);
    }

    @Override
    @Transactional(readOnly = true)
    public BankStatement statement(Actor actor, long entityId, long statementId) {
        authorizeRead(actor, entityId);
        return loadStatement(entityId, statementId);
    }

    @Override
    @Transactional(readOnly = true)
    public TreasuryPage<BankStatement> searchStatements(Actor actor, long entityId, Long bankAccountId,
                                                        String text, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT s.*, b.code AS bank_code FROM treasury_statement s "
                        + "JOIN treasury_bank_account b ON b.entity_id = s.entity_id "
                        + "AND b.id = s.bank_account_id WHERE s.entity_id = ? ");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        if (bankAccountId != null) {
            sql.append("AND s.bank_account_id = ? ");
            args.add(bankAccountId);
        }
        if (!needle.isEmpty()) {
            sql.append("AND (LOWER(s.statement_reference) LIKE ? OR LOWER(s.source_key) LIKE ?) ");
            args.add(needle);
            args.add(needle);
        }
        sql.append("ORDER BY s.statement_date DESC, s.id DESC LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<BankStatement> rows = jdbc.query(sql.toString(), (rs, row) -> mapStatementHeader(rs),
                args.toArray());
        boolean hasNext = rows.size() > pageSize;
        if (hasNext) {
            rows = rows.subList(0, pageSize);
        }
        List<BankStatement> withLines = new ArrayList<>();
        for (BankStatement header : rows) {
            withLines.add(loadStatement(entityId, header.id()));
        }
        return new TreasuryPage<>(withLines, page, pageSize, hasNext);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MatchSuggestion> suggestMatches(Actor actor, long entityId, long statementLineId) {
        authorizeRead(actor, entityId);
        StatementLine line = loadLine(entityId, statementLineId);
        BigDecimal remaining = unmatchedRemainder(line);
        if (remaining.signum() == 0) {
            return List.of();
        }
        List<MatchSuggestion> suggestions = new ArrayList<>();
        boolean inflow = line.amount().signum() > 0;
        LocalDate from = line.valueDate().minusDays(MATCH_DATE_TOLERANCE_DAYS);
        LocalDate to = line.valueDate().plusDays(MATCH_DATE_TOLERANCE_DAYS);
        String ref = line.reference().toLowerCase(Locale.ROOT);
        if (inflow) {
            for (ReceivablePayment payment : receivables.searchPayments(actor, entityId, "", null, 0, 100)
                    .entries()) {
                if (!payment.currency().equals(line.currency())) {
                    continue;
                }
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.RECEIVABLE_PAYMENT,
                        payment.id(), payment.amount());
                if (open.signum() <= 0) {
                    continue;
                }
                if (payment.paymentDate().isBefore(from) || payment.paymentDate().isAfter(to)) {
                    if (!refContains(ref, payment.reference())) {
                        continue;
                    }
                }
                boolean exact = open.compareTo(remaining) == 0;
                boolean refHit = refContains(ref, payment.reference());
                if (exact || refHit) {
                    suggestions.add(new MatchSuggestion(MatchTargetType.RECEIVABLE_PAYMENT, payment.id(),
                            payment.reference(), payment.currency(), open, payment.paymentDate(),
                            exact && refHit ? "Exact amount and reference"
                                    : exact ? "Exact amount within ±3 days"
                                    : "Reference text contains"));
                }
            }
            for (BankTransfer transfer : openTransfers(entityId)) {
                if (!transfer.toCurrency().equals(line.currency())) {
                    continue;
                }
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.TRANSFER_IN,
                        transfer.id(), transfer.toAmount());
                if (open.signum() <= 0) {
                    continue;
                }
                if (withinDate(transfer.transferDate(), from, to) || refContains(ref, transfer.reference())) {
                    if (open.compareTo(remaining) == 0 || refContains(ref, transfer.reference())) {
                        suggestions.add(new MatchSuggestion(MatchTargetType.TRANSFER_IN, transfer.id(),
                                transfer.reference(), transfer.toCurrency(), open, transfer.transferDate(),
                                "Transfer inflow candidate"));
                    }
                }
            }
        } else {
            for (PayablePayment payment : payables.searchPayments(actor, entityId, "", null, 0, 100)
                    .entries()) {
                if (!payment.currency().equals(line.currency())) {
                    continue;
                }
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.PAYABLE_PAYMENT,
                        payment.id(), payment.amount());
                if (open.signum() <= 0) {
                    continue;
                }
                if (payment.paymentDate().isBefore(from) || payment.paymentDate().isAfter(to)) {
                    if (!refContains(ref, payment.reference())) {
                        continue;
                    }
                }
                boolean exact = open.compareTo(remaining) == 0;
                boolean refHit = refContains(ref, payment.reference());
                if (exact || refHit) {
                    suggestions.add(new MatchSuggestion(MatchTargetType.PAYABLE_PAYMENT, payment.id(),
                            payment.reference(), payment.currency(), open, payment.paymentDate(),
                            exact && refHit ? "Exact amount and reference"
                                    : exact ? "Exact amount within ±3 days"
                                    : "Reference text contains"));
                }
            }
            for (ReceivableAllocatedPaymentRefund refund : receivables.searchAllocatedPaymentRefunds(
                    actor, entityId, from, to, line.reference(), line.currency(), MAX_SIZE)) {
                if (!refundJournalsCurrent(actor, entityId, refund)) {
                    continue;
                }
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.RECEIVABLE_REFUND,
                        refund.id(), refund.amount());
                if (open.signum() <= 0) {
                    continue;
                }
                boolean exact = open.compareTo(remaining) == 0;
                boolean refHit = refContains(ref, refund.reference());
                if (exact || refHit) {
                    suggestions.add(new MatchSuggestion(MatchTargetType.RECEIVABLE_REFUND, refund.id(),
                            refund.reference(), refund.currency(), open, refund.refundDate(),
                            exact && refHit ? "Exact amount and reference"
                                    : exact ? "Exact amount within ±3 days"
                                    : "Reference text contains"));
                }
            }
            for (BankCharge charge : openCharges(entityId, line.bankAccountId())) {
                BigDecimal open = money(charge.amount().subtract(charge.matchedAmount()));
                if (open.signum() <= 0 || !charge.currency().equals(line.currency())) {
                    continue;
                }
                if (withinDate(charge.chargeDate(), from, to) || refContains(ref, charge.reference())) {
                    if (open.compareTo(remaining) == 0 || refContains(ref, charge.reference())) {
                        suggestions.add(new MatchSuggestion(MatchTargetType.BANK_CHARGE, charge.id(),
                                charge.reference(), charge.currency(), open, charge.chargeDate(),
                                "Bank charge candidate"));
                    }
                }
            }
            for (BankTransfer transfer : openTransfers(entityId)) {
                if (!transfer.fromCurrency().equals(line.currency())) {
                    continue;
                }
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.TRANSFER_OUT,
                        transfer.id(), transfer.fromAmount());
                if (open.signum() <= 0) {
                    continue;
                }
                if (withinDate(transfer.transferDate(), from, to) || refContains(ref, transfer.reference())) {
                    if (open.compareTo(remaining) == 0 || refContains(ref, transfer.reference())) {
                        suggestions.add(new MatchSuggestion(MatchTargetType.TRANSFER_OUT, transfer.id(),
                                transfer.reference(), transfer.fromCurrency(), open, transfer.transferDate(),
                                "Transfer outflow candidate"));
                    }
                }
            }
        }
        suggestions.sort(Comparator.comparing(MatchSuggestion::reason));
        return List.copyOf(suggestions);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> activeMatchGroupIdsForStatementLine(Actor actor, long entityId, long statementLineId) {
        authorizeRead(actor, entityId);
        loadLine(entityId, statementLineId);
        return List.copyOf(jdbc.query("SELECT DISTINCT g.id FROM treasury_match_group g "
                        + "JOIN treasury_match_link l ON l.entity_id = g.entity_id "
                        + "AND l.match_group_id = g.id WHERE g.entity_id = ? AND l.statement_line_id = ? "
                        + "AND g.status = 'ACTIVE' ORDER BY g.id",
                (rs, row) -> rs.getLong(1), entityId, statementLineId));
    }

    @Override
    @Transactional
    public void matchLines(Actor actor, long entityId, long statementLineId, List<MatchTarget> targets) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (targets == null || targets.isEmpty()) {
            throw new IllegalArgumentException("At least one match target is required.");
        }
        StatementLine line = loadLineForUpdate(entityId, statementLineId);
        BigDecimal remaining = unmatchedRemainder(line);
        if (remaining.signum() <= 0) {
            throw new IllegalArgumentException("Statement line is already fully matched.");
        }
        BigDecimal targetSum = ZERO;
        List<MatchTarget> normalized = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MatchTarget target : targets) {
            if (target == null || target.type() == null) {
                throw new IllegalArgumentException("Match target type is required.");
            }
            BigDecimal amount = positiveMoney(target.amount(), "match amount");
            String key = target.type() + ":" + target.id();
            if (!seen.add(key)) {
                throw new IllegalArgumentException("Duplicate match target " + key + ".");
            }
            validateTargetSign(line, target.type());
            BigDecimal open;
            if (target.type() == MatchTargetType.RECEIVABLE_REFUND) {
                ReceivableAllocatedPaymentRefund refund = lockRefundJournals(actor, entityId, target.id());
                requireSameCurrency(line, refund.currency());
                open = unmatchedTargetAmount(entityId, target.type(), target.id(), refund.amount());
            } else {
                open = openTargetAmount(actor, entityId, target.type(), target.id());
            }
            if (amount.compareTo(open) > 0) {
                throw new IllegalArgumentException(
                        "Match amount " + amount + " exceeds open target " + open + ".");
            }
            targetSum = money(targetSum.add(amount));
            normalized.add(new MatchTarget(target.type(), target.id(), amount));
        }
        if (targetSum.compareTo(remaining) > 0) {
            throw new IllegalArgumentException(
                    "Target amounts exceed unmatched line remainder "
                            + remaining + " (got " + targetSum + ").");
        }
        long groupId = insertId(
                "INSERT INTO treasury_match_group (entity_id, status, created_by) "
                        + "VALUES (?, 'ACTIVE', ?)",
                entityId, actor.id());
        for (MatchTarget target : normalized) {
            jdbc.update("INSERT INTO treasury_match_link (entity_id, match_group_id, statement_line_id, "
                            + "target_type, target_id, amount) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, groupId, statementLineId, target.type().name(), target.id(),
                    target.amount());
            applyTargetMatch(entityId, target.type(), target.id(), target.amount());
        }
        applyLineMatch(entityId, statementLineId, line.matchedAmount(), targetSum, line.amount());
        jdbc.update("INSERT INTO treasury_match_history (entity_id, match_group_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, NULL, 'ACTIVE', ?, ?)",
                entityId, groupId, "Matched statement line " + statementLineId, actor.id());
        audit(actor, "Treasury match group " + groupId + " created for line " + statementLineId);
    }

    @Override
    @Transactional
    public void matchManyToOne(Actor actor, long entityId, List<Long> statementLineIds,
                               MatchTarget target) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (statementLineIds == null || statementLineIds.isEmpty()) {
            throw new IllegalArgumentException("At least one statement line is required.");
        }
        if (target == null || target.type() == null) {
            throw new IllegalArgumentException("Match target is required.");
        }
        BigDecimal targetAmount = positiveMoney(target.amount(), "match amount");
        ReceivableAllocatedPaymentRefund refund = target.type() == MatchTargetType.RECEIVABLE_REFUND
                ? lockRefundJournals(actor, entityId, target.id()) : null;
        BigDecimal open = refund == null ? openTargetAmount(actor, entityId, target.type(), target.id())
                : unmatchedTargetAmount(entityId, target.type(), target.id(), refund.amount());
        if (targetAmount.compareTo(open) != 0) {
            throw new IllegalArgumentException(
                    "Many-to-one match requires the full open target amount " + open + ".");
        }
        BigDecimal lineSum = ZERO;
        List<StatementLine> lines = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Long lineId : statementLineIds) {
            if (lineId == null || !seen.add(lineId)) {
                throw new IllegalArgumentException("Duplicate or null statement line id.");
            }
            StatementLine line = loadLineForUpdate(entityId, lineId);
            validateTargetSign(line, target.type());
            if (refund != null) {
                requireSameCurrency(line, refund.currency());
            }
            BigDecimal rem = unmatchedRemainder(line);
            if (rem.signum() <= 0) {
                throw new IllegalArgumentException("Statement line " + lineId + " has no unmatched amount.");
            }
            lineSum = money(lineSum.add(rem));
            lines.add(line);
        }
        if (lineSum.compareTo(targetAmount) != 0) {
            throw new IllegalArgumentException(
                    "Statement line remainders must sum exactly to target amount "
                            + targetAmount + " (got " + lineSum + ").");
        }
        long groupId = insertId(
                "INSERT INTO treasury_match_group (entity_id, status, created_by) "
                        + "VALUES (?, 'ACTIVE', ?)",
                entityId, actor.id());
        for (StatementLine line : lines) {
            BigDecimal rem = unmatchedRemainder(line);
            jdbc.update("INSERT INTO treasury_match_link (entity_id, match_group_id, statement_line_id, "
                            + "target_type, target_id, amount) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, groupId, line.id(), target.type().name(), target.id(), rem);
            applyLineMatch(entityId, line.id(), line.matchedAmount(), rem, line.amount());
        }
        applyTargetMatch(entityId, target.type(), target.id(), targetAmount);
        jdbc.update("INSERT INTO treasury_match_history (entity_id, match_group_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, NULL, 'ACTIVE', ?, ?)",
                entityId, groupId, "Many-to-one match to " + target.type() + " " + target.id(),
                actor.id());
        audit(actor, "Treasury match group " + groupId + " many-to-one created");
    }

    @Override
    @Transactional
    public void unmatch(Actor actor, long entityId, long matchGroupId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String note = text(reason, 240, "unmatch reason");
        List<String> status = jdbc.query(
                "SELECT status FROM treasury_match_group WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getString(1), entityId, matchGroupId);
        if (status.isEmpty()) {
            throw new IllegalArgumentException("Match group not found.");
        }
        if (!"ACTIVE".equals(status.getFirst())) {
            throw new IllegalArgumentException("Only ACTIVE match groups can be unmatched.");
        }
        List<MatchLinkRow> links = jdbc.query(
                "SELECT statement_line_id, target_type, target_id, amount FROM treasury_match_link "
                        + "WHERE entity_id = ? AND match_group_id = ?",
                (rs, row) -> new MatchLinkRow(rs.getLong("statement_line_id"),
                        MatchTargetType.valueOf(rs.getString("target_type")),
                        rs.getLong("target_id"), money(rs.getBigDecimal("amount"))),
                entityId, matchGroupId);
        for (MatchLinkRow link : links) {
            reverseLineMatch(entityId, link.statementLineId(), link.amount());
            reverseTargetMatch(entityId, link.targetType(), link.targetId(), link.amount());
        }
        jdbc.update("UPDATE treasury_match_group SET status = 'UNMATCHED', unmatched_by = ?, "
                        + "unmatched_at = CURRENT_TIMESTAMP, unmatch_reason = ? "
                        + "WHERE entity_id = ? AND id = ?",
                actor.id(), note, entityId, matchGroupId);
        jdbc.update("INSERT INTO treasury_match_history (entity_id, match_group_id, from_status, "
                        + "to_status, note, changed_by) VALUES (?, ?, 'ACTIVE', 'UNMATCHED', ?, ?)",
                entityId, matchGroupId, note, actor.id());
        audit(actor, "Treasury match group " + matchGroupId + " unmatched");
    }

    @Override
    @Transactional
    public long recordBankCharge(Actor actor, long entityId, long bankAccountId, String reference,
                                 String sourceKey, BigDecimal amount, LocalDate chargeDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        BankAccount bank = loadBankAccount(entityId, bankAccountId);
        String ref = code(reference, 40, "bank charge reference");
        String key = code(sourceKey, 60, "bank charge source key");
        BigDecimal charge = positiveMoney(amount, "bank charge amount");
        LocalDate date = requiredDate(chargeDate, "charge date");
        String hash = bankChargePayload(ref, bankAccountId, charge, bank.currency(), date);
        Long existing = jdbc.query(
                "SELECT id FROM treasury_bank_charge WHERE entity_id = ? AND source_key = ?",
                rs -> rs.next() ? rs.getLong(1) : null, entityId, key);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM treasury_bank_charge WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (existingHash == null) {
                BankCharge saved = loadCharge(entityId, existing);
                existingHash = bankChargePayload(saved.reference(), saved.bankAccountId(), saved.amount(),
                        saved.currency(), saved.chargeDate());
                if (!hash.equals(existingHash)) {
                    throw new IllegalArgumentException("Bank charge source key already used with a different payload.");
                }
                jdbc.update("UPDATE treasury_bank_charge SET payload_hash = ? WHERE entity_id = ? AND id = ?",
                        existingHash, entityId, existing);
                return existing;
            }
            if (!hash.equals(existingHash)) {
                throw new IllegalArgumentException("Bank charge source key already used with a different payload.");
            }
            return existing;
        }
        if (!bank.active()) {
            throw new IllegalArgumentException("Inactive bank accounts cannot record charges.");
        }
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId, AccountRole.EXPENSE);
        AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
        long journalId = accounting.postBalanced(actor, entityId, ref, "BANK-CHARGE", key, date,
                "Bank charge " + ref,
                List.of(new JournalLineRequest(expense.id(), charge, ZERO, null, "Bank charge"),
                        new JournalLineRequest(cash.id(), ZERO, charge, null, "Bank charge")));
        jdbc.update("UPDATE treasury_bank_account SET book_balance = book_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                charge, entityId, bankAccountId);
        long id = insertId("INSERT INTO treasury_bank_charge (entity_id, bank_account_id, reference, "
                        + "source_key, payload_hash, amount, currency, charge_date, journal_id, matched_amount, "
                        + "status, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0.00, 'OPEN', ?)",
                entityId, bankAccountId, ref, key, hash, charge, bank.currency(), date, journalId, actor.id());
        audit(actor, "Treasury bank charge " + ref + " recorded");
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public BankCharge bankCharge(Actor actor, long entityId, long chargeId) {
        authorizeRead(actor, entityId);
        return loadCharge(entityId, chargeId);
    }

    @Override
    @Transactional(readOnly = true)
    public TreasuryPage<BankCharge> searchBankCharges(Actor actor, long entityId, String text,
                                                      int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM treasury_bank_charge WHERE entity_id = ? ");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        if (!needle.isEmpty()) {
            sql.append("AND (LOWER(reference) LIKE ? OR LOWER(source_key) LIKE ?) ");
            args.add(needle);
            args.add(needle);
        }
        sql.append("ORDER BY charge_date DESC, id DESC LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<BankCharge> rows = jdbc.query(sql.toString(), (rs, row) -> mapCharge(rs),
                args.toArray());
        boolean hasNext = rows.size() > pageSize;
        if (hasNext) {
            rows = rows.subList(0, pageSize);
        }
        return new TreasuryPage<>(rows, page, pageSize, hasNext);
    }

    @Override
    @Transactional
    public long createTransfer(Actor actor, long entityId, String reference, String sourceKey,
                               long fromBankAccountId, long toBankAccountId,
                               BigDecimal fromAmount, BigDecimal toAmount,
                               BigDecimal functionalFrom, BigDecimal functionalTo,
                               LocalDate transferDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (fromBankAccountId == toBankAccountId) {
            throw new IllegalArgumentException("Transfer requires two distinct bank accounts.");
        }
        BankAccount from = loadBankAccount(entityId, fromBankAccountId);
        BankAccount to = loadBankAccount(entityId, toBankAccountId);
        String ref = code(reference, 40, "transfer reference");
        String key = code(sourceKey, 60, "transfer source key");
        BigDecimal out = positiveMoney(fromAmount, "from amount");
        BigDecimal in = positiveMoney(toAmount, "to amount");
        BigDecimal funcFrom = positiveMoney(functionalFrom, "functional from");
        BigDecimal funcTo = positiveMoney(functionalTo, "functional to");
        LocalDate date = requiredDate(transferDate, "transfer date");
        String hash = transferPayload(ref, fromBankAccountId, toBankAccountId, out, in,
                from.currency(), to.currency(), funcFrom, funcTo, date);
        Long existing = jdbc.query(
                "SELECT id FROM treasury_transfer WHERE entity_id = ? AND source_key = ?",
                rs -> rs.next() ? rs.getLong(1) : null, entityId, key);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM treasury_transfer WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (existingHash == null) {
                BankTransfer saved = loadTransfer(entityId, existing);
                existingHash = transferPayload(saved.reference(), saved.fromBankAccountId(),
                        saved.toBankAccountId(), saved.fromAmount(), saved.toAmount(), saved.fromCurrency(),
                        saved.toCurrency(), saved.functionalFrom(), saved.functionalTo(), saved.transferDate());
                if (!hash.equals(existingHash)) {
                    throw new IllegalArgumentException("Transfer source key already used with a different payload.");
                }
                jdbc.update("UPDATE treasury_transfer SET payload_hash = ? WHERE entity_id = ? AND id = ?",
                        existingHash, entityId, existing);
                return existing;
            }
            if (!hash.equals(existingHash)) {
                throw new IllegalArgumentException("Transfer source key already used with a different payload.");
            }
            return existing;
        }
        if (!from.active() || !to.active()) {
            throw new IllegalArgumentException("Both bank accounts must be active.");
        }
        boolean sameCurrency = from.currency().equals(to.currency());
        if (sameCurrency && out.compareTo(in) != 0) {
            throw new IllegalArgumentException("Same-currency transfer amounts must be equal.");
        }
        if (sameCurrency && (funcFrom.compareTo(out) != 0 || funcTo.compareTo(in) != 0)) {
            throw new IllegalArgumentException(
                    "Same-currency functional amounts must equal the bank amounts.");
        }
        BigDecimal fxDiff = money(funcFrom.subtract(funcTo));
        Long journalId = null;
        if (fxDiff.signum() != 0) {
            AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
            if (fxDiff.signum() > 0) {
                AccountingAccount expense = accounting.requireMappedAccount(actor, entityId,
                        AccountRole.EXPENSE);
                journalId = accounting.postBalanced(actor, entityId, ref, "FX-TRANSFER", key, date,
                        "FX loss on transfer " + ref,
                        List.of(new JournalLineRequest(expense.id(), fxDiff, ZERO, null, "FX loss"),
                                new JournalLineRequest(cash.id(), ZERO, fxDiff, null, "FX loss")));
            } else {
                BigDecimal gain = fxDiff.abs();
                AccountingAccount revenue = accounting.requireMappedAccount(actor, entityId,
                        AccountRole.REVENUE);
                journalId = accounting.postBalanced(actor, entityId, ref, "FX-TRANSFER", key, date,
                        "FX gain on transfer " + ref,
                        List.of(new JournalLineRequest(cash.id(), gain, ZERO, null, "FX gain"),
                                new JournalLineRequest(revenue.id(), ZERO, gain, null, "FX gain")));
            }
        }
        jdbc.update("UPDATE treasury_bank_account SET book_balance = book_balance - ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                out, entityId, fromBankAccountId);
        jdbc.update("UPDATE treasury_bank_account SET book_balance = book_balance + ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                in, entityId, toBankAccountId);
        long id = insertId("INSERT INTO treasury_transfer (entity_id, reference, source_key, payload_hash, "
                        + "from_bank_account_id, to_bank_account_id, from_amount, to_amount, "
                        + "from_currency, to_currency, functional_from, functional_to, fx_difference, "
                        + "fx_journal_id, transfer_date, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, ref, key, hash, fromBankAccountId, toBankAccountId, out, in,
                from.currency(), to.currency(), funcFrom, funcTo, fxDiff, journalId, date, actor.id());
        audit(actor, "Treasury transfer " + ref + " created fxDiff=" + fxDiff);
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public BankTransfer transfer(Actor actor, long entityId, long transferId) {
        authorizeRead(actor, entityId);
        return loadTransfer(entityId, transferId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankTransfer> fxDifferenceTransfers(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return jdbc.query(
                "SELECT * FROM treasury_transfer WHERE entity_id = ? AND fx_difference <> 0 "
                        + "ORDER BY transfer_date DESC, id DESC",
                (rs, row) -> mapTransfer(rs), entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public CashForecast forecast(Actor actor, long entityId, LocalDate from, int days) {
        authorizeRead(actor, entityId);
        LocalDate start = requiredDate(from, "forecast from date");
        if (days < 1 || days > 365) {
            throw new IllegalArgumentException("Forecast days must be 1–365.");
        }
        LocalDate end = start.plusDays(days);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        BigDecimal opening = latestStatementClosings(entityId);
        if (opening == null) {
            opening = cashBookBalance(actor, entityId, start);
        }
        List<CashForecastLine> lines = new ArrayList<>();
        lines.add(new CashForecastLine(start, "OPENING", "OPENING", opening,
                "Illustrative opening from statements or CASH trial balance"));
        BigDecimal arIn = ZERO;
        for (ReceivableInvoice invoice : receivables.searchInvoices(actor, entityId, "",
                ReceivableInvoiceStatus.POSTED, 0, 100).entries()) {
            if (invoice.openBalance().signum() <= 0 || invoice.dueDate() == null) {
                continue;
            }
            if (invoice.dueDate().isBefore(start) || invoice.dueDate().isAfter(end)) {
                continue;
            }
            if (!invoice.currency().equals(entity.currency())) {
                continue;
            }
            arIn = money(arIn.add(invoice.openBalance()));
            lines.add(new CashForecastLine(invoice.dueDate(), "AR_INVOICE", invoice.reference(),
                    invoice.openBalance(), "Open customer invoice due"));
        }
        BigDecimal apOut = ZERO;
        for (PayableInvoice invoice : payables.searchInvoices(actor, entityId, "",
                PayableInvoiceStatus.POSTED, 0, 100).entries()) {
            if (invoice.openBalance().signum() <= 0 || invoice.dueDate() == null) {
                continue;
            }
            if (invoice.dueDate().isBefore(start) || invoice.dueDate().isAfter(end)) {
                continue;
            }
            if (!invoice.currency().equals(entity.currency())) {
                continue;
            }
            apOut = money(apOut.add(invoice.openBalance()));
            lines.add(new CashForecastLine(invoice.dueDate(), "AP_INVOICE", invoice.reference(),
                    invoice.openBalance().negate(), "Open supplier invoice due"));
        }
        lines.sort(Comparator.comparing(CashForecastLine::date).thenComparing(CashForecastLine::reference));
        BigDecimal closing = money(opening.add(arIn).subtract(apOut));
        return new CashForecast(entityId, start, end, entity.currency(), opening, arIn, apOut, closing,
                "ILLUSTRATIVE educational forecast from public AR/AP APIs; not a production cash model.",
                lines);
    }

    @Override
    @Transactional(readOnly = true)
    public BankReconciliation reconcileReport(Actor actor, long entityId, long bankAccountId,
                                              LocalDate asOf) {
        authorizeRead(actor, entityId);
        BankAccount bank = loadBankAccount(entityId, bankAccountId);
        LocalDate date = requiredDate(asOf, "as-of date");
        BigDecimal statementBalance = latestClosingOnOrBefore(entityId, bankAccountId, date);
        BigDecimal book = cashBookBalance(actor, entityId, date);
        List<StatementLine> unmatchedLines = jdbc.query(
                "SELECT * FROM treasury_statement_line WHERE entity_id = ? AND bank_account_id = ? "
                        + "AND status <> 'MATCHED' AND value_date <= ? ORDER BY value_date, id",
                (rs, row) -> mapLine(rs), entityId, bankAccountId, date);
        List<MatchSuggestion> unmatchedBook = new ArrayList<>();
        for (ReceivablePayment payment : receivables.searchPayments(actor, entityId, "", null, 0, 100)
                .entries()) {
            if (!payment.currency().equals(bank.currency()) || payment.paymentDate().isAfter(date)) {
                continue;
            }
            BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.RECEIVABLE_PAYMENT,
                    payment.id(), payment.amount());
            if (open.signum() > 0) {
                unmatchedBook.add(new MatchSuggestion(MatchTargetType.RECEIVABLE_PAYMENT, payment.id(),
                        payment.reference(), payment.currency(), open, payment.paymentDate(),
                        "Unmatched AR payment"));
            }
        }
        for (ReceivableAllocatedPaymentRefund refund : receivables.searchAllocatedPaymentRefunds(
                actor, entityId, LocalDate.of(1, 1, 1), date, null, bank.currency(), MAX_SIZE)) {
            if (!refundJournalsCurrent(actor, entityId, refund)) {
                continue;
            }
            BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.RECEIVABLE_REFUND,
                    refund.id(), refund.amount());
            if (open.signum() > 0) {
                unmatchedBook.add(new MatchSuggestion(MatchTargetType.RECEIVABLE_REFUND, refund.id(),
                        refund.reference(), refund.currency(), open, refund.refundDate(),
                        "Unmatched customer refund"));
            }
        }
        for (PayablePayment payment : payables.searchPayments(actor, entityId, "", null, 0, 100)
                .entries()) {
            if (!payment.currency().equals(bank.currency()) || payment.paymentDate().isAfter(date)) {
                continue;
            }
            BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.PAYABLE_PAYMENT,
                    payment.id(), payment.amount());
            if (open.signum() > 0) {
                unmatchedBook.add(new MatchSuggestion(MatchTargetType.PAYABLE_PAYMENT, payment.id(),
                        payment.reference(), payment.currency(), open, payment.paymentDate(),
                        "Unmatched AP payment"));
            }
        }
        for (BankCharge charge : openCharges(entityId, bankAccountId)) {
            if (!charge.currency().equals(bank.currency()) || charge.chargeDate().isAfter(date)) {
                continue;
            }
            BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.BANK_CHARGE,
                    charge.id(), charge.amount());
            if (open.signum() > 0) {
                unmatchedBook.add(new MatchSuggestion(MatchTargetType.BANK_CHARGE, charge.id(),
                        charge.reference(), charge.currency(), open, charge.chargeDate(),
                        "Unmatched bank charge"));
            }
        }
        for (BankTransfer transfer : openTransfers(entityId)) {
            if (transfer.transferDate().isAfter(date)) {
                continue;
            }
            if (transfer.fromBankAccountId() == bankAccountId
                    && transfer.fromCurrency().equals(bank.currency())) {
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.TRANSFER_OUT,
                        transfer.id(), transfer.fromAmount());
                if (open.signum() > 0) {
                    unmatchedBook.add(new MatchSuggestion(MatchTargetType.TRANSFER_OUT, transfer.id(),
                            transfer.reference(), transfer.fromCurrency(), open, transfer.transferDate(),
                            "Unmatched transfer outflow"));
                }
            }
            if (transfer.toBankAccountId() == bankAccountId
                    && transfer.toCurrency().equals(bank.currency())) {
                BigDecimal open = unmatchedTargetAmount(entityId, MatchTargetType.TRANSFER_IN,
                        transfer.id(), transfer.toAmount());
                if (open.signum() > 0) {
                    unmatchedBook.add(new MatchSuggestion(MatchTargetType.TRANSFER_IN, transfer.id(),
                            transfer.reference(), transfer.toCurrency(), open, transfer.transferDate(),
                            "Unmatched transfer inflow"));
                }
            }
        }
        BigDecimal difference = money(statementBalance.subtract(book));
        return new BankReconciliation(entityId, bankAccountId, bank.code(), date, statementBalance,
                book, difference, unmatchedLines, unmatchedBook);
    }

    @Override
    @Transactional
    public long createPaymentBatch(Actor actor, long entityId, String reference, String sourceKey,
                                   List<Long> payablePaymentIds) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, 40, "payment batch reference");
        String key = code(sourceKey, 60, "payment batch source key");
        if (payablePaymentIds == null || payablePaymentIds.isEmpty() || payablePaymentIds.size() > 50) {
            throw new IllegalArgumentException("Payment batch requires 1–50 AP payment ids.");
        }
        Set<Long> seen = new HashSet<>();
        for (Long paymentId : payablePaymentIds) {
            if (paymentId == null || !seen.add(paymentId)) {
                throw new IllegalArgumentException("Duplicate or null payable payment id.");
            }
        }
        String hash = paymentBatchPayload(ref, payablePaymentIds);
        Long existing = jdbc.query(
                "SELECT id FROM treasury_payment_batch WHERE entity_id = ? AND source_key = ?",
                rs -> rs.next() ? rs.getLong(1) : null, entityId, key);
        if (existing != null) {
            String existingHash = jdbc.queryForObject(
                    "SELECT payload_hash FROM treasury_payment_batch WHERE entity_id = ? AND id = ?",
                    String.class, entityId, existing);
            if (existingHash == null) {
                PaymentBatch saved = loadPaymentBatch(entityId, existing);
                existingHash = paymentBatchPayload(saved.reference(), saved.payablePaymentIds());
                if (!hash.equals(existingHash)) {
                    throw new IllegalArgumentException("Payment batch source key already used with a different payload.");
                }
                jdbc.update("UPDATE treasury_payment_batch SET payload_hash = ? WHERE entity_id = ? AND id = ?",
                        existingHash, entityId, existing);
                return existing;
            }
            if (!hash.equals(existingHash)) {
                throw new IllegalArgumentException("Payment batch source key already used with a different payload.");
            }
            return existing;
        }
        for (Long paymentId : payablePaymentIds) {
            payables.payment(actor, entityId, paymentId);
        }
        long batchId = insertId(
                "INSERT INTO treasury_payment_batch (entity_id, reference, source_key, payload_hash, "
                        + "status, created_by) VALUES (?, ?, ?, ?, 'SETTLED', ?)",
                entityId, ref, key, hash, actor.id());
        for (Long paymentId : payablePaymentIds) {
            jdbc.update("INSERT INTO treasury_payment_batch_line (entity_id, batch_id, payable_payment_id) "
                            + "VALUES (?, ?, ?)",
                    entityId, batchId, paymentId);
        }
        audit(actor, "Treasury payment batch " + ref + " settled with " + seen.size() + " AP payments");
        return batchId;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentBatch paymentBatch(Actor actor, long entityId, long batchId) {
        authorizeRead(actor, entityId);
        return loadPaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional(readOnly = true)
    public TreasuryPage<PaymentBatch> searchPaymentBatches(Actor actor, long entityId, String text,
                                                           int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM treasury_payment_batch WHERE entity_id = ? ");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        if (!needle.isEmpty()) {
            sql.append("AND (LOWER(reference) LIKE ? OR LOWER(source_key) LIKE ?) ");
            args.add(needle);
            args.add(needle);
        }
        sql.append("ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<PaymentBatch> headers = jdbc.query(sql.toString(),
                (rs, row) -> new PaymentBatch(rs.getLong("id"), entityId, rs.getString("reference"),
                        rs.getString("source_key"), rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant(), List.of()),
                args.toArray());
        boolean hasNext = headers.size() > pageSize;
        if (hasNext) {
            headers = headers.subList(0, pageSize);
        }
        List<PaymentBatch> batches = new ArrayList<>();
        for (PaymentBatch header : headers) {
            batches.add(loadPaymentBatch(entityId, header.id()));
        }
        return new TreasuryPage<>(batches, page, pageSize, hasNext);
    }

    @Override
    @Transactional
    public ExecutablePaymentBatch createExecutablePaymentBatchDraft(
            Actor actor, long entityId, String reference, String sourceKey, LocalDate paymentDate,
            List<Long> paymentProposalIds) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = executableCode(reference, 40, "executable batch reference");
        String key = executableCode(sourceKey, 60, "executable batch source key");
        LocalDate date = requiredDate(paymentDate, "payment date");
        List<Long> proposalIds = executableProposalIds(paymentProposalIds);

        ExecutablePaymentBatch existing = findExecutablePaymentBatchBySourceKey(entityId, key);
        if (existing != null) {
            if (!sameExecutableBatchPayload(existing, ref, date, proposalIds)) {
                throw new IllegalArgumentException(
                        "Executable batch source key already used with a different payload.");
            }
            return existing;
        }
        if (hasExecutableBatchReference(entityId, ref)) {
            throw new IllegalArgumentException("Executable batch reference already exists.");
        }

        LegalEntity entity = platform.legalEntity(actor, entityId);
        String reservationReference = executableReservationReference(key);
        List<ExecutablePaymentBatchLine> lines = new ArrayList<>();
        Set<Long> invoiceIds = new HashSet<>();
        BigDecimal total = ZERO;
        for (Long proposalId : proposalIds) {
            ExecutablePaymentBatchLine line = reservedProposalSnapshot(actor, entityId, proposalId,
                    entity.currency(), reservationReference);
            for (Long invoiceId : line.invoiceIds()) {
                if (!invoiceIds.add(invoiceId)) {
                    throw new IllegalArgumentException(
                            "An invoice cannot appear in more than one batch proposal.");
                }
            }
            total = moneyExact(total.add(line.amount()), "executable batch total");
            lines.add(line);
        }
        if (total.signum() <= 0) {
            throw new IllegalArgumentException("Executable batch total must be positive.");
        }

        long batchId = insertId("INSERT INTO treasury_executable_payment_batch (entity_id, reference, "
                        + "source_key, payment_date, currency, total_amount, status, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?)",
                entityId, ref, key, date, entity.currency(), total, actor.id());
        for (ExecutablePaymentBatchLine line : lines) {
            jdbc.update("INSERT INTO treasury_executable_payment_batch_line (entity_id, batch_id, "
                            + "payment_proposal_id, supplier_id, amount, currency) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, batchId, line.paymentProposalId(), line.supplierId(), line.amount(), line.currency());
            for (Long invoiceId : line.invoiceIds()) {
                jdbc.update("INSERT INTO treasury_executable_payment_batch_invoice (entity_id, batch_id, "
                                + "payment_proposal_id, invoice_id) VALUES (?, ?, ?, ?)",
                        entityId, batchId, line.paymentProposalId(), invoiceId);
            }
        }
        appendExecutableBatchHistory(entityId, batchId, null, ExecutablePaymentBatchStatus.DRAFT,
                actor, "Executable payment batch drafted");
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional
    public ExecutablePaymentBatch approveExecutablePaymentBatch(Actor actor, long entityId, long batchId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ExecutablePaymentBatch batch = lockExecutablePaymentBatch(entityId, batchId);
        if (batch.status() == ExecutablePaymentBatchStatus.APPROVED) {
            return batch;
        }
        if (batch.status() != ExecutablePaymentBatchStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft executable batch can be approved.");
        }
        validateExecutableBatchSources(actor, batch);
        int changed = jdbc.update("UPDATE treasury_executable_payment_batch SET status = 'APPROVED', "
                        + "approved_by = ?, approved_at = CURRENT_TIMESTAMP, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'DRAFT' AND version = ?",
                actor.id(), entityId, batchId, batch.version());
        requireOneExecutableBatchChange(changed, "Executable batch changed before approval.");
        appendExecutableBatchHistory(entityId, batchId, batch.status(),
                ExecutablePaymentBatchStatus.APPROVED, actor, "Executable payment batch approved");
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional
    public ExecutablePaymentBatch cancelExecutablePaymentBatch(Actor actor, long entityId, long batchId,
                                                                String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String note = text(reason, 240, "cancellation reason");
        ExecutablePaymentBatch batch = lockExecutablePaymentBatch(entityId, batchId);
        if (batch.status() == ExecutablePaymentBatchStatus.CANCELLED) {
            if (!note.equals(batch.cancellationReason())) {
                throw new IllegalArgumentException(
                        "Executable batch cancellation already has a different reason.");
            }
            return batch;
        }
        if (batch.status() != ExecutablePaymentBatchStatus.DRAFT
                && batch.status() != ExecutablePaymentBatchStatus.APPROVED) {
            throw new IllegalArgumentException("Only an unexecuted executable batch can be cancelled.");
        }
        int changed = jdbc.update("UPDATE treasury_executable_payment_batch SET status = 'CANCELLED', "
                        + "cancelled_by = ?, cancelled_at = CURRENT_TIMESTAMP, cancellation_reason = ?, "
                        + "version = version + 1 WHERE entity_id = ? AND id = ? AND status = ? AND version = ?",
                actor.id(), note, entityId, batchId, batch.status().name(), batch.version());
        requireOneExecutableBatchChange(changed, "Executable batch changed before cancellation.");
        appendExecutableBatchHistory(entityId, batchId, batch.status(),
                ExecutablePaymentBatchStatus.CANCELLED, actor, note);
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional
    public ExecutablePaymentBatch recordExecutablePaymentBatchExecution(
            Actor actor, long entityId, long batchId, List<ExecutablePaymentBatchLine> results) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ExecutablePaymentBatch batch = lockExecutablePaymentBatch(entityId, batchId);
        List<ExecutablePaymentBatchLine> verifiedResults = executableResultLines(results, batch.lines(), false);
        if (batch.status() == ExecutablePaymentBatchStatus.EXECUTED) {
            if (!sameExecutableResults(batch.lines(), verifiedResults, false)) {
                throw new IllegalArgumentException("Executable batch already has different payment results.");
            }
            return batch;
        }
        if (batch.status() != ExecutablePaymentBatchStatus.APPROVED) {
            throw new IllegalArgumentException("Only an approved executable batch can record execution.");
        }
        for (ExecutablePaymentBatchLine line : verifiedResults) {
            verifyExecutedBatchLine(actor, entityId, batch, line);
        }
        for (ExecutablePaymentBatchLine line : verifiedResults) {
            int changed = jdbc.update("UPDATE treasury_executable_payment_batch_line SET "
                            + "payable_payment_id = ?, payment_journal_id = ? WHERE entity_id = ? "
                            + "AND batch_id = ? AND payment_proposal_id = ? AND payable_payment_id IS NULL",
                    line.payablePaymentId(), line.paymentJournalId(), entityId, batchId,
                    line.paymentProposalId());
            if (changed != 1) {
                throw new IllegalArgumentException("Executable batch payment result conflicts with saved state.");
            }
        }
        int changed = jdbc.update("UPDATE treasury_executable_payment_batch SET status = 'EXECUTED', "
                        + "executed_by = ?, executed_at = CURRENT_TIMESTAMP, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'APPROVED' AND version = ?",
                actor.id(), entityId, batchId, batch.version());
        requireOneExecutableBatchChange(changed, "Executable batch changed before execution was recorded.");
        appendExecutableBatchHistory(entityId, batchId, batch.status(),
                ExecutablePaymentBatchStatus.EXECUTED, actor, "Payables execution results recorded");
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional
    public ExecutablePaymentBatch recordExecutablePaymentBatchReversal(
            Actor actor, long entityId, long batchId, String reversalReference, LocalDate reversalDate,
            String reason, List<ExecutablePaymentBatchLine> results) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String reference = executableCode(reversalReference, 40, "reversal reference");
        LocalDate date = requiredDate(reversalDate, "reversal date");
        String note = text(reason, 240, "reversal reason");
        ExecutablePaymentBatch batch = lockExecutablePaymentBatch(entityId, batchId);
        List<ExecutablePaymentBatchLine> verifiedResults = executableResultLines(results, batch.lines(), true);
        if (batch.status() == ExecutablePaymentBatchStatus.REVERSED) {
            if (!reference.equals(batch.reversalReference()) || !date.equals(batch.reversalDate())
                    || !note.equals(batch.reversalReason())
                    || !sameExecutableResults(batch.lines(), verifiedResults, true)) {
                throw new IllegalArgumentException("Executable batch already has different reversal results.");
            }
            return batch;
        }
        if (batch.status() != ExecutablePaymentBatchStatus.EXECUTED) {
            throw new IllegalArgumentException("Only an executed executable batch can record reversal.");
        }
        if (hasReversalReference(entityId, reference)) {
            throw new IllegalArgumentException("Executable batch reversal reference already exists.");
        }
        for (ExecutablePaymentBatchLine line : verifiedResults) {
            if (hasActivePaymentMatch(entityId, line.payablePaymentId())) {
                throw new IllegalArgumentException(
                        "A payment matched to a bank statement cannot be reversed by this batch.");
            }
            verifyReversedBatchLine(actor, entityId, batch, line, date, note);
        }
        for (ExecutablePaymentBatchLine line : verifiedResults) {
            int changed = jdbc.update("UPDATE treasury_executable_payment_batch_line SET "
                            + "reversal_journal_id = ? WHERE entity_id = ? AND batch_id = ? "
                            + "AND payment_proposal_id = ? AND payable_payment_id = ? "
                            + "AND reversal_journal_id IS NULL",
                    line.reversalJournalId(), entityId, batchId, line.paymentProposalId(),
                    line.payablePaymentId());
            if (changed != 1) {
                throw new IllegalArgumentException("Executable batch reversal result conflicts with saved state.");
            }
        }
        int changed = jdbc.update("UPDATE treasury_executable_payment_batch SET status = 'REVERSED', "
                        + "reversed_by = ?, reversed_at = CURRENT_TIMESTAMP, reversal_date = ?, "
                        + "reversal_reference = ?, reversal_reason = ?, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ? AND status = 'EXECUTED' AND version = ?",
                actor.id(), date, reference, note, entityId, batchId, batch.version());
        requireOneExecutableBatchChange(changed, "Executable batch changed before reversal was recorded.");
        appendExecutableBatchHistory(entityId, batchId, batch.status(),
                ExecutablePaymentBatchStatus.REVERSED, actor, note);
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional(readOnly = true)
    public ExecutablePaymentBatch executablePaymentBatch(Actor actor, long entityId, long batchId) {
        authorizeRead(actor, entityId);
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ExecutablePaymentBatch> executablePaymentBatchBySourceKey(
            Actor actor, long entityId, String sourceKey) {
        authorizeRead(actor, entityId);
        String key = executableCode(sourceKey, 60, "executable batch source key");
        return Optional.ofNullable(findExecutablePaymentBatchBySourceKey(entityId, key));
    }

    @Override
    @Transactional(readOnly = true)
    public TreasuryPage<ExecutablePaymentBatch> searchExecutablePaymentBatches(
            Actor actor, long entityId, String text, ExecutablePaymentBatchStatus status,
            int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT id FROM treasury_executable_payment_batch WHERE entity_id = ? ");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        if (!needle.isEmpty()) {
            sql.append("AND (LOWER(reference) LIKE ? OR LOWER(source_key) LIKE ?) ");
            args.add(needle);
            args.add(needle);
        }
        if (status != null) {
            sql.append("AND status = ? ");
            args.add(status.name());
        }
        sql.append("ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<Long> ids = jdbc.query(sql.toString(), (rs, row) -> rs.getLong(1), args.toArray());
        boolean hasNext = ids.size() > pageSize;
        if (hasNext) {
            ids = ids.subList(0, pageSize);
        }
        List<ExecutablePaymentBatch> batches = ids.stream()
                .map(id -> loadExecutablePaymentBatch(entityId, id)).toList();
        return new TreasuryPage<>(batches, page, pageSize, hasNext);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExecutablePaymentBatchHistory> executablePaymentBatchHistory(
            Actor actor, long entityId, long batchId) {
        authorizeRead(actor, entityId);
        loadExecutablePaymentBatch(entityId, batchId);
        return List.copyOf(jdbc.query("SELECT * FROM treasury_executable_payment_batch_history "
                        + "WHERE entity_id = ? AND batch_id = ? ORDER BY id",
                (rs, row) -> new ExecutablePaymentBatchHistory(rs.getLong("id"),
                        rs.getLong("entity_id"), rs.getLong("batch_id"),
                        rs.getString("from_status") == null ? null
                                : ExecutablePaymentBatchStatus.valueOf(rs.getString("from_status")),
                        ExecutablePaymentBatchStatus.valueOf(rs.getString("to_status")),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant(),
                        rs.getString("reason")), entityId, batchId));
    }

    private PaymentBatch loadPaymentBatch(long entityId, long batchId) {
        List<PaymentBatch> batches = jdbc.query(
                "SELECT * FROM treasury_payment_batch WHERE entity_id = ? AND id = ?",
                (rs, row) -> new PaymentBatch(rs.getLong("id"), entityId, rs.getString("reference"),
                        rs.getString("source_key"), rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant(), List.of()),
                entityId, batchId);
        if (batches.isEmpty()) {
            throw new IllegalArgumentException("Payment batch not found.");
        }
        List<Long> paymentIds = jdbc.query(
                "SELECT payable_payment_id FROM treasury_payment_batch_line "
                        + "WHERE entity_id = ? AND batch_id = ? ORDER BY payable_payment_id",
                (rs, row) -> rs.getLong(1), entityId, batchId);
        PaymentBatch header = batches.getFirst();
        return new PaymentBatch(header.id(), header.entityId(), header.reference(), header.sourceKey(),
                header.status(), header.createdAt(), paymentIds);
    }

    private ExecutablePaymentBatch lockExecutablePaymentBatch(long entityId, long batchId) {
        List<Long> ids = jdbc.query("SELECT id FROM treasury_executable_payment_batch "
                        + "WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, batchId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Executable payment batch not found.");
        }
        return loadExecutablePaymentBatch(entityId, batchId);
    }

    private ExecutablePaymentBatch loadExecutablePaymentBatch(long entityId, long batchId) {
        List<ExecutablePaymentBatch> batches = jdbc.query(
                "SELECT * FROM treasury_executable_payment_batch WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapExecutablePaymentBatch(rs), entityId, batchId);
        if (batches.isEmpty()) {
            throw new IllegalArgumentException("Executable payment batch not found.");
        }
        ExecutablePaymentBatch header = batches.getFirst();
        List<ExecutablePaymentBatchLine> savedLines = jdbc.query(
                "SELECT * FROM treasury_executable_payment_batch_line "
                        + "WHERE entity_id = ? AND batch_id = ? ORDER BY payment_proposal_id",
                (rs, row) -> new ExecutablePaymentBatchLine(rs.getLong("payment_proposal_id"),
                        rs.getLong("supplier_id"), List.of(), rs.getBigDecimal("amount"),
                        rs.getString("currency"), nullableLong(rs, "payable_payment_id"),
                        nullableLong(rs, "payment_journal_id"), nullableLong(rs, "reversal_journal_id")),
                entityId, batchId);
        List<ExecutablePaymentBatchLine> lines = new ArrayList<>();
        for (ExecutablePaymentBatchLine line : savedLines) {
            List<Long> invoiceIds = jdbc.query("SELECT invoice_id "
                            + "FROM treasury_executable_payment_batch_invoice "
                            + "WHERE entity_id = ? AND batch_id = ? AND payment_proposal_id = ? "
                            + "ORDER BY invoice_id",
                    (rs, row) -> rs.getLong(1), entityId, batchId, line.paymentProposalId());
            lines.add(new ExecutablePaymentBatchLine(line.paymentProposalId(), line.supplierId(), invoiceIds,
                    line.amount(), line.currency(), line.payablePaymentId(), line.paymentJournalId(),
                    line.reversalJournalId()));
        }
        return new ExecutablePaymentBatch(header.id(), header.entityId(), header.reference(),
                header.sourceKey(), header.status(), header.paymentDate(), header.currency(),
                header.totalAmount(), header.createdBy(), header.createdAt(), header.approvedBy(),
                header.approvedAt(), header.cancelledBy(), header.cancelledAt(), header.cancellationReason(),
                header.executedBy(), header.executedAt(), header.reversedBy(), header.reversedAt(),
                header.reversalDate(), header.reversalReference(), header.reversalReason(), header.version(),
                lines);
    }

    private ExecutablePaymentBatch mapExecutablePaymentBatch(ResultSet rs) throws SQLException {
        java.sql.Date reversalDate = rs.getDate("reversal_date");
        return new ExecutablePaymentBatch(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getString("reference"), rs.getString("source_key"),
                ExecutablePaymentBatchStatus.valueOf(rs.getString("status")),
                rs.getDate("payment_date").toLocalDate(), rs.getString("currency"),
                money(rs.getBigDecimal("total_amount")), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant(), rs.getString("approved_by"),
                instantOrNull(rs, "approved_at"), rs.getString("cancelled_by"),
                instantOrNull(rs, "cancelled_at"), rs.getString("cancellation_reason"),
                rs.getString("executed_by"), instantOrNull(rs, "executed_at"), rs.getString("reversed_by"),
                instantOrNull(rs, "reversed_at"), reversalDate == null ? null : reversalDate.toLocalDate(),
                rs.getString("reversal_reference"), rs.getString("reversal_reason"),
                rs.getLong("version"), List.of());
    }

    private ExecutablePaymentBatchLine reservedProposalSnapshot(Actor actor, long entityId,
                                                                 long proposalId, String functionalCurrency,
                                                                 String reservationReference) {
        PaymentProposal proposal = payables.paymentProposal(actor, entityId, proposalId);
        if (proposal.status() != PaymentProposalStatus.DRAFT
                || !functionalCurrency.equals(proposal.currency()) || proposal.lines().isEmpty()) {
            throw new IllegalArgumentException(
                    "Executable batches require a draft proposal in the entity's functional currency.");
        }
        Map<Long, BigDecimal> invoiceAmounts = new TreeMap<>();
        Set<Long> suppliers = new HashSet<>();
        BigDecimal total = ZERO;
        for (PaymentProposalLine proposalLine : proposal.lines()) {
            BigDecimal amount = positiveMoney(proposalLine.amount(), "proposal invoice amount");
            if (invoiceAmounts.putIfAbsent(proposalLine.invoiceId(), amount) != null) {
                throw new IllegalArgumentException("Payment proposal contains a duplicate invoice.");
            }
            suppliers.add(proposalLine.supplierId());
            total = moneyExact(total.add(amount), "proposal total");
            PayableInvoice invoice = payables.invoice(actor, entityId, proposalLine.invoiceId());
            if (invoice.status() != PayableInvoiceStatus.POSTED || invoice.disputed()
                    || !functionalCurrency.equals(invoice.currency())
                    || invoice.supplierId() != proposalLine.supplierId()
                    || invoice.openBalance().compareTo(amount) != 0) {
                throw new IllegalArgumentException(
                        "Payment proposal invoice is disputed, stale, unposted, or outside the batch currency.");
            }
        }
        if (suppliers.size() != 1 || (proposal.supplierId() != null
                && !suppliers.contains(proposal.supplierId()))) {
            throw new IllegalArgumentException("Executable batches require single-supplier proposals.");
        }
        BigDecimal proposalTotal = positiveMoney(proposal.totalAmount(), "proposal total");
        if (proposalTotal.compareTo(total) != 0) {
            throw new IllegalArgumentException("Payment proposal total does not match its invoice lines.");
        }
        PaymentProposalReservation reservation = payables.paymentProposalReservation(actor, entityId, proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Payment proposal has no batch reservation."));
        List<Long> invoiceIds = List.copyOf(invoiceAmounts.keySet());
        if (reservation.status() != PaymentProposalReservationStatus.RESERVED
                || !reservationReference.equals(reservation.reservationReference())
                || !sortedIds(reservation.invoiceIds()).equals(invoiceIds)) {
            throw new IllegalArgumentException("Payment proposal reservation does not match this batch.");
        }
        return new ExecutablePaymentBatchLine(proposalId, suppliers.iterator().next(), invoiceIds,
                proposalTotal, proposal.currency(), null, null, null);
    }

    private void validateExecutableBatchSources(Actor actor, ExecutablePaymentBatch batch) {
        LegalEntity entity = platform.legalEntity(actor, batch.entityId());
        if (!entity.currency().equals(batch.currency())) {
            throw new IllegalArgumentException("Executable batch currency differs from the entity currency.");
        }
        String reservationReference = executableReservationReference(batch.sourceKey());
        Set<Long> invoiceIds = new HashSet<>();
        BigDecimal total = ZERO;
        for (ExecutablePaymentBatchLine line : batch.lines()) {
            ExecutablePaymentBatchLine current = reservedProposalSnapshot(actor, batch.entityId(),
                    line.paymentProposalId(), batch.currency(), reservationReference);
            if (!sameSourceLine(line, current)) {
                throw new IllegalArgumentException("Payment proposal source changed after batch creation.");
            }
            for (Long invoiceId : current.invoiceIds()) {
                if (!invoiceIds.add(invoiceId)) {
                    throw new IllegalArgumentException(
                            "An invoice cannot appear in more than one batch proposal.");
                }
            }
            total = moneyExact(total.add(current.amount()), "executable batch total");
        }
        if (total.compareTo(batch.totalAmount()) != 0) {
            throw new IllegalArgumentException("Executable batch total differs from its source proposals.");
        }
    }

    private boolean sameExecutableBatchPayload(ExecutablePaymentBatch batch, String reference,
                                                LocalDate paymentDate, List<Long> proposalIds) {
        return batch.reference().equals(reference) && batch.paymentDate().equals(paymentDate)
                && batch.lines().stream().map(ExecutablePaymentBatchLine::paymentProposalId)
                .toList().equals(proposalIds);
    }

    private List<Long> executableProposalIds(List<Long> proposalIds) {
        if (proposalIds == null || proposalIds.isEmpty() || proposalIds.size() > 50) {
            throw new IllegalArgumentException("An executable batch must contain 1–50 proposals.");
        }
        Set<Long> unique = new HashSet<>();
        for (Long proposalId : proposalIds) {
            if (proposalId == null || proposalId < 1 || !unique.add(proposalId)) {
                throw new IllegalArgumentException("Executable batch proposal IDs must be positive and distinct.");
            }
        }
        return unique.stream().sorted().toList();
    }

    private List<Long> sortedIds(List<Long> ids) {
        if (ids == null || ids.stream().anyMatch(id -> id == null || id < 1)) {
            throw new IllegalArgumentException("Identifiers must be positive.");
        }
        return ids.stream().sorted().toList();
    }

    private boolean sameSourceLine(ExecutablePaymentBatchLine left, ExecutablePaymentBatchLine right) {
        return left.paymentProposalId() == right.paymentProposalId()
                && left.supplierId() == right.supplierId()
                && sortedIds(left.invoiceIds()).equals(sortedIds(right.invoiceIds()))
                && left.amount().compareTo(right.amount()) == 0
                && left.currency().equals(right.currency());
    }

    private String executableReservationReference(String sourceKey) {
        return "TREASURY-PB-" + sourceKey;
    }

    private String executableCode(String value, int max, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > max || !normalized.matches("[A-Z0-9][A-Z0-9_-]*")) {
            throw new IllegalArgumentException(label + " must use a valid code of at most " + max + " characters.");
        }
        return normalized;
    }

    private List<ExecutablePaymentBatchLine> executableResultLines(
            List<ExecutablePaymentBatchLine> results, List<ExecutablePaymentBatchLine> sourceLines,
            boolean reversal) {
        if (results == null || results.size() != sourceLines.size()) {
            throw new IllegalArgumentException("Every executable batch proposal requires exactly one result.");
        }
        Map<Long, ExecutablePaymentBatchLine> byProposal = new HashMap<>();
        for (ExecutablePaymentBatchLine result : results) {
            if (result == null || result.paymentProposalId() < 1
                    || byProposal.putIfAbsent(result.paymentProposalId(), result) != null) {
                throw new IllegalArgumentException("Executable batch result proposal IDs must be distinct.");
            }
        }
        List<ExecutablePaymentBatchLine> ordered = new ArrayList<>();
        for (ExecutablePaymentBatchLine source : sourceLines) {
            ExecutablePaymentBatchLine result = byProposal.remove(source.paymentProposalId());
            if (result == null || !sameSourceLine(source, result)
                    || result.payablePaymentId() == null || result.payablePaymentId() < 1
                    || result.paymentJournalId() == null || result.paymentJournalId() < 1) {
                throw new IllegalArgumentException("Executable batch result does not match its proposal snapshot.");
            }
            if (reversal) {
                if (!Objects.equals(source.payablePaymentId(), result.payablePaymentId())
                        || !Objects.equals(source.paymentJournalId(), result.paymentJournalId())
                        || result.reversalJournalId() == null || result.reversalJournalId() < 1) {
                    throw new IllegalArgumentException("Executable batch reversal result does not match payment.");
                }
            } else if (result.reversalJournalId() != null) {
                throw new IllegalArgumentException("Execution results cannot contain reversal journals.");
            }
            ordered.add(result);
        }
        if (!byProposal.isEmpty()) {
            throw new IllegalArgumentException("Executable batch result contains an unknown proposal.");
        }
        return List.copyOf(ordered);
    }

    private boolean sameExecutableResults(List<ExecutablePaymentBatchLine> saved,
                                          List<ExecutablePaymentBatchLine> requested,
                                          boolean reversal) {
        if (saved.size() != requested.size()) {
            return false;
        }
        for (int index = 0; index < saved.size(); index++) {
            ExecutablePaymentBatchLine left = saved.get(index);
            ExecutablePaymentBatchLine right = requested.get(index);
            if (!sameSourceLine(left, right)
                    || !Objects.equals(left.payablePaymentId(), right.payablePaymentId())
                    || !Objects.equals(left.paymentJournalId(), right.paymentJournalId())
                    || (reversal && !Objects.equals(left.reversalJournalId(), right.reversalJournalId()))) {
                return false;
            }
        }
        return true;
    }

    private void verifyExecutedBatchLine(Actor actor, long entityId, ExecutablePaymentBatch batch,
                                         ExecutablePaymentBatchLine result) {
        PaymentProposal proposal = payables.paymentProposal(actor, entityId, result.paymentProposalId());
        if (proposal.status() != PaymentProposalStatus.EXECUTED
                || !Objects.equals(proposal.paymentId(), result.payablePaymentId())) {
            throw new IllegalArgumentException("Payables has no matching executed proposal result.");
        }
        Map<Long, BigDecimal> invoiceAmounts = proposalInvoiceAmounts(entityId, proposal, result);
        verifyReservation(actor, entityId, batch, result, PaymentProposalReservationStatus.CONSUMED);
        verifyInvoices(actor, entityId, result, invoiceAmounts, false);

        PayablePayment payment = payables.payment(actor, entityId, result.payablePaymentId());
        if (payment.supplierId() != result.supplierId()
                || payment.entityId() != entityId || payment.id() != result.payablePaymentId()
                || payment.status() != PayablePaymentStatus.ALLOCATED
                || payment.amount().compareTo(result.amount()) != 0
                || payment.allocatedAmount().compareTo(result.amount()) != 0
                || payment.remainingAmount().signum() != 0
                || !payment.currency().equals(result.currency())
                || !payment.paymentDate().equals(batch.paymentDate())
                || !Objects.equals(payment.journalId(), result.paymentJournalId())
                || !sameAmounts(invoiceAmounts, paymentAllocationAmounts(payment.allocations()))) {
            throw new IllegalArgumentException("Payables payment or allocations do not match the proposal result.");
        }
        JournalEntry journal = accounting.journal(actor, entityId, result.paymentJournalId());
        if (journal.entityId() != entityId || journal.status() != JournalStatus.POSTED
                || journal.id() != result.paymentJournalId()
                || !journal.journalDate().equals(batch.paymentDate())
                || !"SUPPLIER-PAYMENT".equals(journal.sourceType())
                || !payment.reference().equals(journal.sourceReference())) {
            throw new IllegalArgumentException("Payables payment journal is not a matching posted entry.");
        }
    }

    private void verifyReversedBatchLine(Actor actor, long entityId, ExecutablePaymentBatch batch,
                                         ExecutablePaymentBatchLine result, LocalDate reversalDate,
                                         String reason) {
        PaymentProposal proposal = payables.paymentProposal(actor, entityId, result.paymentProposalId());
        if (proposal.status() != PaymentProposalStatus.REVERSED
                || !Objects.equals(proposal.paymentId(), result.payablePaymentId())) {
            throw new IllegalArgumentException("Payables has no matching reversed proposal result.");
        }
        Map<Long, BigDecimal> invoiceAmounts = proposalInvoiceAmounts(entityId, proposal, result);
        verifyReservation(actor, entityId, batch, result, PaymentProposalReservationStatus.CONSUMED);
        verifyInvoices(actor, entityId, result, invoiceAmounts, true);

        PayablePayment payment = payables.payment(actor, entityId, result.payablePaymentId());
        if (payment.supplierId() != result.supplierId()
                || payment.entityId() != entityId || payment.id() != result.payablePaymentId()
                || payment.status() != PayablePaymentStatus.ALLOCATED
                || payment.amount().compareTo(result.amount()) != 0
                || !payment.currency().equals(result.currency())
                || !payment.paymentDate().equals(batch.paymentDate())
                || !Objects.equals(payment.journalId(), result.paymentJournalId())
                || !sameAmounts(invoiceAmounts, paymentAllocationAmounts(payment.allocations()))) {
            throw new IllegalArgumentException("Reversed Payables payment does not match the batch snapshot.");
        }
        PayablePaymentReversal reversal = payables.paymentProposalReversal(actor, entityId,
                        result.paymentProposalId())
                .orElseThrow(() -> new IllegalArgumentException("Payables reversal evidence is missing."));
        String payablesReference = "PB-REV-" + result.paymentProposalId();
        if (reversal.payablePaymentId() != result.payablePaymentId()
                || reversal.originalJournalId() != result.paymentJournalId()
                || reversal.reversalJournalId() != result.reversalJournalId()
                || !reversal.reversalDate().equals(reversalDate)
                || !reversal.reference().equals(payablesReference)
                || reversal.entityId() != entityId || reversal.proposalId() != result.paymentProposalId()
                || !reversal.reason().equals(reason)
                || !sameAmounts(invoiceAmounts, allocationReversalAmounts(reversal))) {
            throw new IllegalArgumentException("Payables reversal evidence does not match the batch request.");
        }
        JournalEntry originalJournal = accounting.journal(actor, entityId, result.paymentJournalId());
        JournalEntry reversalJournal = accounting.journal(actor, entityId, result.reversalJournalId());
        if (originalJournal.id() != result.paymentJournalId() || originalJournal.entityId() != entityId
                || originalJournal.status() != JournalStatus.REVERSED
                || !Objects.equals(originalJournal.reversedById(), result.reversalJournalId())
                || reversalJournal.entityId() != entityId
                || reversalJournal.id() != result.reversalJournalId()
                || reversalJournal.status() != JournalStatus.POSTED
                || !Objects.equals(reversalJournal.reversalOfId(), result.paymentJournalId())
                || !reversalJournal.journalDate().equals(reversalDate)
                || !reversalJournal.reference().equals(payablesReference)
                || !"REVERSAL".equals(reversalJournal.sourceType())
                || !("JOURNAL-" + result.paymentJournalId()).equals(reversalJournal.sourceReference())) {
            throw new IllegalArgumentException("Accounting reversal journal does not match Payables evidence.");
        }
    }

    private Map<Long, BigDecimal> proposalInvoiceAmounts(long entityId, PaymentProposal proposal,
                                                         ExecutablePaymentBatchLine source) {
        if (proposal.entityId() != entityId || !proposal.currency().equals(source.currency())) {
            throw new IllegalArgumentException("Payment proposal does not match the batch entity or currency.");
        }
        Map<Long, BigDecimal> amounts = new TreeMap<>();
        Set<Long> suppliers = new HashSet<>();
        BigDecimal total = ZERO;
        for (PaymentProposalLine line : proposal.lines()) {
            BigDecimal amount = positiveMoney(line.amount(), "proposal invoice amount");
            if (amounts.putIfAbsent(line.invoiceId(), amount) != null) {
                throw new IllegalArgumentException("Payment proposal contains a duplicate invoice.");
            }
            suppliers.add(line.supplierId());
            total = moneyExact(total.add(amount), "proposal total");
        }
        if (proposal.lines().isEmpty() || suppliers.size() != 1
                || suppliers.iterator().next() != source.supplierId()
                || (proposal.supplierId() != null && proposal.supplierId() != source.supplierId())
                || !List.copyOf(amounts.keySet()).equals(sortedIds(source.invoiceIds()))
                || total.compareTo(source.amount()) != 0
                || positiveMoney(proposal.totalAmount(), "proposal total").compareTo(source.amount()) != 0) {
            throw new IllegalArgumentException("Payment proposal lines differ from the batch source snapshot.");
        }
        return amounts;
    }

    private void verifyReservation(Actor actor, long entityId, ExecutablePaymentBatch batch,
                                   ExecutablePaymentBatchLine source,
                                   PaymentProposalReservationStatus expectedStatus) {
        PaymentProposalReservation reservation = payables.paymentProposalReservation(actor, entityId,
                        source.paymentProposalId())
                .orElseThrow(() -> new IllegalArgumentException("Payables proposal reservation is missing."));
        if (reservation.entityId() != entityId || reservation.proposalId() != source.paymentProposalId()
                || reservation.status() != expectedStatus
                || !reservation.reservationReference().equals(executableReservationReference(batch.sourceKey()))
                || !sortedIds(reservation.invoiceIds()).equals(sortedIds(source.invoiceIds()))) {
            throw new IllegalArgumentException("Payables reservation does not match the batch result.");
        }
    }

    private void verifyInvoices(Actor actor, long entityId, ExecutablePaymentBatchLine source,
                                Map<Long, BigDecimal> invoiceAmounts, boolean reopenedAfterReversal) {
        for (Map.Entry<Long, BigDecimal> entry : invoiceAmounts.entrySet()) {
            PayableInvoice invoice = payables.invoice(actor, entityId, entry.getKey());
            BigDecimal expectedBalance = reopenedAfterReversal ? entry.getValue() : ZERO;
            if (invoice.status() != PayableInvoiceStatus.POSTED || invoice.disputed()
                    || invoice.supplierId() != source.supplierId()
                    || !invoice.currency().equals(source.currency())
                    || invoice.openBalance().compareTo(expectedBalance) != 0) {
                throw new IllegalArgumentException("Payables invoice state does not match the payment result.");
            }
        }
    }

    private Map<Long, BigDecimal> paymentAllocationAmounts(List<PayablePaymentAllocation> allocations) {
        Map<Long, BigDecimal> amounts = new TreeMap<>();
        for (PayablePaymentAllocation allocation : allocations) {
            BigDecimal amount = positiveMoney(allocation.amount(), "payment allocation amount");
            if (amounts.putIfAbsent(allocation.invoiceId(), amount) != null) {
                throw new IllegalArgumentException("Payables payment contains duplicate invoice allocations.");
            }
        }
        return amounts;
    }

    private Map<Long, BigDecimal> allocationReversalAmounts(PayablePaymentReversal reversal) {
        Map<Long, BigDecimal> amounts = new TreeMap<>();
        for (var allocation : reversal.allocationReversals()) {
            BigDecimal amount = positiveMoney(allocation.amount(), "payment allocation reversal amount");
            if (amounts.putIfAbsent(allocation.invoiceId(), amount) != null) {
                throw new IllegalArgumentException("Payables reversal contains duplicate invoice allocations.");
            }
        }
        return amounts;
    }

    private boolean sameAmounts(Map<Long, BigDecimal> left, Map<Long, BigDecimal> right) {
        if (!left.keySet().equals(right.keySet())) {
            return false;
        }
        for (Long key : left.keySet()) {
            if (left.get(key).compareTo(right.get(key)) != 0) {
                return false;
            }
        }
        return true;
    }

    private boolean hasActivePaymentMatch(long entityId, long paymentId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM treasury_match_link l "
                + "JOIN treasury_match_group g ON g.entity_id = l.entity_id AND g.id = l.match_group_id "
                + "WHERE l.entity_id = ? AND l.target_type = 'PAYABLE_PAYMENT' AND l.target_id = ? "
                + "AND g.status = 'ACTIVE'", Integer.class, entityId, paymentId);
        return count != null && count > 0;
    }

    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column) == null ? null : rs.getLong(column);
    }

    private Instant instantOrNull(ResultSet rs, String column) throws SQLException {
        java.sql.Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private ExecutablePaymentBatch findExecutablePaymentBatchBySourceKey(long entityId, String sourceKey) {
        List<Long> ids = jdbc.query("SELECT id FROM treasury_executable_payment_batch "
                        + "WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, sourceKey);
        return ids.isEmpty() ? null : loadExecutablePaymentBatch(entityId, ids.getFirst());
    }

    private boolean hasExecutableBatchReference(long entityId, String reference) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM treasury_executable_payment_batch "
                + "WHERE entity_id = ? AND reference = ?", Integer.class, entityId, reference);
        return count != null && count > 0;
    }

    private boolean hasReversalReference(long entityId, String reference) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM treasury_executable_payment_batch "
                + "WHERE entity_id = ? AND reversal_reference = ?", Integer.class, entityId, reference);
        return count != null && count > 0;
    }

    private void appendExecutableBatchHistory(long entityId, long batchId,
                                              ExecutablePaymentBatchStatus fromStatus,
                                              ExecutablePaymentBatchStatus toStatus,
                                              Actor actor, String reason) {
        jdbc.update("INSERT INTO treasury_executable_payment_batch_history (entity_id, batch_id, "
                        + "from_status, to_status, changed_by, reason) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, batchId, fromStatus == null ? null : fromStatus.name(), toStatus.name(),
                actor.id(), reason);
    }

    private void requireOneExecutableBatchChange(int changed, String message) {
        if (changed != 1) {
            throw new IllegalArgumentException(message);
        }
    }

    private List<ParsedLine> parseCsv(String csvContent, String bankCurrency) {
        CsvParseResult result = parseCsvCollecting(csvContent, bankCurrency);
        if (!result.problems().isEmpty()) {
            throw new IllegalArgumentException(result.problems().getFirst());
        }
        return result.lines();
    }

    /**
     * Shared CSV validation for import (strict) and preview (collects problems).
     * Does not check entity-scoped duplicate externalIds against the database.
     */
    private CsvParseResult parseCsvCollecting(String csvContent, String bankCurrency) {
        List<String> problems = new ArrayList<>();
        List<ParsedLine> lines = new ArrayList<>();
        String[] rows = csvContent.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        if (rows.length < 2) {
            problems.add("CSV must include a header and at least one data row.");
            return new CsvParseResult(lines, problems);
        }
        String header = rows[0].trim().toLowerCase(Locale.ROOT);
        if (!header.equals("bookingdate,valuedate,amount,currency,counterparty,reference,externalid")) {
            problems.add(
                    "CSV header must be bookingDate,valueDate,amount,currency,counterparty,reference,externalId");
            return new CsvParseResult(lines, problems);
        }
        Set<String> externalIds = new HashSet<>();
        for (int i = 1; i < rows.length; i++) {
            String raw = rows[i].trim();
            if (raw.isEmpty()) {
                continue;
            }
            String[] cols = raw.split(",", -1);
            if (cols.length != 7) {
                problems.add("CSV row " + (i + 1) + " must have 7 columns.");
                continue;
            }
            try {
                LocalDate booking = LocalDate.parse(cols[0].trim());
                LocalDate value = LocalDate.parse(cols[1].trim());
                BigDecimal amount = moneyExact(new BigDecimal(cols[2].trim()), "CSV amount");
                String currency = currencyCode(cols[3].trim());
                if (!currency.equals(bankCurrency)) {
                    problems.add("CSV currency " + currency + " must match bank account "
                            + bankCurrency + ".");
                }
                String counterparty = text(cols[4].trim(), 160, "counterparty");
                String reference = text(cols[5].trim(), 160, "line reference");
                String externalId = code(cols[6].trim(), 80, "externalId");
                if (!externalIds.add(externalId)) {
                    problems.add("Duplicate externalId in CSV: " + externalId);
                    continue;
                }
                lines.add(new ParsedLine(booking, value, amount, currency, counterparty, reference,
                        externalId));
            } catch (RuntimeException ex) {
                problems.add("CSV row " + (i + 1) + ": " + ex.getMessage());
            }
        }
        if (lines.isEmpty() && problems.isEmpty()) {
            problems.add("CSV contains no data rows.");
        }
        return new CsvParseResult(lines, problems);
    }

    private void validateTargetSign(StatementLine line, MatchTargetType type) {
        boolean inflow = line.amount().signum() > 0;
        boolean expectsInflow = type == MatchTargetType.RECEIVABLE_PAYMENT
                || type == MatchTargetType.TRANSFER_IN;
        if (inflow != expectsInflow) {
            throw new IllegalArgumentException(
                    "Target type " + type + " does not match statement line sign.");
        }
    }

    private BigDecimal openTargetAmount(Actor actor, long entityId, MatchTargetType type, long targetId) {
        return switch (type) {
            case RECEIVABLE_PAYMENT -> {
                ReceivablePayment payment = receivables.payment(actor, entityId, targetId);
                yield unmatchedTargetAmount(entityId, type, targetId, payment.amount());
            }
            case RECEIVABLE_REFUND -> {
                ReceivableAllocatedPaymentRefund refund = receivables.allocatedPaymentRefund(
                        actor, entityId, targetId);
                yield unmatchedTargetAmount(entityId, type, targetId, refund.amount());
            }
            case PAYABLE_PAYMENT -> {
                PayablePayment payment = payables.payment(actor, entityId, targetId);
                yield unmatchedTargetAmount(entityId, type, targetId, payment.amount());
            }
            case BANK_CHARGE -> {
                BankCharge charge = loadCharge(entityId, targetId);
                yield money(charge.amount().subtract(charge.matchedAmount()));
            }
            case TRANSFER_OUT -> {
                BankTransfer transfer = loadTransfer(entityId, targetId);
                yield unmatchedTargetAmount(entityId, type, targetId, transfer.fromAmount());
            }
            case TRANSFER_IN -> {
                BankTransfer transfer = loadTransfer(entityId, targetId);
                yield unmatchedTargetAmount(entityId, type, targetId, transfer.toAmount());
            }
        };
    }

    private ReceivableAllocatedPaymentRefund lockRefundJournals(Actor actor, long entityId, long refundId) {
        ReceivableAllocatedPaymentRefund refund = receivables.allocatedPaymentRefund(actor, entityId, refundId);
        if (refund.entityId() != entityId) {
            throw new IllegalArgumentException("Allocated payment refund not found in this entity.");
        }
        List<Long> journalIds = new ArrayList<>(List.of(refund.creditJournalId(), refund.refundJournalId()));
        if (journalIds.getFirst() < 1 || journalIds.getLast() < 1
                || journalIds.getFirst().equals(journalIds.getLast())) {
            throw new IllegalArgumentException("Allocated payment refund has invalid linked journal evidence.");
        }
        journalIds.sort(Long::compareTo);
        for (long journalId : journalIds) {
            accounting.lockPostedSourceJournal(actor, entityId, journalId);
        }
        return refund;
    }

    private boolean refundJournalsCurrent(Actor actor, long entityId, ReceivableAllocatedPaymentRefund refund) {
        if (refund.entityId() != entityId || refund.creditJournalId() < 1 || refund.refundJournalId() < 1
                || refund.creditJournalId() == refund.refundJournalId()) {
            return false;
        }
        List<Long> sourceIds = List.of(refund.creditJournalId(), refund.refundJournalId());
        List<JournalEntry> journals = accounting.journalsWithReversals(actor, entityId, sourceIds);
        Map<Long, JournalEntry> byId = new HashMap<>();
        for (JournalEntry journal : journals) {
            byId.put(journal.id(), journal);
        }
        for (long sourceId : sourceIds) {
            JournalEntry source = byId.get(sourceId);
            if (source == null || source.status() != JournalStatus.POSTED
                    || source.reversalOfId() != null || source.reversedById() != null) {
                return false;
            }
            if (journals.stream().anyMatch(journal -> !sourceIds.contains(journal.id())
                    && Objects.equals(journal.reversalOfId(), sourceId))) {
                return false;
            }
        }
        return true;
    }

    private void requireSameCurrency(StatementLine line, String currency) {
        if (!line.currency().equals(currency)) {
            throw new IllegalArgumentException("Allocated refund currency must match the statement line currency.");
        }
    }

    private BigDecimal unmatchedTargetAmount(long entityId, MatchTargetType type, long targetId,
                                             BigDecimal gross) {
        BigDecimal matched = jdbc.query(
                "SELECT COALESCE(SUM(l.amount), 0) FROM treasury_match_link l "
                        + "JOIN treasury_match_group g ON g.entity_id = l.entity_id "
                        + "AND g.id = l.match_group_id "
                        + "WHERE l.entity_id = ? AND l.target_type = ? AND l.target_id = ? "
                        + "AND g.status = 'ACTIVE'",
                rs -> rs.next() ? money(rs.getBigDecimal(1)) : ZERO,
                entityId, type.name(), targetId);
        return money(gross.subtract(matched == null ? ZERO : matched));
    }

    private void applyTargetMatch(long entityId, MatchTargetType type, long targetId, BigDecimal amount) {
        if (type == MatchTargetType.BANK_CHARGE) {
            BankCharge charge = loadCharge(entityId, targetId);
            BigDecimal matched = money(charge.matchedAmount().add(amount));
            String status = matched.compareTo(charge.amount()) == 0 ? "MATCHED" : "OPEN";
            jdbc.update("UPDATE treasury_bank_charge SET matched_amount = ?, status = ? "
                            + "WHERE entity_id = ? AND id = ?",
                    matched, status, entityId, targetId);
        }
    }

    private void reverseTargetMatch(long entityId, MatchTargetType type, long targetId, BigDecimal amount) {
        if (type == MatchTargetType.BANK_CHARGE) {
            BankCharge charge = loadCharge(entityId, targetId);
            BigDecimal matched = money(charge.matchedAmount().subtract(amount));
            if (matched.signum() < 0) {
                throw new IllegalStateException("Bank charge matched amount underflow.");
            }
            jdbc.update("UPDATE treasury_bank_charge SET matched_amount = ?, status = 'OPEN' "
                            + "WHERE entity_id = ? AND id = ?",
                    matched, entityId, targetId);
        }
    }

    private void applyLineMatch(long entityId, long lineId, BigDecimal previousMatched,
                                BigDecimal add, BigDecimal lineAmount) {
        BigDecimal matched = money(previousMatched.add(add));
        BigDecimal abs = lineAmount.abs();
        String status;
        if (matched.compareTo(ZERO) == 0) {
            status = "UNMATCHED";
        } else if (matched.compareTo(abs) == 0) {
            status = "MATCHED";
        } else {
            status = "PARTIALLY_MATCHED";
        }
        jdbc.update("UPDATE treasury_statement_line SET matched_amount = ?, status = ? "
                        + "WHERE entity_id = ? AND id = ?",
                matched, status, entityId, lineId);
    }

    private void reverseLineMatch(long entityId, long lineId, BigDecimal subtract) {
        StatementLine line = loadLine(entityId, lineId);
        BigDecimal matched = money(line.matchedAmount().subtract(subtract));
        if (matched.signum() < 0) {
            throw new IllegalStateException("Statement line matched amount underflow.");
        }
        applyLineMatch(entityId, lineId, ZERO, matched, line.amount());
    }

    private BigDecimal unmatchedRemainder(StatementLine line) {
        return money(line.amount().abs().subtract(line.matchedAmount()));
    }

    private BigDecimal latestStatementClosings(long entityId) {
        return jdbc.query(
                "SELECT SUM(closing_balance) FROM ("
                        + "SELECT s.closing_balance FROM treasury_statement s "
                        + "WHERE s.entity_id = ? AND s.id = ("
                        + "SELECT s2.id FROM treasury_statement s2 "
                        + "WHERE s2.entity_id = s.entity_id AND s2.bank_account_id = s.bank_account_id "
                        + "ORDER BY s2.statement_date DESC, s2.id DESC LIMIT 1)"
                        + " AND EXISTS (SELECT 1 FROM treasury_bank_account b "
                        + "WHERE b.entity_id = s.entity_id AND b.id = s.bank_account_id AND b.active = TRUE)"
                        + ")",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    BigDecimal closing = rs.getBigDecimal(1);
                    return closing == null ? null : money(closing);
                }, entityId);
    }

    private BigDecimal latestClosingOnOrBefore(long entityId, long bankAccountId, LocalDate asOf) {
        BigDecimal value = jdbc.query(
                "SELECT closing_balance FROM treasury_statement WHERE entity_id = ? "
                        + "AND bank_account_id = ? AND statement_date <= ? "
                        + "ORDER BY statement_date DESC, id DESC LIMIT 1",
                rs -> rs.next() ? money(rs.getBigDecimal(1)) : ZERO,
                entityId, bankAccountId, asOf);
        return value == null ? ZERO : value;
    }

    /**
     * Signed mapped-CASH book balance: trial-balance debit minus credit.
     * A credit balance (overdraft) is therefore negative, not omitted as zero.
     */
    private BigDecimal cashBookBalance(Actor actor, long entityId, LocalDate asOf) {
        AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
        return accounting.trialBalance(actor, entityId, asOf).stream()
                .filter(row -> row.accountId() == cash.id())
                .map(row -> money(row.debitBalance().subtract(row.creditBalance())))
                .findFirst()
                .orElse(ZERO);
    }

    private List<BankTransfer> openTransfers(long entityId) {
        return jdbc.query("SELECT * FROM treasury_transfer WHERE entity_id = ? ORDER BY id",
                (rs, row) -> mapTransfer(rs), entityId);
    }

    private List<BankCharge> openCharges(long entityId, long bankAccountId) {
        return jdbc.query(
                "SELECT * FROM treasury_bank_charge WHERE entity_id = ? AND bank_account_id = ? "
                        + "AND status = 'OPEN' ORDER BY id",
                (rs, row) -> mapCharge(rs), entityId, bankAccountId);
    }

    private BankAccount loadBankAccount(long entityId, long bankAccountId) {
        List<BankAccount> rows = jdbc.query(
                "SELECT * FROM treasury_bank_account WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapBankAccount(rs), entityId, bankAccountId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Bank account not found.");
        }
        return rows.getFirst();
    }

    private BankStatement loadStatement(long entityId, long statementId) {
        List<BankStatement> headers = jdbc.query(
                "SELECT s.*, b.code AS bank_code FROM treasury_statement s "
                        + "JOIN treasury_bank_account b ON b.entity_id = s.entity_id "
                        + "AND b.id = s.bank_account_id WHERE s.entity_id = ? AND s.id = ?",
                (rs, row) -> mapStatementHeader(rs), entityId, statementId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Statement not found.");
        }
        List<StatementLine> lines = jdbc.query(
                "SELECT * FROM treasury_statement_line WHERE entity_id = ? AND statement_id = ? "
                        + "ORDER BY line_number",
                (rs, row) -> mapLine(rs), entityId, statementId);
        BankStatement header = headers.getFirst();
        return new BankStatement(header.id(), header.entityId(), header.bankAccountId(),
                header.bankAccountCode(), header.statementReference(), header.sourceKey(),
                header.statementDate(), header.openingBalance(), header.closingBalance(),
                header.status(), header.lineCount(), header.createdAt(), lines);
    }

    private StatementLine loadLine(long entityId, long lineId) {
        List<StatementLine> rows = jdbc.query(
                "SELECT * FROM treasury_statement_line WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapLine(rs), entityId, lineId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Statement line not found.");
        }
        return rows.getFirst();
    }

    private StatementLine loadLineForUpdate(long entityId, long lineId) {
        List<StatementLine> rows = jdbc.query(
                "SELECT * FROM treasury_statement_line WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> mapLine(rs), entityId, lineId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Statement line not found.");
        }
        return rows.getFirst();
    }

    private BankCharge loadCharge(long entityId, long chargeId) {
        List<BankCharge> rows = jdbc.query(
                "SELECT * FROM treasury_bank_charge WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapCharge(rs), entityId, chargeId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Bank charge not found.");
        }
        return rows.getFirst();
    }

    private BankTransfer loadTransfer(long entityId, long transferId) {
        List<BankTransfer> rows = jdbc.query(
                "SELECT * FROM treasury_transfer WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapTransfer(rs), entityId, transferId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Transfer not found.");
        }
        return rows.getFirst();
    }

    private BankAccount mapBankAccount(ResultSet rs) throws SQLException {
        return new BankAccount(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"),
                rs.getString("name"), rs.getString("currency"), rs.getString("iban_simulated"),
                rs.getBoolean("active"), money(rs.getBigDecimal("book_balance")),
                rs.getTimestamp("created_at").toInstant());
    }

    private BankStatement mapStatementHeader(ResultSet rs) throws SQLException {
        return new BankStatement(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("bank_account_id"), rs.getString("bank_code"),
                rs.getString("statement_reference"), rs.getString("source_key"),
                rs.getDate("statement_date").toLocalDate(), money(rs.getBigDecimal("opening_balance")),
                money(rs.getBigDecimal("closing_balance")),
                StatementStatus.valueOf(rs.getString("status")), rs.getInt("line_count"),
                rs.getTimestamp("created_at").toInstant(), List.of());
    }

    private StatementLine mapLine(ResultSet rs) throws SQLException {
        return new StatementLine(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("statement_id"),
                rs.getLong("bank_account_id"), rs.getInt("line_number"),
                rs.getDate("booking_date").toLocalDate(), rs.getDate("value_date").toLocalDate(),
                money(rs.getBigDecimal("amount")), rs.getString("currency"),
                rs.getString("counterparty"), rs.getString("reference"), rs.getString("external_id"),
                StatementLineStatus.valueOf(rs.getString("status")),
                money(rs.getBigDecimal("matched_amount")));
    }

    private BankCharge mapCharge(ResultSet rs) throws SQLException {
        return new BankCharge(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("bank_account_id"),
                rs.getString("reference"), rs.getString("source_key"), money(rs.getBigDecimal("amount")),
                rs.getString("currency"), rs.getDate("charge_date").toLocalDate(),
                rs.getLong("journal_id"), money(rs.getBigDecimal("matched_amount")),
                BankChargeStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant());
    }

    private BankTransfer mapTransfer(ResultSet rs) throws SQLException {
        Long journal = rs.getObject("fx_journal_id") == null ? null : rs.getLong("fx_journal_id");
        return new BankTransfer(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("source_key"), rs.getLong("from_bank_account_id"),
                rs.getLong("to_bank_account_id"), money(rs.getBigDecimal("from_amount")),
                money(rs.getBigDecimal("to_amount")), rs.getString("from_currency"),
                rs.getString("to_currency"), money(rs.getBigDecimal("functional_from")),
                money(rs.getBigDecimal("functional_to")), money(rs.getBigDecimal("fx_difference")),
                journal, rs.getDate("transfer_date").toLocalDate(),
                rs.getTimestamp("created_at").toInstant());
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
            throw new SecurityException("Only administrators may change treasury records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        List<Long> ids = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
    }

    private void lockBankAccount(long entityId, long bankAccountId) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM treasury_bank_account WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, bankAccountId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Bank account not found.");
        }
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private String bankChargePayload(String reference, long bankAccountId, BigDecimal amount,
                                     String currency, LocalDate chargeDate) {
        return payloadHash("BANK_CHARGE|" + reference + "|" + bankAccountId + "|" + amount.toPlainString()
                + "|" + currency + "|" + chargeDate);
    }

    private String transferPayload(String reference, long fromBankAccountId, long toBankAccountId,
                                   BigDecimal fromAmount, BigDecimal toAmount, String fromCurrency,
                                   String toCurrency, BigDecimal functionalFrom, BigDecimal functionalTo,
                                   LocalDate transferDate) {
        return payloadHash("TRANSFER|" + reference + "|" + fromBankAccountId + "|" + toBankAccountId
                + "|" + fromAmount.toPlainString() + "|" + toAmount.toPlainString() + "|" + fromCurrency
                + "|" + toCurrency + "|" + functionalFrom.toPlainString() + "|"
                + functionalTo.toPlainString() + "|" + transferDate);
    }

    private String paymentBatchPayload(String reference, List<Long> payablePaymentIds) {
        return payloadHash("PAYMENT_BATCH|" + reference + "|"
                + payablePaymentIds.stream().sorted().toList());
    }

    private String payloadHash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", ex);
        }
    }

    private long insertId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Insert did not return a generated identifier.");
        }
        return key.longValue();
    }

    private static boolean refContains(String haystackLower, String needle) {
        return needle != null && !needle.isBlank()
                && haystackLower.contains(needle.toLowerCase(Locale.ROOT));
    }

    private static boolean withinDate(LocalDate value, LocalDate from, LocalDate to) {
        return !value.isBefore(from) && !value.isAfter(to);
    }

    private static String code(String value, int max, String label) {
        if (value == null || value.isBlank() || value.length() > max) {
            throw new IllegalArgumentException(label + " is required (max " + max + ").");
        }
        return value.trim();
    }

    private static String text(String value, int max, String label) {
        if (value == null || value.isBlank() || value.length() > max) {
            throw new IllegalArgumentException(label + " is required (max " + max + ").");
        }
        return value.trim();
    }

    private static String currencyCode(String currency) {
        if (currency == null || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code.");
        }
        return currency;
    }

    private static LocalDate requiredDate(LocalDate date, String label) {
        if (date == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return date;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal moneyExact(BigDecimal value, String label) {
        if (value == null || value.scale() > 2) {
            throw new IllegalArgumentException(label + " must have at most 2 decimals.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal positiveMoney(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0 || value.scale() > 2) {
            throw new IllegalArgumentException(label + " must be a positive amount with at most 2 decimals.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String like(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return "%" + text.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static int boundPage(int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be >= 0.");
        }
        return page;
    }

    private static int boundSize(int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("Page size must be 1–" + MAX_SIZE + ".");
        }
        return size;
    }

    private record ParsedLine(LocalDate bookingDate, LocalDate valueDate, BigDecimal amount,
                              String currency, String counterparty, String reference,
                              String externalId) {}

    private record CsvParseResult(List<ParsedLine> lines, List<String> problems) {}

    private record MatchLinkRow(long statementLineId, MatchTargetType targetType, long targetId,
                                BigDecimal amount) {}
}
