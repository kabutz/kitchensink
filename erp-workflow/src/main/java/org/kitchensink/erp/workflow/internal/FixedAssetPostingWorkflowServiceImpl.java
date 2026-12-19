// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerPostingRequest;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetPostingSource;
import org.kitchensink.erp.assets.api.AssetPostingSourceStatus;
import org.kitchensink.erp.assets.api.AssetPostingSourceType;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.AssetTransfer;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLine;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capitalizes Payables expense-line allocations into registered assets (decision #29, KS-19-010).
 * <p>Lock order: the shared {@code legal_entity} row, then the Workflow AP-line capacity row, then (inside the
 * owners) Payables, Accounting and Assets. The entity lock is the same first lock that a direct
 * {@code PayablesService.postInvoice} takes, so a direct post either commits before this command reads the invoice
 * (and the command reclassifies only) or waits until this command has committed. The entity lock therefore also
 * serves as the decision's invoice-posting gate; the persisted capacity row bounds the line aggregate.
 */
public class FixedAssetPostingWorkflowServiceImpl implements FixedAssetPostingWorkflowService {
    static final String SOURCE_TYPE = "FA-CAPITALIZATION";
    private static final int MAX_REASON = 240;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final PayablesService payables;
    private final AccountingService accounting;
    private final AssetService assets;
    private final Clock clock;

    /** Creates the fixed-asset capitalization coordinator.
     * @param jdbc shared transaction-aware JDBC access for the entity lock and Workflow-owned rows
     * @param platform entity authorization, functional currency and audit trail
     * @param payables owner of the source invoice and its single AP/tax posting
     * @param accounting sole journal writer and owner of account-role mappings
     * @param assets owner of the asset register and its ledger-posting evidence
     * @param clock source of the commit timestamp
     */
    public FixedAssetPostingWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
                                                PayablesService payables, AccountingService accounting,
                                                AssetService assets, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.payables = Objects.requireNonNull(payables);
        this.accounting = Objects.requireNonNull(accounting);
        this.assets = Objects.requireNonNull(assets);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetPostingResult capitalizeApExpenseLine(Actor actor, long entityId, long assetId,
                                                           long payableInvoiceId, int invoiceLineNumber,
                                                           BigDecimal amount, LocalDate postingDate,
                                                           String reason) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(assetId, "Asset");
        requirePositive(payableInvoiceId, "Payables invoice");
        requirePositive(invoiceLineNumber, "Invoice line");
        BigDecimal exactAmount = amount(amount);
        Objects.requireNonNull(postingDate, "postingDate");
        String normalizedReason = reason(reason);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        // 1. The shared entity lock serializes this command with every Workflow and Payables writer of the entity.
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        FixedAssetPostingResult prior = stored("a.entity_id = ? AND a.invoice_id = ? AND a.line_number = ? "
                + "AND a.asset_id = ?", entityId, payableInvoiceId, invoiceLineNumber, assetId);
        if (prior != null) {
            if (prior.amount().compareTo(exactAmount) != 0 || !prior.postingDate().equals(postingDate)
                    || !Objects.equals(prior.reason(), normalizedReason)) {
                throw new IllegalArgumentException("This asset allocation was already capitalized with different data.");
            }
            return prior;
        }
        if (stored("a.entity_id = ? AND a.asset_id = ?", entityId, assetId) != null) {
            throw new IllegalArgumentException("The asset has already been capitalized from another source line.");
        }

        // 2. The persisted line-capacity row bounds every allocation drawn from this invoice line.
        BigDecimal allocated = lockLineCapacity(entityId, payableInvoiceId, invoiceLineNumber);
        PayableInvoice invoice = payables.invoice(actor, entityId, payableInvoiceId);
        PayableInvoiceLine line = eligibleLine(entity, invoice, invoiceLineNumber);
        boolean postInvoice = invoice.status() == PayableInvoiceStatus.APPROVED;
        if (postInvoice && !postingDate.equals(invoice.invoiceDate())) {
            throw new IllegalArgumentException("An approved invoice is posted and reclassified on its invoice date.");
        }
        if (!postInvoice) {
            if (postingDate.isBefore(invoice.invoiceDate())) {
                throw new IllegalArgumentException("Reclassification cannot precede the invoice date.");
            }
            if (normalizedReason == null) {
                throw new IllegalArgumentException("A reason is required to reclassify an already posted invoice.");
            }
        }
        Asset asset = eligibleAsset(actor, entity, assetId, exactAmount);
        if (allocated.add(exactAmount).compareTo(line.netAmount()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds the remaining net amount of the invoice line ("
                    + line.netAmount().subtract(allocated).toPlainString() + " " + entity.currency() + ").");
        }
        Long costCenterId = costCenterOn(actor, entityId, asset, postingDate);
        AccountingAccount fixedAssetCost = accounting.requireMappedAccount(actor, entityId,
                AccountRole.FIXED_ASSET_COST);
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId, AccountRole.EXPENSE);

        // 3. Payables posts the approved invoice once; an already posted invoice is never posted again.
        long apJournalId;
        if (postInvoice) {
            payables.postInvoice(actor, entityId, payableInvoiceId);
            PayableInvoice posted = payables.invoice(actor, entityId, payableInvoiceId);
            if (posted.status() != PayableInvoiceStatus.POSTED || posted.journalId() == null) {
                throw new IllegalStateException("Payables did not post the source invoice.");
            }
            apJournalId = posted.journalId();
        } else {
            apJournalId = invoice.journalId();
        }

        // 4. Accounting writes the net reclassification under the stable per-asset source identity.
        long postingId = jdbc.queryForObject("SELECT NEXT VALUE FOR workflow_fa_capitalization_seq", Long.class);
        String journalReference = "FAC" + Long.toString(postingId, 36).toUpperCase(Locale.ROOT);
        String sourceReference = "AP:" + payableInvoiceId + ":LINE:" + invoiceLineNumber + ":ASSET:" + assetId;
        String memo = "Capitalize AP " + invoice.reference() + " line " + invoiceLineNumber;
        long reclassJournalId = accounting.postBalanced(actor, entityId, journalReference, SOURCE_TYPE,
                sourceReference, postingDate, "Fixed-asset capitalization of AP invoice " + invoice.reference()
                        + " line " + invoiceLineNumber + " into asset " + asset.reference(),
                List.of(new JournalLineRequest(fixedAssetCost.id(), exactAmount, BigDecimal.ZERO, costCenterId, memo),
                        new JournalLineRequest(expense.id(), BigDecimal.ZERO, exactAmount, costCenterId, memo)));

        // 5. Assets validates the posted journal against the register and records immutable evidence.
        AssetLedgerPosting evidence = assets.recordLedgerPosting(actor, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.CAPITALIZATION, SOURCE_TYPE,
                        sourceReference, postingId, reclassJournalId));
        if (evidence.entityId() != entityId || evidence.assetId() != assetId
                || evidence.workflowPostingId() != postingId || evidence.journalId() != reclassJournalId
                || evidence.eventAmount().compareTo(exactAmount) != 0) {
            throw new IllegalStateException("Assets evidence does not match the capitalization.");
        }

        jdbc.update("UPDATE workflow_fa_line_capacity SET allocated_amount = allocated_amount + ? "
                + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ?",
                exactAmount, entityId, payableInvoiceId, invoiceLineNumber);
        jdbc.update("INSERT INTO workflow_fa_capitalization (id, entity_id, asset_id, invoice_id, line_number, amount, "
                        + "currency, posting_date, reason, source_type, source_reference, ap_journal_id, "
                        + "ap_posted_by_workflow, reclass_journal_id, reclass_journal_reference, asset_evidence_id, "
                        + "recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                postingId, entityId, assetId, payableInvoiceId, invoiceLineNumber, exactAmount, entity.currency(),
                postingDate, normalizedReason, SOURCE_TYPE, sourceReference, apJournalId, postInvoice,
                reclassJournalId, journalReference, evidence.id(), actor.id(), Timestamp.from(clock.instant()));
        platform.recordAuditEvent(actor, "Workflow capitalized " + exactAmount.toPlainString() + " "
                + entity.currency() + " from AP invoice " + invoice.reference() + " line " + invoiceLineNumber
                + " into asset " + asset.reference() + " with journal " + reclassJournalId
                + (postInvoice ? " after posting the invoice." : "."));
        return stored("a.entity_id = ? AND a.id = ?", entityId, postingId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public FixedAssetPostingResult posting(Actor actor, long entityId, long postingId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(postingId, "Fixed-asset posting");
        platform.legalEntity(actor, entityId);
        FixedAssetPostingResult result = stored("a.entity_id = ? AND a.id = ?", entityId, postingId);
        if (result == null) {
            throw new IllegalArgumentException("Fixed-asset posting does not exist in the selected legal entity.");
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetChargeResult postDepreciation(Actor actor, long entityId, long assetId,
                                                   long depreciationPreviewId) {
        return postCharge(actor, entityId, assetId, depreciationPreviewId, AssetPostingSourceType.DEPRECIATION);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetChargeResult postImpairment(Actor actor, long entityId, long assetId,
                                                 long impairmentPreviewId) {
        return postCharge(actor, entityId, assetId, impairmentPreviewId, AssetPostingSourceType.IMPAIRMENT);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public FixedAssetChargeResult charge(Actor actor, long entityId, long chargeId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(chargeId, "Fixed-asset charge");
        platform.legalEntity(actor, entityId);
        FixedAssetChargeResult result = storedCharge("c.entity_id = ? AND c.id = ?", entityId, chargeId);
        if (result == null) {
            throw new IllegalArgumentException("Fixed-asset charge does not exist in the selected legal entity.");
        }
        return result;
    }

    /**
     * Posts an approved depreciation or impairment preview. Lock order: the shared {@code legal_entity} row (the same
     * first lock as capitalization), then inside the owners Accounting and the Assets row lock. The preview amount and
     * date come from {@code AssetService.postingSource} and are never recalculated.
     */
    private FixedAssetChargeResult postCharge(Actor actor, long entityId, long assetId, long previewId,
                                              AssetPostingSourceType type) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(assetId, "Asset");
        requirePositive(previewId, "Preview");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        FixedAssetChargeResult prior = storedCharge("c.entity_id = ? AND c.event_type = ? AND c.preview_id = ?",
                entityId, type.name(), previewId);
        if (prior != null) {
            if (prior.assetId() != assetId) {
                throw new IllegalArgumentException("The preview was already posted for a different asset.");
            }
            return prior;
        }
        AssetPostingSource source = assets.postingSource(actor, entityId, assetId, type, previewId);
        if (source.entityId() != entityId || source.assetId() != assetId || source.eventId() != previewId
                || source.status() != AssetPostingSourceStatus.APPROVED_PREVIEW) {
            throw new IllegalArgumentException("The approved preview does not match the selected entity and asset.");
        }
        if (!entity.currency().equals(source.currency())) {
            throw new IllegalArgumentException("Asset currency must equal the entity functional currency.");
        }
        BigDecimal amount = source.amount();
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The approved preview has no positive charge to post.");
        }
        if (storedCharge("c.entity_id = ? AND c.source_type = ? AND c.source_reference = ?", entityId,
                source.accountingSourceType(), source.accountingSourceReference()) != null) {
            throw new IllegalArgumentException("A different approved preview was already posted for "
                    + source.accountingSourceReference() + ".");
        }
        boolean depreciation = type == AssetPostingSourceType.DEPRECIATION;
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId,
                depreciation ? AccountRole.DEPRECIATION_EXPENSE : AccountRole.IMPAIRMENT_LOSS);
        AccountingAccount contra = accounting.requireMappedAccount(actor, entityId,
                depreciation ? AccountRole.ACCUMULATED_DEPRECIATION : AccountRole.ACCUMULATED_IMPAIRMENT);

        long chargeId = jdbc.queryForObject("SELECT NEXT VALUE FOR workflow_fa_charge_seq", Long.class);
        String journalReference = (depreciation ? "FAD" : "FAI") + Long.toString(chargeId, 36).toUpperCase(Locale.ROOT);
        String label = depreciation ? "depreciation" : "impairment";
        String memo = "Asset " + source.acquisitionReference() + " " + label + " " + source.accountingSourceReference();
        long journalId = accounting.postBalanced(actor, entityId, journalReference, source.accountingSourceType(),
                source.accountingSourceReference(), source.effectiveOn(), "Fixed-asset " + label + " for asset "
                        + assetId + " from approved preview " + previewId,
                List.of(new JournalLineRequest(expense.id(), amount, BigDecimal.ZERO, source.costCenterId(), memo),
                        new JournalLineRequest(contra.id(), BigDecimal.ZERO, amount, source.costCenterId(), memo)));

        AssetLedgerPosting evidence = assets.recordLedgerPosting(actor, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.valueOf(type.name()),
                        source.accountingSourceType(), source.accountingSourceReference(), chargeId, journalId));
        if (evidence.entityId() != entityId || evidence.assetId() != assetId
                || evidence.workflowPostingId() != chargeId || evidence.journalId() != journalId
                || evidence.eventAmount().compareTo(amount) != 0) {
            throw new IllegalStateException("Assets evidence does not match the " + label + " charge.");
        }
        jdbc.update("INSERT INTO workflow_fa_charge (id, entity_id, asset_id, event_type, preview_id, amount, currency, "
                        + "posting_date, source_type, source_reference, journal_id, journal_reference, "
                        + "asset_evidence_id, recorded_by, recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                chargeId, entityId, assetId, type.name(), previewId, amount, entity.currency(), source.effectiveOn(),
                source.accountingSourceType(), source.accountingSourceReference(), journalId, journalReference,
                evidence.id(), actor.id(), Timestamp.from(clock.instant()));
        platform.recordAuditEvent(actor, "Workflow posted " + label + " of " + amount.toPlainString() + " "
                + entity.currency() + " for asset " + source.acquisitionReference() + " from approved preview "
                + previewId + " with journal " + journalId + ".");
        return storedCharge("c.entity_id = ? AND c.id = ?", entityId, chargeId);
    }

    private FixedAssetChargeResult storedCharge(String where, Object... args) {
        return jdbc.query("SELECT * FROM workflow_fa_charge c WHERE " + where, CHARGE_ROW, args).stream()
                .findFirst().orElse(null);
    }

    private static final RowMapper<FixedAssetChargeResult> CHARGE_ROW = (rs, row) -> new FixedAssetChargeResult(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"), rs.getString("event_type"),
            rs.getLong("preview_id"), rs.getBigDecimal("amount"), rs.getString("currency"),
            rs.getObject("posting_date", LocalDate.class), rs.getString("source_type"),
            rs.getString("source_reference"), rs.getLong("journal_id"), rs.getString("journal_reference"),
            rs.getLong("asset_evidence_id"), rs.getString("recorded_by"), rs.getTimestamp("recorded_at").toInstant());

    private BigDecimal lockLineCapacity(long entityId, long invoiceId, int lineNumber) {
        String select = "SELECT allocated_amount FROM workflow_fa_line_capacity "
                + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ? FOR UPDATE";
        List<BigDecimal> rows = jdbc.queryForList(select, BigDecimal.class, entityId, invoiceId, lineNumber);
        if (rows.isEmpty()) {
            jdbc.update("INSERT INTO workflow_fa_line_capacity (entity_id, invoice_id, line_number, allocated_amount) "
                    + "VALUES (?, ?, ?, 0)", entityId, invoiceId, lineNumber);
            rows = jdbc.queryForList(select, BigDecimal.class, entityId, invoiceId, lineNumber);
        }
        return rows.getFirst();
    }

    private PayableInvoiceLine eligibleLine(LegalEntity entity, PayableInvoice invoice, int lineNumber) {
        if (invoice.entityId() != entity.id()) {
            throw new IllegalArgumentException("Payables invoice does not belong to the selected legal entity.");
        }
        if (invoice.invoiceKind() != PayableInvoiceKind.EXPENSE) {
            throw new IllegalArgumentException("Only non-PO EXPENSE invoices can be capitalized; PO invoices clear "
                    + "receipt accrual, not expense.");
        }
        boolean approved = invoice.status() == PayableInvoiceStatus.APPROVED
                && invoice.matchStatus() == PayableMatchStatus.MATCHED;
        boolean posted = invoice.status() == PayableInvoiceStatus.POSTED && invoice.journalId() != null;
        if (!approved && !posted) {
            throw new IllegalArgumentException("The invoice must be approved and matched, or already posted.");
        }
        if (invoice.disputed()) {
            throw new IllegalArgumentException("A disputed invoice cannot be capitalized.");
        }
        if (!entity.currency().equals(invoice.currency())) {
            throw new IllegalArgumentException("Invoice currency must equal the entity functional currency.");
        }
        PayableInvoiceLine line = invoice.lines().stream().filter(candidate -> candidate.lineNumber() == lineNumber)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Invoice line does not exist."));
        if (line.creditedQuantity() != null && line.creditedQuantity().signum() != 0) {
            throw new IllegalArgumentException("An invoice line with a posted supplier credit is not eligible.");
        }
        if (line.netAmount() == null || line.netAmount().signum() <= 0) {
            throw new IllegalArgumentException("The invoice line has no positive net amount.");
        }
        return line;
    }

    private Asset eligibleAsset(Actor actor, LegalEntity entity, long assetId, BigDecimal amount) {
        Asset asset = assets.asset(actor, entity.id(), assetId);
        if (asset.entityId() != entity.id()) {
            throw new IllegalArgumentException("Asset does not belong to the selected legal entity.");
        }
        if (asset.status() == AssetStatus.DISPOSED) {
            throw new IllegalArgumentException("A disposed asset cannot be capitalized.");
        }
        if (!entity.currency().equals(asset.currency())) {
            throw new IllegalArgumentException("Asset currency must equal the entity functional currency.");
        }
        if (asset.costAmount().compareTo(amount) != 0) {
            throw new IllegalArgumentException("The allocation must equal the asset's registered cost ("
                    + asset.costAmount().toPlainString() + ").");
        }
        return asset;
    }

    /** Resolves the asset's cost center on a date from its registered assignment and transfer history. */
    private Long costCenterOn(Actor actor, long entityId, Asset asset, LocalDate date) {
        List<AssetTransfer> history = assets.transfers(actor, entityId, asset.id()).stream()
                .sorted(Comparator.comparing(AssetTransfer::transferredOn).thenComparingLong(AssetTransfer::id))
                .toList();
        Long current = history.isEmpty() ? asset.costCenterId() : history.getFirst().fromCostCenterId();
        Long onDate = current;
        for (AssetTransfer transfer : history) {
            if (!Objects.equals(current, transfer.fromCostCenterId())) {
                throw new IllegalStateException("Asset transfer history cannot establish the cost-center assignment.");
            }
            current = transfer.toCostCenterId();
            if (!transfer.transferredOn().isAfter(date)) {
                onDate = current;
            }
        }
        if (!Objects.equals(current, asset.costCenterId())) {
            throw new IllegalStateException("Asset transfer history does not match the current cost-center assignment.");
        }
        return onDate;
    }

    private FixedAssetPostingResult stored(String where, Object... args) {
        return jdbc.query("SELECT * FROM workflow_fa_capitalization a WHERE " + where, ROW, args).stream()
                .findFirst().orElse(null);
    }

    private static final RowMapper<FixedAssetPostingResult> ROW = (rs, row) -> new FixedAssetPostingResult(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"), rs.getLong("invoice_id"),
            rs.getInt("line_number"), rs.getBigDecimal("amount"), rs.getString("currency"),
            rs.getObject("posting_date", LocalDate.class), rs.getString("reason"), rs.getString("source_type"),
            rs.getString("source_reference"), rs.getLong("ap_journal_id"), rs.getBoolean("ap_posted_by_workflow"),
            rs.getLong("reclass_journal_id"), rs.getString("reclass_journal_reference"),
            rs.getLong("asset_evidence_id"), rs.getString("recorded_by"),
            rs.getTimestamp("recorded_at").toInstant());

    private static BigDecimal amount(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("The allocation must be a positive amount in exact cents.");
        }
        return amount.setScale(2);
    }

    private static String reason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String trimmed = reason.strip();
        if (trimmed.length() > MAX_REASON) {
            throw new IllegalArgumentException("The reason must be at most " + MAX_REASON + " characters.");
        }
        return trimmed;
    }

    private static void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Fixed-asset posting requires an administrator.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value <= 0) {
            throw new IllegalArgumentException(label + " ID must be positive.");
        }
    }
}
