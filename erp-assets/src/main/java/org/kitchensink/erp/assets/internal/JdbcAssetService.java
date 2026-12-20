// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.CostCenter;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetActionReview;
import org.kitchensink.erp.assets.api.AssetCostCenterSummary;
import org.kitchensink.erp.assets.api.AssetDisposalLedgerFacts;
import org.kitchensink.erp.assets.api.AssetDisposalPreview;
import org.kitchensink.erp.assets.api.AssetEstimateRevision;
import org.kitchensink.erp.assets.api.AssetImpairmentPreview;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerPostingRequest;
import org.kitchensink.erp.assets.api.AssetLedgerReconciliation;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetMaintenanceRecord;
import org.kitchensink.erp.assets.api.AssetPage;
import org.kitchensink.erp.assets.api.AssetPostingSource;
import org.kitchensink.erp.assets.api.AssetPostingSourceStatus;
import org.kitchensink.erp.assets.api.AssetPostingSourceType;
import org.kitchensink.erp.assets.api.AssetPeriodClose;
import org.kitchensink.erp.assets.api.AssetRegisterSummary;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.AssetTransfer;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** JDBC asset register and immutable ledger evidence; Accounting journals are never written here. */
public class JdbcAssetService implements AssetService {
    private static final String CAPITALIZATION_SOURCE_TYPE = "FA-CAPITALIZATION";
    private static final String CAPITALIZATION_REVERSAL_SOURCE_TYPE = "FA-POSTING-REVERSAL";
    private static final String DEPRECIATION_SOURCE_TYPE = "FA-DEPRECIATION";
    private static final String IMPAIRMENT_SOURCE_TYPE = "FA-IMPAIRMENT";
    private static final String DISPOSAL_SOURCE_TYPE = "FA-DISPOSAL";
    private static final Pattern CAPITALIZATION_SOURCE_REFERENCE =
            Pattern.compile("^AP:([1-9][0-9]*):LINE:([1-9][0-9]*):ASSET:([1-9][0-9]*)$");
    private static final Pattern CAPITALIZATION_REVERSAL_SOURCE_REFERENCE =
            Pattern.compile("^POSTING:([1-9][0-9]*)$");
    private static final Pattern DEPRECIATION_SOURCE_REFERENCE =
            Pattern.compile("^ASSET:([1-9][0-9]*):PERIOD:([0-9]{4}-[0-9]{2})$");
    private static final Pattern IMPAIRMENT_SOURCE_REFERENCE =
            Pattern.compile("^ASSET:([1-9][0-9]*):IMPAIRMENT:([1-9][0-9]*)$");
    private static final Pattern DISPOSAL_SOURCE_REFERENCE =
            Pattern.compile("^ASSET:([1-9][0-9]*):DISPOSAL:([1-9][0-9]*)$");
    private static final String ASSET_SELECT = """
            SELECT a.*, d.proceeds AS disposal_proceeds, d.reference AS disposal_reference,
                CASE
                    WHEN a.status = 'DISPOSED' AND EXISTS (SELECT 1 FROM assets_ledger_posting_evidence e
                        WHERE e.entity_id = a.entity_id AND e.asset_id = a.id AND e.event_type = 'DISPOSAL')
                        THEN 'DISPOSAL_POSTED'
                    WHEN EXISTS (SELECT 1 FROM assets_ledger_posting_evidence e
                        WHERE e.entity_id = a.entity_id AND e.asset_id = a.id
                            AND e.event_type = 'CAPITALIZATION'
                            AND NOT EXISTS (SELECT 1 FROM assets_ledger_posting_evidence r
                                WHERE r.entity_id = e.entity_id AND r.reverses_evidence_id = e.id))
                        THEN 'POSTED'
                    WHEN EXISTS (SELECT 1 FROM assets_ledger_posting_evidence e
                        WHERE e.entity_id = a.entity_id AND e.asset_id = a.id
                            AND e.event_type = 'CAPITALIZATION')
                        THEN 'REVERSED'
                    ELSE 'NOT_POSTED'
                END AS ledger_status
            FROM assets_asset a LEFT JOIN assets_disposal_preview d
                ON d.entity_id = a.entity_id AND d.asset_id = a.id
            """;
    private static final String DISPOSAL_SELECT = """
            SELECT d.*,
                CASE WHEN EXISTS (SELECT 1 FROM assets_ledger_posting_evidence e
                    WHERE e.entity_id = d.entity_id AND e.asset_id = d.asset_id AND e.event_type = 'DISPOSAL')
                    THEN 'DISPOSAL_POSTED' ELSE 'NOT_POSTED' END AS ledger_status
            FROM assets_disposal_preview d
            """;
    private static final RowMapper<Asset> ASSET_ROW = (rs, row) -> {
        long costCenterId = rs.getLong("cost_center_id");
        Long costCenter = rs.wasNull() ? null : costCenterId;
        java.sql.Date inServiceDate = rs.getDate("in_service_on");
        java.sql.Date disposalDate = rs.getDate("disposed_on");
        return new Asset(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("asset_reference"),
                rs.getLong("catalog_sku_id"), rs.getString("sku_reference_snapshot"),
                rs.getString("sku_name_snapshot"), rs.getString("serial_reference"),
                rs.getString("acquisition_reference"), rs.getDate("acquired_on").toLocalDate(),
                inServiceDate == null ? null : inServiceDate.toLocalDate(), rs.getBigDecimal("cost_amount"),
                rs.getBigDecimal("residual_value"), rs.getInt("useful_life_months"),
                DepreciationMethod.valueOf(rs.getString("method")), rs.getBigDecimal("declining_annual_rate"),
                rs.getString("currency"), costCenter, AssetStatus.valueOf(rs.getString("status")),
                AssetLedgerStatus.valueOf(rs.getString("ledger_status")),
                disposalDate == null ? null : disposalDate.toLocalDate(),
                rs.getBigDecimal("disposal_proceeds"), rs.getString("disposal_reference"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    };
    private static final RowMapper<AssetEstimateRevision> ESTIMATE_ROW = (rs, row) ->
            new AssetEstimateRevision(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                    rs.getDate("effective_on").toLocalDate(), rs.getBigDecimal("residual_value"),
                    rs.getInt("useful_life_months"), DepreciationMethod.valueOf(rs.getString("method")),
                    rs.getBigDecimal("declining_annual_rate"), rs.getString("reason"),
                    rs.getString("idempotency_key"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<DepreciationPreview> DEPRECIATION_ROW = (rs, row) ->
            new DepreciationPreview(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                    rs.getDate("period_starts_on").toLocalDate(), rs.getDate("period_ends_on").toLocalDate(),
                    rs.getInt("service_days"), rs.getInt("period_days"), rs.getBigDecimal("opening_carrying_value"),
                    rs.getBigDecimal("depreciation_amount"), rs.getBigDecimal("accumulated_depreciation"),
                    rs.getBigDecimal("impairment_amount"), rs.getBigDecimal("closing_carrying_value"),
                    rs.getBigDecimal("residual_value"), DepreciationMethod.valueOf(rs.getString("method")),
                    DepreciationPreviewStatus.valueOf(rs.getString("status")), rs.getString("idempotency_key"),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<AssetTransfer> TRANSFER_ROW = (rs, row) -> {
        long fromId = rs.getLong("from_cost_center_id");
        Long from = rs.wasNull() ? null : fromId;
        long toId = rs.getLong("to_cost_center_id");
        Long to = rs.wasNull() ? null : toId;
        return new AssetTransfer(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                from, to, rs.getDate("transferred_on").toLocalDate(), rs.getString("reason"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    };
    private static final RowMapper<AssetMaintenanceRecord> MAINTENANCE_ROW = (rs, row) ->
            new AssetMaintenanceRecord(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                    rs.getDate("serviced_on").toLocalDate(), rs.getString("category"),
                    rs.getString("description"), rs.getString("source_reference"),
                    rs.getString("idempotency_key"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<AssetImpairmentPreview> IMPAIRMENT_ROW = (rs, row) ->
            new AssetImpairmentPreview(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                    rs.getDate("effective_on").toLocalDate(), rs.getBigDecimal("amount"),
                    rs.getBigDecimal("carrying_value_after"), rs.getString("reference"), rs.getString("reason"),
                    rs.getString("idempotency_key"), DepreciationPreviewStatus.valueOf(rs.getString("status")),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<AssetDisposalPreview> DISPOSAL_ROW = (rs, row) ->
            new AssetDisposalPreview(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                    rs.getDate("disposed_on").toLocalDate(), rs.getBigDecimal("carrying_value"),
                    rs.getBigDecimal("proceeds"), rs.getBigDecimal("estimated_gain_loss"),
                    rs.getString("reference"), rs.getString("reason"), rs.getString("idempotency_key"),
                    AssetLedgerStatus.valueOf(rs.getString("ledger_status")),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<AssetPeriodClose> CLOSE_ROW = (rs, row) ->
            new AssetPeriodClose(rs.getLong("id"), rs.getLong("entity_id"),
                    rs.getDate("period_starts_on").toLocalDate(), rs.getDate("period_ends_on").toLocalDate(),
                    rs.getString("reason"), rs.getString("idempotency_key"), rs.getString("status"),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<AssetLedgerPosting> LEDGER_POSTING_ROW = (rs, row) -> {
        long reversesEvidenceId = rs.getLong("reverses_evidence_id");
        Long reversesEvidence = rs.wasNull() ? null : reversesEvidenceId;
        long reversedJournalId = rs.getLong("reversed_journal_id");
        Long reversedJournal = rs.wasNull() ? null : reversedJournalId;
        long proceedsReceivableId = rs.getLong("proceeds_receivable_id");
        Long proceedsReceivable = rs.wasNull() ? null : proceedsReceivableId;
        AssetLedgerPostingEventType eventType = AssetLedgerPostingEventType.valueOf(rs.getString("event_type"));
        AssetDisposalLedgerFacts disposalFacts = eventType == AssetLedgerPostingEventType.DISPOSAL
                ? new AssetDisposalLedgerFacts(rs.getBigDecimal("cost_amount"),
                        rs.getBigDecimal("accumulated_depreciation"), rs.getBigDecimal("accumulated_impairment"),
                        rs.getBigDecimal("proceeds"), rs.getBigDecimal("gain"), rs.getBigDecimal("loss"),
                        proceedsReceivable)
                : null;
        return new AssetLedgerPosting(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"),
                eventType,
                rs.getString("event_source_type"), rs.getString("event_source_reference"),
                rs.getLong("workflow_posting_id"), rs.getLong("journal_id"),
                rs.getString("accounting_source_type"), rs.getString("accounting_source_reference"),
                rs.getBigDecimal("event_amount"), rs.getString("currency"),
                rs.getDate("effective_on").toLocalDate(), reversesEvidence, reversedJournal,
                rs.getString("reversal_reference"), rs.getString("reversal_reason"),
                rs.getString("recorded_by"), rs.getObject("recorded_at", OffsetDateTime.class).toInstant(),
                disposalFacts);
    };

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final AccountingService accounting;
    private final Clock clock;
    /** Serializes acquisition-key lookup and creation until the transaction completes within this JVM. */
    private final ReentrantLock acquisitionRegistrationLock = new ReentrantLock();

    /** Creates the entity-scoped asset service. */
    public JdbcAssetService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                            AccountingService accounting, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.catalog = catalog;
        this.accounting = accounting;
        this.clock = clock;
    }

    @Override
    @Transactional
    public long registerAcquisition(Actor actor, long entityId, String reference, long catalogSkuId,
                                   String serialReference, String acquisitionReference, LocalDate acquiredOn,
                                   BigDecimal costAmount, BigDecimal residualValue, int usefulLifeMonths,
                                   DepreciationMethod method, BigDecimal decliningAnnualRate,
                                   Long costCenterId, String idempotencyKey) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String assetReference = reference(reference);
        String serial = serialReference == null || serialReference.isBlank()
                ? null : text(serialReference, 80, "Serial reference");
        String sourceReference = reference(acquisitionReference);
        if (acquiredOn == null || acquiredOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Acquisition date is required and cannot be in the future.");
        }
        BigDecimal cost = exact(costAmount, 2, 19, "Acquisition cost", false);
        BigDecimal residual = exact(residualValue, 2, 19, "Residual value", true);
        if (residual.compareTo(cost) > 0) {
            throw new IllegalArgumentException("Residual value cannot exceed acquisition cost.");
        }
        if (usefulLifeMonths < 1 || usefulLifeMonths > 600) {
            throw new IllegalArgumentException("Useful life must be from 1 to 600 months.");
        }
        DepreciationMethod selectedMethod = requireMethod(method);
        BigDecimal rate = rateFor(selectedMethod, decliningAnnualRate);
        String key = idempotencyKey(idempotencyKey);
        lockAcquisitionRegistrationUntilTransactionCompletes();
        List<Asset> byKey = jdbc.query(ASSET_SELECT + " WHERE a.entity_id = ? AND a.idempotency_key = ?",
                ASSET_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            Asset existing = byKey.getFirst();
            if (existing.reference().equals(assetReference) && existing.catalogSkuId() == catalogSkuId
                    && Objects.equals(existing.serialReference(), serial)
                    && existing.acquisitionReference().equals(sourceReference)
                    && existing.acquiredOn().equals(acquiredOn) && existing.costAmount().compareTo(cost) == 0
                    && existing.residualValue().compareTo(residual) == 0
                    && existing.usefulLifeMonths() == usefulLifeMonths && existing.method() == selectedMethod
                    && Objects.equals(existing.decliningAnnualRate(), rate)
                    && Objects.equals(originalAcquisitionCostCenter(entityId, existing), costCenterId)) {
                return existing.id();
            }
            throw new IllegalArgumentException("Asset acquisition key was reused with a different payload.");
        }
        CatalogSku sku = catalog.sku(actor, entityId, catalogSkuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Select an active Catalog SKU for the asset register.");
        }
        if (sku.trackingPolicy() == TrackingPolicy.SERIAL && serial == null) {
            throw new IllegalArgumentException("Serialized Catalog SKUs require an asset serial reference.");
        }
        validateCostCenter(actor, entityId, costCenterId);
        if (exists("SELECT id FROM assets_asset WHERE entity_id = ? AND asset_reference = ?",
                entityId, assetReference)) {
            throw new IllegalArgumentException("Asset reference already exists in this legal entity.");
        }
        if (serial != null && exists("SELECT id FROM assets_asset WHERE entity_id = ? AND serial_reference = ?",
                entityId, serial)) {
            throw new IllegalArgumentException("Asset serial reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long assetId = insert("""
                INSERT INTO assets_asset (entity_id, asset_reference, catalog_sku_id, sku_reference_snapshot,
                    sku_name_snapshot, tracking_policy, serial_reference, acquisition_reference, idempotency_key,
                    acquired_on, cost_amount, residual_value, useful_life_months, method, declining_annual_rate,
                    currency, cost_center_id, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?)
                """, entityId, assetReference, sku.id(), sku.sku(), sku.name(), sku.trackingPolicy().name(),
                serial, sourceReference, key, acquiredOn, cost, residual, usefulLifeMonths,
                selectedMethod.name(), rate, entity.currency(), costCenterId, actor.id(), offset(now));
        event(actor, entityId, assetId, "ASSET", assetId, "ACQUISITION_REGISTERED",
                "Asset acquisition registered as DRAFT / NOT_POSTED: " + assetReference + ".", now);
        return assetId;
    }

    @Override
    @Transactional
    public Asset activateAsset(Actor actor, long entityId, long assetId, LocalDate inServiceOn,
                               String activationNote) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        String note = text(activationNote, 300, "Activation note");
        if (asset.status() == AssetStatus.IN_SERVICE && Objects.equals(asset.inServiceOn(), inServiceOn)) {
            return asset;
        }
        if (asset.status() != AssetStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT assets can enter service.");
        }
        if (inServiceOn == null || inServiceOn.isBefore(asset.acquiredOn())
                || inServiceOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("In-service date must be on or after acquisition and not in the future.");
        }
        ensureOpenAssetPeriod(entityId, inServiceOn.withDayOfMonth(1));
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE assets_asset SET status = 'IN_SERVICE', in_service_on = ?
                WHERE entity_id = ? AND id = ? AND status = 'DRAFT'
                """, inServiceOn, entityId, assetId);
        event(actor, entityId, assetId, "ASSET", assetId, "ASSET_ACTIVATED",
                note + " No capitalization evidence was changed.", now);
        return requireAsset(entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public Asset asset(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return requireAsset(entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public AssetPage<Asset> searchAssets(Actor actor, long entityId, String text, AssetStatus status,
                                         int page, int size) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        validatePage(text, page, size);
        StringBuilder sql = new StringBuilder(ASSET_SELECT + " WHERE a.entity_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        if (status != null) {
            sql.append(" AND a.status = ?");
            parameters.add(status.name());
        }
        String search = text.trim();
        if (!search.isEmpty()) {
            sql.append(" AND (LOWER(a.asset_reference) LIKE ? ESCAPE '!' OR LOWER(a.sku_reference_snapshot) LIKE ? ESCAPE '!'");
            sql.append(" OR LOWER(COALESCE(a.serial_reference, '')) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(search.toLowerCase()) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY a.id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        List<Asset> results = jdbc.query(sql.toString(), ASSET_ROW, parameters.toArray());
        boolean hasNext = results.size() > size;
        if (hasNext) {
            results.removeLast();
        }
        return new AssetPage<>(results, hasNext);
    }

    @Override
    @Transactional
    public DepreciationPreview previewDepreciation(Actor actor, long entityId, long assetId,
                                                   LocalDate periodStartsOn, LocalDate periodEndsOn,
                                                   String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        validateMonth(periodStartsOn, periodEndsOn);
        String key = idempotencyKey(idempotencyKey);
        List<DepreciationPreview> byKey = jdbc.query("""
                SELECT * FROM assets_depreciation_preview WHERE entity_id = ? AND idempotency_key = ?
                """, DEPRECIATION_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            DepreciationPreview existing = byKey.getFirst();
            if (existing.assetId() == assetId && existing.periodStartsOn().equals(periodStartsOn)
                    && existing.periodEndsOn().equals(periodEndsOn)) {
                return existing;
            }
            throw new IllegalArgumentException("Depreciation idempotency key was reused with a different payload.");
        }
        if (asset.status() != AssetStatus.IN_SERVICE) {
            throw new IllegalStateException("Only IN_SERVICE assets can receive depreciation previews.");
        }
        if (periodEndsOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Depreciation preview cannot be generated for a future period.");
        }
        ensureOpenAssetPeriod(entityId, periodStartsOn);
        if (exists("""
                SELECT id FROM assets_depreciation_preview
                WHERE entity_id = ? AND asset_id = ? AND period_starts_on = ?
                """, entityId, assetId, periodStartsOn)) {
            throw new IllegalStateException("A depreciation preview already exists for this asset-period.");
        }
        if (exists("""
                SELECT id FROM assets_depreciation_preview
                WHERE entity_id = ? AND asset_id = ? AND period_starts_on < ? AND status = 'PREVIEW'
                """, entityId, assetId, periodStartsOn)) {
            throw new IllegalStateException("Approve or resolve the prior depreciation preview before continuing.");
        }
        if (exists("""
                SELECT id FROM assets_impairment_preview
                WHERE entity_id = ? AND asset_id = ? AND effective_on <= ? AND status = 'PREVIEW'
                """, entityId, assetId, periodStartsOn)) {
            throw new IllegalStateException("Approve the effective impairment preview before depreciation.");
        }
        LocalDate firstServiceMonth = asset.inServiceOn().withDayOfMonth(1);
        LocalDate expectedPeriod = nextExpectedPeriod(entityId, assetId, firstServiceMonth);
        if (!periodStartsOn.equals(expectedPeriod)) {
            throw new IllegalStateException("Depreciation previews must be generated chronologically without gaps.");
        }
        Estimates estimates = estimatesFor(entityId, asset, periodStartsOn);
        LocalDate lifeEndsOn = firstServiceMonth.plusMonths(estimates.usefulLifeMonths());
        if (!periodStartsOn.isBefore(lifeEndsOn)) {
            throw new IllegalStateException("Useful life is complete; no further depreciation is permitted.");
        }
        LocalDate serviceStart = asset.inServiceOn().isAfter(periodStartsOn) ? asset.inServiceOn() : periodStartsOn;
        LocalDate serviceEnd = periodEndsOn.isBefore(lifeEndsOn.minusDays(1))
                ? periodEndsOn : lifeEndsOn.minusDays(1);
        if (serviceEnd.isBefore(serviceStart)) {
            throw new IllegalStateException("Asset is not in service during this depreciation period.");
        }
        int serviceDays = Math.toIntExact(ChronoUnit.DAYS.between(serviceStart, serviceEnd) + 1);
        int periodDays = periodStartsOn.lengthOfMonth();
        BigDecimal priorDepreciation = sum("""
                SELECT COALESCE(SUM(depreciation_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on < ? AND status = 'APPROVED_PREVIEW'
                """, entityId, assetId, periodStartsOn);
        BigDecimal priorImpairment = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2))) FROM assets_impairment_preview
                WHERE entity_id = ? AND asset_id = ? AND effective_on < ? AND status = 'APPROVED_PREVIEW'
                """, entityId, assetId, periodStartsOn);
        BigDecimal currentImpairment = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2))) FROM assets_impairment_preview
                WHERE entity_id = ? AND asset_id = ? AND effective_on = ? AND status = 'APPROVED_PREVIEW'
                """, entityId, assetId, periodStartsOn);
        BigDecimal opening = asset.costAmount().subtract(priorDepreciation).subtract(priorImpairment);
        BigDecimal depreciableNow = opening.subtract(currentImpairment).subtract(estimates.residualValue());
        if (depreciableNow.signum() < 0) {
            throw new IllegalStateException("Approved depreciation and impairment exceed the residual-value floor.");
        }
        boolean finalPeriod = !serviceEnd.isBefore(lifeEndsOn.minusDays(1));
        long elapsedMonths = ChronoUnit.MONTHS.between(firstServiceMonth, periodStartsOn);
        int remainingMonths = Math.max(1, estimates.usefulLifeMonths() - Math.toIntExact(elapsedMonths));
        BigDecimal monthlyBase;
        if (finalPeriod) {
            monthlyBase = depreciableNow;
        } else if (estimates.method() == DepreciationMethod.STRAIGHT_LINE) {
            monthlyBase = depreciableNow.divide(BigDecimal.valueOf(remainingMonths), 10, RoundingMode.HALF_UP);
        } else {
            monthlyBase = opening.subtract(currentImpairment)
                    .multiply(estimates.decliningAnnualRate())
                    .divide(new BigDecimal("1200"), 10, RoundingMode.HALF_UP);
        }
        BigDecimal depreciation = finalPeriod ? monthlyBase : monthlyBase
                .multiply(BigDecimal.valueOf(serviceDays))
                .divide(BigDecimal.valueOf(periodDays), 10, RoundingMode.HALF_UP)
                .setScale(2, RoundingMode.HALF_UP);
        if (depreciation.compareTo(depreciableNow) > 0) {
            depreciation = depreciableNow;
        }
        BigDecimal accumulated = priorDepreciation.add(depreciation);
        BigDecimal closing = opening.subtract(currentImpairment).subtract(depreciation);
        Instant now = clock.instant();
        long previewId = insert("""
                INSERT INTO assets_depreciation_preview (entity_id, asset_id, period_starts_on, period_ends_on,
                    service_days, period_days, opening_carrying_value, depreciation_amount,
                    accumulated_depreciation, impairment_amount, closing_carrying_value, residual_value,
                    method, useful_life_months, declining_annual_rate, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PREVIEW', ?, ?, ?)
                """, entityId, assetId, periodStartsOn, periodEndsOn, serviceDays, periodDays,
                opening, depreciation, accumulated, currentImpairment, closing, estimates.residualValue(),
                estimates.method().name(), estimates.usefulLifeMonths(), estimates.decliningAnnualRate(),
                key, actor.id(), offset(now));
        event(actor, entityId, assetId, "DEPRECIATION", previewId, "DEPRECIATION_PREVIEW_CREATED",
                "Non-posting depreciation preview created for " + periodStartsOn + ".", now);
        return requireDepreciation(entityId, previewId);
    }

    @Override
    @Transactional
    public DepreciationPreview approveDepreciationPreview(Actor actor, long entityId, long previewId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        DepreciationPreview existing = requireDepreciation(entityId, previewId);
        lockAsset(entityId, existing.assetId());
        DepreciationPreview preview = requireDepreciation(entityId, previewId);
        if (preview.status() == DepreciationPreviewStatus.APPROVED_PREVIEW) {
            return preview;
        }
        ensureOpenAssetPeriod(entityId, preview.periodStartsOn());
        Instant now = clock.instant();
        int updated = jdbc.update("UPDATE assets_depreciation_preview SET status = 'APPROVED_PREVIEW' "
                        + "WHERE entity_id = ? AND id = ? AND status = 'PREVIEW'",
                entityId, previewId);
        if (updated != 1) {
            DepreciationPreview current = requireDepreciation(entityId, previewId);
            if (current.status() == DepreciationPreviewStatus.APPROVED_PREVIEW) {
                return current;
            }
            throw new IllegalStateException("Depreciation preview has already changed.");
        }
        event(actor, entityId, preview.assetId(), "DEPRECIATION", previewId, "DEPRECIATION_PREVIEW_APPROVED",
                "Depreciation preview accepted for register use; no journal was posted.", now);
        return requireDepreciation(entityId, previewId);
    }

    @Override
    @Transactional
    public AssetEstimateRevision reviseEstimates(Actor actor, long entityId, long assetId,
                                                 LocalDate effectiveOn, BigDecimal residualValue,
                                                 int usefulLifeMonths, DepreciationMethod method,
                                                 BigDecimal decliningAnnualRate, String reason,
                                                 String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        if (asset.status() != AssetStatus.IN_SERVICE) {
            throw new IllegalStateException("Only IN_SERVICE assets can revise depreciation estimates.");
        }
        validateMonthStart(effectiveOn);
        if (effectiveOn.isBefore(asset.inServiceOn())) {
            throw new IllegalArgumentException("Estimate revision cannot predate the in-service date.");
        }
        BigDecimal residual = exact(residualValue, 2, 19, "Residual value", true);
        if (residual.compareTo(asset.costAmount()) > 0) {
            throw new IllegalArgumentException("Residual value cannot exceed acquisition cost.");
        }
        if (usefulLifeMonths < 1 || usefulLifeMonths > 600) {
            throw new IllegalArgumentException("Useful life must be from 1 to 600 months.");
        }
        DepreciationMethod selectedMethod = requireMethod(method);
        BigDecimal rate = rateFor(selectedMethod, decliningAnnualRate);
        String note = text(reason, 300, "Estimate revision reason");
        String key = idempotencyKey(idempotencyKey);
        List<AssetEstimateRevision> byKey = jdbc.query("""
                SELECT * FROM assets_estimate_revision WHERE entity_id = ? AND idempotency_key = ?
                """, ESTIMATE_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            AssetEstimateRevision existing = byKey.getFirst();
            if (existing.assetId() == assetId && existing.effectiveOn().equals(effectiveOn)
                    && existing.residualValue().compareTo(residual) == 0
                    && existing.usefulLifeMonths() == usefulLifeMonths && existing.method() == selectedMethod
                    && Objects.equals(existing.decliningAnnualRate(), rate) && existing.reason().equals(note)) {
                return existing;
            }
            throw new IllegalArgumentException("Estimate idempotency key was reused with different terms.");
        }
        ensureOpenAssetPeriod(entityId, effectiveOn);
        LocalDate latestPreview = latestApprovedDepreciationMonth(entityId, assetId);
        if (latestPreview != null && !effectiveOn.isAfter(latestPreview)) {
            throw new IllegalArgumentException("Estimate changes must take effect after the last approved preview.");
        }
        ensureNextCalculationMonth(entityId, asset, effectiveOn);
        if (exists("""
                SELECT id FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on >= ?
                """, entityId, assetId, effectiveOn)) {
            throw new IllegalStateException("Estimate changes cannot rewrite already generated previews.");
        }
        if (exists("SELECT id FROM assets_estimate_revision WHERE entity_id = ? AND asset_id = ? AND effective_on = ?",
                entityId, assetId, effectiveOn)) {
            throw new IllegalStateException("An estimate revision already exists for this effective month.");
        }
        BigDecimal carrying = carryingBefore(entityId, asset, effectiveOn);
        BigDecimal sameMonthImpairment = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2))) FROM assets_impairment_preview
                WHERE entity_id = ? AND asset_id = ? AND effective_on = ?
                """, entityId, assetId, effectiveOn);
        BigDecimal carryingAfterImpairment = carrying.subtract(sameMonthImpairment);
        if (carryingAfterImpairment.signum() < 0) {
            throw new IllegalStateException("Scheduled impairments exceed effective carrying value.");
        }
        if (residual.compareTo(carryingAfterImpairment) > 0) {
            throw new IllegalArgumentException("Residual value cannot exceed effective carrying value after impairments.");
        }
        LocalDate lifeEndsOn = asset.inServiceOn().withDayOfMonth(1).plusMonths(usefulLifeMonths);
        if (!effectiveOn.isBefore(lifeEndsOn)) {
            throw new IllegalArgumentException("Useful life must include the estimate revision effective month.");
        }
        Instant now = clock.instant();
        long revisionId = insert("""
                INSERT INTO assets_estimate_revision (entity_id, asset_id, effective_on, residual_value,
                    useful_life_months, method, declining_annual_rate, reason, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, effectiveOn, residual, usefulLifeMonths, selectedMethod.name(),
                rate, note, key, actor.id(), offset(now));
        event(actor, entityId, assetId, "ESTIMATE", revisionId, "ESTIMATE_REVISED",
                "Prospective depreciation estimates revised effective " + effectiveOn + ".", now);
        return requireEstimate(entityId, revisionId);
    }

    @Override
    @Transactional
    public AssetTransfer transferAsset(Actor actor, long entityId, long assetId, Long targetCostCenterId,
                                       LocalDate transferredOn, String reason, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        String note = text(reason, 300, "Transfer reason");
        String key = idempotencyKey(idempotencyKey);
        List<AssetTransfer> byKey = jdbc.query("SELECT * FROM assets_transfer WHERE entity_id = ? AND idempotency_key = ?",
                TRANSFER_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            AssetTransfer existing = byKey.getFirst();
            if (existing.assetId() == assetId && Objects.equals(existing.toCostCenterId(), targetCostCenterId)
                    && existing.transferredOn().equals(transferredOn) && existing.reason().equals(note)) {
                return existing;
            }
            throw new IllegalArgumentException("Asset transfer key was reused with a different payload.");
        }
        validateTransfer(actor, entityId, asset, targetCostCenterId, transferredOn);
        Instant now = clock.instant();
        long transferId = insert("""
                INSERT INTO assets_transfer (entity_id, asset_id, from_cost_center_id, to_cost_center_id,
                    transferred_on, reason, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, asset.costCenterId(), targetCostCenterId, transferredOn,
                note, key, actor.id(), offset(now));
        jdbc.update("UPDATE assets_asset SET cost_center_id = ? WHERE entity_id = ? AND id = ?",
                targetCostCenterId, entityId, assetId);
        event(actor, entityId, assetId, "TRANSFER", transferId, "ASSET_TRANSFERRED",
                "Asset cost-center responsibility transferred; no journal was posted.", now);
        return requireTransfer(entityId, transferId);
    }

    @Override
    @Transactional
    public AssetImpairmentPreview recordImpairment(Actor actor, long entityId, long assetId,
                                                   LocalDate effectiveOn, BigDecimal amount,
                                                   String reference, String reason, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        validateMonthStart(effectiveOn);
        BigDecimal impairment = exact(amount, 2, 19, "Impairment amount", false);
        String impairmentReference = reference(reference);
        String note = text(reason, 300, "Impairment reason");
        String key = idempotencyKey(idempotencyKey);
        List<AssetImpairmentPreview> byKey = jdbc.query("""
                SELECT * FROM assets_impairment_preview WHERE entity_id = ? AND idempotency_key = ?
                """, IMPAIRMENT_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            AssetImpairmentPreview existing = byKey.getFirst();
            if (existing.assetId() == assetId && existing.effectiveOn().equals(effectiveOn)
                    && existing.amount().compareTo(impairment) == 0
                    && existing.reference().equals(impairmentReference) && existing.reason().equals(note)) {
                return existing;
            }
            throw new IllegalArgumentException("Impairment key was reused with a different payload.");
        }
        if (asset.status() != AssetStatus.IN_SERVICE) {
            throw new IllegalStateException("Only IN_SERVICE assets can record an impairment preview.");
        }
        ensureOpenAssetPeriod(entityId, effectiveOn);
        LocalDate latestPreview = latestApprovedDepreciationMonth(entityId, assetId);
        if (effectiveOn.isBefore(asset.inServiceOn())
                || (latestPreview != null && !effectiveOn.isAfter(latestPreview))
                || exists("""
                SELECT id FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on >= ?
                """, entityId, assetId, effectiveOn)) {
            throw new IllegalStateException("Impairment must be entered before the effective month's depreciation preview.");
        }
        ensureNextCalculationMonth(entityId, asset, effectiveOn);
        BigDecimal carrying = carryingBefore(entityId, asset, effectiveOn);
        BigDecimal residual = estimatesFor(entityId, asset, effectiveOn).residualValue();
        BigDecimal sameMonthImpairment = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2))) FROM assets_impairment_preview
                WHERE entity_id = ? AND asset_id = ? AND effective_on = ?
                """, entityId, assetId, effectiveOn);
        if (impairment.compareTo(carrying.subtract(residual).subtract(sameMonthImpairment)) > 0) {
            throw new IllegalArgumentException("Impairment cannot reduce carrying value below residual value.");
        }
        BigDecimal carryingAfter = carrying.subtract(sameMonthImpairment).subtract(impairment);
        if (exists("SELECT id FROM assets_impairment_preview WHERE entity_id = ? AND reference = ?",
                entityId, impairmentReference)) {
            throw new IllegalArgumentException("Impairment reference already exists in this entity.");
        }
        Instant now = clock.instant();
        long impairmentId = insert("""
                INSERT INTO assets_impairment_preview (entity_id, asset_id, effective_on, amount,
                    carrying_value_after, reference, reason, idempotency_key, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PREVIEW', ?, ?)
                """, entityId, assetId, effectiveOn, impairment, carryingAfter, impairmentReference, note, key,
                actor.id(), offset(now));
        event(actor, entityId, assetId, "IMPAIRMENT", impairmentId, "IMPAIRMENT_PREVIEW_CREATED",
                "Non-posting impairment estimate created.", now);
        return requireImpairment(entityId, impairmentId);
    }

    @Override
    @Transactional
    public AssetImpairmentPreview approveImpairmentPreview(Actor actor, long entityId, long impairmentId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        AssetImpairmentPreview existing = requireImpairment(entityId, impairmentId);
        lockAsset(entityId, existing.assetId());
        AssetImpairmentPreview impairment = requireImpairment(entityId, impairmentId);
        if (impairment.status() == DepreciationPreviewStatus.APPROVED_PREVIEW) {
            return impairment;
        }
        Asset asset = requireAsset(entityId, impairment.assetId());
        if (asset.status() != AssetStatus.IN_SERVICE) {
            throw new IllegalStateException("Only IN_SERVICE assets can approve impairment previews.");
        }
        ensureOpenAssetPeriod(entityId, impairment.effectiveOn());
        ensureNextCalculationMonth(entityId, asset, impairment.effectiveOn());
        if (exists("""
                SELECT id FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on = ?
                """, entityId, impairment.assetId(), impairment.effectiveOn())) {
            throw new IllegalStateException("Depreciation exists for the impairment effective month.");
        }
        BigDecimal carrying = carryingBefore(entityId, asset, impairment.effectiveOn());
        BigDecimal residual = estimatesFor(entityId, asset, impairment.effectiveOn()).residualValue();
        BigDecimal sameMonthImpairments = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2))) FROM assets_impairment_preview
                WHERE entity_id = ? AND asset_id = ? AND effective_on = ?
                """, entityId, asset.id(), impairment.effectiveOn());
        if (sameMonthImpairments.compareTo(carrying.subtract(residual)) > 0) {
            throw new IllegalStateException("The impairment timeline exceeds effective carrying value after revisions.");
        }
        Instant now = clock.instant();
        int updated = jdbc.update("UPDATE assets_impairment_preview SET status = 'APPROVED_PREVIEW' "
                        + "WHERE entity_id = ? AND id = ? AND status = 'PREVIEW'",
                entityId, impairmentId);
        if (updated != 1) {
            AssetImpairmentPreview current = requireImpairment(entityId, impairmentId);
            if (current.status() == DepreciationPreviewStatus.APPROVED_PREVIEW) {
                return current;
            }
            throw new IllegalStateException("Impairment preview has already changed.");
        }
        event(actor, entityId, impairment.assetId(), "IMPAIRMENT", impairmentId, "IMPAIRMENT_PREVIEW_APPROVED",
                "Impairment accepted for register calculations; no journal was posted.", now);
        return requireImpairment(entityId, impairmentId);
    }

    @Override
    @Transactional
    public AssetMaintenanceRecord recordMaintenance(Actor actor, long entityId, long assetId,
                                                    LocalDate servicedOn, String category, String description,
                                                    String sourceReference, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        if (asset.status() == AssetStatus.DRAFT) {
            throw new IllegalStateException("Maintenance can only be recorded for an in-service or disposed asset.");
        }
        if (servicedOn == null || servicedOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Service date is required and cannot be in the future.");
        }
        ensureOpenAssetPeriod(entityId, servicedOn.withDayOfMonth(1));
        String maintenanceCategory = text(category, 60, "Maintenance category");
        String detail = text(description, 240, "Maintenance description");
        String source = reference(sourceReference);
        String key = idempotencyKey(idempotencyKey);
        List<AssetMaintenanceRecord> byKey = jdbc.query("""
                SELECT * FROM assets_maintenance WHERE entity_id = ? AND idempotency_key = ?
                """, MAINTENANCE_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            AssetMaintenanceRecord existing = byKey.getFirst();
            if (existing.assetId() == assetId && existing.servicedOn().equals(servicedOn)
                    && existing.category().equals(maintenanceCategory) && existing.description().equals(detail)
                    && existing.sourceReference().equals(source)) {
                return existing;
            }
            throw new IllegalArgumentException("Maintenance key was reused with a different payload.");
        }
        Instant now = clock.instant();
        long maintenanceId = insert("""
                INSERT INTO assets_maintenance (entity_id, asset_id, serviced_on, category, description,
                    source_reference, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, servicedOn, maintenanceCategory, detail, source, key,
                actor.id(), offset(now));
        event(actor, entityId, assetId, "MAINTENANCE", maintenanceId, "MAINTENANCE_RECORDED",
                "Maintenance log stored; any expense remains in Payables.", now);
        return requireMaintenance(entityId, maintenanceId);
    }

    @Override
    @Transactional
    public AssetDisposalPreview disposeAsset(Actor actor, long entityId, long assetId, LocalDate disposedOn,
                                             BigDecimal proceeds, String reference, String reason,
                                             String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        BigDecimal exactProceeds = exact(proceeds, 2, 19, "Disposal proceeds", true);
        String disposalReference = reference(reference);
        String note = text(reason, 300, "Disposal reason");
        String key = idempotencyKey(idempotencyKey);
        List<AssetDisposalPreview> byKey = jdbc.query(DISPOSAL_SELECT
                + " WHERE d.entity_id = ? AND d.idempotency_key = ?", DISPOSAL_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            AssetDisposalPreview existing = byKey.getFirst();
            if (existing.assetId() == assetId && existing.disposedOn().equals(disposedOn)
                    && existing.proceeds().compareTo(exactProceeds) == 0
                    && existing.reference().equals(disposalReference) && existing.reason().equals(note)) {
                return existing;
            }
            throw new IllegalArgumentException("Disposal key was reused with a different payload.");
        }
        BigDecimal carryingValue = disposalCarryingValue(entityId, asset, disposedOn);
        BigDecimal gainLoss = exactProceeds.subtract(carryingValue);
        Instant now = clock.instant();
        long disposalId = insert("""
                INSERT INTO assets_disposal_preview (entity_id, asset_id, disposed_on, carrying_value,
                    proceeds, estimated_gain_loss, reference, reason, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, disposedOn, carryingValue, exactProceeds, gainLoss,
                disposalReference, note, key, actor.id(), offset(now));
        jdbc.update("UPDATE assets_asset SET status = 'DISPOSED', disposed_on = ? WHERE entity_id = ? AND id = ?",
                disposedOn, entityId, assetId);
        event(actor, entityId, assetId, "DISPOSAL", disposalId, "DISPOSAL_PREVIEW_CREATED",
                "Asset removed from the operational register; estimated gain/loss is not posted.", now);
        return requireDisposal(entityId, assetId);
    }


    @Override
    @Transactional
    public AssetActionReview reviewTransfer(Actor actor, long entityId, long assetId,
                                            Long targetCostCenterId, LocalDate transferredOn) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        validateTransfer(actor, entityId, asset, targetCostCenterId, transferredOn);
        return new AssetActionReview(asset, assetRevision(entityId, assetId), null);
    }

    @Override
    @Transactional
    public AssetActionReview reviewDisposal(Actor actor, long entityId, long assetId,
                                            LocalDate disposedOn, BigDecimal proceeds) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        Asset asset = requireAsset(entityId, assetId);
        exact(proceeds, 2, 19, "Disposal proceeds", true);
        return new AssetActionReview(asset, assetRevision(entityId, assetId),
                disposalCarryingValue(entityId, asset, disposedOn));
    }

    @Override
    @Transactional
    public AssetTransfer confirmTransfer(Actor actor, long entityId, long assetId, Long targetCostCenterId,
                                          LocalDate transferredOn, String reason, String idempotencyKey,
                                          long reviewedRevision) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        if (!exists("SELECT id FROM assets_transfer WHERE entity_id = ? AND idempotency_key = ?",
                entityId, idempotencyKey)) {
            requireReviewedRevision(entityId, assetId, reviewedRevision);
        }
        return transferAsset(actor, entityId, assetId, targetCostCenterId, transferredOn, reason, idempotencyKey);
    }

    @Override
    @Transactional
    public AssetDisposalPreview confirmDisposal(Actor actor, long entityId, long assetId, LocalDate disposedOn,
                                                BigDecimal proceeds, String reference, String reason,
                                                String idempotencyKey, long reviewedRevision) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockAsset(entityId, assetId);
        if (!exists("SELECT id FROM assets_disposal_preview WHERE entity_id = ? AND idempotency_key = ?",
                entityId, idempotencyKey)) {
            requireReviewedRevision(entityId, assetId, reviewedRevision);
        }
        return disposeAsset(actor, entityId, assetId, disposedOn, proceeds, reference, reason, idempotencyKey);
    }

    /** Reads the opaque revision from immutable owned history while holding the asset lock. */
    private long assetRevision(long entityId, long assetId) {
        return jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM assets_history WHERE entity_id = ? AND asset_id = ?",
                Long.class, entityId, assetId);
    }

    /** Rejects stale register facts in the same transaction that will execute the command. */
    private void requireReviewedRevision(long entityId, long assetId, long reviewedRevision) {
        if (reviewedRevision != assetRevision(entityId, assetId)) {
            throw new IllegalStateException("Asset changed after review. Review the current facts again before confirming.");
        }
    }

    /** Validates transfer eligibility without creating any event or changing the register. */
    private void validateTransfer(Actor actor, long entityId, Asset asset, Long targetCostCenterId,
                                  LocalDate transferredOn) {
        long assetId = asset.id();
        if (asset.status() != AssetStatus.IN_SERVICE) {
            throw new IllegalStateException("Only IN_SERVICE assets can transfer cost centers.");
        }
        if (transferredOn == null || transferredOn.isAfter(LocalDate.now(clock))
                || transferredOn.isBefore(asset.inServiceOn())) {
            throw new IllegalArgumentException("Transfer date must be on or after service and not in the future.");
        }
        ensureOpenAssetPeriod(entityId, transferredOn.withDayOfMonth(1));
        LocalDate latestTransferOn = latestTransferDate(entityId, assetId);
        if (latestTransferOn != null && transferredOn.isBefore(latestTransferOn)) {
            throw new IllegalStateException("Transfer date cannot precede a later recorded asset transfer.");
        }
        validateCostCenter(actor, entityId, targetCostCenterId);
        if (Objects.equals(asset.costCenterId(), targetCostCenterId)) {
            throw new IllegalArgumentException("Asset already belongs to that cost center.");
        }
    }

    /** Resolves the disposal estimate using the same eligibility rules as the register command. */
    private BigDecimal disposalCarryingValue(long entityId, Asset asset, LocalDate disposedOn) {
        long assetId = asset.id();
        if (asset.status() != AssetStatus.IN_SERVICE) {
            throw new IllegalStateException("Only IN_SERVICE assets can be disposed.");
        }
        if (disposedOn == null || disposedOn.isAfter(LocalDate.now(clock))
                || disposedOn.isBefore(asset.inServiceOn())
                || !disposedOn.equals(disposedOn.with(TemporalAdjusters.lastDayOfMonth()))) {
            throw new IllegalArgumentException("Disposal is recorded at a non-future month-end on/after service.");
        }
        ensureOpenAssetPeriod(entityId, disposedOn.withDayOfMonth(1));
        LocalDate monthStart = disposedOn.withDayOfMonth(1);
        if (exists("""
                SELECT id FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on > ?
                """, entityId, assetId, monthStart)) {
            throw new IllegalStateException("Asset cannot be disposed before a later recorded depreciation preview.");
        }
        List<DepreciationPreview> depreciation = jdbc.query("""
                SELECT * FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on = ?
                """, DEPRECIATION_ROW, entityId, assetId, monthStart);
        BigDecimal carryingValue;
        if (depreciation.isEmpty()) {
            if (requiresDepreciationPreview(entityId, asset, monthStart)) {
                throw new IllegalStateException("Approve the disposal-month depreciation preview before disposal.");
            }
            carryingValue = carryingBefore(entityId, asset, monthStart);
        } else if (depreciation.getFirst().status() != DepreciationPreviewStatus.APPROVED_PREVIEW) {
            throw new IllegalStateException("Approve the disposal-month depreciation preview before disposal.");
        } else {
            carryingValue = depreciation.getFirst().closingCarryingValue();
        }
        return carryingValue;
    }

    @Override
    @Transactional
    public AssetPeriodClose closeAssetPeriod(Actor actor, long entityId, LocalDate periodStartsOn,
                                             LocalDate periodEndsOn, String reason, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        validateMonth(periodStartsOn, periodEndsOn);
        if (periodEndsOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Asset register cannot close a future month.");
        }
        String note = text(reason, 300, "Period close reason");
        String key = idempotencyKey(idempotencyKey);
        List<AssetPeriodClose> byKey = jdbc.query("""
                SELECT * FROM assets_period_close WHERE entity_id = ? AND idempotency_key = ?
                """, CLOSE_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            AssetPeriodClose existing = byKey.getFirst();
            if (existing.periodStartsOn().equals(periodStartsOn) && existing.periodEndsOn().equals(periodEndsOn)
                    && existing.reason().equals(note)) {
                return existing;
            }
            throw new IllegalArgumentException("Asset close key was reused with a different period or reason.");
        }
        if (exists("SELECT id FROM assets_period_close WHERE entity_id = ? AND period_starts_on = ?",
                entityId, periodStartsOn)) {
            throw new IllegalStateException("Asset register period is already closed.");
        }
        List<Long> assets = jdbc.query("""
                SELECT id FROM assets_asset WHERE entity_id = ? AND in_service_on <= ?
                    AND (status = 'IN_SERVICE' OR (status = 'DISPOSED' AND disposed_on >= ?))
                ORDER BY id
                """, (rs, row) -> rs.getLong("id"), entityId, periodEndsOn, periodStartsOn);
        for (Long assetId : assets) {
            List<DepreciationPreview> depreciation = jdbc.query("""
                    SELECT * FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                        AND period_starts_on = ?
                    """, DEPRECIATION_ROW, entityId, assetId, periodStartsOn);
            if (!depreciation.isEmpty()) {
                if (depreciation.getFirst().status() != DepreciationPreviewStatus.APPROVED_PREVIEW) {
                    throw new IllegalStateException("Approve every eligible asset depreciation preview before close.");
                }
                continue;
            }
            Asset asset = requireAsset(entityId, assetId);
            if (requiresDepreciationPreview(entityId, asset, periodStartsOn)) {
                throw new IllegalStateException("Approve every eligible asset depreciation preview before close.");
            }
        }
        Instant now = clock.instant();
        long closeId = insert("""
                INSERT INTO assets_period_close (entity_id, period_starts_on, period_ends_on, reason,
                    idempotency_key, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, 'CLOSED_PREVIEW', ?, ?)
                """, entityId, periodStartsOn, periodEndsOn, note, key, actor.id(), offset(now));
        event(actor, entityId, null, "PERIOD_CLOSE", closeId, "ASSET_PERIOD_CLOSED",
                "Asset register preview period closed; Accounting period is unchanged.", now);
        return requireClose(entityId, closeId);
    }

    @Override
    @Transactional(readOnly = true)
    public AssetRegisterSummary registerSummary(Actor actor, long entityId) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        BigDecimal acquisitionCost = sum("""
                SELECT COALESCE(SUM(cost_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_asset WHERE entity_id = ?
                """, entityId);
        BigDecimal depreciation = sum("""
                SELECT COALESCE(SUM(depreciation_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_depreciation_preview WHERE entity_id = ? AND status = 'APPROVED_PREVIEW'
                """, entityId);
        BigDecimal impairments = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_impairment_preview WHERE entity_id = ? AND status = 'APPROVED_PREVIEW'
                """, entityId);
        BigDecimal activeCost = sum("""
                SELECT COALESCE(SUM(cost_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_asset WHERE entity_id = ? AND status <> 'DISPOSED'
                """, entityId);
        BigDecimal activeDepreciation = sum("""
                SELECT COALESCE(SUM(d.depreciation_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_depreciation_preview d JOIN assets_asset a
                    ON a.entity_id = d.entity_id AND a.id = d.asset_id
                WHERE d.entity_id = ? AND d.status = 'APPROVED_PREVIEW' AND a.status <> 'DISPOSED'
                """, entityId);
        BigDecimal activeImpairment = sum("""
                SELECT COALESCE(SUM(i.amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_impairment_preview i JOIN assets_asset a
                    ON a.entity_id = i.entity_id AND a.id = i.asset_id
                WHERE i.entity_id = ? AND i.status = 'APPROVED_PREVIEW' AND a.status <> 'DISPOSED'
                """, entityId);
        BigDecimal carrying = activeCost.subtract(activeDepreciation).subtract(activeImpairment);
        BigDecimal proceeds = sum("""
                SELECT COALESCE(SUM(proceeds), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_disposal_preview WHERE entity_id = ?
                """, entityId);
        BigDecimal gainLoss = sum("""
                SELECT COALESCE(SUM(estimated_gain_loss), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_disposal_preview WHERE entity_id = ?
                """, entityId);
        Long activeCount = jdbc.queryForObject("SELECT COUNT(*) FROM assets_asset WHERE entity_id = ? AND status = 'IN_SERVICE'",
                Long.class, entityId);
        Long disposedCount = jdbc.queryForObject("SELECT COUNT(*) FROM assets_asset WHERE entity_id = ? AND status = 'DISPOSED'",
                Long.class, entityId);
        return new AssetRegisterSummary(acquisitionCost, depreciation, impairments, carrying, proceeds, gainLoss,
                activeCount, disposedCount, entity.currency(), AssetLedgerStatus.PREVIEW_ONLY);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetCostCenterSummary> costCenterReport(Actor actor, long entityId) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        return jdbc.query("""
                SELECT a.cost_center_id,
                    COUNT(*) AS registered_assets,
                    SUM(CASE WHEN a.status = 'DRAFT' THEN 1 ELSE 0 END) AS draft_assets,
                    SUM(CASE WHEN a.status = 'IN_SERVICE' THEN 1 ELSE 0 END) AS in_service_assets,
                    SUM(a.cost_amount) AS acquisition_cost,
                    SUM(COALESCE(d.amount, CAST(0 AS DECIMAL(19, 2)))) AS accumulated_depreciation,
                    SUM(COALESCE(i.amount, CAST(0 AS DECIMAL(19, 2)))) AS approved_impairments,
                    SUM(a.cost_amount - COALESCE(d.amount, CAST(0 AS DECIMAL(19, 2)))
                        - COALESCE(i.amount, CAST(0 AS DECIMAL(19, 2)))) AS estimated_carrying_value
                FROM assets_asset a
                LEFT JOIN (
                    SELECT entity_id, asset_id, SUM(depreciation_amount) AS amount
                    FROM assets_depreciation_preview WHERE status = 'APPROVED_PREVIEW'
                    GROUP BY entity_id, asset_id
                ) d ON d.entity_id = a.entity_id AND d.asset_id = a.id
                LEFT JOIN (
                    SELECT entity_id, asset_id, SUM(amount) AS amount
                    FROM assets_impairment_preview WHERE status = 'APPROVED_PREVIEW'
                    GROUP BY entity_id, asset_id
                ) i ON i.entity_id = a.entity_id AND i.asset_id = a.id
                WHERE a.entity_id = ? AND a.status <> 'DISPOSED'
                GROUP BY a.cost_center_id
                ORDER BY CASE WHEN a.cost_center_id IS NULL THEN 0 ELSE 1 END, a.cost_center_id
                """, (rs, row) -> {
            long id = rs.getLong("cost_center_id");
            Long costCenterId = rs.wasNull() ? null : id;
            return new AssetCostCenterSummary(costCenterId, rs.getLong("registered_assets"),
                    rs.getLong("draft_assets"), rs.getLong("in_service_assets"),
                    rs.getBigDecimal("acquisition_cost"), rs.getBigDecimal("accumulated_depreciation"),
                    rs.getBigDecimal("approved_impairments"), rs.getBigDecimal("estimated_carrying_value"),
                    entity.currency(), AssetLedgerStatus.PREVIEW_ONLY);
        }, entityId);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AssetLedgerReconciliation ledgerReconciliation(Actor actor, long entityId, LocalDate asOf) {
        requireAdministrator(actor);
        if (asOf == null) {
            throw new IllegalArgumentException("A reconciliation cutoff date is required.");
        }
        LegalEntity entity = platform.legalEntity(actor, entityId);

        List<AssetLedgerPosting> evidence = jdbc.query("""
                SELECT * FROM assets_ledger_posting_evidence
                WHERE entity_id = ? ORDER BY effective_on, id
                """, LEDGER_POSTING_ROW, entityId);
        Map<Long, AssetLedgerPosting> evidenceById = new HashMap<>();
        Map<Long, AssetLedgerPosting> reversalsByEvidenceId = new HashMap<>();
        for (AssetLedgerPosting posting : evidence) {
            evidenceById.put(posting.id(), posting);
            if (posting.reversesEvidenceId() != null) {
                reversalsByEvidenceId.put(posting.reversesEvidenceId(), posting);
            }
        }

        AccountingAccount fixedAssetCost = accounting.requireMappedAccount(actor, entityId, AccountRole.FIXED_ASSET_COST);
        AccountingAccount accumulatedDepreciation = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCUMULATED_DEPRECIATION);
        AccountingAccount accumulatedImpairment = accounting.requireMappedAccount(actor, entityId,
                AccountRole.ACCUMULATED_IMPAIRMENT);
        if (fixedAssetCost.id() == accumulatedDepreciation.id()
                || fixedAssetCost.id() == accumulatedImpairment.id()
                || accumulatedDepreciation.id() == accumulatedImpairment.id()) {
            throw new IllegalStateException("Fixed-asset reconciliation requires distinct mapped control accounts.");
        }

        BigDecimal registerGrossCost = new BigDecimal("0.00");
        BigDecimal registerAccumulatedDepreciation = new BigDecimal("0.00");
        BigDecimal registerAccumulatedImpairment = new BigDecimal("0.00");
        for (AssetLedgerPosting posting : evidence) {
            if (posting.effectiveOn().isAfter(asOf)) {
                continue;
            }
            JournalEntry journal = validateReconciliationEvidence(actor, entity, posting,
                    evidenceById, reversalsByEvidenceId);
            switch (posting.eventType()) {
                case CAPITALIZATION -> registerGrossCost = registerGrossCost.add(posting.eventAmount());
                case DEPRECIATION -> registerAccumulatedDepreciation =
                        registerAccumulatedDepreciation.add(posting.eventAmount());
                case IMPAIRMENT -> registerAccumulatedImpairment =
                        registerAccumulatedImpairment.add(posting.eventAmount());
                case CAPITALIZATION_REVERSAL -> registerGrossCost = registerGrossCost.subtract(posting.eventAmount());
                case DISPOSAL -> {
                    if ((journal.status() == JournalStatus.POSTED || journal.status() == JournalStatus.REVERSED)
                            && !disposalReversedAsOf(actor, entity, journal, asOf)) {
                        AssetDisposalLedgerFacts facts = posting.disposalFacts();
                        registerGrossCost = registerGrossCost.subtract(facts.costAmount());
                        registerAccumulatedDepreciation =
                                registerAccumulatedDepreciation.subtract(facts.accumulatedDepreciation());
                        registerAccumulatedImpairment =
                                registerAccumulatedImpairment.subtract(facts.accumulatedImpairment());
                    }
                }
            }
        }

        List<TrialBalanceRow> trialBalance = accounting.trialBalance(actor, entityId, asOf);
        BigDecimal ledgerGrossCost = trialBalanceBalance(trialBalance, fixedAssetCost.id(), false);
        BigDecimal ledgerAccumulatedDepreciation =
                trialBalanceBalance(trialBalance, accumulatedDepreciation.id(), true);
        BigDecimal ledgerAccumulatedImpairment =
                trialBalanceBalance(trialBalance, accumulatedImpairment.id(), true);
        BigDecimal registerNetCarryingValue = registerGrossCost
                .subtract(registerAccumulatedDepreciation).subtract(registerAccumulatedImpairment);
        BigDecimal ledgerNetCarryingValue = ledgerGrossCost
                .subtract(ledgerAccumulatedDepreciation).subtract(ledgerAccumulatedImpairment);

        return new AssetLedgerReconciliation(entityId, asOf, entity.currency(), registerGrossCost, ledgerGrossCost,
                ledgerGrossCost.subtract(registerGrossCost), registerAccumulatedDepreciation,
                ledgerAccumulatedDepreciation, ledgerAccumulatedDepreciation.subtract(registerAccumulatedDepreciation),
                registerAccumulatedImpairment, ledgerAccumulatedImpairment,
                ledgerAccumulatedImpairment.subtract(registerAccumulatedImpairment), registerNetCarryingValue,
                ledgerNetCarryingValue, ledgerNetCarryingValue.subtract(registerNetCarryingValue));
    }

    private JournalEntry validateReconciliationEvidence(Actor actor, LegalEntity entity, AssetLedgerPosting posting,
                                                        Map<Long, AssetLedgerPosting> evidenceById,
                                                        Map<Long, AssetLedgerPosting> reversalsByEvidenceId) {
        try {
            validateLedgerEventKey(posting.eventType(), posting.eventSourceType(),
                    posting.eventSourceReference(), posting.assetId());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Unsupported or invalid asset ledger evidence source.", ex);
        }
        if (posting.entityId() != entity.id() || posting.workflowPostingId() <= 0 || posting.journalId() <= 0
                || posting.eventAmount() == null || posting.eventAmount().signum() < 0
                || (posting.eventType() != AssetLedgerPostingEventType.DISPOSAL
                    && posting.eventAmount().signum() == 0)
                || !entity.currency().equals(posting.currency())) {
            throw new IllegalStateException("Asset ledger evidence is incomplete or inconsistent with its entity.");
        }
        if (posting.eventType() == AssetLedgerPostingEventType.DISPOSAL) {
            validateDisposalEvidenceFacts(posting);
        }

        AssetLedgerPosting reversedEvidence = null;
        if (posting.eventType() == AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL) {
            reversedEvidence = posting.reversesEvidenceId() == null
                    ? null : evidenceById.get(posting.reversesEvidenceId());
            if (reversedEvidence == null
                    || reversedEvidence.eventType() != AssetLedgerPostingEventType.CAPITALIZATION
                    || reversedEvidence.assetId() != posting.assetId()
                    || reversedEvidence.workflowPostingId() != posting.workflowPostingId()
                    || !Objects.equals(posting.reversedJournalId(), reversedEvidence.journalId())
                    || posting.eventAmount().compareTo(reversedEvidence.eventAmount()) != 0
                    || posting.effectiveOn().isBefore(reversedEvidence.effectiveOn())
                    || reversalsByEvidenceId.get(reversedEvidence.id()) != posting) {
                throw new IllegalStateException("Capitalization reversal evidence does not match its original event.");
            }
        }

        String expectedSourceType = switch (posting.eventType()) {
            case CAPITALIZATION -> CAPITALIZATION_SOURCE_TYPE;
            case DEPRECIATION -> DEPRECIATION_SOURCE_TYPE;
            case IMPAIRMENT -> IMPAIRMENT_SOURCE_TYPE;
            case CAPITALIZATION_REVERSAL -> "REVERSAL";
            case DISPOSAL -> DISPOSAL_SOURCE_TYPE;
        };
        String expectedSourceReference = posting.eventType() == AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL
                ? "JOURNAL-" + reversedEvidence.journalId() : posting.eventSourceReference();
        if (!expectedSourceType.equals(posting.accountingSourceType())
                || !expectedSourceReference.equals(posting.accountingSourceReference())) {
            throw new IllegalStateException("Asset evidence does not identify its supported Accounting source.");
        }

        JournalEntry journal;
        try {
            journal = accounting.journal(actor, entity.id(), posting.journalId());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Asset evidence references a missing Accounting journal.", ex);
        }
        if (journal.entityId() != entity.id() || journal.id() != posting.journalId()
                || !entity.currency().equals(journal.currency())
                || !posting.effectiveOn().equals(journal.journalDate())
                || !expectedSourceType.equals(journal.sourceType())
                || !expectedSourceReference.equals(journal.sourceReference())) {
            throw new IllegalStateException("Asset evidence does not match its Accounting journal.");
        }

        if (posting.eventType() == AssetLedgerPostingEventType.CAPITALIZATION) {
            AssetLedgerPosting reversal = reversalsByEvidenceId.get(posting.id());
            if ((journal.status() == JournalStatus.REVERSED)
                    != (reversal != null)
                    || (reversal != null && !Objects.equals(journal.reversedById(), reversal.journalId()))
                    || (journal.status() != JournalStatus.POSTED && journal.status() != JournalStatus.REVERSED)) {
                throw new IllegalStateException("Capitalization journal and Assets reversal evidence disagree.");
            }
        } else if (posting.eventType() == AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL) {
            JournalEntry originalJournal;
            try {
                originalJournal = accounting.journal(actor, entity.id(), reversedEvidence.journalId());
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Capitalization reversal references a missing original journal.", ex);
            }
            if (journal.status() != JournalStatus.POSTED
                    || !Objects.equals(journal.reversalOfId(), reversedEvidence.journalId())
                    || originalJournal.status() != JournalStatus.REVERSED
                    || !Objects.equals(originalJournal.reversedById(), journal.id())
                    || !Objects.equals(posting.reversalReference(), journal.reference())) {
                throw new IllegalStateException("Accounting journal is not the posted reversal in Assets evidence.");
            }
        } else if (posting.eventType() == AssetLedgerPostingEventType.DISPOSAL) {
            if (journal.status() == JournalStatus.POSTED || journal.status() == JournalStatus.REVERSED) {
                requireBalancedJournal(journal);
            }
        } else if (journal.status() != JournalStatus.POSTED) {
            throw new IllegalStateException("Depreciation and impairment evidence requires a posted journal.");
        }
        return journal;
    }

    private void validateDisposalEvidenceFacts(AssetLedgerPosting posting) {
        AssetDisposalLedgerFacts facts = posting.disposalFacts();
        if (facts == null || facts.costAmount() == null || facts.accumulatedDepreciation() == null
                || facts.accumulatedImpairment() == null || facts.proceeds() == null
                || facts.gain() == null || facts.loss() == null || facts.costAmount().signum() <= 0
                || facts.accumulatedDepreciation().signum() < 0 || facts.accumulatedImpairment().signum() < 0
                || facts.proceeds().signum() < 0 || facts.gain().signum() < 0 || facts.loss().signum() < 0) {
            throw new IllegalStateException("Disposal evidence has incomplete or invalid financial facts.");
        }
        BigDecimal netBookValue = facts.costAmount()
                .subtract(facts.accumulatedDepreciation()).subtract(facts.accumulatedImpairment());
        BigDecimal gainOrLoss = facts.proceeds().subtract(netBookValue);
        if (netBookValue.signum() < 0 || !sameAmount(posting.eventAmount(), netBookValue)
                || !sameAmount(facts.gain(), gainOrLoss.max(BigDecimal.ZERO))
                || !sameAmount(facts.loss(), gainOrLoss.negate().max(BigDecimal.ZERO))
                || (facts.proceeds().signum() > 0
                    && (facts.proceedsReceivableId() == null || facts.proceedsReceivableId() <= 0))
                || (facts.proceeds().signum() == 0 && facts.proceedsReceivableId() != null)) {
            throw new IllegalStateException("Disposal evidence facts do not balance to its carrying value.");
        }
    }

    private boolean disposalReversedAsOf(Actor actor, LegalEntity entity, JournalEntry disposalJournal,
                                         LocalDate asOf) {
        if (disposalJournal.status() != JournalStatus.REVERSED) {
            return false;
        }
        if (disposalJournal.reversedById() == null) {
            throw new IllegalStateException("Reversed disposal journal does not identify its Accounting reversal.");
        }
        JournalEntry reversal;
        try {
            reversal = accounting.journal(actor, entity.id(), disposalJournal.reversedById());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Disposal reversal references a missing Accounting journal.", ex);
        }
        if (reversal.entityId() != entity.id() || reversal.status() != JournalStatus.POSTED
                || !Objects.equals(reversal.reversalOfId(), disposalJournal.id())
                || !Objects.equals(disposalJournal.reversedById(), reversal.id())
                || !entity.currency().equals(reversal.currency())
                || !"REVERSAL".equals(reversal.sourceType())
                || !("JOURNAL-" + disposalJournal.id()).equals(reversal.sourceReference())
                || reversal.journalDate().isBefore(disposalJournal.journalDate())) {
            throw new IllegalStateException("Accounting journal does not identify a valid posted disposal reversal.");
        }
        requireBalancedJournal(reversal);
        if (!exactOppositeLines(disposalJournal, reversal)) {
            throw new IllegalStateException("Disposal reversal journal does not exactly reverse its original journal.");
        }
        return !reversal.journalDate().isAfter(asOf);
    }

    private BigDecimal trialBalanceBalance(List<TrialBalanceRow> trialBalance, long accountId, boolean creditNormal) {
        return trialBalance.stream().filter(row -> row.accountId() == accountId).findFirst()
                .map(row -> creditNormal ? row.creditBalance().subtract(row.debitBalance())
                        : row.debitBalance().subtract(row.creditBalance()))
                .orElse(new BigDecimal("0.00"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetEstimateRevision> estimateRevisions(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        return jdbc.query("""
                SELECT * FROM assets_estimate_revision WHERE entity_id = ? AND asset_id = ?
                ORDER BY effective_on, id
                """, ESTIMATE_ROW, entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DepreciationPreview> depreciationPreviews(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        return jdbc.query("""
                SELECT * FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                ORDER BY period_starts_on, id
                """, DEPRECIATION_ROW, entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetTransfer> transfers(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        return jdbc.query("SELECT * FROM assets_transfer WHERE entity_id = ? AND asset_id = ? ORDER BY transferred_on, id",
                TRANSFER_ROW, entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public AssetPostingSource postingSource(Actor actor, long entityId, long assetId,
                                            AssetPostingSourceType eventType, long eventId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        if (eventType == null || eventId <= 0) {
            throw new IllegalArgumentException("An asset event type and positive event ID are required.");
        }
        Asset asset = requireAsset(entityId, assetId);
        return switch (eventType) {
            case DEPRECIATION -> {
                DepreciationPreview preview = requireDepreciation(entityId, eventId);
                requireSourceAsset(preview.assetId(), assetId);
                if (preview.status() != DepreciationPreviewStatus.APPROVED_PREVIEW) {
                    throw new IllegalStateException("Only an approved depreciation preview can supply posting facts.");
                }
                LocalDate effectiveOn = preview.periodEndsOn();
                yield new AssetPostingSource(entityId, assetId, asset.acquisitionReference(),
                        eventType, preview.id(), effectiveOn, preview.depreciationAmount(),
                        preview.closingCarryingValue(), null, null, asset.currency(),
                        effectiveCostCenter(entityId, asset, effectiveOn), AssetPostingSourceStatus.APPROVED_PREVIEW,
                        "FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:" + YearMonth.from(preview.periodStartsOn()));
            }
            case IMPAIRMENT -> {
                AssetImpairmentPreview preview = requireImpairment(entityId, eventId);
                requireSourceAsset(preview.assetId(), assetId);
                if (preview.status() != DepreciationPreviewStatus.APPROVED_PREVIEW) {
                    throw new IllegalStateException("Only an approved impairment preview can supply posting facts.");
                }
                LocalDate effectiveOn = preview.effectiveOn();
                yield new AssetPostingSource(entityId, assetId, asset.acquisitionReference(),
                        eventType, preview.id(), effectiveOn, preview.amount(), preview.carryingValueAfter(),
                        null, null, asset.currency(), effectiveCostCenter(entityId, asset, effectiveOn),
                        AssetPostingSourceStatus.APPROVED_PREVIEW, "FA-IMPAIRMENT",
                        "ASSET:" + assetId + ":IMPAIRMENT:" + preview.id());
            }
            case DISPOSAL -> {
                AssetDisposalPreview preview = requireDisposal(entityId, assetId);
                if (preview.id() != eventId) {
                    throw new IllegalArgumentException("Disposal source does not match the selected event ID.");
                }
                if (asset.status() != AssetStatus.DISPOSED) {
                    throw new IllegalStateException("A disposal source must belong to a disposed asset.");
                }
                LocalDate effectiveOn = preview.disposedOn();
                yield new AssetPostingSource(entityId, assetId, asset.acquisitionReference(),
                        eventType, preview.id(), effectiveOn, null, preview.carryingValue(), preview.proceeds(),
                        preview.estimatedGainLoss(), asset.currency(), effectiveCostCenter(entityId, asset, effectiveOn),
                        AssetPostingSourceStatus.CONFIRMED_NOT_POSTED, "FA-DISPOSAL",
                        "ASSET:" + assetId + ":DISPOSAL:" + preview.id());
            }
        };
    }

    @Override
    @Transactional
    public AssetLedgerPosting recordLedgerPosting(Actor actor, long entityId, long assetId,
                                                   AssetLedgerPostingRequest request) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        if (request == null) {
            throw new IllegalArgumentException("A ledger posting request is required.");
        }
        if (request.eventType() != AssetLedgerPostingEventType.CAPITALIZATION
                && request.eventType() != AssetLedgerPostingEventType.DEPRECIATION
                && request.eventType() != AssetLedgerPostingEventType.IMPAIRMENT
                && request.eventType() != AssetLedgerPostingEventType.DISPOSAL) {
            throw new IllegalArgumentException("Assets records capitalization, depreciation, impairment and disposal evidence only.");
        }
        if (request.eventType() != AssetLedgerPostingEventType.DISPOSAL && request.proceedsReceivableId() != null) {
            throw new IllegalArgumentException("A proceeds Receivables ID is valid only for a disposal event.");
        }
        validateLedgerEventKey(request.eventType(), request.eventSourceType(), request.eventSourceReference(), assetId);
        if (request.workflowPostingId() <= 0 || request.journalId() <= 0) {
            throw new IllegalArgumentException("A positive Workflow posting ID and Accounting journal ID are required.");
        }

        Asset asset = lockAsset(entityId, assetId);
        AssetPostingSource source = null;
        AssetDisposalLedgerFacts disposalFacts = null;
        if (request.eventType() == AssetLedgerPostingEventType.DEPRECIATION
                || request.eventType() == AssetLedgerPostingEventType.IMPAIRMENT) {
            source = approvedPostingSource(actor, entityId, assetId, request);
            requireActiveCapitalizationEvidence(entityId, assetId);
        } else if (request.eventType() == AssetLedgerPostingEventType.DISPOSAL) {
            source = confirmedDisposalPostingSource(actor, entityId, assetId, request);
            requireActiveCapitalizationEvidence(entityId, assetId);
            requireActiveDisposalCapitalizationEvidence(actor, entity, assetId);
            disposalFacts = disposalLedgerFacts(actor, entity, asset, source, request.proceedsReceivableId());
        }
        Optional<AssetLedgerPosting> prior = findLedgerPosting(entityId, request.eventSourceType(),
                request.eventSourceReference());
        if (prior.isPresent()) {
            AssetLedgerPosting existing = prior.get();
            boolean matchingDisposal = request.eventType() != AssetLedgerPostingEventType.DISPOSAL
                    || (sameDisposalFacts(existing.disposalFacts(), disposalFacts)
                        && sameAmount(existing.eventAmount(), disposalNetBookValue(disposalFacts))
                        && existing.effectiveOn().equals(source.effectiveOn())
                        && existing.currency().equals(source.currency())
                        && existing.accountingSourceType().equals(source.accountingSourceType())
                        && existing.accountingSourceReference().equals(source.accountingSourceReference()));
            if (existing.assetId() == assetId && existing.eventType() == request.eventType()
                    && existing.workflowPostingId() == request.workflowPostingId()
                    && existing.journalId() == request.journalId() && matchingDisposal) {
                return existing;
            }
            throw new IllegalArgumentException("Ledger posting source key was reused with a different payload.");
        }
        if (disposalFacts != null && disposalFacts.proceedsReceivableId() != null
                && exists("SELECT id FROM assets_ledger_posting_evidence WHERE entity_id = ? AND proceeds_receivable_id = ?",
                        entityId, disposalFacts.proceedsReceivableId())) {
            throw new IllegalArgumentException("Receivables ID already has disposal ledger evidence in this entity.");
        }
        if (exists("SELECT id FROM assets_ledger_posting_evidence WHERE entity_id = ? AND journal_id = ?",
                entityId, request.journalId())) {
            throw new IllegalArgumentException("Accounting journal already has Assets ledger evidence.");
        }

        JournalEntry journal = accounting.journal(actor, entityId, request.journalId());
        BigDecimal amount;
        if (request.eventType() == AssetLedgerPostingEventType.CAPITALIZATION) {
            validateCapitalizationJournal(actor, entity, asset, request, journal);
            amount = asset.costAmount();
        } else if (request.eventType() == AssetLedgerPostingEventType.DISPOSAL) {
            validateDisposalJournal(actor, entity, request, source, disposalFacts, journal);
            amount = disposalNetBookValue(disposalFacts);
        } else {
            validateApprovedChargeJournal(actor, entity, request, assetId, source, journal);
            amount = source.amount();
        }
        if (exists("SELECT id FROM assets_ledger_posting_evidence WHERE entity_id = ? "
                        + "AND accounting_source_type = ? AND accounting_source_reference = ?",
                entityId, journal.sourceType(), journal.sourceReference())) {
            throw new IllegalArgumentException("Accounting source key already has Assets ledger evidence.");
        }

        Instant recordedAt = clock.instant();
        long evidenceId = insert("""
                INSERT INTO assets_ledger_posting_evidence (entity_id, asset_id, event_type,
                    event_source_type, event_source_reference, workflow_posting_id, journal_id,
                    accounting_source_type, accounting_source_reference, event_amount, currency,
                    effective_on, reverses_evidence_id, reversed_journal_id, reversal_reference,
                    reversal_reason, recorded_by, recorded_at, cost_amount, accumulated_depreciation,
                    accumulated_impairment, proceeds, gain, loss, proceeds_receivable_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, request.eventType().name(), request.eventSourceType(),
                request.eventSourceReference(), request.workflowPostingId(), journal.id(), journal.sourceType(),
                journal.sourceReference(), amount, asset.currency(), journal.journalDate(),
                actor.id(), offset(recordedAt), disposalFacts == null ? null : disposalFacts.costAmount(),
                disposalFacts == null ? null : disposalFacts.accumulatedDepreciation(),
                disposalFacts == null ? null : disposalFacts.accumulatedImpairment(),
                disposalFacts == null ? null : disposalFacts.proceeds(),
                disposalFacts == null ? null : disposalFacts.gain(), disposalFacts == null ? null : disposalFacts.loss(),
                disposalFacts == null ? null : disposalFacts.proceedsReceivableId());
        ledgerEvidenceEvent(actor, entityId, assetId, evidenceId, request.eventType().name() + "_RECORDED",
                request.eventType().name() + " journal " + journal.id()
                        + " recorded as immutable Assets evidence.", recordedAt);
        return requireLedgerPosting(entityId, assetId, evidenceId);
    }

    @Override
    @Transactional
    public AssetLedgerPosting recordCapitalizationReversal(Actor actor, long entityId, long assetId,
                                                             long originalEvidenceId, long reversalJournalId,
                                                             String reversalReference, LocalDate reversalDate,
                                                             String reason) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        if (originalEvidenceId <= 0 || reversalJournalId <= 0 || reversalDate == null) {
            throw new IllegalArgumentException("Positive evidence and journal IDs and a reversal date are required.");
        }
        String normalizedReference = reference(reversalReference);
        String normalizedReason = text(reason, 240, "Reversal reason");
        Asset asset = lockAsset(entityId, assetId);
        AssetLedgerPosting originalEvidence = requireLedgerPosting(entityId, assetId, originalEvidenceId);
        if (originalEvidence.eventType() != AssetLedgerPostingEventType.CAPITALIZATION) {
            throw new IllegalArgumentException("Only capitalization evidence can be reversed in this Assets slice.");
        }

        String eventSourceReference = "POSTING:" + originalEvidence.workflowPostingId();
        Optional<AssetLedgerPosting> prior = findLedgerPosting(entityId, CAPITALIZATION_REVERSAL_SOURCE_TYPE,
                eventSourceReference);
        if (prior.isPresent()) {
            AssetLedgerPosting existing = prior.get();
            if (existing.assetId() == assetId && existing.eventType()
                    == AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL
                    && Objects.equals(existing.reversesEvidenceId(), originalEvidenceId)
                    && existing.journalId() == reversalJournalId
                    && existing.reversalReference().equals(normalizedReference)
                    && existing.effectiveOn().equals(reversalDate)
                    && existing.reversalReason().equals(normalizedReason)) {
                return existing;
            }
            throw new IllegalArgumentException("Capitalization reversal source key was reused with a different payload.");
        }
        if (exists("SELECT id FROM assets_ledger_posting_evidence WHERE entity_id = ? AND reverses_evidence_id = ?",
                entityId, originalEvidenceId)) {
            throw new IllegalStateException("Capitalization evidence already has a reversal.");
        }
        requireNoActiveCapitalizationDependencies(entityId, asset);

        JournalEntry originalJournal = accounting.journal(actor, entityId, originalEvidence.journalId());
        JournalEntry reversalJournal = accounting.journal(actor, entityId, reversalJournalId);
        validateCapitalizationReversal(entity, asset, originalEvidence, originalJournal, reversalJournal,
                normalizedReference, reversalDate, normalizedReason);
        if (exists("SELECT id FROM assets_ledger_posting_evidence WHERE entity_id = ? AND journal_id = ?",
                entityId, reversalJournalId)
                || exists("SELECT id FROM assets_ledger_posting_evidence WHERE entity_id = ? "
                        + "AND accounting_source_type = ? AND accounting_source_reference = ?",
                entityId, reversalJournal.sourceType(), reversalJournal.sourceReference())) {
            throw new IllegalArgumentException("Accounting reversal journal already has Assets ledger evidence.");
        }

        Instant recordedAt = clock.instant();
        long evidenceId = insert("""
                INSERT INTO assets_ledger_posting_evidence (entity_id, asset_id, event_type,
                    event_source_type, event_source_reference, workflow_posting_id, journal_id,
                    accounting_source_type, accounting_source_reference, event_amount, currency,
                    effective_on, reverses_evidence_id, reversed_journal_id, reversal_reference,
                    reversal_reason, recorded_by, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL.name(),
                CAPITALIZATION_REVERSAL_SOURCE_TYPE, eventSourceReference, originalEvidence.workflowPostingId(),
                reversalJournal.id(), reversalJournal.sourceType(), reversalJournal.sourceReference(),
                originalEvidence.eventAmount(), asset.currency(), reversalJournal.journalDate(), originalEvidence.id(),
                originalEvidence.journalId(), normalizedReference, normalizedReason, actor.id(), offset(recordedAt));
        ledgerEvidenceEvent(actor, entityId, assetId, evidenceId, "CAPITALIZATION_REVERSED",
                "Capitalization evidence " + originalEvidence.id() + " linked to Accounting reversal journal "
                        + reversalJournal.id() + ".", recordedAt);
        return requireLedgerPosting(entityId, assetId, evidenceId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssetLedgerPosting> ledgerPosting(Actor actor, long entityId, long assetId,
                                                       AssetLedgerPostingEventType eventType,
                                                       String eventSourceType, String eventSourceReference) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        validateLedgerEventKey(eventType, eventSourceType, eventSourceReference, assetId);
        Optional<AssetLedgerPosting> posting = findLedgerPosting(entityId, eventSourceType, eventSourceReference);
        if (posting.isPresent() && (posting.get().assetId() != assetId || posting.get().eventType() != eventType)) {
            throw new IllegalArgumentException("Ledger evidence source key belongs to a different asset or event type.");
        }
        return posting;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetLedgerPosting> ledgerPostings(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        return jdbc.query("""
                SELECT * FROM assets_ledger_posting_evidence
                WHERE entity_id = ? AND asset_id = ? ORDER BY effective_on, id
                """, LEDGER_POSTING_ROW, entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetMaintenanceRecord> maintenanceRecords(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        return jdbc.query("SELECT * FROM assets_maintenance WHERE entity_id = ? AND asset_id = ? ORDER BY serviced_on, id",
                MAINTENANCE_ROW, entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetImpairmentPreview> impairmentPreviews(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        return jdbc.query("SELECT * FROM assets_impairment_preview WHERE entity_id = ? AND asset_id = ? ORDER BY effective_on, id",
                IMPAIRMENT_ROW, entityId, assetId);
    }

    @Override
    @Transactional(readOnly = true)
    public AssetDisposalPreview disposalPreview(Actor actor, long entityId, long assetId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireAsset(entityId, assetId);
        List<AssetDisposalPreview> rows = jdbc.query(DISPOSAL_SELECT
                + " WHERE d.entity_id = ? AND d.asset_id = ?", DISPOSAL_ROW, entityId, assetId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Estimates estimatesFor(long entityId, Asset asset, LocalDate periodStart) {
        List<AssetEstimateRevision> revisions = jdbc.query("""
                SELECT * FROM assets_estimate_revision WHERE entity_id = ? AND asset_id = ? AND effective_on <= ?
                ORDER BY effective_on DESC, id DESC LIMIT 1
                """, ESTIMATE_ROW, entityId, asset.id(), periodStart);
        if (revisions.isEmpty()) {
            return new Estimates(asset.residualValue(), asset.usefulLifeMonths(),
                    asset.method(), asset.decliningAnnualRate());
        }
        AssetEstimateRevision revision = revisions.getFirst();
        return new Estimates(revision.residualValue(), revision.usefulLifeMonths(),
                revision.method(), revision.decliningAnnualRate());
    }

    private boolean requiresDepreciationPreview(long entityId, Asset asset, LocalDate periodStart) {
        LocalDate firstServiceMonth = asset.inServiceOn().withDayOfMonth(1);
        LocalDate nextExpected = nextExpectedPeriod(entityId, asset.id(), firstServiceMonth);
        if (nextExpected.isBefore(periodStart) && hasDepreciationMonth(entityId, asset, nextExpected)) {
            throw new IllegalStateException("Approve the missing eligible depreciation preview for "
                    + nextExpected + " before continuing.");
        }
        return hasDepreciationMonth(entityId, asset, periodStart);
    }

    private boolean hasDepreciationMonth(long entityId, Asset asset, LocalDate periodStart) {
        LocalDate firstServiceMonth = asset.inServiceOn().withDayOfMonth(1);
        Estimates estimates = estimatesFor(entityId, asset, periodStart);
        LocalDate lifeEndsOn = firstServiceMonth.plusMonths(estimates.usefulLifeMonths());
        return periodStart.isBefore(lifeEndsOn);
    }

    private BigDecimal carryingBefore(long entityId, Asset asset, LocalDate periodStart) {
        BigDecimal depreciation = sum("""
                SELECT COALESCE(SUM(depreciation_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?
                    AND period_starts_on < ? AND status = 'APPROVED_PREVIEW'
                """, entityId, asset.id(), periodStart);
        BigDecimal impairment = sum("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2)))
                FROM assets_impairment_preview WHERE entity_id = ? AND asset_id = ?
                    AND effective_on < ? AND status = 'APPROVED_PREVIEW'
                """, entityId, asset.id(), periodStart);
        return asset.costAmount().subtract(depreciation).subtract(impairment);
    }

    private LocalDate nextExpectedPeriod(long entityId, long assetId, LocalDate firstServiceMonth) {
        List<LocalDate> rows = jdbc.query("""
                SELECT MAX(period_starts_on) AS last_period FROM assets_depreciation_preview
                WHERE entity_id = ? AND asset_id = ? AND status = 'APPROVED_PREVIEW'
                """, (rs, row) -> {
            java.sql.Date date = rs.getDate("last_period");
            return date == null ? null : date.toLocalDate();
        }, entityId, assetId);
        LocalDate last = rows.getFirst();
        return last == null ? firstServiceMonth : last.plusMonths(1);
    }

    private void ensureNextCalculationMonth(long entityId, Asset asset, LocalDate effectiveOn) {
        LocalDate firstServiceMonth = asset.inServiceOn().withDayOfMonth(1);
        LocalDate nextExpected = nextExpectedPeriod(entityId, asset.id(), firstServiceMonth);
        if (effectiveOn.isAfter(nextExpected)) {
            throw new IllegalStateException("Resolve depreciation period " + nextExpected
                    + " before accepting an estimate or impairment effective " + effectiveOn + ".");
        }
    }

    private LocalDate latestApprovedDepreciationMonth(long entityId, long assetId) {
        List<LocalDate> rows = jdbc.query("""
                SELECT MAX(period_starts_on) AS last_period FROM assets_depreciation_preview
                WHERE entity_id = ? AND asset_id = ? AND status = 'APPROVED_PREVIEW'
                """, (rs, row) -> {
            java.sql.Date date = rs.getDate("last_period");
            return date == null ? null : date.toLocalDate();
        }, entityId, assetId);
        return rows.getFirst();
    }

    private void validateCostCenter(Actor actor, long entityId, Long costCenterId) {
        if (costCenterId == null) {
            return;
        }
        List<CostCenter> costCenters = accounting.costCenters(actor, entityId);
        if (costCenters.stream().noneMatch(center -> center.id() == costCenterId && center.active())) {
            throw new IllegalArgumentException("Cost center must be active in the selected legal entity.");
        }
    }

    private void ensureOpenAssetPeriod(long entityId, LocalDate periodStartsOn) {
        if (exists("SELECT id FROM assets_period_close WHERE entity_id = ? AND period_starts_on = ?",
                entityId, periodStartsOn)) {
            throw new IllegalStateException("Asset register period is closed.");
        }
    }

    private void validateMonth(LocalDate startsOn, LocalDate endsOn) {
        if (startsOn == null || endsOn == null || !startsOn.equals(startsOn.withDayOfMonth(1))
                || !endsOn.equals(startsOn.with(TemporalAdjusters.lastDayOfMonth()))) {
            throw new IllegalArgumentException("Asset period must be the first through last day of one month.");
        }
    }

    private void validateMonthStart(LocalDate date) {
        if (date == null || !date.equals(date.withDayOfMonth(1))) {
            throw new IllegalArgumentException("Effective date must be the first day of a month.");
        }
    }

    private DepreciationMethod requireMethod(DepreciationMethod method) {
        if (method == null) {
            throw new IllegalArgumentException("Depreciation method is required.");
        }
        return method;
    }

    private BigDecimal rateFor(DepreciationMethod method, BigDecimal rate) {
        if (method == DepreciationMethod.STRAIGHT_LINE) {
            if (rate != null) {
                throw new IllegalArgumentException("Straight-line depreciation does not accept a declining rate.");
            }
            return null;
        }
        BigDecimal exactRate = exact(rate, 4, 7, "Declining-balance annual rate", false);
        if (exactRate.compareTo(new BigDecimal("100.0000")) > 0) {
            throw new IllegalArgumentException("Declining-balance annual rate cannot exceed 100 percent.");
        }
        return exactRate;
    }

    private boolean exists(String sql, Object... parameters) {
        return !jdbc.queryForList(sql, Long.class, parameters).isEmpty();
    }

    /** Holds the acquisition mutex until commit or rollback so retries observe the committed business key. */
    private void lockAcquisitionRegistrationUntilTransactionCompletes() {
        acquisitionRegistrationLock.lock();
        try {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                throw new IllegalStateException("Asset acquisition registration requires an active transaction.");
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    acquisitionRegistrationLock.unlock();
                }
            });
        } catch (RuntimeException ex) {
            acquisitionRegistrationLock.unlock();
            throw ex;
        }
    }

    /** Returns the initial assignment preserved by the first immutable transfer, or the acquisition assignment. */
    private Long originalAcquisitionCostCenter(long entityId, Asset asset) {
        List<Long> origins = jdbc.query("""
                SELECT from_cost_center_id FROM assets_transfer WHERE entity_id = ? AND asset_id = ?
                ORDER BY id LIMIT 1
                """, (rs, row) -> rs.getObject("from_cost_center_id", Long.class), entityId, asset.id());
        return origins.isEmpty() ? asset.costCenterId() : origins.getFirst();
    }

    /** Returns the latest effective date in an asset's transfer history. */
    private LocalDate latestTransferDate(long entityId, long assetId) {
        List<LocalDate> latest = jdbc.query("""
                SELECT MAX(transferred_on) AS latest_transfer_on FROM assets_transfer
                WHERE entity_id = ? AND asset_id = ?
                """, (rs, row) -> {
            java.sql.Date date = rs.getDate("latest_transfer_on");
            return date == null ? null : date.toLocalDate();
        }, entityId, assetId);
        return latest.getFirst();
    }

    /** Resolves the historical assignment from the acquisition assignment and the immutable effective-date chain. */
    private Long effectiveCostCenter(long entityId, Asset asset, LocalDate effectiveOn) {
        List<AssetTransfer> transferHistory = jdbc.query("""
                SELECT * FROM assets_transfer WHERE entity_id = ? AND asset_id = ? ORDER BY transferred_on, id
                """, TRANSFER_ROW, entityId, asset.id());
        Long initialAssignment = transferHistory.isEmpty()
                ? asset.costCenterId() : transferHistory.getFirst().fromCostCenterId();
        Long currentAssignment = initialAssignment;
        Long assignmentAtEvent = initialAssignment;
        for (AssetTransfer transfer : transferHistory) {
            if (!Objects.equals(currentAssignment, transfer.fromCostCenterId())) {
                throw new IllegalStateException("Asset transfer history cannot establish a continuous assignment.");
            }
            currentAssignment = transfer.toCostCenterId();
            if (!transfer.transferredOn().isAfter(effectiveOn)) {
                assignmentAtEvent = currentAssignment;
            }
        }
        if (!Objects.equals(currentAssignment, asset.costCenterId())) {
            throw new IllegalStateException("Asset transfer history does not match the current assignment.");
        }
        return assignmentAtEvent;
    }

    private void requireSourceAsset(long sourceAssetId, long requestedAssetId) {
        if (sourceAssetId != requestedAssetId) {
            throw new IllegalArgumentException("Asset event does not belong to the selected asset.");
        }
    }

    private BigDecimal sum(String sql, Object... parameters) {
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, parameters);
        return value == null ? BigDecimal.ZERO.setScale(2) : value;
    }

    private long insert(String sql, Object... parameters) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return an asset identifier.");
        }
        return key.longValue();
    }

    private void event(Actor actor, long entityId, Long assetId, String recordType, long recordId,
                       String eventType, String description, Instant occurredAt) {
        jdbc.update("""
                INSERT INTO assets_history (entity_id, asset_id, record_type, record_id, event_type,
                    description, actor_id, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, assetId, recordType, recordId, eventType,
                text(description, 300, "History description"), actor.id(), offset(occurredAt));
        platform.recordAuditEvent(actor, "Assets " + eventType + " " + recordType + " " + recordId
                + " in entity " + entityId + "; no ledger posting");
    }

    private void validateCapitalizationJournal(Actor actor, LegalEntity entity, Asset asset,
                                               AssetLedgerPostingRequest request, JournalEntry journal) {
        if (journal == null || journal.id() != request.journalId() || journal.entityId() != entity.id()) {
            throw new IllegalArgumentException("Accounting journal does not belong to the selected legal entity.");
        }
        if (journal.status() != JournalStatus.POSTED) {
            throw new IllegalStateException("Capitalization evidence requires a posted Accounting journal.");
        }
        if (!CAPITALIZATION_SOURCE_TYPE.equals(journal.sourceType())
                || !request.eventSourceReference().equals(journal.sourceReference())) {
            throw new IllegalArgumentException("Accounting journal source does not match the capitalization event.");
        }
        if (!entity.currency().equals(asset.currency()) || !entity.currency().equals(journal.currency())) {
            throw new IllegalArgumentException("Accounting journal currency does not match the asset's functional currency.");
        }
        requireBalancedJournal(journal);

        AccountingAccount fixedAssetCost = accounting.requireMappedAccount(actor, entity.id(),
                AccountRole.FIXED_ASSET_COST);
        AccountingAccount expense = accounting.requireMappedAccount(actor, entity.id(), AccountRole.EXPENSE);
        BigDecimal amount = asset.costAmount();
        if (fixedAssetCost.id() == expense.id() || fixedAssetCost.entityId() != entity.id()
                || expense.entityId() != entity.id() || journal.lines().size() != 2
                || !hasJournalLine(journal, fixedAssetCost.id(), amount, BigDecimal.ZERO)
                || !hasJournalLine(journal, expense.id(), BigDecimal.ZERO, amount)) {
            throw new IllegalStateException("Capitalization journal must debit FIXED_ASSET_COST and credit EXPENSE "
                    + "for the exact registered asset cost.");
        }
    }

    private AssetPostingSource approvedPostingSource(Actor actor, long entityId, long assetId,
                                                      AssetLedgerPostingRequest request) {
        AssetPostingSource source;
        if (request.eventType() == AssetLedgerPostingEventType.DEPRECIATION) {
            Matcher matcher = DEPRECIATION_SOURCE_REFERENCE.matcher(request.eventSourceReference());
            if (!matcher.matches()) {
                throw new IllegalArgumentException("Depreciation source key is malformed.");
            }
            YearMonth period = parseSourcePeriod(matcher.group(2));
            List<DepreciationPreview> previews = jdbc.query("""
                    SELECT * FROM assets_depreciation_preview
                    WHERE entity_id = ? AND asset_id = ? AND period_starts_on = ?
                    """, DEPRECIATION_ROW, entityId, assetId, period.atDay(1));
            if (previews.isEmpty()) {
                throw new IllegalArgumentException("Depreciation source does not identify an approved monthly preview.");
            }
            source = postingSource(actor, entityId, assetId, AssetPostingSourceType.DEPRECIATION,
                    previews.getFirst().id());
        } else {
            Matcher matcher = IMPAIRMENT_SOURCE_REFERENCE.matcher(request.eventSourceReference());
            if (!matcher.matches()) {
                throw new IllegalArgumentException("Impairment source key is malformed.");
            }
            long previewId = parsePositiveLong(matcher.group(2), "Impairment preview ID");
            source = postingSource(actor, entityId, assetId, AssetPostingSourceType.IMPAIRMENT, previewId);
        }
        if (source.status() != AssetPostingSourceStatus.APPROVED_PREVIEW
                || !request.eventSourceType().equals(source.accountingSourceType())
                || !request.eventSourceReference().equals(source.accountingSourceReference())) {
            throw new IllegalArgumentException("Ledger source key does not match the approved Assets preview.");
        }
        return source;
    }

    private AssetPostingSource confirmedDisposalPostingSource(Actor actor, long entityId, long assetId,
                                                               AssetLedgerPostingRequest request) {
        Matcher matcher = DISPOSAL_SOURCE_REFERENCE.matcher(request.eventSourceReference());
        if (!matcher.matches() || !DISPOSAL_SOURCE_TYPE.equals(request.eventSourceType())
                || parsePositiveLong(matcher.group(1), "Asset ID") != assetId) {
            throw new IllegalArgumentException("Disposal source key does not identify the selected asset event.");
        }
        long disposalId = parsePositiveLong(matcher.group(2), "Disposal ID");
        AssetPostingSource source = postingSource(actor, entityId, assetId, AssetPostingSourceType.DISPOSAL,
                disposalId);
        if (source.status() != AssetPostingSourceStatus.CONFIRMED_NOT_POSTED
                || source.entityId() != entityId || source.assetId() != assetId
                || source.eventType() != AssetPostingSourceType.DISPOSAL || source.eventId() != disposalId
                || !DISPOSAL_SOURCE_TYPE.equals(source.accountingSourceType())
                || !request.eventSourceType().equals(source.accountingSourceType())
                || !request.eventSourceReference().equals(source.accountingSourceReference())) {
            throw new IllegalArgumentException("Disposal evidence requires the exact confirmed Assets source.");
        }
        return source;
    }

    private AssetDisposalLedgerFacts disposalLedgerFacts(Actor actor, LegalEntity entity, Asset asset,
                                                          AssetPostingSource source, Long proceedsReceivableId) {
        if (source.effectiveOn() == null || source.carryingValue() == null || source.proceeds() == null
                || source.estimatedGainLoss() == null || !asset.currency().equals(source.currency())) {
            throw new IllegalStateException("Confirmed disposal source is missing exact financial facts.");
        }
        List<AssetLedgerPosting> contraEvidence = jdbc.query("""
                SELECT * FROM assets_ledger_posting_evidence
                WHERE entity_id = ? AND asset_id = ? AND event_type IN ('DEPRECIATION', 'IMPAIRMENT')
                    AND effective_on <= ?
                ORDER BY effective_on, id
                """, LEDGER_POSTING_ROW, entity.id(), asset.id(), source.effectiveOn());
        BigDecimal accumulatedDepreciation = new BigDecimal("0.00");
        BigDecimal accumulatedImpairment = new BigDecimal("0.00");
        for (AssetLedgerPosting posting : contraEvidence) {
            validatePostedDisposalContraEvidence(actor, entity, asset.id(), posting);
            if (posting.eventType() == AssetLedgerPostingEventType.DEPRECIATION) {
                accumulatedDepreciation = accumulatedDepreciation.add(posting.eventAmount());
            } else {
                accumulatedImpairment = accumulatedImpairment.add(posting.eventAmount());
            }
        }
        BigDecimal cost = asset.costAmount();
        BigDecimal netBookValue = cost.subtract(accumulatedDepreciation).subtract(accumulatedImpairment);
        if (cost.signum() <= 0 || accumulatedDepreciation.signum() < 0 || accumulatedImpairment.signum() < 0
                || netBookValue.signum() < 0 || source.carryingValue().compareTo(netBookValue) != 0) {
            throw new IllegalStateException("Confirmed disposal carrying value does not match posted asset evidence.");
        }
        BigDecimal proceeds = source.proceeds();
        BigDecimal expectedGainLoss = proceeds.subtract(netBookValue);
        if (proceeds.signum() < 0 || source.estimatedGainLoss().compareTo(expectedGainLoss) != 0) {
            throw new IllegalStateException("Confirmed disposal gain or loss does not match its posted asset vector.");
        }
        if ((proceeds.signum() > 0 && (proceedsReceivableId == null || proceedsReceivableId <= 0))
                || (proceeds.signum() == 0 && proceedsReceivableId != null)) {
            throw new IllegalArgumentException("Positive proceeds require a positive Receivables ID; zero proceeds require null.");
        }
        BigDecimal gain = expectedGainLoss.signum() > 0 ? expectedGainLoss : BigDecimal.ZERO;
        BigDecimal loss = expectedGainLoss.signum() < 0 ? expectedGainLoss.negate() : BigDecimal.ZERO;
        return new AssetDisposalLedgerFacts(cost, accumulatedDepreciation, accumulatedImpairment,
                proceeds, gain, loss, proceedsReceivableId);
    }

    private void requireActiveDisposalCapitalizationEvidence(Actor actor, LegalEntity entity, long assetId) {
        List<AssetLedgerPosting> activeEvidence = jdbc.query("""
                SELECT e.* FROM assets_ledger_posting_evidence e
                WHERE e.entity_id = ? AND e.asset_id = ? AND e.event_type = 'CAPITALIZATION'
                    AND NOT EXISTS (SELECT 1 FROM assets_ledger_posting_evidence r
                        WHERE r.entity_id = e.entity_id AND r.reverses_evidence_id = e.id)
                ORDER BY e.effective_on, e.id
                """, LEDGER_POSTING_ROW, entity.id(), assetId);
        for (AssetLedgerPosting evidence : activeEvidence) {
            validateLedgerEventKey(evidence.eventType(), evidence.eventSourceType(),
                    evidence.eventSourceReference(), assetId);
            if (evidence.entityId() != entity.id() || evidence.eventAmount() == null
                    || evidence.eventAmount().signum() <= 0 || !entity.currency().equals(evidence.currency())
                    || !CAPITALIZATION_SOURCE_TYPE.equals(evidence.accountingSourceType())
                    || !evidence.eventSourceType().equals(evidence.accountingSourceType())
                    || !evidence.eventSourceReference().equals(evidence.accountingSourceReference())) {
                throw new IllegalStateException("Active capitalization evidence is inconsistent with its entity or source.");
            }
            JournalEntry journal = requirePostedEvidenceJournal(actor, entity, evidence);
            if (journal.status() != JournalStatus.POSTED
                    || totalDebits(journal).compareTo(evidence.eventAmount()) != 0
                    || totalCredits(journal).compareTo(evidence.eventAmount()) != 0) {
                throw new IllegalStateException("Active capitalization evidence does not have a posted matching journal.");
            }
        }
        if (activeEvidence.isEmpty()) {
            throw new IllegalStateException("Disposal ledger evidence requires active capitalization evidence.");
        }
    }

    private void validatePostedDisposalContraEvidence(Actor actor, LegalEntity entity, long assetId,
                                                       AssetLedgerPosting posting) {
        String expectedSourceType = switch (posting.eventType()) {
            case DEPRECIATION -> DEPRECIATION_SOURCE_TYPE;
            case IMPAIRMENT -> IMPAIRMENT_SOURCE_TYPE;
            default -> throw new IllegalStateException("Disposal contra evidence has an unsupported event type.");
        };
        try {
            validateLedgerEventKey(posting.eventType(), posting.eventSourceType(),
                    posting.eventSourceReference(), assetId);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Disposal contra evidence has an invalid source key.", ex);
        }
        if (posting.entityId() != entity.id() || posting.eventAmount() == null
                || posting.eventAmount().signum() <= 0 || !entity.currency().equals(posting.currency())
                || !expectedSourceType.equals(posting.eventSourceType())
                || !expectedSourceType.equals(posting.accountingSourceType())
                || !posting.eventSourceReference().equals(posting.accountingSourceReference())) {
            throw new IllegalStateException("Disposal contra evidence is inconsistent with its entity or source.");
        }
        JournalEntry journal = requirePostedEvidenceJournal(actor, entity, posting);
        if (journal.status() != JournalStatus.POSTED) {
            throw new IllegalStateException("Disposal requires contra evidence whose Accounting journal remains posted.");
        }
    }

    private JournalEntry requirePostedEvidenceJournal(Actor actor, LegalEntity entity, AssetLedgerPosting evidence) {
        JournalEntry journal;
        try {
            journal = accounting.journal(actor, entity.id(), evidence.journalId());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Asset evidence references a missing Accounting journal.", ex);
        }
        if (journal.entityId() != entity.id() || journal.id() != evidence.journalId()
                || !entity.currency().equals(journal.currency()) || !evidence.currency().equals(journal.currency())
                || !evidence.effectiveOn().equals(journal.journalDate())
                || !evidence.accountingSourceType().equals(journal.sourceType())
                || !evidence.accountingSourceReference().equals(journal.sourceReference())) {
            throw new IllegalStateException("Asset evidence does not match its Accounting journal.");
        }
        requireBalancedJournal(journal);
        return journal;
    }

    private BigDecimal disposalNetBookValue(AssetDisposalLedgerFacts facts) {
        return facts.costAmount().subtract(facts.accumulatedDepreciation()).subtract(facts.accumulatedImpairment());
    }

    private boolean sameDisposalFacts(AssetDisposalLedgerFacts first, AssetDisposalLedgerFacts second) {
        return first != null && second != null
                && first.costAmount().compareTo(second.costAmount()) == 0
                && first.accumulatedDepreciation().compareTo(second.accumulatedDepreciation()) == 0
                && first.accumulatedImpairment().compareTo(second.accumulatedImpairment()) == 0
                && first.proceeds().compareTo(second.proceeds()) == 0
                && first.gain().compareTo(second.gain()) == 0
                && first.loss().compareTo(second.loss()) == 0
                && Objects.equals(first.proceedsReceivableId(), second.proceedsReceivableId());
    }

    private YearMonth parseSourcePeriod(String value) {
        try {
            return YearMonth.parse(value);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Depreciation source period must use a valid YYYY-MM month.", ex);
        }
    }

    private void validateApprovedChargeJournal(Actor actor, LegalEntity entity, AssetLedgerPostingRequest request,
                                              long assetId, AssetPostingSource source, JournalEntry journal) {
        if (source == null || source.entityId() != entity.id() || source.assetId() != assetId
                || !source.eventType().name().equals(request.eventType().name())
                || source.status() != AssetPostingSourceStatus.APPROVED_PREVIEW
                || journal == null || journal.id() != request.journalId() || journal.entityId() != entity.id()) {
            throw new IllegalArgumentException("Approved Assets source or Accounting journal does not match the request.");
        }
        if (journal.status() != JournalStatus.POSTED) {
            throw new IllegalStateException("Depreciation or impairment evidence requires a posted Accounting journal.");
        }
        if (!request.eventSourceType().equals(journal.sourceType())
                || !request.eventSourceReference().equals(journal.sourceReference())) {
            throw new IllegalArgumentException("Accounting journal source does not match the approved Assets event.");
        }
        if (!entity.currency().equals(source.currency()) || !entity.currency().equals(journal.currency())) {
            throw new IllegalArgumentException("Accounting journal currency does not match the asset's functional currency.");
        }
        if (source.amount() == null || source.amount().signum() <= 0
                || !source.effectiveOn().equals(journal.journalDate())) {
            throw new IllegalStateException("Accounting journal amount and date must match the approved Assets preview.");
        }
        requireBalancedJournal(journal);

        AccountRole expenseRole = request.eventType() == AssetLedgerPostingEventType.DEPRECIATION
                ? AccountRole.DEPRECIATION_EXPENSE : AccountRole.IMPAIRMENT_LOSS;
        AccountRole contraRole = request.eventType() == AssetLedgerPostingEventType.DEPRECIATION
                ? AccountRole.ACCUMULATED_DEPRECIATION : AccountRole.ACCUMULATED_IMPAIRMENT;
        AccountingAccount expense = accounting.requireMappedAccount(actor, entity.id(), expenseRole);
        AccountingAccount contra = accounting.requireMappedAccount(actor, entity.id(), contraRole);
        BigDecimal amount = source.amount();
        if (expense.id() == contra.id() || expense.entityId() != entity.id() || contra.entityId() != entity.id()
                || journal.lines().size() != 2 || !hasJournalLine(journal, expense.id(), amount, BigDecimal.ZERO)
                || !hasJournalLine(journal, contra.id(), BigDecimal.ZERO, amount)) {
            throw new IllegalStateException("Fixed-asset charge journal must contain the exact mapped expense debit "
                    + "and accumulated-amount credit.");
        }
    }

    private void validateDisposalJournal(Actor actor, LegalEntity entity, AssetLedgerPostingRequest request,
                                         AssetPostingSource source, AssetDisposalLedgerFacts facts,
                                         JournalEntry journal) {
        if (source == null || facts == null || source.entityId() != entity.id()
                || source.status() != AssetPostingSourceStatus.CONFIRMED_NOT_POSTED
                || !request.eventSourceType().equals(source.accountingSourceType())
                || !request.eventSourceReference().equals(source.accountingSourceReference())
                || journal == null || journal.id() != request.journalId() || journal.entityId() != entity.id()) {
            throw new IllegalArgumentException("Confirmed Assets disposal source or Accounting journal does not match the request.");
        }
        if (journal.status() != JournalStatus.POSTED) {
            throw new IllegalStateException("Disposal evidence requires a posted Accounting journal.");
        }
        if (!entity.currency().equals(source.currency()) || !entity.currency().equals(journal.currency())) {
            throw new IllegalArgumentException("Disposal journal currency does not match the entity functional currency.");
        }
        if (!source.effectiveOn().equals(journal.journalDate())) {
            throw new IllegalStateException("Disposal journal date must match the confirmed disposal date.");
        }
        if (!request.eventSourceType().equals(journal.sourceType())
                || !request.eventSourceReference().equals(journal.sourceReference())) {
            throw new IllegalArgumentException("Accounting journal source does not match the confirmed disposal.");
        }
        requireBalancedJournal(journal);

        List<ExpectedDisposalJournalLine> expected = new ArrayList<>();
        addDisposalJournalLine(actor, entity, AccountRole.ACCUMULATED_DEPRECIATION,
                facts.accumulatedDepreciation(), true, source.costCenterId(), expected);
        addDisposalJournalLine(actor, entity, AccountRole.ACCUMULATED_IMPAIRMENT,
                facts.accumulatedImpairment(), true, source.costCenterId(), expected);
        addDisposalJournalLine(actor, entity, AccountRole.ASSET_DISPOSAL_CLEARING,
                facts.proceeds(), true, source.costCenterId(), expected);
        addDisposalJournalLine(actor, entity, AccountRole.ASSET_DISPOSAL_LOSS,
                facts.loss(), true, source.costCenterId(), expected);
        addDisposalJournalLine(actor, entity, AccountRole.FIXED_ASSET_COST,
                facts.costAmount(), false, source.costCenterId(), expected);
        addDisposalJournalLine(actor, entity, AccountRole.ASSET_DISPOSAL_GAIN,
                facts.gain(), false, source.costCenterId(), expected);
        if (journal.lines().size() != expected.size()
                || expected.stream().anyMatch(line -> !hasDisposalJournalLine(journal, line))) {
            throw new IllegalStateException("Disposal journal must contain exactly the mapped derecognition vector "
                    + "at the asset's effective cost center.");
        }
    }

    private void addDisposalJournalLine(Actor actor, LegalEntity entity, AccountRole role, BigDecimal amount,
                                        boolean debit, Long costCenterId,
                                        List<ExpectedDisposalJournalLine> expected) {
        if (amount.signum() == 0) {
            return;
        }
        AccountingAccount account = accounting.requireMappedAccount(actor, entity.id(), role);
        if (account.entityId() != entity.id()
                || expected.stream().anyMatch(line -> line.accountId() == account.id())) {
            throw new IllegalStateException("Disposal roles require distinct active same-entity mapped accounts.");
        }
        expected.add(new ExpectedDisposalJournalLine(account.id(), debit ? amount : BigDecimal.ZERO,
                debit ? BigDecimal.ZERO : amount, costCenterId));
    }

    private boolean hasDisposalJournalLine(JournalEntry journal, ExpectedDisposalJournalLine expected) {
        return journal.lines().stream().anyMatch(line -> line.accountId() == expected.accountId()
                && sameAmount(line.debit(), expected.debit()) && sameAmount(line.credit(), expected.credit())
                && Objects.equals(line.costCenterId(), expected.costCenterId()));
    }

    private void validateCapitalizationReversal(LegalEntity entity, Asset asset,
                                                AssetLedgerPosting originalEvidence, JournalEntry originalJournal,
                                                JournalEntry reversalJournal, String reversalReference,
                                                LocalDate reversalDate, String reason) {
        if (originalJournal == null || originalJournal.id() != originalEvidence.journalId()
                || originalJournal.entityId() != entity.id()
                || !originalEvidence.accountingSourceType().equals(originalJournal.sourceType())
                || !originalEvidence.accountingSourceReference().equals(originalJournal.sourceReference())) {
            throw new IllegalArgumentException("Original Accounting journal does not match capitalization evidence.");
        }
        if (reversalJournal == null || reversalJournal.entityId() != entity.id()
                || reversalJournal.status() != JournalStatus.POSTED
                || !Objects.equals(reversalJournal.reversalOfId(), originalJournal.id())
                || originalJournal.status() != JournalStatus.REVERSED
                || !Objects.equals(originalJournal.reversedById(), reversalJournal.id())) {
            throw new IllegalStateException("Accounting journal is not the posted reversal of the capitalization journal.");
        }
        String expectedSourceReference = "JOURNAL-" + originalJournal.id();
        if (!"REVERSAL".equals(reversalJournal.sourceType())
                || !expectedSourceReference.equals(reversalJournal.sourceReference())) {
            throw new IllegalArgumentException("Accounting reversal source does not identify the original journal.");
        }
        if (!reversalReference.equals(reversalJournal.reference())
                || !reversalDate.equals(reversalJournal.journalDate())
                || !("Reversal of " + originalJournal.reference() + ": " + reason)
                        .equals(reversalJournal.description())) {
            throw new IllegalArgumentException("Reversal reference, date or reason does not match the Accounting journal.");
        }
        if (!entity.currency().equals(asset.currency()) || !asset.currency().equals(originalEvidence.currency())
                || !entity.currency().equals(originalJournal.currency())
                || !entity.currency().equals(reversalJournal.currency())) {
            throw new IllegalArgumentException("Accounting reversal currency does not match the asset's functional currency.");
        }
        requireBalancedJournal(originalJournal);
        requireBalancedJournal(reversalJournal);
        if (!exactOppositeLines(originalJournal, reversalJournal)) {
            throw new IllegalStateException("Accounting reversal lines do not exactly reverse the original journal.");
        }
        BigDecimal originalDebit = totalDebits(originalJournal);
        BigDecimal originalCredit = totalCredits(originalJournal);
        if (originalDebit.compareTo(originalEvidence.eventAmount()) != 0
                || originalCredit.compareTo(originalEvidence.eventAmount()) != 0) {
            throw new IllegalStateException("Original capitalization journal no longer matches its saved evidence.");
        }
    }

    private void requireCapitalizationSourceReference(String sourceReference, long assetId) {
        Matcher matcher = sourceReference == null ? null : CAPITALIZATION_SOURCE_REFERENCE.matcher(sourceReference);
        if (matcher == null || !matcher.matches()) {
            throw new IllegalArgumentException("Capitalization source reference must identify an AP invoice line and asset.");
        }
        parsePositiveLong(matcher.group(1), "AP invoice ID");
        parsePositiveLong(matcher.group(2), "AP invoice line number");
        if (parsePositiveLong(matcher.group(3), "asset ID") != assetId) {
            throw new IllegalArgumentException("Capitalization source reference does not identify the selected asset.");
        }
    }

    private void validateLedgerEventKey(AssetLedgerPostingEventType eventType, String sourceType,
                                        String sourceReference, long assetId) {
        if (eventType == null) {
            throw new IllegalArgumentException("A ledger evidence event type is required.");
        }
        switch (eventType) {
            case CAPITALIZATION -> {
                if (!CAPITALIZATION_SOURCE_TYPE.equals(sourceType)) {
                    throw new IllegalArgumentException("Capitalization evidence requires the FA-CAPITALIZATION source type.");
                }
                requireCapitalizationSourceReference(sourceReference, assetId);
            }
            case CAPITALIZATION_REVERSAL -> {
                Matcher matcher = sourceReference == null
                        ? null : CAPITALIZATION_REVERSAL_SOURCE_REFERENCE.matcher(sourceReference);
                if (!CAPITALIZATION_REVERSAL_SOURCE_TYPE.equals(sourceType)
                        || matcher == null || !matcher.matches()) {
                    throw new IllegalArgumentException("Capitalization reversal source key is malformed.");
                }
                parsePositiveLong(matcher.group(1), "Workflow posting ID");
            }
            case DEPRECIATION -> requireDepreciationSourceReference(sourceType, sourceReference, assetId);
            case IMPAIRMENT -> requireImpairmentSourceReference(sourceType, sourceReference, assetId);
            case DISPOSAL -> {
                Matcher matcher = sourceReference == null ? null : DISPOSAL_SOURCE_REFERENCE.matcher(sourceReference);
                if (!DISPOSAL_SOURCE_TYPE.equals(sourceType) || matcher == null || !matcher.matches()) {
                    throw new IllegalArgumentException("Disposal evidence requires the FA-DISPOSAL source key.");
                }
                if (parsePositiveLong(matcher.group(1), "asset ID") != assetId) {
                    throw new IllegalArgumentException("Disposal source reference does not identify the selected asset.");
                }
                parsePositiveLong(matcher.group(2), "Disposal preview ID");
            }
        }
    }

    private void requireDepreciationSourceReference(String sourceType, String sourceReference, long assetId) {
        Matcher matcher = sourceReference == null ? null : DEPRECIATION_SOURCE_REFERENCE.matcher(sourceReference);
        if (!DEPRECIATION_SOURCE_TYPE.equals(sourceType) || matcher == null || !matcher.matches()) {
            throw new IllegalArgumentException("Depreciation evidence requires the FA-DEPRECIATION period source key.");
        }
        if (parsePositiveLong(matcher.group(1), "asset ID") != assetId) {
            throw new IllegalArgumentException("Depreciation source reference does not identify the selected asset.");
        }
        parseSourcePeriod(matcher.group(2));
    }

    private void requireImpairmentSourceReference(String sourceType, String sourceReference, long assetId) {
        Matcher matcher = sourceReference == null ? null : IMPAIRMENT_SOURCE_REFERENCE.matcher(sourceReference);
        if (!IMPAIRMENT_SOURCE_TYPE.equals(sourceType) || matcher == null || !matcher.matches()) {
            throw new IllegalArgumentException("Impairment evidence requires the FA-IMPAIRMENT preview source key.");
        }
        if (parsePositiveLong(matcher.group(1), "asset ID") != assetId) {
            throw new IllegalArgumentException("Impairment source reference does not identify the selected asset.");
        }
        parsePositiveLong(matcher.group(2), "Impairment preview ID");
    }

    private long parsePositiveLong(String value, String label) {
        try {
            long parsed = Long.parseLong(value);
            if (parsed <= 0) {
                throw new IllegalArgumentException(label + " must be positive.");
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + " is outside the supported range.", ex);
        }
    }

    private boolean hasJournalLine(JournalEntry journal, long accountId,
                                   BigDecimal expectedDebit, BigDecimal expectedCredit) {
        return journal.lines().stream().anyMatch(line -> line.accountId() == accountId
                && sameAmount(line.debit(), expectedDebit) && sameAmount(line.credit(), expectedCredit));
    }

    private void requireBalancedJournal(JournalEntry journal) {
        if (journal.lines().isEmpty()) {
            throw new IllegalStateException("Accounting journal must contain balanced lines.");
        }
        for (JournalLine line : journal.lines()) {
            BigDecimal debit = line.debit();
            BigDecimal credit = line.credit();
            if (debit == null || credit == null || debit.signum() < 0 || credit.signum() < 0
                    || (debit.signum() == 0) == (credit.signum() == 0)) {
                throw new IllegalStateException("Accounting journal contains an invalid debit/credit line.");
            }
        }
        if (totalDebits(journal).compareTo(totalCredits(journal)) != 0) {
            throw new IllegalStateException("Accounting journal is not balanced.");
        }
    }

    private BigDecimal totalDebits(JournalEntry journal) {
        return journal.lines().stream().map(JournalLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal totalCredits(JournalEntry journal) {
        return journal.lines().stream().map(JournalLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean exactOppositeLines(JournalEntry original, JournalEntry reversal) {
        if (original.lines().size() != reversal.lines().size()) {
            return false;
        }
        for (int index = 0; index < original.lines().size(); index++) {
            JournalLine originalLine = original.lines().get(index);
            JournalLine reversalLine = reversal.lines().get(index);
            if (originalLine.accountId() != reversalLine.accountId()
                    || !Objects.equals(originalLine.costCenterId(), reversalLine.costCenterId())
                    || !sameAmount(originalLine.debit(), reversalLine.credit())
                    || !sameAmount(originalLine.credit(), reversalLine.debit())) {
                return false;
            }
        }
        return true;
    }

    private boolean sameAmount(BigDecimal actual, BigDecimal expected) {
        return actual != null && expected != null && actual.compareTo(expected) == 0;
    }

    private void requireNoActiveCapitalizationDependencies(long entityId, Asset asset) {
        if (asset.status() == AssetStatus.DISPOSED
                || exists("SELECT id FROM assets_disposal_preview WHERE entity_id = ? AND asset_id = ?",
                entityId, asset.id())) {
            throw new IllegalStateException("A confirmed disposal still depends on this capitalization.");
        }
        if (exists("SELECT id FROM assets_depreciation_preview WHERE entity_id = ? AND asset_id = ?",
                entityId, asset.id())) {
            throw new IllegalStateException("A depreciation preview still depends on this capitalization.");
        }
        if (exists("SELECT id FROM assets_impairment_preview WHERE entity_id = ? AND asset_id = ?",
                entityId, asset.id())) {
            throw new IllegalStateException("An impairment preview still depends on this capitalization.");
        }
    }

    private void requireActiveCapitalizationEvidence(long entityId, long assetId) {
        if (!exists("""
                SELECT e.id FROM assets_ledger_posting_evidence e
                WHERE e.entity_id = ? AND e.asset_id = ? AND e.event_type = 'CAPITALIZATION'
                    AND NOT EXISTS (SELECT 1 FROM assets_ledger_posting_evidence r
                        WHERE r.entity_id = e.entity_id AND r.reverses_evidence_id = e.id)
                """, entityId, assetId)) {
            throw new IllegalStateException("Depreciation or impairment evidence requires active capitalization evidence.");
        }
    }

    private Optional<AssetLedgerPosting> findLedgerPosting(long entityId, String eventSourceType,
                                                           String eventSourceReference) {
        List<AssetLedgerPosting> rows = jdbc.query("""
                SELECT * FROM assets_ledger_posting_evidence
                WHERE entity_id = ? AND event_source_type = ? AND event_source_reference = ?
                """, LEDGER_POSTING_ROW, entityId, eventSourceType, eventSourceReference);
        return rows.stream().findFirst();
    }

    private AssetLedgerPosting requireLedgerPosting(long entityId, long assetId, long evidenceId) {
        List<AssetLedgerPosting> rows = jdbc.query("""
                SELECT * FROM assets_ledger_posting_evidence
                WHERE entity_id = ? AND asset_id = ? AND id = ?
                """, LEDGER_POSTING_ROW, entityId, assetId, evidenceId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Ledger evidence does not exist for the selected asset.");
        }
        return rows.getFirst();
    }

    private void ledgerEvidenceEvent(Actor actor, long entityId, long assetId, long evidenceId,
                                    String eventType, String description, Instant occurredAt) {
        jdbc.update("""
                INSERT INTO assets_history (entity_id, asset_id, record_type, record_id, event_type,
                    description, actor_id, occurred_at)
                VALUES (?, ?, 'LEDGER_POSTING', ?, ?, ?, ?, ?)
                """, entityId, assetId, evidenceId, eventType, text(description, 300, "History description"),
                actor.id(), offset(occurredAt));
        platform.recordAuditEvent(actor, "Assets " + eventType + " evidence " + evidenceId
                + " for asset " + assetId + " in entity " + entityId + ".");
    }

    private Asset requireAsset(long entityId, long assetId) {
        List<Asset> rows = jdbc.query(ASSET_SELECT + " WHERE a.entity_id = ? AND a.id = ?",
                ASSET_ROW, entityId, assetId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Asset does not exist in the selected legal entity.");
        }
        return rows.getFirst();
    }

    private Asset lockAsset(long entityId, long assetId) {
        if (!exists("SELECT id FROM assets_asset WHERE entity_id = ? AND id = ? FOR UPDATE",
                entityId, assetId)) {
            throw new IllegalArgumentException("Asset does not exist in the selected legal entity.");
        }
        return requireAsset(entityId, assetId);
    }

    private DepreciationPreview requireDepreciation(long entityId, long previewId) {
        List<DepreciationPreview> rows = jdbc.query("""
                SELECT * FROM assets_depreciation_preview WHERE entity_id = ? AND id = ?
                """, DEPRECIATION_ROW, entityId, previewId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Depreciation preview does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private AssetEstimateRevision requireEstimate(long entityId, long revisionId) {
        List<AssetEstimateRevision> rows = jdbc.query("""
                SELECT * FROM assets_estimate_revision WHERE entity_id = ? AND id = ?
                """, ESTIMATE_ROW, entityId, revisionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Estimate revision does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private AssetTransfer requireTransfer(long entityId, long transferId) {
        List<AssetTransfer> rows = jdbc.query("SELECT * FROM assets_transfer WHERE entity_id = ? AND id = ?",
                TRANSFER_ROW, entityId, transferId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Asset transfer does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private AssetMaintenanceRecord requireMaintenance(long entityId, long maintenanceId) {
        List<AssetMaintenanceRecord> rows = jdbc.query("SELECT * FROM assets_maintenance WHERE entity_id = ? AND id = ?",
                MAINTENANCE_ROW, entityId, maintenanceId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Maintenance event does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private AssetImpairmentPreview requireImpairment(long entityId, long impairmentId) {
        List<AssetImpairmentPreview> rows = jdbc.query("SELECT * FROM assets_impairment_preview WHERE entity_id = ? AND id = ?",
                IMPAIRMENT_ROW, entityId, impairmentId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Impairment preview does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private AssetDisposalPreview requireDisposal(long entityId, long assetId) {
        List<AssetDisposalPreview> rows = jdbc.query(DISPOSAL_SELECT
                + " WHERE d.entity_id = ? AND d.asset_id = ?", DISPOSAL_ROW, entityId, assetId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Disposal preview does not exist for the selected asset.");
        }
        return rows.getFirst();
    }

    private AssetPeriodClose requireClose(long entityId, long closeId) {
        List<AssetPeriodClose> rows = jdbc.query("SELECT * FROM assets_period_close WHERE entity_id = ? AND id = ?",
                CLOSE_ROW, entityId, closeId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Asset register close does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Asset records and financial estimates require an administrator.");
        }
    }

    private String reference(String input) {
        if (input == null || !input.trim().matches("[A-Z0-9][A-Z0-9_-]{0,39}")) {
            throw new IllegalArgumentException("Reference must use 1–40 uppercase letters, digits, _ or -.");
        }
        return input.trim();
    }

    private String text(String input, int maxLength, String label) {
        if (input == null || input.trim().isEmpty() || input.trim().length() > maxLength) {
            throw new IllegalArgumentException(label + " is required and must be at most " + maxLength + " characters.");
        }
        return input.trim();
    }

    private String idempotencyKey(String input) {
        if (input == null || !input.matches("[A-Za-z0-9][A-Za-z0-9:_.-]{0,99}")) {
            throw new IllegalArgumentException("Idempotency key must be 1–100 safe letters, digits or :_.- characters.");
        }
        return input;
    }

    private BigDecimal exact(BigDecimal value, int scale, int precision, String label, boolean allowZero) {
        if (value == null || value.signum() < 0 || (!allowZero && value.signum() == 0)) {
            throw new IllegalArgumentException(label + " must be " + (allowZero ? "nonnegative" : "positive") + ".");
        }
        try {
            BigDecimal normalized = value.setScale(scale, RoundingMode.UNNECESSARY);
            if (normalized.precision() > precision) {
                throw new IllegalArgumentException(label + " exceeds supported precision.");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " must be exactly representable to " + scale + " decimals.", ex);
        }
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private void validatePage(String text, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Search requires text up to 100 chars, page 0–1000 and size 1–100.");
        }
    }

    private OffsetDateTime offset(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private record ExpectedDisposalJournalLine(long accountId, BigDecimal debit, BigDecimal credit,
                                               Long costCenterId) {}

    private record Estimates(BigDecimal residualValue, int usefulLifeMonths,
                             DepreciationMethod method, BigDecimal decliningAnnualRate) {}
}