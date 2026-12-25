// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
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
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;

/** Adds Manufacturing receiving-inspection findings and one Inventory-owned quarantine story. */
public final class DemoQualityInspectionHistoryPart implements DemoPart {
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String COMPONENT_SUPPLIER = "DEMO-S-2";
    private static final String QUALITY_PURCHASE_ORDER = "DEMO-PO-QUALITY-MFG-001";
    private static final String QUALITY_RECEIPT_SOURCE_KEY = "DEMO-PO-KEY-MFG-QI-001";
    private static final String QUALITY_RECEIPT_REFERENCE = "DEMO-DELIVERY-MFG-QI-001";
    private static final String QUALITY_ACKNOWLEDGEMENT = "DEMO-ACK-MFG-QI-001";
    private static final int COMPONENT_LINE_COUNT = 3;
    private static final int RECEIPT_LINE_COUNT = 5;
    private static final BigDecimal COMPONENT_QUANTITY = new BigDecimal("3");
    private static final BigDecimal COMPONENT_UNIT_COST = new BigDecimal("1.00");
    private static final String PURCHASE_RECEIPT_PREFIX = "Procurement receipt DEMO-DELIVERY-MFG-";
    private static final String NONCONFORMANCE_REFERENCE = "DEMO-NC-INSPECTION-MFG-001";
    private static final String STORY_TITLE = "A failed inspection and its consequences";
    private static final String STORY_EXPECTED = "A received purchase line failed sampling; the entire line is on "
            + "Inventory quality hold and its linked nonconformance remains ACTION_REQUIRED when loading completes.";
    private static final InspectionSamplingPolicy SAMPLING_POLICY = new InspectionSamplingPolicy(3, 0, 1);

    private final PlatformService platform;
    private final CrmService crm;
    private final InventoryService inventory;
    private final CatalogService catalog;
    private final ProcurementService procurement;
    private final PurchaseReceiptPostingWorkflowService receiptPosting;
    private final QualityInspectionPlanService plans;
    private final QualityInspectionDispositionService dispositions;
    private final QualityService quality;

    /** Captures the owner-module operations required for Manufacturing receiving inspections. */
    public DemoQualityInspectionHistoryPart(PlatformService platform, CrmService crm, InventoryService inventory,
                                           CatalogService catalog, ProcurementService procurement,
                                           PurchaseReceiptPostingWorkflowService receiptPosting,
                                           QualityInspectionPlanService plans,
                                           QualityInspectionDispositionService dispositions, QualityService quality) {
        this.platform = platform;
        this.crm = crm;
        this.inventory = inventory;
        this.catalog = catalog;
        this.procurement = procurement;
        this.receiptPosting = receiptPosting;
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
        long qualityReceiptId = createComponentReceipt(actor, entity, context.endDate());
        List<InspectionSource> sources = inspectionSources(actor, entity.id());
        if (sources.isEmpty()) {
            throw new IllegalStateException("No discrete posted Manufacturing Inventory receipt lines are available "
                    + "for inspection.");
        }
        InspectionSource failedSource = sources.stream()
                .filter(source -> source.receipt().id() == qualityReceiptId)
                .findFirst().orElseThrow(() -> new IllegalStateException("The new Manufacturing component receipt "
                        + "was not available to the inspection loader."));
        if (!failedSource.categoryCode().equals("DEMO-COMPONENTS")) {
            throw new IllegalStateException("The failed-inspection source is not a Manufacturing component.");
        }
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
        return new DemoCounts(0, 0, 0, 0, 0, 0, 1, 1, sources.size() + 1);
    }

