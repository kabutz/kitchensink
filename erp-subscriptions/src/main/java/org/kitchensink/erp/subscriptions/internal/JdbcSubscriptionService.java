// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;
import org.kitchensink.erp.subscriptions.api.SubscriptionContract;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractSnapshotEntry;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionDueContract;
import org.kitchensink.erp.subscriptions.api.SubscriptionHistoryEvent;
import org.kitchensink.erp.subscriptions.api.SubscriptionPage;
import org.kitchensink.erp.subscriptions.api.SubscriptionPlan;
import org.kitchensink.erp.subscriptions.api.SubscriptionRateSnapshot;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.subscriptions.api.SubscriptionUsage;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * JDBC implementation for entity-owned subscription records and immutable previews.
 */
public class JdbcSubscriptionService implements SubscriptionService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final String CONTRACT_SELECT = """
            SELECT id, reference, account_id, plan_id, plan_code_snapshot, plan_name_snapshot,
                   currency, starts_on, billing_day, next_billing_date, cancelled_on, status
            """;
    private static final RowMapper<SubscriptionPlan> PLAN_ROW = (rs, row) -> {
        String currency = rs.getString("currency");
        return new SubscriptionPlan(rs.getLong("id"), rs.getString("code"), rs.getString("name"), currency,
                moneyAmount(rs.getBigDecimal("monthly_fee"), currency),
                rs.getBigDecimal("included_units"), moneyAmount(rs.getBigDecimal("fee_per_unit"), currency),
                moneyAmount(rs.getBigDecimal("minimum_commitment"), currency));
    };
    private static final RowMapper<SubscriptionContract> CONTRACT_ROW = (rs, row) -> new SubscriptionContract(
            rs.getLong("id"), rs.getString("reference"), rs.getLong("account_id"), rs.getLong("plan_id"),
            rs.getString("plan_code_snapshot"), rs.getString("plan_name_snapshot"), rs.getString("currency"),
            rs.getDate("starts_on").toLocalDate(), rs.getInt("billing_day"),
            rs.getDate("next_billing_date").toLocalDate(),
            rs.getDate("cancelled_on") == null ? null : rs.getDate("cancelled_on")
                    .toLocalDate(),
            SubscriptionContractStatus.valueOf(rs.getString("status")));
    private static final RowMapper<Rate> RATE_ROW = (rs, row) -> new Rate(
            rs.getDate("effective_on").toLocalDate(), rs.getString("currency"),
            rs.getBigDecimal("monthly_fee"), rs.getBigDecimal("included_units"),
            rs.getBigDecimal("fee_per_unit"), rs.getBigDecimal("minimum_commitment"));
    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final Clock clock;

    /**
     * Creates the entity-scoped JDBC service.
     *
     * @param jdbc     transaction-aware database access
     * @param platform entity access and audit
     * @param crm      customer ownership validation
     * @param clock    deterministic local business date source
     */
    public JdbcSubscriptionService(JdbcTemplate jdbc, PlatformService platform, CrmService crm, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.crm = Objects.requireNonNull(crm, "crm");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public long createPlan(Actor actor, long entityId, String code, String name, BigDecimal monthlyFee,
                           String currency, BigDecimal includedUnits, BigDecimal feePerUnit,
                           BigDecimal minimumCommitment) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String normalizedCode = requiredText(code, 30, "Plan code").toUpperCase(Locale.ROOT);
        String normalizedName = requiredText(name, 120, "Plan name");
        String normalizedCurrency = validCurrency(currency);
        if (!entity.currency().equals(normalizedCurrency)) {
            throw new IllegalArgumentException("Plan currency must match the legal entity functional currency");
        }
        requireNonNegative(monthlyFee, "Monthly fee");
        requireNonNegative(includedUnits, "Included units");
        requireNonNegative(feePerUnit, "Fee per unit");
        requireNonNegative(minimumCommitment, "Minimum commitment");
        requireDecimal(monthlyFee, 19, 4, "Monthly fee");
        requireDecimal(includedUnits, 19, 6, "Included units");
        requireDecimal(feePerUnit, 19, 4, "Fee per unit");
        requireDecimal(minimumCommitment, 19, 4, "Minimum commitment");
        requireMoneyScale(monthlyFee, normalizedCurrency, "Monthly fee");
        requireMoneyScale(feePerUnit, normalizedCurrency, "Fee per unit");
        requireMoneyScale(minimumCommitment, normalizedCurrency, "Minimum commitment");
        List<Long> existingPlan = jdbc.queryForList(
                "SELECT id FROM subscription_plan WHERE entity_id = ? AND code = ?",
                Long.class, entityId, normalizedCode);
        if (!existingPlan.isEmpty()) {
            SubscriptionPlan existing = findPlan(entityId, existingPlan.getFirst());
            if (existing.name().equals(normalizedName) && existing.currency()
                    .equals(normalizedCurrency)
                    && existing.monthlyFee().compareTo(monthlyFee) == 0
                    && existing.includedUnits().compareTo(includedUnits) == 0
                    && existing.feePerUnit().compareTo(feePerUnit) == 0
                    && existing.minimumCommitment()
                    .compareTo(minimumCommitment) == 0) {
                return existing.id();
            }
            throw new IllegalArgumentException("Plan code already exists with different terms");
        }
        long id;
        try {
            id = insertId("""
                            INSERT INTO subscription_plan
                            (entity_id, code, name, currency, monthly_fee, included_units, fee_per_unit,
                             minimum_commitment, created_by)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """, entityId, normalizedCode, normalizedName, normalizedCurrency, monthlyFee,
                    includedUnits, feePerUnit, minimumCommitment, actor.id());
        } catch (DuplicateKeyException collision) {
            return jdbc.queryForList("""
                                    SELECT id FROM subscription_plan
                                    WHERE entity_id = ? AND code = ? AND name = ? AND currency = ?
                                      AND monthly_fee = ? AND included_units = ? AND fee_per_unit = ?
                                      AND minimum_commitment = ?
                                    """, Long.class, entityId, normalizedCode, normalizedName, normalizedCurrency, monthlyFee,
                            includedUnits, feePerUnit, minimumCommitment)
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Plan code already exists with different terms", collision));
        }
        platform.recordAuditEvent(actor, "Subscription plan created: " + normalizedCode
                + " for entity " + entityId);
        return id;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionPage<SubscriptionPlan> searchPlans(Actor actor, long entityId, String text,
                                                          int page, int size) {
        platform.legalEntity(actor, entityId);
        validatePage(page, size);
        String query = searchText(text);
        String filter = " FROM subscription_plan WHERE entity_id = ? AND "
                + "(LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)";
        long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class, entityId, query, query);
        List<SubscriptionPlan> entries = jdbc.query("SELECT id, code, name, currency, monthly_fee, "
                        + "included_units, fee_per_unit, minimum_commitment" + filter
                        + " ORDER BY code, id LIMIT ? OFFSET ?", PLAN_ROW,
                entityId, query, query, size, (long) page * size);
        return new SubscriptionPage<>(entries, total, (long) (page + 1) * size < total);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public long createContract(Actor actor, long entityId, String reference, long accountId,
                               long planId, LocalDate startsOn) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        if (startsOn == null) {
            throw new IllegalArgumentException("Contract start date is required");
        }
        String normalizedReference = requiredText(reference, 40, "Contract reference").toUpperCase(Locale.ROOT);
        List<Long> existingContract = jdbc.queryForList(
                "SELECT id FROM subscription_contract WHERE entity_id = ? AND reference = ?",
                Long.class, entityId, normalizedReference);
        if (!existingContract.isEmpty()) {
            SubscriptionContract existing = findContract(entityId, existingContract.getFirst());
            if (existing.accountId() == accountId && existing.planId() == planId
                    && existing.startsOn().equals(startsOn)) {
                return existing.id();
            }
            throw new IllegalArgumentException("Contract reference already exists with different terms");
        }
        CrmAccount account = crm.account(actor, entityId, accountId);
        if (account.entityId() != entityId) {
            throw new IllegalArgumentException("CRM account belongs to a different legal entity");
        }
        if (account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("Merged CRM accounts cannot start a subscription contract");
        }
        if (account.customerIdentifier() == null || account.customerIdentifier()
                .isBlank()) {
            throw new IllegalArgumentException("CRM account must have a customer identifier");
        }
        SubscriptionPlan plan = findPlan(entityId, planId);
        LocalDate nextBilling = anchoredDate(startsOn.plusMonths(1), startsOn.getDayOfMonth());
        long id;
        try {
            id = insertId("""
                            INSERT INTO subscription_contract
                            (entity_id, reference, account_id, plan_id, plan_code_snapshot, plan_name_snapshot,
                             currency, starts_on, billing_day, next_billing_date, status, created_by)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                            """, entityId, normalizedReference, accountId, plan.id(), plan.code(), plan.name(),
                    plan.currency(), startsOn, startsOn.getDayOfMonth(), nextBilling, actor.id());
        } catch (DuplicateKeyException collision) {
            return jdbc.queryForList("""
                            SELECT id FROM subscription_contract
                            WHERE entity_id = ? AND reference = ? AND account_id = ? AND plan_id = ?
                              AND starts_on = ?
                            """, Long.class, entityId, normalizedReference, accountId, planId, startsOn)
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Contract reference already exists with different terms", collision));
        }
        saveRate(actor, entityId, id, startsOn, plan);
        history(actor, entityId, id, "CREATED", "Contract created: " + normalizedReference);
        platform.recordAuditEvent(actor, "Subscription contract created: " + normalizedReference
                + " for entity " + entityId);
        return id;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionContract contract(Actor actor, long entityId, long contractId) {
        platform.legalEntity(actor, entityId);
        return findContract(entityId, contractId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public LocalDate currentPeriodStart(Actor actor, long entityId, long contractId) {
        platform.legalEntity(actor, entityId);
        SubscriptionContract contract = findContract(entityId, contractId);
        return latestPeriodStart(entityId, contract);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionPage<SubscriptionContract> searchContracts(Actor actor, long entityId, String text,
                                                                  SubscriptionContractStatus status,
                                                                  int page, int size) {
        platform.legalEntity(actor, entityId);
        validatePage(page, size);
        String query = searchText(text);
        String filter = " FROM subscription_contract WHERE entity_id = ? AND "
                + "(LOCATE(LOWER(?), LOWER(reference)) > 0 OR LOCATE(LOWER(?), LOWER(plan_name_snapshot)) > 0 "
                + "OR CAST(account_id AS VARCHAR) = ?) AND (? IS NULL OR status = ?)";
        String state = status == null ? null : status.name();
        long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class,
                entityId, query, query, query, state, state);
        List<SubscriptionContract> entries = jdbc.query(CONTRACT_SELECT + filter
                        + " ORDER BY reference, id LIMIT ? OFFSET ?", CONTRACT_ROW,
                entityId, query, query, query, state, state, size, (long) page * size);
        return new SubscriptionPage<>(entries, total, (long) (page + 1) * size < total);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SubscriptionContractSnapshot contractsAsOf(Actor actor, long entityId, LocalDate asOfDate) {
        LegalEntity entity = platform.legalEntity(actor, entityId);
        ZoneId entityZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        if (asOfDate == null || asOfDate.isAfter(clock.instant().atZone(entityZone).toLocalDate())) {
            throw new IllegalArgumentException("Subscription snapshot date is required and cannot be in the future");
        }
        List<SubscriptionContractSnapshotEntry> contracts = jdbc.query("""
                SELECT c.id AS contract_id, c.starts_on, c.cancelled_on, c.currency AS contract_currency,
                       r.plan_id, r.plan_code_snapshot, r.plan_name_snapshot, r.effective_on,
                       r.currency AS rate_currency, r.monthly_fee, r.included_units, r.fee_per_unit,
                       r.minimum_commitment
                FROM subscription_contract c
                LEFT JOIN subscription_contract_rate r
                  ON r.entity_id = c.entity_id AND r.contract_id = c.id
                 AND r.effective_on = (
                     SELECT MAX(r2.effective_on)
                     FROM subscription_contract_rate r2
                     WHERE r2.entity_id = c.entity_id AND r2.contract_id = c.id
                       AND r2.effective_on <= ?
                 )
                WHERE c.entity_id = ? AND c.starts_on <= ?
                  AND (c.cancelled_on IS NULL OR c.cancelled_on > ?)
                ORDER BY c.id
                """, (rs, row) -> {
            var effectiveOn = rs.getDate("effective_on");
            if (effectiveOn == null) {
                throw new IllegalStateException("Active subscription contract has no effective rate snapshot");
            }
            String rateCurrency = rs.getString("rate_currency");
            if (!entity.currency().equals(rs.getString("contract_currency"))
                    || !entity.currency().equals(rateCurrency)) {
                throw new IllegalStateException("Subscription contract rate currency does not match entity currency");
            }
            SubscriptionRateSnapshot rate = new SubscriptionRateSnapshot(rs.getLong("plan_id"),
                    rs.getString("plan_code_snapshot"), rs.getString("plan_name_snapshot"),
                    effectiveOn.toLocalDate(), rateCurrency,
                    moneyAmount(rs.getBigDecimal("monthly_fee"), rateCurrency),
                    rs.getBigDecimal("included_units"), moneyAmount(rs.getBigDecimal("fee_per_unit"), rateCurrency),
                    moneyAmount(rs.getBigDecimal("minimum_commitment"), rateCurrency));
            var cancelledOn = rs.getDate("cancelled_on");
            return new SubscriptionContractSnapshotEntry(rs.getLong("contract_id"),
                    rs.getDate("starts_on").toLocalDate(),
                    cancelledOn == null ? null : cancelledOn.toLocalDate(), rate);
        }, asOfDate, entityId, asOfDate, asOfDate);
        return new SubscriptionContractSnapshot(entityId, asOfDate, entity.currency(), contracts);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void changePlan(Actor actor, long entityId, long contractId, long newPlanId,
                           LocalDate effectiveOn, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        SubscriptionContract contract = lockContract(entityId, contractId);
        if (effectiveOn == null) {
            throw new IllegalArgumentException("Plan change effective date is required");
        }
        String normalizedReason = requiredText(reason, 240, "Plan change reason");
        List<Long> existingRate = jdbc.queryForList("""
                SELECT plan_id FROM subscription_contract_rate
                WHERE entity_id = ? AND contract_id = ? AND effective_on = ?
                """, Long.class, entityId, contractId, effectiveOn);
        if (!existingRate.isEmpty()) {
            if (existingRate.getFirst() == newPlanId) {
                return;
            }
            throw new IllegalArgumentException("A plan change is already scheduled for that effective date");
        }
        if (contract.status() != SubscriptionContractStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active contracts can change plans");
        }
        SubscriptionPlan plan = findPlan(entityId, newPlanId);
        if (!contract.currency().equals(plan.currency())) {
            throw new IllegalArgumentException("Plan currency must match the contract currency");
        }
        LocalDate today = LocalDate.now(clock);
        if (contract.nextBillingDate().isBefore(today)) {
            throw new IllegalArgumentException("Generate overdue renewal previews before scheduling a plan change");
        }
        if (effectiveOn.isBefore(today)) {
            throw new IllegalArgumentException("Plan changes cannot be retroactive");
        }
        if (effectiveOn.isBefore(contract.nextBillingDate())) {
            LocalDate currentPeriodStart = latestPeriodStart(entityId, contract);
            if (effectiveOn.isBefore(currentPeriodStart) || hasPreview(entityId, contractId, currentPeriodStart)) {
                throw new IllegalArgumentException(
                        "Mid-cycle plan changes must be effective in the current unpreviewed period");
            }
        }
        saveRate(actor, entityId, contractId, effectiveOn, plan);
        history(actor, entityId, contractId, "PLAN_CHANGED",
                "Plan change effective " + effectiveOn + ": " + normalizedReason);
        platform.recordAuditEvent(actor, "Subscription plan change recorded for contract "
                + contract.reference() + " effective " + effectiveOn);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void cancelContract(Actor actor, long entityId, long contractId, LocalDate effectiveOn, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        SubscriptionContract contract = lockContract(entityId, contractId);
        if (effectiveOn == null) {
            throw new IllegalArgumentException("Cancellation date is required");
        }
        String normalizedReason = requiredText(reason, 240, "Cancellation reason");
        String description = "Contract cancellation effective " + effectiveOn + ": " + normalizedReason;
        if (contract.status() != SubscriptionContractStatus.ACTIVE) {
            if ((contract.status() == SubscriptionContractStatus.CANCELLATION_SCHEDULED
                    || contract.status() == SubscriptionContractStatus.CANCELLED)
                    && effectiveOn.equals(contract.cancelledOn())
                    && historyExists(entityId, contractId, "CANCELLED", description)) {
                return;
            }
            throw new IllegalArgumentException("Only active contracts can be cancelled");
        }
        LocalDate today = LocalDate.now(clock);
        if (effectiveOn.isBefore(today) || effectiveOn.isBefore(contract.startsOn())) {
            throw new IllegalArgumentException("Cancellation date cannot be retroactive");
        }
        String nextStatus = effectiveOn.isAfter(today) ? "CANCELLATION_SCHEDULED" : "CANCELLED";
        jdbc.update("UPDATE subscription_contract SET cancelled_on = ?, status = ? "
                + "WHERE entity_id = ? AND id = ?", effectiveOn, nextStatus, entityId, contractId);
        history(actor, entityId, contractId, "CANCELLED", description);
        platform.recordAuditEvent(actor, "Subscription contract cancelled: " + contract.reference()
                + " effective " + effectiveOn);
        platform.sendNotification(actor, entityId, actor.id(),
                "Subscription contract " + contract.reference() + " cancellation effective " + effectiveOn);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public SubscriptionUsage recordUsage(Actor actor, long entityId, long contractId, LocalDate periodStart,
                                         String sourceKey, BigDecimal quantity, LocalDate recordedOn) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        SubscriptionContract contract = lockContract(entityId, contractId);
        LocalDate today = LocalDate.now(clock);
        if (periodStart == null) {
            throw new IllegalArgumentException("Usage must belong to the current unbilled service period");
        }
        String normalizedKey = requiredText(sourceKey, 80, "Usage source key");
        requireNonNegative(quantity, "Usage quantity");
        requireDecimal(quantity, 19, 6, "Usage quantity");
        if (recordedOn == null || recordedOn.isAfter(today)) {
            throw new IllegalArgumentException("Usage recorded date cannot be in the future");
        }
        List<SubscriptionUsage> existing = jdbc.query("""
                        SELECT id, period_start, source_key, quantity, recorded_on
                        FROM subscription_usage WHERE entity_id = ? AND contract_id = ? AND source_key = ?
                        """, (rs, row) -> new SubscriptionUsage(rs.getLong("id"),
                        rs.getDate("period_start")
                                .toLocalDate(), rs.getString("source_key"),
                        rs.getBigDecimal("quantity"), rs.getDate("recorded_on")
                        .toLocalDate()),
                entityId, contractId, normalizedKey);
        if (!existing.isEmpty()) {
            SubscriptionUsage prior = existing.getFirst();
            if (!prior.periodStart().equals(periodStart) || prior.quantity()
                    .compareTo(quantity) != 0
                    || !prior.recordedOn().equals(recordedOn)) {
                throw new IllegalArgumentException("Usage source key was already used with a different payload");
            }
            return prior;
        }
        if (contract.status() == SubscriptionContractStatus.CANCELLED
                || (contract.cancelledOn() != null && today.isAfter(contract.cancelledOn()))) {
            throw new IllegalArgumentException("Usage cannot be recorded after the cancellation date");
        }
        if (periodStart.isBefore(contract.startsOn())) {
            throw new IllegalArgumentException("Usage cannot be recorded before the contract starts");
        }
        if (periodStart.isAfter(recordedOn)) {
            throw new IllegalArgumentException("Usage cannot be recorded before its service period begins");
        }
        if (hasPreview(entityId, contractId, periodStart)) {
            throw new IllegalArgumentException("Usage cannot change after a billing preview is created");
        }
        LocalDate expectedStart = latestPeriodStart(entityId, contract);
        if (!periodStart.equals(expectedStart)) {
            throw new IllegalArgumentException("Usage must belong to the current unbilled service period");
        }
        BigDecimal openCycleUsage = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0)
                FROM subscription_usage
                WHERE entity_id = ? AND contract_id = ? AND period_start = ?
                """, BigDecimal.class, entityId, contractId, periodStart);
        BigDecimal resultingUsage = openCycleUsage.add(quantity);
        if (!decimalFits(resultingUsage, 19, 6)) {
            throw new IllegalArgumentException("Usage total cannot be saved in the subscription usage range "
                    + "for contract " + contract.reference() + " and period " + periodStart
                    + "; correct the reading to a smaller quantity");
        }
        Rate rate = rateFor(entityId, contractId, periodStart);
        BigDecimal usageCharge = resultingUsage.subtract(rate.includedUnits())
                .max(ZERO)
                .multiply(rate.feePerUnit());
        BigDecimal resultingFullCharge = rate.monthlyFee()
                .add(usageCharge)
                .max(rate.minimumCommitment())
                .setScale(Currency.getInstance(rate.currency()).getDefaultFractionDigits(), RoundingMode.HALF_UP);
        if (!decimalFits(resultingFullCharge, 19, 4)) {
            throw new IllegalArgumentException("Usage full charge exceeds DECIMAL(19,4) for contract "
                    + contract.reference() + " and period " + periodStart
                    + "; correct the reading to a smaller quantity");
        }
        long id;
        try {
            id = insertId("""
                    INSERT INTO subscription_usage
                    (entity_id, contract_id, period_start, source_key, quantity, recorded_on, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, entityId, contractId, periodStart, normalizedKey, quantity, recordedOn, actor.id());
        } catch (DuplicateKeyException collision) {
            SubscriptionUsage prior = jdbc.query("""
                                    SELECT id, period_start, source_key, quantity, recorded_on
                                    FROM subscription_usage
                                    WHERE entity_id = ? AND contract_id = ? AND source_key = ?
                                    """, (rs, row) -> new SubscriptionUsage(rs.getLong("id"),
                                    rs.getDate("period_start")
                                            .toLocalDate(), rs.getString("source_key"),
                                    rs.getBigDecimal("quantity"), rs.getDate("recorded_on")
                                    .toLocalDate()),
                            entityId, contractId, normalizedKey)
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Concurrent usage replay could not resolve the saved reading", collision));
            if (!prior.periodStart().equals(periodStart) || prior.quantity()
                    .compareTo(quantity) != 0
                    || !prior.recordedOn().equals(recordedOn)) {
                throw new IllegalArgumentException(
                        "Usage source key was already used with a different payload", collision);
            }
            return prior;
        }
        platform.recordAuditEvent(actor, "Subscription usage recorded for contract "
                + contract.reference() + " period " + periodStart);
        return new SubscriptionUsage(id, periodStart, normalizedKey, quantity, recordedOn);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public int previewRenewals(Actor actor, long entityId, LocalDate throughDate) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireThroughDate(throughDate);
        List<Long> contractIds = jdbc.queryForList(
                "SELECT id FROM subscription_contract WHERE entity_id = ? ORDER BY id", Long.class, entityId);
        int created = 0;
        for (long contractId : contractIds) {
            created += previewContract(actor, entityId, contractId, throughDate);
        }
        if (created > 0) {
            platform.recordAuditEvent(actor, "Subscription renewal previews created: " + created
                    + " through " + throughDate + " for entity " + entityId);
        }
        return created;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionPage<SubscriptionDueContract> searchDueContracts(Actor actor, long entityId,
                                                                         LocalDate asOfDate, String text,
                                                                         int page, int size) {
        platform.legalEntity(actor, entityId);
        requireThroughDate(asOfDate);
        validatePage(page, size);
        String query = searchText(text);
        List<SubscriptionContract> contracts = jdbc.query(CONTRACT_SELECT + """
                        FROM subscription_contract
                        WHERE entity_id = ? AND LOCATE(LOWER(?), LOWER(reference)) > 0
                        ORDER BY reference, id
                        """, CONTRACT_ROW, entityId, query);
        List<SubscriptionDueContract> dueContracts = new ArrayList<>();
        for (SubscriptionContract contract : contracts) {
            List<DuePeriod> duePeriods = eligiblePeriods(entityId, contract, asOfDate);
            List<DuePeriod> unpreviewed = duePeriods.stream()
                    .filter(period -> !period.alreadyPreviewed())
                    .toList();
            if (!unpreviewed.isEmpty()) {
                DuePeriod oldest = unpreviewed.getFirst();
                dueContracts.add(new SubscriptionDueContract(contract.id(), contract.reference(),
                        oldest.periodStart(), oldest.dueOn(), unpreviewed.size()));
            }
        }
        long total = dueContracts.size();
        int from = Math.min(page * size, dueContracts.size());
        int to = Math.min(from + size, dueContracts.size());
        return new SubscriptionPage<>(dueContracts.subList(from, to), total,
                (long) (page + 1) * size < total);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionPage<SubscriptionBillingPreview> searchBillingPreviews(Actor actor, long entityId,
                                                                              String text, int page, int size) {
        platform.legalEntity(actor, entityId);
        validatePage(page, size);
        String query = searchText(text);
        String filter = " FROM subscription_billing_preview WHERE entity_id = ? "
                + "AND LOCATE(LOWER(?), LOWER(contract_reference_snapshot)) > 0";
        long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class, entityId, query);
        List<SubscriptionBillingPreview> entries = jdbc.query("""
                        SELECT id, contract_id, contract_reference_snapshot, period_start, period_end,
                               due_on, usage_units, amount, currency, status
                        """ + filter + " ORDER BY due_on DESC, id DESC LIMIT ? OFFSET ?",
                PREVIEW_ROW, entityId, query, size, (long) page * size);
        return new SubscriptionPage<>(entries, total, (long) (page + 1) * size < total);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionBillingSource resolveBillingSource(Actor actor, long entityId, long previewId) {
        platform.legalEntity(actor, entityId);
        if (previewId < 1) {
            throw new IllegalArgumentException("Billing preview ID must be positive");
        }
        return jdbc.query("""
                        SELECT p.id, p.contract_id, p.contract_reference_snapshot, p.period_start, p.period_end,
                               p.due_on, p.usage_units, p.amount, p.currency, p.status,
                               c.account_id AS customer_account_id
                        FROM subscription_billing_preview p
                        JOIN subscription_contract c ON c.entity_id = p.entity_id AND c.id = p.contract_id
                        WHERE p.entity_id = ? AND p.id = ?
                        """, (rs, row) -> {
                    SubscriptionBillingPreview preview = PREVIEW_ROW.mapRow(rs, row);
                    return new SubscriptionBillingSource(entityId, rs.getLong("customer_account_id"), preview,
                            "SUBSCRIPTION-" + entityId + "-" + preview.id());
                }, entityId, previewId).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Subscription billing preview not found in this entity"));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public List<SubscriptionUsage> usage(Actor actor, long entityId, long contractId, LocalDate periodStart) {
        platform.legalEntity(actor, entityId);
        findContract(entityId, contractId);
        if (periodStart == null) {
            throw new IllegalArgumentException("Period start is required");
        }
        return jdbc.query("""
                        SELECT id, period_start, source_key, quantity, recorded_on FROM subscription_usage
                        WHERE entity_id = ? AND contract_id = ? AND period_start = ? ORDER BY id
                        """, (rs, row) -> new SubscriptionUsage(rs.getLong("id"),
                        rs.getDate("period_start")
                                .toLocalDate(), rs.getString("source_key"),
                        rs.getBigDecimal("quantity"), rs.getDate("recorded_on")
                        .toLocalDate()),
                entityId, contractId, periodStart);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public List<SubscriptionRateSnapshot> rateHistory(Actor actor, long entityId, long contractId) {
        platform.legalEntity(actor, entityId);
        findContract(entityId, contractId);
        return jdbc.query("""
                        SELECT plan_id, plan_code_snapshot, plan_name_snapshot, effective_on, currency,
                               monthly_fee, included_units, fee_per_unit, minimum_commitment
                        FROM subscription_contract_rate
                        WHERE entity_id = ? AND contract_id = ? ORDER BY effective_on, id
                        """, (rs, row) -> new SubscriptionRateSnapshot(rs.getLong("plan_id"),
                        rs.getString("plan_code_snapshot"), rs.getString("plan_name_snapshot"),
                        rs.getDate("effective_on")
                                .toLocalDate(), rs.getString("currency"),
                        moneyAmount(rs.getBigDecimal("monthly_fee"), rs.getString("currency")),
                        rs.getBigDecimal("included_units"),
                        moneyAmount(rs.getBigDecimal("fee_per_unit"), rs.getString("currency")),
                        moneyAmount(rs.getBigDecimal("minimum_commitment"), rs.getString("currency"))),
                entityId, contractId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public List<SubscriptionHistoryEvent> history(Actor actor, long entityId, long contractId) {
        platform.legalEntity(actor, entityId);
        findContract(entityId, contractId);
        return jdbc.query("""
                SELECT id, event_type, description, actor_id, occurred_at
                FROM subscription_history WHERE entity_id = ? AND contract_id = ?
                ORDER BY occurred_at DESC, id DESC
                """, (rs, row) -> new SubscriptionHistoryEvent(rs.getLong("id"),
                rs.getString("event_type"), rs.getString("description"), rs.getString("actor_id"),
                rs.getTimestamp("occurred_at")
                        .toInstant()), entityId, contractId);
    }

    private int previewContract(Actor actor, long entityId, long contractId, LocalDate throughDate) {
        SubscriptionContract contract = lockContract(entityId, contractId);
        int created = 0;
        for (DuePeriod period : eligiblePeriods(entityId, contract, throughDate)) {
            if (!period.alreadyPreviewed()) {
                created += createPreview(actor, entityId, contract, period.periodStart(), period.periodEnd(),
                        period.dueOn());
            }
            if (!period.cancellationInside()) {
                LocalDate nextDue = anchoredDate(period.dueOn().plusMonths(1), contract.billingDay());
                jdbc.update("UPDATE subscription_contract SET next_billing_date = ? "
                        + "WHERE entity_id = ? AND id = ?", nextDue, entityId, contractId);
            }
        }
        if (contract.status() == SubscriptionContractStatus.CANCELLATION_SCHEDULED
                && contract.cancelledOn() != null && !contract.cancelledOn()
                .isAfter(throughDate)) {
            jdbc.update("UPDATE subscription_contract SET status = 'CANCELLED' "
                    + "WHERE entity_id = ? AND id = ?", entityId, contractId);
            history(actor, entityId, contractId, "CANCELLATION_EFFECTIVE",
                    "Scheduled cancellation became effective " + contract.cancelledOn());
            platform.recordAuditEvent(actor, "Subscription cancellation became effective for contract "
                    + contract.reference() + " on " + contract.cancelledOn());
            platform.sendNotification(actor, entityId, actor.id(),
                    "Subscription contract " + contract.reference() + " cancellation is now effective");
        }
        return created;
    }

    /**
     * Calculates scheduled periods through the inclusive cutoff without changing contract or preview state.
     *
     * @param entityId owning legal entity
     * @param contract contract whose billing anchor and cancellation are evaluated
     * @param throughDate inclusive cutoff date
     * @return chronological eligible periods, including whether each already has a persisted preview
     */
    private List<DuePeriod> eligiblePeriods(long entityId, SubscriptionContract contract, LocalDate throughDate) {
        List<DuePeriod> periods = new ArrayList<>();
        LocalDate periodStart = latestPeriodStart(entityId, contract);
        LocalDate due = nextBoundary(contract, periodStart);
        while (!periodStart.isAfter(throughDate)
                && (contract.cancelledOn() == null || !periodStart.isAfter(contract.cancelledOn()))) {
            boolean cancellationInside = contract.cancelledOn() != null
                    && !contract.cancelledOn().isBefore(periodStart)
                    && contract.cancelledOn().isBefore(due);
            if (due.isAfter(throughDate)
                    && (!cancellationInside || contract.cancelledOn().isAfter(throughDate))) {
                break;
            }
            LocalDate dueOn = cancellationInside ? contract.cancelledOn() : due;
            LocalDate periodEnd = cancellationInside ? contract.cancelledOn() : due.minusDays(1);
            periods.add(new DuePeriod(periodStart, periodEnd, dueOn, cancellationInside,
                    hasPreview(entityId, contract.id(), periodStart)));
            if (cancellationInside) {
                break;
            }
            periodStart = due;
            due = anchoredDate(due.plusMonths(1), contract.billingDay());
        }
        return periods;
    }

    /**
     * Rejects a missing or future preview cutoff using the configured business clock.
     *
     * @param throughDate inclusive cutoff date
     * @throws IllegalArgumentException if the cutoff is missing or in the future
     */
    private void requireThroughDate(LocalDate throughDate) {
        if (throughDate == null || throughDate.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Renewal preview date cannot be in the future");
        }
    }

    private int createPreview(Actor actor, long entityId, SubscriptionContract contract,
                              LocalDate periodStart, LocalDate periodEnd, LocalDate dueOn) {
        BigDecimal usage = jdbc.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM subscription_usage
                WHERE entity_id = ? AND contract_id = ? AND period_start = ?
                """, BigDecimal.class, entityId, contract.id(), periodStart);
        if (!decimalFits(usage, 19, 6)) {
            throw new IllegalArgumentException("Renewal preview cannot be saved: usage aggregate for contract "
                    + contract.reference() + " and period " + periodStart
                    + " exceeds DECIMAL(19,6); owner-reviewed data recovery is required");
        }
        LocalDate scheduledDue = nextBoundary(contract, periodStart);
        long fullDays = ChronoUnit.DAYS.between(periodStart, scheduledDue);
        List<Rate> rates = ratesThrough(entityId, contract.id(), periodEnd);
        int firstRateIndex = -1;
        for (int i = 0; i < rates.size(); i++) {
            if (rates.get(i).effectiveOn().isAfter(periodStart)) {
                break;
            }
            firstRateIndex = i;
        }
        if (firstRateIndex < 0) {
            throw new IllegalStateException("Contract rate snapshot is missing");
        }
        String currency = rates.get(firstRateIndex).currency();
        int currencyScale = Currency.getInstance(currency).getDefaultFractionDigits();
        BigDecimal weightedCharge = ZERO;
        for (int i = firstRateIndex; i < rates.size(); i++) {
            Rate rate = rates.get(i);
            if (!currency.equals(rate.currency())) {
                throw new IllegalStateException("Contract rate snapshots use different currencies");
            }
            LocalDate segmentStart = rate.effectiveOn().isAfter(periodStart)
                    ? rate.effectiveOn() : periodStart;
            LocalDate segmentEnd = i + 1 < rates.size()
                    ? rates.get(i + 1).effectiveOn().minusDays(1) : periodEnd;
            long segmentDays = ChronoUnit.DAYS.between(segmentStart, segmentEnd) + 1;
            if (segmentDays <= 0) {
                continue;
            }
            BigDecimal usageCharge = usage.subtract(rate.includedUnits())
                    .max(ZERO)
                    .multiply(rate.feePerUnit());
            BigDecimal fullCycleCharge = rate.monthlyFee()
                    .add(usageCharge)
                    .max(rate.minimumCommitment());
            BigDecimal roundedFullCharge = fullCycleCharge.setScale(currencyScale, RoundingMode.HALF_UP);
            if (!decimalFits(roundedFullCharge, 19, 4)) {
                throw new IllegalArgumentException("Renewal preview cannot be saved: full charge for contract "
                        + contract.reference() + " and period " + periodStart
                        + " exceeds DECIMAL(19,4); correct the usage or plan terms");
            }
            weightedCharge = weightedCharge.add(fullCycleCharge.multiply(BigDecimal.valueOf(segmentDays)));
        }
        BigDecimal amount = weightedCharge.divide(BigDecimal.valueOf(fullDays), currencyScale,
                RoundingMode.HALF_UP);
        if (!decimalFits(amount, 19, 4)) {
            throw new IllegalArgumentException("Renewal preview cannot be saved: prorated charge for contract "
                    + contract.reference() + " and period " + periodStart
                    + " exceeds DECIMAL(19,4); correct the usage or plan terms");
        }
        jdbc.update("""
                        INSERT INTO subscription_billing_preview
                        (entity_id, contract_id, contract_reference_snapshot, period_start, period_end, due_on,
                         usage_units, amount, currency, created_by)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, entityId, contract.id(), contract.reference(), periodStart, periodEnd,
                dueOn, usage, amount, currency, actor.id());
        history(actor, entityId, contract.id(), "PREVIEW_CREATED",
                "Non-posting billing preview created for period " + periodStart + " through " + periodEnd);
        platform.sendNotification(actor, entityId, actor.id(),
                "Subscription renewal preview ready for " + contract.reference() + " due " + dueOn);
        return 1;
    }

    private LocalDate nextBoundary(SubscriptionContract contract, LocalDate periodStart) {
        LocalDate date = contract.startsOn();
        LocalDate boundary = contract.nextBillingDate();
        while (boundary.isBefore(periodStart) || boundary.equals(periodStart)) {
            date = boundary;
            boundary = anchoredDate(date.plusMonths(1), contract.billingDay());
        }
        return boundary;
    }

    private LocalDate latestPeriodStart(long entityId, SubscriptionContract contract) {
        List<LocalDate> lastEnd = jdbc.queryForList("""
                SELECT period_end FROM subscription_billing_preview
                WHERE entity_id = ? AND contract_id = ? ORDER BY period_start DESC LIMIT 1
                """, LocalDate.class, entityId, contract.id());
        return lastEnd.isEmpty() ? contract.startsOn() : lastEnd.getFirst()
                .plusDays(1);
    }

    private Rate rateFor(long entityId, long contractId, LocalDate periodStart) {
        return jdbc.query("""
                        SELECT effective_on, currency, monthly_fee, included_units, fee_per_unit, minimum_commitment
                        FROM subscription_contract_rate
                        WHERE entity_id = ? AND contract_id = ? AND effective_on <= ?
                        ORDER BY effective_on DESC, id DESC LIMIT 1
                        """, RATE_ROW, entityId, contractId, periodStart)
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Contract rate snapshot is missing"));
    }

    private List<Rate> ratesThrough(long entityId, long contractId, LocalDate effectiveThrough) {
        return jdbc.query("""
                SELECT effective_on, currency, monthly_fee, included_units, fee_per_unit, minimum_commitment
                FROM subscription_contract_rate
                WHERE entity_id = ? AND contract_id = ? AND effective_on <= ?
                ORDER BY effective_on, id
                """, RATE_ROW, entityId, contractId, effectiveThrough);
    }

    private void saveRate(Actor actor, long entityId, long contractId, LocalDate effectiveOn,
                          SubscriptionPlan plan) {
        jdbc.update("""
                        INSERT INTO subscription_contract_rate
                        (entity_id, contract_id, effective_on, plan_id, plan_code_snapshot, plan_name_snapshot,
                         currency, monthly_fee, included_units, fee_per_unit, minimum_commitment, created_by)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, entityId, contractId, effectiveOn, plan.id(), plan.code(), plan.name(),
                plan.currency(), plan.monthlyFee(), plan.includedUnits(), plan.feePerUnit(),
                plan.minimumCommitment(), actor.id());
    }

    private SubscriptionPlan findPlan(long entityId, long planId) {
        return jdbc.query("SELECT id, code, name, currency, monthly_fee, included_units, fee_per_unit, "
                                + "minimum_commitment FROM subscription_plan WHERE entity_id = ? AND id = ?",
                        PLAN_ROW, entityId, planId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Subscription plan not found in this entity"));
    }

    private SubscriptionContract findContract(long entityId, long contractId) {
        return jdbc.query(CONTRACT_SELECT + " FROM subscription_contract WHERE entity_id = ? AND id = ?", CONTRACT_ROW,
                        entityId, contractId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Subscription contract not found in this entity"));
    }

    private SubscriptionContract lockContract(long entityId, long contractId) {
        return jdbc.query(CONTRACT_SELECT + " FROM subscription_contract WHERE entity_id = ? AND id = ? FOR UPDATE",
                        CONTRACT_ROW, entityId, contractId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Subscription contract not found in this entity"));
    }

    private boolean hasPreview(long entityId, long contractId, LocalDate periodStart) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM subscription_billing_preview
                WHERE entity_id = ? AND contract_id = ? AND period_start = ?)
                """, Boolean.class, entityId, contractId, periodStart));
    }

    private void history(Actor actor, long entityId, long contractId, String event, String description) {
        jdbc.update("""
                INSERT INTO subscription_history(entity_id, contract_id, event_type, description, actor_id)
                VALUES (?, ?, ?, ?, ?)
                """, entityId, contractId, event, description, actor.id());
    }

    private boolean historyExists(long entityId, long contractId, String event, String description) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM subscription_history
                WHERE entity_id = ? AND contract_id = ? AND event_type = ? AND description = ?)
                """, Boolean.class, entityId, contractId, event, description));
    }

    private long insertId(String sql, Object... args) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, key);
        Number value = key.getKey();
        if (value == null) {
            throw new IllegalStateException("Database did not return a generated identifier");
        }
        return value.longValue();
    }

    private static LocalDate anchoredDate(LocalDate month, int billingDay) {
        YearMonth yearMonth = YearMonth.from(month);
        return yearMonth.atDay(Math.min(billingDay, yearMonth.lengthOfMonth()));
    }

    private static String validCurrency(String currency) {
        String normalized = requiredText(currency, 3, "Currency").toUpperCase(Locale.ROOT);
        try {
            Currency result = Currency.getInstance(normalized);
            if (result.getDefaultFractionDigits() < 0) {
                throw new IllegalArgumentException("Currency must have a defined minor-unit scale");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Currency must be an ISO 4217 code", ex);
        }
        return normalized;
    }

    private static String requiredText(String value, int maxLength, String label) {
        if (value == null || value.isBlank() || value.trim()
                .length() > maxLength) {
            throw new IllegalArgumentException(label + " must contain 1 to " + maxLength + " characters");
        }
        return value.trim();
    }

    private static String searchText(String text) {
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Search text must contain at most 100 characters");
        }
        return text.trim();
    }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must not be negative");
        }
    }

    private static void requireDecimal(BigDecimal value, int precision, int scale, String label) {
        if (!decimalFits(value, precision, scale)) {
            throw new IllegalArgumentException(label + " exceeds supported precision (" + precision + ", " + scale + ")");
        }
    }

    private static boolean decimalFits(BigDecimal value, int precision, int scale) {
        if (value == null) {
            return false;
        }
        BigDecimal normalized = value.stripTrailingZeros();
        int integerDigits = Math.max(0, normalized.precision() - normalized.scale());
        return normalized.scale() <= scale && integerDigits <= precision - scale;
    }

    private static void requireMoneyScale(BigDecimal value, String currency, String label) {
        int scale = Currency.getInstance(currency).getDefaultFractionDigits();
        if (value.stripTrailingZeros().scale() > scale) {
            throw new IllegalArgumentException(label + " exceeds the currency's minor-unit scale of " + scale);
        }
    }

    private static BigDecimal moneyAmount(BigDecimal amount, String currency) {
        return amount.setScale(Currency.getInstance(currency)
                .getDefaultFractionDigits(), RoundingMode.UNNECESSARY);
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be 0–1000 and size must be 1–100");
        }
    }

    private static void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Administrator persona required");
        }
    }

    private static final RowMapper<SubscriptionBillingPreview> PREVIEW_ROW = (rs, row) -> {
        String currency = rs.getString("currency");
        return new SubscriptionBillingPreview(rs.getLong("id"), rs.getLong("contract_id"),
                rs.getString("contract_reference_snapshot"), rs.getDate("period_start")
                .toLocalDate(),
                rs.getDate("period_end").toLocalDate(), rs.getDate("due_on")
                .toLocalDate(),
                rs.getBigDecimal("usage_units"), moneyAmount(rs.getBigDecimal("amount"), currency),
                currency, rs.getString("status"));
    };

    /**
     * A billing interval considered by both the due queue and preview generation.
     *
     * @param periodStart first service day
     * @param periodEnd last service day, inclusive
     * @param dueOn scheduled billing date or effective cancellation date
     * @param cancellationInside whether cancellation closes the period before its regular boundary
     * @param alreadyPreviewed whether this period already has an immutable preview
     */
    private record DuePeriod(LocalDate periodStart, LocalDate periodEnd, LocalDate dueOn,
                             boolean cancellationInside, boolean alreadyPreviewed) {
    }

    private record Rate(LocalDate effectiveOn, String currency, BigDecimal monthlyFee,
                        BigDecimal includedUnits,
                        BigDecimal feePerUnit, BigDecimal minimumCommitment) {
    }
}
