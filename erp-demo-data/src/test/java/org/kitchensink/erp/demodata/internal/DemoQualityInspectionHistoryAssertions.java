// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityDispositionType;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityRecordType;
import org.kitchensink.erp.quality.api.QualityService;

/** Public-owner assertions for receipt inspection evidence and its Inventory-owned quarantine effect. */
final class DemoQualityInspectionHistoryAssertions {
    private static final String NONCONFORMANCE_REFERENCE = "DEMO-NC-INSPECTION-MFG-001";

    private DemoQualityInspectionHistoryAssertions() {}

    /** Verifies posted receipt sources, sample outcomes, the held component and its open quality history. */
    static List<String> assertHistory(Actor actor, DemoRun run, Instant loadingStartedAt, PlatformService platform,
                                      InventoryService inventory, ProcurementService procurement, CatalogService catalog,
                                      QualityInspectionPlanService plans,
                                      QualityInspectionDispositionService dispositions, QualityService quality) {
        DemoScenario story = run.scenarios().stream()
                .filter(scenario -> scenario.title().equals("A failed inspection and its consequences"))
                .findFirst().orElseThrow(() -> new AssertionError("Missing failed-inspection story."));
        String pathPrefix = "/inventory?text=";
        assertTrue(story.path().startsWith(pathPrefix), story.path());
        String storySku = story.path().substring(pathPrefix.length());
        LegalEntity manufacturing = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().equals("DEMO-MFG")).findFirst().orElseThrow();
        var orders = procurement.searchPurchaseOrders(actor, manufacturing.id(), "DEMO-PO-QUALITY-MFG-001", "",
                0, 10);
        assertEquals(1, orders.total(), "the inspection source has its own demo purchase order");
        var order = orders.entries().getFirst();
        assertEquals(5, order.lines().size());
        for (var orderLine : order.lines()) {
            assertEquals(0, orderLine.orderedQuantity().compareTo(new BigDecimal("3")));
            assertEquals(0, orderLine.receivedQuantity().compareTo(new BigDecimal("3")));
            assertEquals("DEMO-COMPONENTS",
                    catalog.sku(actor, manufacturing.id(), orderLine.skuId()).categoryCode());
        }
        var recordedReceipts = procurement.searchReceipts(actor, manufacturing.id(), "DEMO-DELIVERY-MFG-QI-001",
                0, 10);
        assertEquals(1, recordedReceipts.total(), "the source receipt is recorded through Procurement");
        var recordedReceipt = recordedReceipts.entries().getFirst();
        assertEquals(order.id(), recordedReceipt.purchaseOrderId());
        assertEquals(5, recordedReceipt.lines().size());
        for (int index = 0; index < recordedReceipt.lines().size(); index++) {
            var receiptLine = recordedReceipt.lines().get(index);
            assertEquals(order.lines().get(index).skuId(), receiptLine.skuId());
            assertEquals(0, receiptLine.quantity().compareTo(new BigDecimal("3")));
            assertEquals("EA", receiptLine.unitCode());
        }
        List<QualityInspectionPlan> inspectionPlans = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = plans.searchPlans(actor, manufacturing.id(), "", null, page, 100);
            inspectionPlans.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        assertFalse(inspectionPlans.isEmpty(), "Manufacturing has receipt inspection plans");
        List<QualityInspectionPlan> accepted = inspectionPlans.stream()
                .filter(plan -> plan.status() == QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE).toList();
        List<QualityInspectionPlan> partial = inspectionPlans.stream()
                .filter(plan -> plan.status() == QualityInspectionPlanStatus.IN_PROGRESS).toList();
        List<QualityInspectionPlan> rejected = inspectionPlans.stream()
                .filter(plan -> plan.status() == QualityInspectionPlanStatus.SAMPLE_REJECTED).toList();
        assertEquals(1, rejected.size(), "one receipt inspection is rejected");
        if (!run.profile().testOnly()) {
            assertTrue(accepted.size() > partial.size(), "most inspections pass");
            assertTrue(accepted.size() > inspectionPlans.size() / 2, "most eligible inspections pass");
            assertFalse(partial.isEmpty(), "some sample inspections remain in progress");
        }
        for (QualityInspectionPlan plan : inspectionPlans) {
            assertFalse(plan.createdAt().isBefore(loadingStartedAt), "inspection is timestamped during loading");
            assertFalse(plan.updatedAt().isBefore(loadingStartedAt), "inspection result is timestamped during loading");
            var receipt = inventory.receipt(actor, manufacturing.id(), plan.sourceLine().receiptId());
            assertEquals("POSTED", receipt.status());
            assertTrue(receipt.description().startsWith("Procurement receipt DEMO-DELIVERY-MFG-"),
                    "inspection source belongs to Manufacturing purchase history");
            assertEquals(receipt.reference(), plan.sourceLine().receiptReference());
            var receiptLine = receipt.lines().stream()
                    .filter(line -> line.lineNumber() == plan.sourceLine().lineNumber()).findFirst().orElseThrow();
            assertEquals(receiptLine.sku(), plan.sourceLine().skuCode());
            assertEquals(receiptLine.baseQuantity(), plan.sourceLine().baseQuantity());
            assertFalse(plan.results().isEmpty());
        }

