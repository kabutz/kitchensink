// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityDispositionRequest;
import org.kitchensink.erp.quality.api.QualityDispositionType;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.quality.api.QualityRecordDraft;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityRecordType;
import org.kitchensink.erp.quality.api.QualityService;

/** Adds Manufacturing receiving-inspection findings and one Inventory-owned quarantine story. */
public final class DemoQualityInspectionHistoryPart implements DemoPart {
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String PURCHASE_RECEIPT_PREFIX = "Procurement receipt DEMO-DELIVERY-MFG-";
    private static final String NONCONFORMANCE_REFERENCE = "DEMO-NC-INSPECTION-MFG-001";
    private static final String STORY_TITLE = "A failed inspection and its consequences";
    private static final String STORY_EXPECTED = "A received purchase line failed sampling; the entire line is on "
            + "Inventory quality hold and its linked nonconformance remains ACTION_REQUIRED when loading completes.";
    private static final InspectionSamplingPolicy SAMPLING_POLICY = new InspectionSamplingPolicy(3, 0, 1);

    private final PlatformService platform;
    private final InventoryService inventory;
    private final CatalogService catalog;
    private final QualityInspectionPlanService plans;
    private final QualityInspectionDispositionService dispositions;
    private final QualityService quality;

    /** Captures the owner-module operations required for Manufacturing receiving inspections. */
    public DemoQualityInspectionHistoryPart(PlatformService platform, InventoryService inventory,
                                           CatalogService catalog, QualityInspectionPlanService plans,
                                           QualityInspectionDispositionService dispositions, QualityService quality) {
        this.platform = platform;
        this.inventory = inventory;
        this.catalog = catalog;
        this.plans = plans;
        this.dispositions = dispositions;
        this.quality = quality;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "QUALITY-INSPECTION-HISTORY";
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Manufacturing receiving inspection history";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(ENTITY_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo Manufacturing entity is missing."));
        List<InspectionSource> sources = inspectionSources(actor, entity.id());
        if (sources.isEmpty()) {
            throw new IllegalStateException("No discrete posted Manufacturing Inventory receipt lines are available "
                    + "for inspection.");
        }
        InspectionSource componentSource = sources.stream()
                .filter(source -> source.categoryCode().equals("DEMO-COMPONENTS"))
                .findFirst().orElse(null);
        if (componentSource == null && !context.profile().testOnly()) {
            throw new IllegalStateException("No discrete received Manufacturing component line is available "
                    + "for the failed-inspection story.");
        }
        InspectionSource failedSource = componentSource == null ? sources.getFirst() : componentSource;
        int partialTarget = sources.size() < 3 ? 0 : Math.max(1, sources.size() / 5);
        List<InspectionSource> partialSources = sources.stream()
                .filter(source -> !source.equals(failedSource) && source.lotUnitCount() > 1)
                .limit(partialTarget).toList();
        for (InspectionSource source : sources) {
            QualityInspectionPlan plan = openPlan(actor, entity, source);
            if (source.equals(failedSource)) {
                rejectAndQuarantine(actor, entity, source, plan);
            } else if (partialSources.contains(source)) {
                recordResult(actor, entity, source, plan, 1, 0, "Partial receiving sample; more units remain.");
            } else {
                int sampleUnits = (int) Math.min(source.lotUnitCount(), SAMPLING_POLICY.sampleUnits());
                recordResult(actor, entity, source, plan, sampleUnits, 0,
                        "Receiving sample completed with no observed defects.");
            }
        }
        context.scenarioSink().accept(new DemoScenario(0, entity.id(), STORY_TITLE, STORY_EXPECTED,
                "/inventory?text=" + failedSource.line().sku()));
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, sources.size() + 1);
    }

    private List<InspectionSource> inspectionSources(Actor actor, long entityId) {
        List<InventoryReceipt> receipts = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = inventory.searchReceipts(actor, entityId, "", "POSTED", page, 100);
            receipts.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        List<InspectionSource> sources = new ArrayList<>();
        for (InventoryReceipt receipt : receipts) {
            if (!receipt.description().startsWith(PURCHASE_RECEIPT_PREFIX)) continue;
            for (InventoryReceiptLine line : receipt.lines()) {
                long lotUnitCount = wholeUnits(line.baseQuantity());
                if (lotUnitCount < 1) continue;
                String categoryCode = catalog.sku(actor, entityId, line.skuId()).categoryCode();
                sources.add(new InspectionSource(receipt, line, lotUnitCount, categoryCode));
            }
        }
        return sources.stream().sorted(Comparator.comparing(InspectionSource::identity)).toList();
    }

    private QualityInspectionPlan openPlan(Actor actor, LegalEntity entity, InspectionSource source) {
        String identity = source.identity();
        return plans.openPlan(actor, entity.id(), new QualityInspectionPlanRequest(requestKey(identity, "PLAN"),
                source.receipt().id(), source.line().lineNumber(), SAMPLING_POLICY,
                "DEMO-RECEIVING-CRITERIA-MFG", "Deterministic receiving sample for " + identity + "."));
    }

    private void recordResult(Actor actor, LegalEntity entity, InspectionSource source, QualityInspectionPlan plan,
                              int inspectedUnits, int observedDefects, String note) {
        plans.recordResult(actor, entity.id(), plan.id(), new QualityInspectionResultRequest(
                requestKey(source.identity(), "RESULT"), inspectedUnits, observedDefects,
                "DEMO-RECEIVING-RESULT-" + source.identity(), note));
    }

    private void rejectAndQuarantine(Actor actor, LegalEntity entity, InspectionSource source,
                                      QualityInspectionPlan plan) {
        QualityInspectionPlan rejected = plans.recordResult(actor, entity.id(), plan.id(),
                new QualityInspectionResultRequest(requestKey(source.identity(), "RESULT"), 1, 1,
                        "DEMO-RECEIVING-REJECT-" + source.identity(),
                        "One defective component was found in the receiving sample."));
        if (rejected.status() != QualityInspectionPlanStatus.SAMPLE_REJECTED) {
            throw new IllegalStateException("The featured component inspection was not rejected.");
        }
        dispositions.record(actor, entity.id(), plan.id(), new QualityDispositionRequest(
                requestKey(source.identity(), "QUARANTINE"), QualityDispositionType.QUARANTINE, null,
                "DEMO-RECEIVING-QUARANTINE-" + source.identity(),
                "Quarantine the failed receipt line pending supplier investigation."));
        long nonconformanceId = quality.createRecord(actor, entity.id(), new QualityRecordDraft(
                QualityRecordType.NONCONFORMANCE, NONCONFORMANCE_REFERENCE,
                "Component failed the Manufacturing receiving sample.", rejected.reference(),
                null, null, null, null));
        quality.transition(actor, entity.id(), QualityRecordType.NONCONFORMANCE, nonconformanceId,
                QualityRecordStatus.UNDER_REVIEW, "Review the failed receiving sample and supplier evidence.");
        quality.transition(actor, entity.id(), QualityRecordType.NONCONFORMANCE, nonconformanceId,
                QualityRecordStatus.ACTION_REQUIRED, "Corrective action is required before the component is accepted.");
    }

    private static long wholeUnits(BigDecimal quantity) {
        try {
            return quantity.toBigIntegerExact().longValueExact();
        } catch (ArithmeticException exception) {
            return 0;
        }
    }

    private static String requestKey(String identity, String operation) {
        return UUID.nameUUIDFromBytes((identity + "|" + operation).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private record InspectionSource(InventoryReceipt receipt, InventoryReceiptLine line, long lotUnitCount,
                                    String categoryCode) {
        String identity() {
            return receipt.reference() + "/LINE-" + line.lineNumber();
        }
    }
}