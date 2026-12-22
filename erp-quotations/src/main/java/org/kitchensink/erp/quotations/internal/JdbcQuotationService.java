// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingQuoteLine;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteResult;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.Quotation;
import org.kitchensink.erp.quotations.api.QuotationAlternative;
import org.kitchensink.erp.quotations.api.QuotationConversion;
import org.kitchensink.erp.quotations.api.QuotationConversionLine;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationHistory;
import org.kitchensink.erp.quotations.api.QuotationLine;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationPage;
import org.kitchensink.erp.quotations.api.QuotationPolicy;
import org.kitchensink.erp.quotations.api.QuotationRevision;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC-backed quote workflows with immutable revision and acceptance snapshots. */
public class JdbcQuotationService implements QuotationService {
    private static final RowMapper<QuotationLine> LINE_ROW = JdbcQuotationService::quotationLine;
    private static final RowMapper<QuotationAlternative> ALTERNATIVE_ROW = (rs, row) ->
            new QuotationAlternative(rs.getString("alternative_code"), rs.getString("alternative_name"),
                    rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount"),
                    rs.getBigDecimal("discount_percent"), rs.getBigDecimal("net_amount"),
                    rs.getBigDecimal("tax_amount"), rs.getBigDecimal("required_total"),
                    rs.getBigDecimal("estimated_cost"), rs.getBigDecimal("margin_percent"));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final Clock clock;