        QualityInspectionPlan failed = rejected.getFirst();
        assertEquals(storySku, failed.sourceLine().skuCode());
        assertEquals("Procurement receipt DEMO-DELIVERY-MFG-QI-001",
                inventory.receipt(actor, manufacturing.id(), failed.sourceLine().receiptId()).description());
        assertEquals("DEMO-COMPONENTS",
                catalog.sku(actor, manufacturing.id(), failed.sourceLine().skuId()).categoryCode());
        var failedDispositions = dispositions.dispositions(actor, manufacturing.id(), failed.id());
        assertEquals(1, failedDispositions.size());
        var quarantine = failedDispositions.getFirst();
        assertEquals(QualityDispositionType.QUARANTINE, quarantine.type());
        assertEquals(failed.sourceLine().baseQuantity(), quarantine.quantity());
        assertEquals(1, quarantine.effects().size());
        var effect = quarantine.effects().getFirst();
        var hold = inventory.qualityHold(actor, manufacturing.id(), effect.holdId());
        assertEquals("HELD", hold.status());
        assertEquals(effect.batchCode(), hold.batchCode());
        assertEquals(effect.quantity(), hold.originalQuantity());
        assertEquals(effect.quantity(), hold.remainingQuantity());
        assertEquals(1, hold.events().size());
        assertEquals("HOLD", hold.events().getFirst().eventType());
        List<InventoryBalance> balances = inventory.searchStock(actor, manufacturing.id(), storySku,
                null, null, 0, 100).entries();
        assertTrue(balances.stream().anyMatch(balance -> balance.batchCode().equals(effect.batchCode())
                && balance.qualityHeld().compareTo(effect.quantity()) >= 0
                && balance.available().compareTo(balance.onHand().subtract(balance.reserved())
                        .subtract(balance.qualityHeld())) == 0));

        var records = quality.search(actor, manufacturing.id(), QualityRecordType.NONCONFORMANCE,
                NONCONFORMANCE_REFERENCE, null, 0, 10).entries();
        assertEquals(1, records.size());
        var record = records.getFirst();
        assertEquals(QualityRecordStatus.ACTION_REQUIRED, record.status());
        assertEquals(failed.reference(), record.sourceReference());
        assertFalse(record.createdAt().isBefore(loadingStartedAt), "nonconformance is timestamped during loading");
        assertFalse(record.updatedAt().isBefore(loadingStartedAt), "nonconformance transitions are timestamped during loading");
        var history = quality.history(actor, manufacturing.id(), QualityRecordType.NONCONFORMANCE, record.id());
        assertEquals(List.of(QualityRecordStatus.OPEN, QualityRecordStatus.UNDER_REVIEW,
                        QualityRecordStatus.ACTION_REQUIRED),
                history.stream().map(event -> event.toStatus()).toList());
        assertTrue(history.stream().allMatch(event -> !event.changedAt().isBefore(loadingStartedAt)),
                "nonconformance history is timestamped during loading");
        return List.of("DEMO-MFG: " + inspectionPlans.size() + " receipt plans; " + accepted.size()
                + " accepted, " + partial.size() + " partial, one rejected and quarantined; linked record remains "
                + record.status() + ".");
    }
}