    private long createComponentReceipt(Actor actor, LegalEntity entity, LocalDate receiptDate) {
        List<CatalogSku> components = componentSkus(actor, entity.id());
        long supplierId = historySupplier(actor, entity.id());
        InventoryBin bin = mainBin(actor, entity.id());
        Actor approver = platform.localActor("demo-procurement-approver");
        if (approver.role() != Actor.Role.ADMIN) {
            throw new IllegalStateException("The demo procurement approver must be an administrator.");
        }
        List<PurchaseOrderLineRequest> orderLines = new ArrayList<>();
        List<PurchaseReceiptLineRequest> receiptLines = new ArrayList<>();
        for (int index = 0; index < components.size(); index++) {
            CatalogSku component = components.get(index);
            String itemCode = "DEMO-QUALITY-MFG-COMPONENT-" + (index + 1);
            procurement.setSupplierCatalogItem(actor, entity.id(), supplierId, component.id(), itemCode,
                    component.unitCode(), COMPONENT_UNIT_COST, entity.currency(), 14);
        }
        for (int index = 0; index < RECEIPT_LINE_COUNT; index++) {
            CatalogSku component = components.get(index % components.size());
            orderLines.add(new PurchaseOrderLineRequest(component.id(), COMPONENT_QUANTITY, component.unitCode(),
                    COMPONENT_UNIT_COST, "Fictional component for Manufacturing receiving inspection"));
            receiptLines.add(new PurchaseReceiptLineRequest(index + 1, COMPONENT_QUANTITY,
                    component.unitCode(), null, null));
        }
        long orderId = procurement.createPurchaseOrder(actor, entity.id(), QUALITY_PURCHASE_ORDER, supplierId,
                entity.currency(), receiptDate, orderLines);
        procurement.submitPurchaseOrder(actor, entity.id(), orderId);
        procurement.approvePurchaseOrder(approver, entity.id(), orderId,
                "Approved fictional component for receiving-inspection history");
        procurement.acknowledgePurchaseOrder(actor, entity.id(), orderId, QUALITY_ACKNOWLEDGEMENT, receiptDate);
        long receiptId = procurement.recordReceipt(actor, entity.id(), orderId, QUALITY_RECEIPT_SOURCE_KEY,
                QUALITY_RECEIPT_REFERENCE, receiptDate, receiptLines);
        return receiptPosting.postReceipt(actor, entity.id(), receiptId, bin.id()).inventoryReceiptId();
    }

    private List<CatalogSku> componentSkus(Actor actor, long entityId) {
        List<CatalogSku> candidates = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = catalog.searchSkus(actor, entityId, "", null, "DEMO-COMPONENTS",
                    CatalogLifecycle.ACTIVE, null, page, 100);
            candidates.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        List<CatalogSku> eligible = candidates.stream()
                .filter(candidate -> candidate.unitCode().equals("EA")
                        && candidate.trackingPolicy() == TrackingPolicy.BULK)
                .filter(candidate -> {
                    var baseUnit = catalog.productBaseUnit(actor, entityId, candidate.id());
                    return baseUnit.code().equals("EA") && baseUnit.dimension().equals("COUNT")
                            && baseUnit.factorToBase().compareTo(BigDecimal.ONE) == 0;
                })
                .sorted(Comparator.comparing(CatalogSku::sku))
                .limit(COMPONENT_LINE_COUNT)
                .toList();
        if (eligible.size() != COMPONENT_LINE_COUNT) {
            throw new IllegalStateException("At least " + COMPONENT_LINE_COUNT
                    + " active whole-unit Manufacturing component SKUs are required for inspection history.");
        }
        return eligible;
    }

    private long historySupplier(Actor actor, long entityId) {
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, COMPONENT_SUPPLIER, page, 100);
            CrmAccount supplier = result.entries().stream()
                    .filter(account -> COMPONENT_SUPPLIER.equals(account.supplierIdentifier())).findFirst().orElse(null);
            if (supplier != null) return supplier.id();
            if (!result.hasNext()) break;
        }
        throw new IllegalStateException("Demo Manufacturing history supplier is missing: " + COMPONENT_SUPPLIER);
    }

    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(candidate -> candidate.code().equals("DEMO-MAIN")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing for Manufacturing."));
        return inventory.bins(actor, entityId).stream()
                .filter(candidate -> candidate.warehouseId() == warehouse.id() && candidate.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing for Manufacturing."));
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