// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryQualityHold;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.QualityDispositionRequest;
import org.kitchensink.erp.quality.api.QualityDispositionType;
import org.kitchensink.erp.quality.api.QualityHoldEffect;
import org.kitchensink.erp.quality.api.QualityInspectionDisposition;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityReceiptLineSnapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** JDBC-backed Quality decisions; every stock effect goes through Inventory's public hold API. */
public class JdbcQualityInspectionDispositionService implements QualityInspectionDispositionService {
    private static final String BULK_BATCH = "@BULK";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final InventoryService inventory;
    private final QualityInspectionPlanService plans;
    private final Clock clock;

    /** Creates the disposition service.
     *
     * @param jdbc transaction-aware Quality persistence
     * @param platform entity authorization and shared audit
     * @param inventory sole owner of holds, availability and stock
     * @param plans Quality plan reads and finding state
     * @param clock deterministic event timestamp source
     */
    public JdbcQualityInspectionDispositionService(JdbcTemplate jdbc, PlatformService platform,
                                                   InventoryService inventory, QualityInspectionPlanService plans,
                                                   Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.plans = Objects.requireNonNull(plans, "plans");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public QualityInspectionDisposition record(Actor actor, long entityId, long planId,
                                               QualityDispositionRequest request) {
        Objects.requireNonNull(request, "request");
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may record Quality dispositions.");
        }
        platform.legalEntity(actor, entityId);
        if (planId < 1) {
            throw new IllegalArgumentException("A positive Quality inspection plan identifier is required.");
        }
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
        QualityInspectionPlan plan = plans.plan(actor, entityId, planId);
        List<QualityInspectionDisposition> existing = load(entityId, planId);
        for (QualityInspectionDisposition prior : existing) {
            if (prior.requestKey().equals(request.requestKey())) {
                if (matches(prior, request)) {
                    return prior;
                }
                throw new IllegalArgumentException("Quality disposition key was reused with different details.");
            }
        }
        QualityReceiptLineSnapshot line = plan.sourceLine();
        String source = line.receiptReference() + "/LINE-" + line.lineNumber();
        int number = existing.size() + 1;
        List<QualityHoldEffect> effects = request.type() == QualityDispositionType.QUARANTINE
                ? quarantine(actor, entityId, plan, existing, request, source, number)
                : release(actor, entityId, plan, existing, request, source, number);
        BigDecimal total = effects.stream().map(QualityHoldEffect::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        Instant now = clock.instant();
        long id = insert(actor, entityId, planId, number, request, total, now);
        for (int index = 0; index < effects.size(); index++) {
            QualityHoldEffect effect = effects.get(index);
            jdbc.update("INSERT INTO quality_disposition_hold_effect (entity_id, disposition_id, effect_number, "
                            + "hold_id, hold_reference, batch_code, quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, id, index + 1, effect.holdId(), effect.holdReference(), effect.batchCode(),
                    effect.quantity().toPlainString());
        }
        platform.recordAuditEvent(actor, "Quality inspection plan " + plan.reference() + " recorded "
                + request.type() + " disposition " + number);
        return new QualityInspectionDisposition(id, entityId, planId, number, request.requestKey(),
                request.type(), total, request.evidenceReference(), request.note(), actor.id(), now, effects);
    }

    /** {@inheritDoc} */
    @Override
    public List<QualityInspectionDisposition> dispositions(Actor actor, long entityId, long planId) {
        plans.plan(actor, entityId, planId);
        return load(entityId, planId);
    }

    private List<QualityHoldEffect> quarantine(Actor actor, long entityId, QualityInspectionPlan plan,
                                               List<QualityInspectionDisposition> existing,
                                               QualityDispositionRequest request, String source, int number) {
        if (plan.status() == QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE) {
            throw new IllegalArgumentException("An acceptable sample is released, not quarantined.");
        }
        if (existing.stream().anyMatch(item -> item.type() == QualityDispositionType.QUARANTINE)) {
            throw new IllegalArgumentException("This inspection plan is already quarantined.");
        }
        QualityReceiptLineSnapshot line = plan.sourceLine();
        InventoryReceipt receipt = inventory.receipt(actor, entityId, line.receiptId());
        List<String> batches;
        BigDecimal quantityPerHold;
        if (!line.serialNumbers().isEmpty()) {
            batches = line.serialNumbers().stream().sorted().toList();
            try {
                // Express exactly one base unit in the receipt unit; inexact fan-out is rejected.
                quantityPerHold = line.quantity().divide(line.baseQuantity(), 6, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException("Serialized receipt unit cannot be fanned out exactly.", exception);
            }
        } else {
            batches = List.of(line.lotCode() == null ? BULK_BATCH : line.lotCode());
            quantityPerHold = line.quantity();
        }
        List<QualityHoldEffect> effects = new ArrayList<>();
        for (int index = 0; index < batches.size(); index++) {
            String batch = batches.get(index);
            InventoryQualityHold hold = inventory.placeQualityHold(actor, entityId,
                    "QH-P" + plan.id() + "-" + (index + 1), line.skuId(), receipt.binId(), batch,
                    quantityPerHold, line.unitCode(), source, request.note());
            effects.add(new QualityHoldEffect(hold.id(), hold.holdReference(), hold.batchCode(),
                    hold.originalQuantity()));
        }
        return effects;
    }

    private List<QualityHoldEffect> release(Actor actor, long entityId, QualityInspectionPlan plan,
                                            List<QualityInspectionDisposition> existing,
                                            QualityDispositionRequest request, String source, int number) {
        if (plan.status() != QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE) {
            throw new IllegalArgumentException("Only an acceptable sample finding may be released.");
        }
        QualityInspectionDisposition held = existing.stream()
                .filter(item -> item.type() == QualityDispositionType.QUARANTINE).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This inspection plan has no Quality hold to release."));
        List<InventoryQualityHold> holds = held.effects().stream()
                .map(effect -> inventory.qualityHold(actor, entityId, effect.holdId())).toList();
        BigDecimal remaining = holds.stream().map(InventoryQualityHold::remainingQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (request.quantity().compareTo(remaining) > 0) {
            throw new IllegalArgumentException("Release exceeds the remaining held quantity of "
                    + remaining.toPlainString() + ".");
        }
        List<QualityHoldEffect> effects = new ArrayList<>();
        BigDecimal left = request.quantity();
        for (InventoryQualityHold hold : holds) {
            if (left.signum() == 0) {
                break;
            }
            BigDecimal take = hold.remainingQuantity().min(left);
            if (take.signum() == 0) {
                continue;
            }
            inventory.releaseQualityHold(actor, entityId, hold.id(),
                    "QR-P" + plan.id() + "-D" + number + "-H" + hold.id(), take, hold.unitCode(), source,
                    request.note());
            effects.add(new QualityHoldEffect(hold.id(), hold.holdReference(), hold.batchCode(), take));
            left = left.subtract(take);
        }
        return effects;
    }

    private long insert(Actor actor, long entityId, long planId, int number, QualityDispositionRequest request,
                        BigDecimal total, Instant now) {
        jdbc.update("INSERT INTO quality_inspection_disposition (entity_id, plan_id, disposition_number, "
                        + "request_key, disposition_type, quantity, evidence_reference, note, recorded_by, "
                        + "recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, planId, number, request.requestKey(), request.type().name(), total.toPlainString(),
                request.evidenceReference(), request.note(), actor.id(), now.toString());
        Long id = jdbc.queryForObject("SELECT id FROM quality_inspection_disposition WHERE entity_id = ? "
                + "AND plan_id = ? AND disposition_number = ?", Long.class, entityId, planId, number);
        if (id == null) {
            throw new IllegalStateException("Quality disposition was not persisted.");
        }
        return id;
    }

    private List<QualityInspectionDisposition> load(long entityId, long planId) {
        return jdbc.query("SELECT id, disposition_number, request_key, disposition_type, quantity, "
                        + "evidence_reference, note, recorded_by, recorded_at FROM quality_inspection_disposition "
                        + "WHERE entity_id = ? AND plan_id = ? ORDER BY disposition_number",
                (rs, row) -> new QualityInspectionDisposition(rs.getLong("id"), entityId, planId,
                        rs.getInt("disposition_number"), rs.getString("request_key"),
                        QualityDispositionType.valueOf(rs.getString("disposition_type")),
                        new BigDecimal(rs.getString("quantity")), rs.getString("evidence_reference"),
                        rs.getString("note"), rs.getString("recorded_by"),
                        Instant.parse(rs.getString("recorded_at")), effects(entityId, rs.getLong("id"))),
                entityId, planId);
    }

    private List<QualityHoldEffect> effects(long entityId, long dispositionId) {
        return jdbc.query("SELECT hold_id, hold_reference, batch_code, quantity FROM quality_disposition_hold_effect "
                        + "WHERE entity_id = ? AND disposition_id = ? ORDER BY effect_number",
                (rs, row) -> new QualityHoldEffect(rs.getLong("hold_id"), rs.getString("hold_reference"),
                        rs.getString("batch_code"), new BigDecimal(rs.getString("quantity"))),
                entityId, dispositionId);
    }

    private static boolean matches(QualityInspectionDisposition prior, QualityDispositionRequest request) {
        return prior.type() == request.type() && prior.evidenceReference().equals(request.evidenceReference())
                && prior.note().equals(request.note())
                && (request.quantity() == null || prior.quantity().compareTo(request.quantity()) == 0);
    }
}