    /** Creates the service using public neighboring-module contracts. */
    public JdbcQuotationService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                CatalogService catalog, PricingService pricing, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.clock = clock;
    }

    @Override
    public QuotationPolicy policy(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return policy(entityId);
    }

    @Override
    @Transactional
    public void configure(Actor actor, long entityId, BigDecimal discountApprovalPercent,
                          BigDecimal minimumMarginPercent) {
        authorizeWrite(actor, entityId);
        BigDecimal discountThreshold = boundedPercent(discountApprovalPercent, "discount approval percent", 0, 100);
        BigDecimal marginFloor = boundedPercent(minimumMarginPercent, "minimum margin percent", -100, 100);
        jdbc.update("MERGE INTO quotation_settings (entity_id, discount_approval_percent, "
                        + "minimum_margin_percent, updated_by, updated_at) KEY(entity_id) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, discountThreshold, marginFloor, actor.id());
        audit(actor, "Quotation approval policy updated for entity " + entityId);
    }

    @Override
    @Transactional
    public long createQuote(Actor actor, long entityId, String reference, long accountId, LocalDate validThrough,
                            long priceBookId, String countryCode, String selectedAlternative,
                            List<QuotationLineRequest> lines) {
        return createQuoteAt(actor, entityId, reference, accountId, LocalDate.now(clock), validThrough,
                priceBookId, countryCode, selectedAlternative, lines);
    }

    long createQuoteAsOf(Actor actor, long entityId, String reference, long accountId,
                         LocalDate createdOn, LocalDate validThrough, long priceBookId,
                         String countryCode, String selectedAlternative,
                         List<QuotationLineRequest> lines) {
        return createQuoteAt(actor, entityId, reference, accountId, createdOn, validThrough,
                priceBookId, countryCode, selectedAlternative, lines);
    }

    private long createQuoteAt(Actor actor, long entityId, String reference, long accountId,
                               LocalDate businessDate, LocalDate validThrough, long priceBookId,
                               String countryCode, String selectedAlternative,
                               List<QuotationLineRequest> lines) {
        authorizeWrite(actor, entityId);
        requireCurrentOrPastBusinessDate(businessDate);
        requireValidThrough(businessDate, validThrough);
        String normalizedReference = code(reference, 40, "quotation reference");
        CrmAccount account = customer(actor, entityId, accountId);
        int revision = 1;
        try {
            long quoteId = insertId("INSERT INTO quotation_quote "
                            + "(entity_id, reference, account_id, account_name, current_revision, created_by, created_on) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedReference, account.id(), account.name(), revision, actor.id(), businessDate);
            createRevision(actor, entityId, quoteId, revision, businessDate, validThrough, priceBookId, countryCode,
                    selectedAlternative, lines, account);
            addHistory(actor, entityId, quoteId, revision, QuotationStatus.DRAFT, "Quote created.", businessDate);
            audit(actor, "Quotation created: " + normalizedReference);
            return quoteId;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Quotation reference already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public int reviseQuote(Actor actor, long entityId, long quoteId, LocalDate validThrough, long priceBookId,
                           String countryCode, String selectedAlternative, List<QuotationLineRequest> lines) {
        return reviseQuoteAt(actor, entityId, quoteId, LocalDate.now(clock), validThrough, priceBookId,
                countryCode, selectedAlternative, lines);
    }

    int reviseQuoteAsOf(Actor actor, long entityId, long quoteId, LocalDate businessDate,
                        LocalDate validThrough, long priceBookId, String countryCode,
                        String selectedAlternative, List<QuotationLineRequest> lines) {
        return reviseQuoteAt(actor, entityId, quoteId, businessDate, validThrough, priceBookId,
                countryCode, selectedAlternative, lines);
    }

    private int reviseQuoteAt(Actor actor, long entityId, long quoteId, LocalDate businessDate,
                              LocalDate validThrough, long priceBookId, String countryCode,
                              String selectedAlternative, List<QuotationLineRequest> lines) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        requireValidThrough(businessDate, validThrough);
        QuotationRevision previous = revision(actor, entityId, quoteId, header.currentRevision());
        if (previous.status() != QuotationStatus.APPROVED && previous.status() != QuotationStatus.REJECTED
                && previous.status() != QuotationStatus.EXPIRED) {
            throw new IllegalArgumentException("Only an approved, rejected or expired quote can be revised.");
        }
        CrmAccount account = customer(actor, entityId, header.accountId());
        int nextRevision = header.currentRevision() + 1;
        jdbc.update("UPDATE quotation_revision SET status = 'SUPERSEDED', changed_by = ?, "
                + "changed_at = CURRENT_TIMESTAMP WHERE entity_id = ? AND quote_id = ? AND revision_number = ?",
                actor.id(), entityId, quoteId, header.currentRevision());
        addHistory(actor, entityId, quoteId, header.currentRevision(), QuotationStatus.SUPERSEDED,
                "Superseded by revision " + nextRevision + ".", businessDate);
        jdbc.update("UPDATE quotation_quote SET current_revision = ? WHERE entity_id = ? AND id = ?",
                nextRevision, entityId, quoteId);
        createRevision(actor, entityId, quoteId, nextRevision, businessDate, validThrough, priceBookId, countryCode,
                selectedAlternative, lines, account);
        addHistory(actor, entityId, quoteId, nextRevision, QuotationStatus.DRAFT, "Revision created.", businessDate);
        audit(actor, "Quotation revised: " + header.reference() + " revision " + nextRevision);
        return nextRevision;
    }

    @Override
    public Quotation quote(Actor actor, long entityId, long quoteId) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT q.id, q.entity_id, q.reference, q.account_id, q.account_name, "
                        + "q.current_revision, CASE WHEN c.quote_id IS NULL THEN r.status ELSE 'CANCELLED' END AS status, "
                        + "q.created_at, q.created_on FROM quotation_quote q JOIN quotation_revision r "
                        + "ON r.entity_id = q.entity_id AND r.quote_id = q.id "
                        + "AND r.revision_number = q.current_revision LEFT JOIN quotation_cancellation c "
                        + "ON c.entity_id = q.entity_id AND c.quote_id = q.id "
                        + "AND c.revision_number = q.current_revision WHERE q.entity_id = ? AND q.id = ?",
                (rs, row) -> new Quotation(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                        rs.getLong("account_id"), rs.getString("account_name"), rs.getInt("current_revision"),
                        QuotationStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
                        nullableDate(rs, "created_on")),
                entityId, quoteId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found."));
    }

    @Override
    public QuotationRevision revision(Actor actor, long entityId, long quoteId, int revisionNumber) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT r.*, CASE WHEN c.quote_id IS NULL THEN r.status ELSE 'CANCELLED' END "
                        + "AS effective_status FROM quotation_revision r LEFT JOIN quotation_cancellation c "
                        + "ON c.entity_id = r.entity_id AND c.quote_id = r.quote_id "
                        + "AND c.revision_number = r.revision_number WHERE r.entity_id = ? "
                        + "AND r.quote_id = ? AND r.revision_number = ?",
                (rs, row) -> revisionRow(rs), entityId, quoteId, revisionNumber).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quotation revision not found."));
    }

    @Override
    public List<QuotationLine> lines(Actor actor, long entityId, long quoteId, int revisionNumber) {
        authorizeRead(actor, entityId);
        revision(actor, entityId, quoteId, revisionNumber);
        return List.copyOf(jdbc.query("SELECT * FROM quotation_line WHERE entity_id = ? AND quote_id = ? "
                        + "AND revision_number = ? ORDER BY line_number",
                LINE_ROW, entityId, quoteId, revisionNumber));
    }

    @Override
    public List<QuotationAlternative> alternatives(Actor actor, long entityId, long quoteId, int revisionNumber) {
        authorizeRead(actor, entityId);
        revision(actor, entityId, quoteId, revisionNumber);
        return List.copyOf(jdbc.query("SELECT * FROM quotation_alternative WHERE entity_id = ? "
                        + "AND quote_id = ? AND revision_number = ? ORDER BY alternative_code",
                ALTERNATIVE_ROW, entityId, quoteId, revisionNumber));
    }

    @Override
    public List<QuotationConversionLine> acceptedLines(Actor actor, long entityId, long quoteId) {
        authorizeRead(actor, entityId);
        quote(actor, entityId, quoteId);
        return List.copyOf(jdbc.query("SELECT line_number, sku_code, quantity, unit_code, unit_price, gross_amount "
                        + "FROM quotation_acceptance_line WHERE entity_id = ? AND quote_id = ? ORDER BY line_number",
                (rs, row) -> new QuotationConversionLine(rs.getInt("line_number"), rs.getString("sku_code"),
                        rs.getBigDecimal("quantity"), rs.getString("unit_code"), rs.getBigDecimal("unit_price"),
                        rs.getBigDecimal("gross_amount")), entityId, quoteId));
    }

    @Override
    public QuotationPage<Quotation> searchQuotes(Actor actor, long entityId, String text,
                                                  QuotationStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        paging(text, page, size);
        String term = literalPattern(text);
        String statusSql = status == null ? "" : " AND (CASE WHEN EXISTS (SELECT 1 FROM quotation_cancellation c "
                + "WHERE c.entity_id = q.entity_id AND c.quote_id = q.id "
                + "AND c.revision_number = q.current_revision) THEN 'CANCELLED' ELSE r.status END) = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, term));
        if (status != null) {
            args.add(status.name());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM quotation_quote q JOIN quotation_revision r "
                        + "ON r.entity_id = q.entity_id AND r.quote_id = q.id "
                        + "AND r.revision_number = q.current_revision WHERE q.entity_id = ? "
                        + "AND LOWER(q.reference || ' ' || q.account_name) LIKE ? ESCAPE '\\'" + statusSql,
                Long.class, args.toArray());
        args.add(size);
        args.add(page * size);
        List<Long> ids = jdbc.query("SELECT q.id FROM quotation_quote q JOIN quotation_revision r "
                        + "ON r.entity_id = q.entity_id AND r.quote_id = q.id "
                        + "AND r.revision_number = q.current_revision WHERE q.entity_id = ? "
                        + "AND LOWER(q.reference || ' ' || q.account_name) LIKE ? ESCAPE '\\'" + statusSql
                        + " ORDER BY q.created_at DESC, q.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), args.toArray());
        List<Quotation> entries = ids.stream().map(id -> quote(actor, entityId, id)).toList();
        return new QuotationPage<>(entries, page, size, total == null ? 0 : total,
                (long) (page + 1) * size < (total == null ? 0 : total));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public QuotationPage<AcceptedQuotation> acceptedQuotes(Actor actor, long entityId,
                                                             Instant acceptedFromInclusive,
                                                             Instant acceptedBeforeExclusive,
                                                             int page, int size) {
        authorizeRead(actor, entityId);
        validateAcceptedQuotePage(acceptedFromInclusive, acceptedBeforeExclusive, page, size);
        String cohortTables = "FROM quotation_acceptance a JOIN quotation_quote q "
                + "ON q.entity_id = a.entity_id AND q.id = a.quote_id "
                + "JOIN quotation_revision r ON r.entity_id = a.entity_id AND r.quote_id = a.quote_id "
                + "AND r.revision_number = a.revision_number JOIN quotation_history h "
                + "ON h.entity_id = a.entity_id AND h.quote_id = a.quote_id "
                + "AND h.revision_number = a.revision_number AND h.status = ? "
                + "WHERE a.entity_id = ? AND h.changed_at >= ? AND h.changed_at < ?";
        List<Object> rangeArguments = List.of(QuotationStatus.ACCEPTED.name(), entityId,
                acceptedFromInclusive.atOffset(ZoneOffset.UTC), acceptedBeforeExclusive.atOffset(ZoneOffset.UTC));
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + cohortTables, Long.class, rangeArguments.toArray());
        List<Object> pageArguments = new ArrayList<>(rangeArguments);
        pageArguments.add(size);
        pageArguments.add((long) page * size);
        List<AcceptedQuotation> entries = jdbc.query("SELECT a.quote_id, q.reference, a.revision_number, "
                        + "h.changed_at, r.currency, a.accepted_total " + cohortTables
                        + " ORDER BY h.changed_at ASC, a.quote_id ASC LIMIT ? OFFSET ?",
                (rs, row) -> new AcceptedQuotation(rs.getLong("quote_id"), rs.getString("reference"),
                        rs.getInt("revision_number"), rs.getTimestamp("changed_at").toInstant(),
                        rs.getString("currency"), rs.getBigDecimal("accepted_total")), pageArguments.toArray());
        long matching = total == null ? 0 : total;
        return new QuotationPage<>(entries, page, size, matching, (long) (page + 1) * size < matching);
    }

    @Override
    public List<QuotationHistory> history(Actor actor, long entityId, long quoteId) {
        authorizeRead(actor, entityId);
        quote(actor, entityId, quoteId);
        return List.copyOf(jdbc.query("SELECT revision_number, status, note, changed_by, changed_at, business_date "
                        + "FROM quotation_history WHERE entity_id = ? AND quote_id = ? ORDER BY id",
                (rs, row) -> new QuotationHistory(rs.getInt("revision_number"),
                        QuotationStatus.valueOf(rs.getString("status")), rs.getString("note"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant(),
                        nullableDate(rs, "business_date")),
                entityId, quoteId));
    }

    @Override
    @Transactional
    public void submitRevision(Actor actor, long entityId, long quoteId, int revisionNumber) {
        submitRevisionAt(actor, entityId, quoteId, revisionNumber, LocalDate.now(clock));
    }

    void submitRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate) {
        submitRevisionAt(actor, entityId, quoteId, revisionNumber, businessDate);
    }

    private void submitRevisionAt(Actor actor, long entityId, long quoteId, int revisionNumber,
                                  LocalDate businessDate) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        requireCurrent(entityId, quoteId, revisionNumber);
        QuotationRevision current = revision(actor, entityId, quoteId, revisionNumber);
        if (current.status() != QuotationStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft quotation revision can be submitted.");
        }
        if (current.validThrough().isBefore(businessDate)) {
            throw new IllegalArgumentException("Quotation validity must include the submission date.");
        }
        CrmAccount account = customer(actor, entityId, quote(actor, entityId, quoteId).accountId());
        jdbc.update("UPDATE quotation_revision SET credit_status = ? WHERE entity_id = ? AND quote_id = ? "
                        + "AND revision_number = ?",
                account.creditStatus().name(), entityId, quoteId, revisionNumber);
        changeStatus(actor, entityId, quoteId, revisionNumber, QuotationStatus.SUBMITTED, "", businessDate);
    }

    @Override
    @Transactional
    public void approveRevision(Actor actor, long entityId, long quoteId, int revisionNumber, String note) {
        approveRevisionAt(actor, entityId, quoteId, revisionNumber, LocalDate.now(clock), note);
    }

    void approveRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                             LocalDate businessDate, String note) {
        approveRevisionAt(actor, entityId, quoteId, revisionNumber, businessDate, note);
    }

    private void approveRevisionAt(Actor actor, long entityId, long quoteId, int revisionNumber,
                                   LocalDate businessDate, String note) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        requireCurrent(entityId, quoteId, revisionNumber);
        QuotationRevision current = revision(actor, entityId, quoteId, revisionNumber);
        if (current.status() != QuotationStatus.SUBMITTED) {
            throw new IllegalArgumentException("Only a submitted quotation revision can be approved.");
        }
        if (current.validThrough().isBefore(businessDate)) {
            throw new IllegalArgumentException("Expired quotations cannot be approved.");
        }
        CrmAccount account = customer(actor, entityId, quote(actor, entityId, quoteId).accountId());
        if (!"APPROVED".equals(account.creditStatus().name())) {
            throw new IllegalArgumentException("CRM credit review must be APPROVED before quote approval.");
        }
        jdbc.update("UPDATE quotation_revision SET credit_status = ? WHERE entity_id = ? AND quote_id = ? "
                        + "AND revision_number = ?",
                account.creditStatus().name(), entityId, quoteId, revisionNumber);
        QuotationPolicy policy = policy(entityId);
        boolean override = current.discountPercent().compareTo(policy.discountApprovalPercent()) > 0
                || current.marginPercent().compareTo(policy.minimumMarginPercent()) < 0;
        String reason = optionalText(note, 240, "approval note");
        if (override && reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to approve a discount or margin exception.");
        }
        changeStatus(actor, entityId, quoteId, revisionNumber, QuotationStatus.APPROVED, reason, businessDate);
    }

    @Override
    @Transactional
    public void rejectRevision(Actor actor, long entityId, long quoteId, int revisionNumber, String reason) {
        rejectRevisionAt(actor, entityId, quoteId, revisionNumber, LocalDate.now(clock), reason);
    }

    void rejectRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate, String reason) {
        rejectRevisionAt(actor, entityId, quoteId, revisionNumber, businessDate, reason);
    }

    private void rejectRevisionAt(Actor actor, long entityId, long quoteId, int revisionNumber,
                                  LocalDate businessDate, String reason) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        requireCurrent(entityId, quoteId, revisionNumber);
        if (revision(actor, entityId, quoteId, revisionNumber).status() != QuotationStatus.SUBMITTED) {
            throw new IllegalArgumentException("Only a submitted quotation revision can be rejected.");
        }
        changeStatus(actor, entityId, quoteId, revisionNumber, QuotationStatus.REJECTED,
                requiredText(reason, 240, "rejection reason"), businessDate);
    }

    @Override
    @Transactional
    public void expireRevision(Actor actor, long entityId, long quoteId, int revisionNumber, LocalDate businessDate) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        requireCurrent(entityId, quoteId, revisionNumber);
        QuotationRevision current = revision(actor, entityId, quoteId, revisionNumber);
        if (current.status() != QuotationStatus.APPROVED || !businessDate.isAfter(current.validThrough())) {
            throw new IllegalArgumentException("Only an approved quote past its valid-through date can expire.");
        }
        changeStatus(actor, entityId, quoteId, revisionNumber, QuotationStatus.EXPIRED,
                "Expired on " + businessDate + ".", businessDate);
    }

    @Override
    @Transactional
    public void cancelQuote(Actor actor, long entityId, long quoteId, String reason) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        String normalizedReason = requiredText(reason, 240, "cancellation reason");
        List<Cancellation> existing = jdbc.query("SELECT revision_number, reason "
                        + "FROM quotation_cancellation WHERE entity_id = ? AND quote_id = ?",
                (rs, row) -> new Cancellation(rs.getInt("revision_number"), rs.getString("reason")), entityId, quoteId);
        if (!existing.isEmpty()) {
            Cancellation cancellation = existing.getFirst();
            if (cancellation.revisionNumber() == header.currentRevision()
                    && cancellation.reason().equals(normalizedReason)) {
                return;
            }
            throw new IllegalArgumentException("Quotation is already cancelled with a different request.");
        }
        QuotationRevision current = revision(actor, entityId, quoteId, header.currentRevision());
        LocalDate businessDate = LocalDate.now(clock);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        if (switch (current.status()) {
            case DRAFT, SUBMITTED, APPROVED, REJECTED, EXPIRED -> false;
            case ACCEPTED, CANCELLED, SUPERSEDED -> true;
        }) {
            throw new IllegalArgumentException("Only the current unaccepted quotation revision can be cancelled.");
        }
        if (current.status() == QuotationStatus.APPROVED && businessDate.isAfter(current.validThrough())) {
            throw new IllegalArgumentException("Expire the approved quotation before cancelling it.");
        }
        jdbc.update("INSERT INTO quotation_cancellation (entity_id, quote_id, revision_number, cancelled_on, "
                        + "reason, cancelled_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, quoteId, header.currentRevision(), businessDate, normalizedReason, actor.id());
        String note = "Cancelled on " + businessDate + ": " + normalizedReason;
        addHistory(actor, entityId, quoteId, header.currentRevision(), QuotationStatus.CANCELLED, note, businessDate);
        audit(actor, "Quotation cancelled: " + header.reference() + " on " + businessDate
                + ": " + normalizedReason);
    }

    @Override
    @Transactional
    public void acceptRevision(Actor actor, long entityId, long quoteId, int revisionNumber,
                               String alternativeCode, List<Integer> selectedOptionalLineNumbers) {
        acceptRevisionAt(actor, entityId, quoteId, revisionNumber, LocalDate.now(clock), alternativeCode,
                selectedOptionalLineNumbers);
    }

    void acceptRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate, String alternativeCode,
                            List<Integer> selectedOptionalLineNumbers) {
        acceptRevisionAt(actor, entityId, quoteId, revisionNumber, businessDate, alternativeCode,
                selectedOptionalLineNumbers);
    }

    private void acceptRevisionAt(Actor actor, long entityId, long quoteId, int revisionNumber,
                                  LocalDate businessDate, String alternativeCode,
                                  List<Integer> selectedOptionalLineNumbers) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        QuoteHeader header = quoteHeader(entityId, quoteId);
        validateBusinessDate(entityId, quoteId, businessDate, header.createdOn());
        requireCurrent(entityId, quoteId, revisionNumber);
        String selectedAlternative = code(alternativeCode, 30, "alternative code");
        Set<Integer> selectedOptional = selectedOptionalLineNumbers == null
                ? Set.of() : new HashSet<>(selectedOptionalLineNumbers);
        if (selectedOptional.size() != (selectedOptionalLineNumbers == null ? 0 : selectedOptionalLineNumbers.size())) {
            throw new IllegalArgumentException("Optional quotation lines must be selected only once.");
        }
        List<QuotationLine> alternativeLines = lines(actor, entityId, quoteId, revisionNumber).stream()
                .filter(line -> line.alternativeCode().equals(selectedAlternative)).toList();
        Set<Integer> optionalNumbers = alternativeLines.stream().filter(QuotationLine::optional)
                .map(QuotationLine::lineNumber).collect(java.util.stream.Collectors.toSet());
        if (alternativeLines.isEmpty() || !optionalNumbers.containsAll(selectedOptional)) {
            throw new IllegalArgumentException("Only optional lines in the selected alternative can be accepted.");
        }
        List<QuotationLine> accepted = alternativeLines.stream()
                .filter(line -> !line.optional() || selectedOptional.contains(line.lineNumber())).toList();
        List<Integer> existingAcceptance = jdbc.query("SELECT revision_number, alternative_code FROM quotation_acceptance "
                        + "WHERE entity_id = ? AND quote_id = ?",
                (rs, row) -> rs.getInt("revision_number") == revisionNumber
                                && rs.getString("alternative_code").equals(selectedAlternative)
                                ? 1 : 0,
                entityId, quoteId);
        if (!existingAcceptance.isEmpty()) {
            Set<Integer> existingLines = new HashSet<>(jdbc.query("SELECT line_number FROM quotation_acceptance_line "
                            + "WHERE entity_id = ? AND quote_id = ?",
                    (rs, row) -> rs.getInt(1), entityId, quoteId));
            Set<Integer> expectedLines = accepted.stream().map(QuotationLine::lineNumber)
                    .collect(java.util.stream.Collectors.toSet());
            if (existingAcceptance.getFirst() == 1 && existingLines.equals(expectedLines)) {
                return;
            }
            throw new IllegalArgumentException("Quotation acceptance already exists with a different payload.");
        }
        QuotationRevision revision = revision(actor, entityId, quoteId, revisionNumber);
        if (revision.status() != QuotationStatus.APPROVED) {
            throw new IllegalArgumentException("Only an approved current revision can be accepted.");
        }
        if (businessDate.isAfter(revision.validThrough())) {
            throw new IllegalArgumentException("Expired quotations cannot be accepted.");
        }
        if (!revision.selectedAlternative().equals(selectedAlternative)) {
            throw new IllegalArgumentException("Only the reviewed alternative can be accepted.");
        }
        Quotation quote = quote(actor, entityId, quoteId);
        if (!"APPROVED".equals(customer(actor, entityId, quote.accountId()).creditStatus().name())) {
            throw new IllegalArgumentException("CRM credit review must remain APPROVED at acceptance.");
        }
        BigDecimal total = accepted.stream().map(QuotationLine::grossAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        jdbc.update("INSERT INTO quotation_acceptance (entity_id, quote_id, revision_number, alternative_code, "
                        + "accepted_total, accepted_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, quoteId, revisionNumber, revision.selectedAlternative(), total, actor.id());
        for (QuotationLine line : accepted) {
            BigDecimal unitPrice = line.quantity().signum() == 0 ? BigDecimal.ZERO
                    : line.netAmount().divide(line.quantity(), 4, RoundingMode.HALF_UP);
            jdbc.update("INSERT INTO quotation_acceptance_line (entity_id, quote_id, line_number, sku_id, "
                            + "sku_code, description, quantity, unit_code, unit_price, gross_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, quoteId, line.lineNumber(), line.skuId(), line.skuCode(), line.description(),
                    line.quantity(), line.unitCode(), unitPrice, line.grossAmount());
        }
        changeStatus(actor, entityId, quoteId, revisionNumber, QuotationStatus.ACCEPTED,
                "Accepted alternative " + revision.selectedAlternative() + " for " + total + " " + revision.currency(),
                businessDate);
    }

    @Override
    @Transactional
    public QuotationConversion recordConversion(Actor actor, long entityId, long quoteId, String reference,
                                                 List<QuotationConversionLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        lockQuote(entityId, quoteId);
        quote(actor, entityId, quoteId);
        String normalizedReference = code(reference, 40, "conversion reference");
        List<NormalizedConversionLine> lines = normalizeConversionLines(requestedLines);
        List<Long> existing = jdbc.query("SELECT id FROM quotation_conversion WHERE entity_id = ? AND reference = ?",
                (rs, row) -> rs.getLong(1), entityId, normalizedReference);
        if (!existing.isEmpty()) {
            QuotationConversion previous = conversion(actor, entityId, existing.getFirst());
            if (previous.quoteId() == quoteId && sameConversionLines(previous.lines(), lines)) {
                return previous;
            }
            throw new IllegalArgumentException("Conversion reference already exists with a different payload.");
        }
        Integer accepted = jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, entityId, quoteId);
        if (accepted == null || accepted != 1) {
            throw new IllegalArgumentException("Only accepted quotes are eligible for conversion.");
        }
        Map<Integer, AcceptedLine> acceptedLines = acceptedLineMap(entityId, quoteId);
        for (NormalizedConversionLine line : lines) {
            AcceptedLine source = acceptedLines.get(line.lineNumber());
            if (source == null) {
                throw new IllegalArgumentException("Conversion line is not in the accepted quote snapshot.");
            }
            BigDecimal prior = jdbc.queryForObject("SELECT COALESCE(SUM(l.quantity), 0) "
                            + "FROM quotation_conversion_line l JOIN quotation_conversion c "
                            + "ON c.entity_id = l.entity_id AND c.id = l.conversion_id "
                            + "WHERE l.entity_id = ? AND c.quote_id = ? AND l.line_number = ?",
                    BigDecimal.class, entityId, quoteId, line.lineNumber());
            if (prior.add(line.quantity()).compareTo(source.quantity()) > 0) {
                throw new IllegalArgumentException("Conversion quantity exceeds accepted quote quantity.");
            }
        }
        long id;
        try {
            id = insertId("INSERT INTO quotation_conversion "
                            + "(entity_id, quote_id, revision_number, reference, status, created_by) "
                            + "SELECT entity_id, quote_id, revision_number, ?, 'ELIGIBLE', ? "
                            + "FROM quotation_acceptance WHERE entity_id = ? AND quote_id = ?",
                    normalizedReference, actor.id(), entityId, quoteId);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Conversion reference already exists.", ex);
        }
        for (NormalizedConversionLine line : lines) {
            AcceptedLine source = acceptedLines.get(line.lineNumber());
            BigDecimal gross = source.grossAmount().multiply(line.quantity())
                    .divide(source.quantity(), 2, RoundingMode.HALF_UP);
            jdbc.update("INSERT INTO quotation_conversion_line "
                            + "(entity_id, conversion_id, line_number, sku_code, quantity, unit_code, "
                            + "unit_price, gross_amount) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, id, line.lineNumber(), source.skuCode(), line.quantity(), source.unitCode(),
                    source.unitPrice(), gross);
        }
        audit(actor, "Quotation conversion eligibility recorded: " + normalizedReference);
        return conversion(actor, entityId, id);
    }

    @Override
    public QuotationConversion conversion(Actor actor, long entityId, long conversionId) {
        authorizeRead(actor, entityId);
        ConversionHeader header = jdbc.query("SELECT id, reference, quote_id, revision_number, status, created_at "
                        + "FROM quotation_conversion WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ConversionHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getLong("quote_id"), rs.getInt("revision_number"), rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant()), entityId, conversionId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quotation conversion not found."));
        List<QuotationConversionLine> lines = jdbc.query("SELECT line_number, sku_code, quantity, unit_code, "
                        + "unit_price, gross_amount FROM quotation_conversion_line "
                        + "WHERE entity_id = ? AND conversion_id = ? ORDER BY line_number",
                (rs, row) -> new QuotationConversionLine(rs.getInt("line_number"), rs.getString("sku_code"),
                        rs.getBigDecimal("quantity"), rs.getString("unit_code"), rs.getBigDecimal("unit_price"),
                        rs.getBigDecimal("gross_amount")), entityId, conversionId);
        return new QuotationConversion(header.id(), header.reference(), header.quoteId(), header.revisionNumber(),
                header.status(), header.createdAt(), lines);
    }

    @Override
    public List<QuotationConversion> conversions(Actor actor, long entityId, long quoteId) {
        authorizeRead(actor, entityId);
        quote(actor, entityId, quoteId);
        List<Long> ids = jdbc.query("SELECT id FROM quotation_conversion WHERE entity_id = ? AND quote_id = ? "
                        + "ORDER BY created_at, id",
                (rs, row) -> rs.getLong(1), entityId, quoteId);
        return ids.stream().map(id -> conversion(actor, entityId, id)).toList();
    }

    private void createRevision(Actor actor, long entityId, long quoteId, int revisionNumber, LocalDate businessDate,
                                LocalDate validThrough, long priceBookId, String countryCode, String selectedAlternative,
                                List<QuotationLineRequest> requests, CrmAccount account) {
        if (validThrough == null || validThrough.isBefore(businessDate)) {
            throw new IllegalArgumentException("Quotation valid-through date cannot be before its business date.");
        }
        List<NormalizedLine> normalized = normalizeLines(actor, entityId, requests);
        String selected = code(selectedAlternative, 30, "selected alternative");
        if (normalized.stream().noneMatch(line -> line.alternativeCode().equals(selected))) {
            throw new IllegalArgumentException("Selected alternative must exist in the quote revision.");
        }
        String country = countryCode(countryCode);
        PricingPriceBook book = pricing.priceBook(actor, entityId, priceBookId);
        if (book.status().name().equals("CLOSED")) {
            throw new IllegalArgumentException("A closed price book cannot price a quotation.");
        }
        jdbc.update("INSERT INTO quotation_revision (entity_id, quote_id, revision_number, status, valid_through, "
                        + "price_book_id, currency, country_code, selected_alternative, credit_status, changed_by) "
                        + "VALUES (?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?)",
                entityId, quoteId, revisionNumber, validThrough, priceBookId, book.currency(), country,
                selected, account.creditStatus().name(), actor.id());

        Map<String, List<NormalizedLine>> alternatives = new java.util.TreeMap<>();
        normalized.forEach(line -> alternatives.computeIfAbsent(line.alternativeCode(), ignored -> new ArrayList<>())
                .add(line));
        for (Map.Entry<String, List<NormalizedLine>> alternative : alternatives.entrySet()) {
            List<PricingQuoteLineRequest> pricingLines = alternative.getValue().stream()
                    .map(line -> new PricingQuoteLineRequest(line.skuId(), line.quantity())).toList();
            PricingQuoteResult priceResult = pricing.simulate(actor, entityId,
                    new PricingQuoteRequest(priceBookId, account.id(), pricingLines, null, book.currency(),
                            country, businessDate));
            Map<Long, PricingQuoteLine> prices = new HashMap<>();
            priceResult.lines().forEach(line -> prices.put(line.skuId(), line));
            BigDecimal subtotal = BigDecimal.ZERO;
            BigDecimal discount = BigDecimal.ZERO;
            BigDecimal net = BigDecimal.ZERO;
            BigDecimal tax = BigDecimal.ZERO;
            BigDecimal requiredTotal = BigDecimal.ZERO;
            BigDecimal cost = BigDecimal.ZERO;
            for (NormalizedLine line : alternative.getValue()) {
                PricingQuoteLine priced = prices.get(line.skuId());
                if (priced == null) {
                    throw new IllegalStateException("Pricing did not return every requested quote line.");
                }
                jdbc.update("INSERT INTO quotation_line (entity_id, quote_id, revision_number, line_number, "
                                + "alternative_code, alternative_name, sku_id, sku_code, description, quantity, "
                                + "unit_code, optional, estimated_lead_days, estimated_unit_cost, subtotal, discount, "
                                + "net_amount, tax_amount, gross_amount, tax_category, tax_inclusive) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, quoteId, revisionNumber, line.lineNumber(), line.alternativeCode(),
                        line.alternativeName(), line.sku().id(), line.sku().sku(), line.sku().name(),
                        line.quantity(), line.unitCode(), line.optional(), line.estimatedLeadDays(),
                        line.estimatedUnitCost(), priced.subtotal(), priced.discount(), priced.netAmount(),
                        priced.taxAmount(), priced.grossAmount(), priced.taxCategory(), priced.taxInclusive());
                if (!line.optional()) {
                    subtotal = subtotal.add(priced.subtotal());
                    discount = discount.add(priced.discount());
                    net = net.add(priced.netAmount());
                    tax = tax.add(priced.taxAmount());
                    requiredTotal = requiredTotal.add(priced.grossAmount());
                    cost = cost.add(line.quantity().multiply(line.estimatedUnitCost()));
                }
            }
            subtotal = money(subtotal);
            discount = money(discount);
            net = money(net);
            tax = money(tax);
            requiredTotal = money(requiredTotal);
            cost = money(cost);
            BigDecimal discountPercent = percentage(discount, subtotal);
            BigDecimal marginPercent = margin(net, cost);
            jdbc.update("INSERT INTO quotation_alternative (entity_id, quote_id, revision_number, "
                            + "alternative_code, alternative_name, subtotal, discount, discount_percent, "
                            + "net_amount, tax_amount, required_total, estimated_cost, margin_percent) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, quoteId, revisionNumber, alternative.getKey(),
                    alternative.getValue().getFirst().alternativeName(), subtotal, discount, discountPercent,
                    net, tax, requiredTotal, cost, marginPercent);
            if (alternative.getKey().equals(selected)) {
                jdbc.update("UPDATE quotation_revision SET subtotal = ?, discount = ?, discount_percent = ?, "
                                + "net_amount = ?, tax_amount = ?, required_total = ?, estimated_cost = ?, "
                                + "margin_percent = ? WHERE entity_id = ? AND quote_id = ? AND revision_number = ?",
                        subtotal, discount, discountPercent, net, tax, requiredTotal, cost, marginPercent,
                        entityId, quoteId, revisionNumber);
            }
        }
    }

    private List<NormalizedLine> normalizeLines(Actor actor, long entityId, List<QuotationLineRequest> requests) {
        if (requests == null || requests.isEmpty() || requests.size() > 100) {
            throw new IllegalArgumentException("A quotation needs between one and 100 lines.");
        }
        List<NormalizedLine> result = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        Map<String, Set<Long>> skus = new HashMap<>();
        Map<String, Boolean> required = new HashMap<>();
        int number = 1;
        for (QuotationLineRequest request : requests) {
            if (request == null) {
                throw new IllegalArgumentException("Quotation lines cannot be empty.");
            }
            String alternative = code(request.alternativeCode(), 30, "alternative code");
            String name = requiredText(request.alternativeName(), 80, "alternative name");
            if (names.putIfAbsent(alternative, name) != null && !names.get(alternative).equals(name)) {
                throw new IllegalArgumentException("Each alternative code must use one consistent name.");
            }
            if (!skus.computeIfAbsent(alternative, ignored -> new HashSet<>()).add(request.skuId())) {
                throw new IllegalArgumentException("An alternative may contain a SKU only once.");
            }
            if (!request.optional()) {
                required.put(alternative, true);
            }
            if (request.estimatedLeadDays() < 0 || request.estimatedLeadDays() > 3650) {
                throw new IllegalArgumentException("Estimated lead days must be between 0 and 3650.");
            }
            BigDecimal quantity = positive(request.quantity(), 6, "quotation quantity");
            BigDecimal unitCost = nonnegative(request.estimatedUnitCost(), 4, "estimated unit cost");
            CatalogSku sku = catalog.sku(actor, entityId, request.skuId());
            if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
                throw new IllegalArgumentException("Only active Catalog SKUs can be quoted.");
            }
            String unit = code(request.unitCode(), 20, "unit code");
            if (!sku.unitCode().equals(unit)) {
                throw new IllegalArgumentException("Quotation line unit must match the Catalog SKU base unit.");
            }
            result.add(new NormalizedLine(number++, alternative, name, sku.id(), sku, quantity, unit,
                    request.optional(), request.estimatedLeadDays(), unitCost));
        }
        if (names.size() > 10 || required.size() != names.size()) {
            throw new IllegalArgumentException("Each of one to ten alternatives needs at least one required line.");
        }
        return List.copyOf(result);
    }

    private List<NormalizedConversionLine> normalizeConversionLines(List<QuotationConversionLineRequest> input) {
        if (input == null || input.isEmpty() || input.size() > 100) {
            throw new IllegalArgumentException("A conversion needs between one and 100 quote lines.");
        }
        Set<Integer> unique = new HashSet<>();
        List<NormalizedConversionLine> result = new ArrayList<>();
        for (QuotationConversionLineRequest line : input) {
            if (line == null || line.lineNumber() < 1 || !unique.add(line.lineNumber())) {
                throw new IllegalArgumentException("Conversion line numbers must be positive and distinct.");
            }
            result.add(new NormalizedConversionLine(line.lineNumber(), positive(line.quantity(), 6,
                    "conversion quantity")));
        }
        result.sort(java.util.Comparator.comparingInt(NormalizedConversionLine::lineNumber));
        return List.copyOf(result);
    }

    private Map<Integer, AcceptedLine> acceptedLineMap(long entityId, long quoteId) {
        Map<Integer, AcceptedLine> result = new HashMap<>();
        jdbc.query("SELECT line_number, sku_code, quantity, unit_code, unit_price, gross_amount "
                        + "FROM quotation_acceptance_line WHERE entity_id = ? AND quote_id = ?",
                rs -> {
                    result.put(rs.getInt("line_number"), new AcceptedLine(rs.getString("sku_code"),
                            rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                            rs.getBigDecimal("unit_price"), rs.getBigDecimal("gross_amount")));
                },
                entityId, quoteId);
        return result;
    }

    private void changeStatus(Actor actor, long entityId, long quoteId, int revisionNumber,
                              QuotationStatus status, String note, LocalDate businessDate) {
        jdbc.update("UPDATE quotation_revision SET status = ?, decision_note = ?, changed_by = ?, "
                        + "changed_at = CURRENT_TIMESTAMP WHERE entity_id = ? AND quote_id = ? AND revision_number = ?",
                status.name(), note, actor.id(), entityId, quoteId, revisionNumber);
        addHistory(actor, entityId, quoteId, revisionNumber, status, note, businessDate);
        audit(actor, "Quotation revision " + revisionNumber + " " + status + " for " + quoteHeader(entityId, quoteId).reference());
    }

    private void addHistory(Actor actor, long entityId, long quoteId, int revision,
                            QuotationStatus status, String note, LocalDate businessDate) {
        jdbc.update("INSERT INTO quotation_history (entity_id, quote_id, revision_number, status, note, changed_by, "
                        + "business_date) VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, quoteId, revision, status.name(), note, actor.id(), businessDate);
    }

    private QuotationRevision revisionRow(ResultSet rs) throws SQLException {
        return new QuotationRevision(rs.getLong("quote_id"), rs.getInt("revision_number"),
                QuotationStatus.valueOf(rs.getString("effective_status")), rs.getDate("valid_through").toLocalDate(),
                rs.getLong("price_book_id"), rs.getString("currency"), rs.getString("country_code"),
                rs.getString("selected_alternative"), rs.getString("credit_status"),
                rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount"),
                rs.getBigDecimal("discount_percent"), rs.getBigDecimal("net_amount"),
                rs.getBigDecimal("tax_amount"), rs.getBigDecimal("required_total"),
                rs.getBigDecimal("estimated_cost"), rs.getBigDecimal("margin_percent"),
                rs.getString("decision_note"), rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant());
    }

    private static QuotationLine quotationLine(ResultSet rs, int row) throws SQLException {
        return new QuotationLine(rs.getInt("line_number"), rs.getString("alternative_code"),
                rs.getString("alternative_name"), rs.getLong("sku_id"), rs.getString("sku_code"),
                rs.getString("description"), rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                rs.getBoolean("optional"), rs.getInt("estimated_lead_days"),
                rs.getBigDecimal("estimated_unit_cost"), rs.getBigDecimal("subtotal"),
                rs.getBigDecimal("discount"), rs.getBigDecimal("net_amount"), rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("gross_amount"), rs.getString("tax_category"), rs.getBoolean("tax_inclusive"));
    }

    private QuoteHeader quoteHeader(long entityId, long quoteId) {
        return jdbc.query("SELECT id, reference, account_id, current_revision, created_on FROM quotation_quote "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> new QuoteHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getLong("account_id"), rs.getInt("current_revision"), nullableDate(rs, "created_on")),
                entityId, quoteId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Quotation not found."));
    }

    private void validateBusinessDate(long entityId, long quoteId, LocalDate businessDate, LocalDate createdOn) {
        requireCurrentOrPastBusinessDate(businessDate);
        if (createdOn != null && businessDate.isBefore(createdOn)) {
            throw new IllegalArgumentException("Quotation business dates cannot precede its creation date.");
        }
        List<LocalDate> previous = jdbc.query("SELECT business_date FROM quotation_history "
                        + "WHERE entity_id = ? AND quote_id = ? ORDER BY id DESC LIMIT 1",
                (rs, row) -> nullableDate(rs, "business_date"), entityId, quoteId);
        if (!previous.isEmpty() && previous.getFirst() != null && businessDate.isBefore(previous.getFirst())) {
            throw new IllegalArgumentException("Quotation business dates cannot move backwards in history.");
        }
    }

    private void requireCurrentOrPastBusinessDate(LocalDate businessDate) {
        if (businessDate == null || businessDate.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Quotation business date cannot be after today.");
        }
    }

    private static void requireValidThrough(LocalDate businessDate, LocalDate validThrough) {
        if (validThrough == null || validThrough.isBefore(businessDate)) {
            throw new IllegalArgumentException("Quotation valid-through date cannot be before its business date.");
        }
    }

    private static LocalDate nullableDate(ResultSet rs, String column) throws SQLException {
        java.sql.Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private QuotationPolicy policy(long entityId) {
        return jdbc.query("SELECT discount_approval_percent, minimum_margin_percent FROM quotation_settings "
                        + "WHERE entity_id = ?",
                (rs, row) -> new QuotationPolicy(rs.getBigDecimal(1), rs.getBigDecimal(2)), entityId).stream()
                .findFirst().orElse(new QuotationPolicy(new BigDecimal("10.00"), new BigDecimal("15.00")));
    }

    private CrmAccount customer(Actor actor, long entityId, long accountId) {
        CrmAccount account = crm.account(actor, entityId, accountId);
        if (account.mergedIntoAccountId() != null || account.customerIdentifier() == null) {
            throw new IllegalArgumentException("Quotation customer must be an unmerged CRM customer account.");
        }
        return account;
    }

    private void requireCurrent(long entityId, long quoteId, int revisionNumber) {
        if (quoteHeader(entityId, quoteId).currentRevision() != revisionNumber) {
            throw new IllegalArgumentException("Only the current quotation revision may change.");
        }
    }

    private void lockQuote(long entityId, long quoteId) {
        jdbc.queryForObject("SELECT id FROM quotation_quote WHERE entity_id = ? AND id = ? FOR UPDATE",
                Long.class, entityId, quoteId);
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
            throw new SecurityException("Only administrators may change quotation records.");
        }
        authorizeRead(actor, entityId);
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private long insertId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"ID"});
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return the generated quotation identifier.");
        }
        return key.longValue();
    }

    private static boolean sameConversionLines(List<QuotationConversionLine> existing,
                                               List<NormalizedConversionLine> requested) {
        if (existing.size() != requested.size()) {
            return false;
        }
        Map<Integer, BigDecimal> values = new HashMap<>();
        existing.forEach(line -> values.put(line.lineNumber(), line.quantity()));
        return requested.stream().allMatch(line -> values.containsKey(line.lineNumber())
                && line.quantity().compareTo(values.get(line.lineNumber())) == 0);
    }

    private static String code(String value, int maxLength, String label) {
        String normalized = requiredText(value, maxLength, label).toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9._-]*")) {
            throw new IllegalArgumentException(label + " must use letters, numbers, dot, underscore or hyphen.");
        }
        return normalized;
    }

    private static String countryCode(String value) {
        String country = requiredText(value, 2, "country code").toUpperCase(Locale.ROOT);
        if (!country.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("Country code must be a two-letter ISO code.");
        }
        return country;
    }

    private static String requiredText(String value, int maxLength, String label) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new IllegalArgumentException(label + " is required and limited to " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static String optionalText(String value, int maxLength, String label) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(label + " is limited to " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static BigDecimal positive(BigDecimal value, int scale, String label) {
        BigDecimal result = bounded(value, scale, label);
        if (result.signum() <= 0) {
            throw new IllegalArgumentException(label + " must be positive.");
        }
        return result;
    }

    private static BigDecimal nonnegative(BigDecimal value, int scale, String label) {
        BigDecimal result = bounded(value, scale, label);
        if (result.signum() < 0) {
            throw new IllegalArgumentException(label + " cannot be negative.");
        }
        return result;
    }

    private static BigDecimal bounded(BigDecimal value, int scale, String label) {
        if (value == null || value.scale() > scale) {
            throw new IllegalArgumentException(label + " supports at most " + scale + " decimal places.");
        }
        return value.setScale(scale, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal boundedPercent(BigDecimal value, String label, int min, int max) {
        BigDecimal result = bounded(value, 2, label);
        if (result.compareTo(BigDecimal.valueOf(min)) < 0 || result.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new IllegalArgumentException(label + " must be between " + min + " and " + max + ".");
        }
        return result;
    }

    private static BigDecimal percentage(BigDecimal amount, BigDecimal base) {
        return base.signum() == 0 ? BigDecimal.ZERO.setScale(2)
                : amount.multiply(BigDecimal.valueOf(100)).divide(base, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal margin(BigDecimal net, BigDecimal cost) {
        return net.signum() <= 0 ? new BigDecimal("-100.00")
                : net.subtract(cost).multiply(BigDecimal.valueOf(100)).divide(net, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static void paging(String text, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid quotation search or paging input.");
        }
    }

    private static void validateAcceptedQuotePage(Instant fromInclusive, Instant beforeExclusive,
                                                  int page, int size) {
        if (fromInclusive == null || beforeExclusive == null || !beforeExclusive.isAfter(fromInclusive)
                || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Accepted-quote range must be ordered and paging must be bounded.");
        }
    }

    private static String literalPattern(String text) {
        return "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private record NormalizedLine(int lineNumber, String alternativeCode, String alternativeName, long skuId,
                                  CatalogSku sku, BigDecimal quantity, String unitCode, boolean optional,
                                  int estimatedLeadDays, BigDecimal estimatedUnitCost) {}
    private record NormalizedConversionLine(int lineNumber, BigDecimal quantity) {}
    private record AcceptedLine(String skuCode, BigDecimal quantity, String unitCode,
                                BigDecimal unitPrice, BigDecimal grossAmount) {}
    private record QuoteHeader(long id, String reference, long accountId, int currentRevision, LocalDate createdOn) {}

    private record Cancellation(int revisionNumber, String reason) {}

    private record ConversionHeader(long id, String reference, long quoteId, int revisionNumber,
                                    String status, java.time.Instant createdAt) {}
}
