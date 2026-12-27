// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.ExplodedComponent;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;

/** Public-owner regression assertions for the deterministic Manufacturing recipe-supply slice. */
final class ManufacturingRecipeAssertions {
    private static final String BASIN_SKU = "DEMO-MFG-COMP-BASIN-01";
    private static final String BRACKET_SKU = "DEMO-MFG-COMP-BRACKET-01";
    private static final String FINISHED_SKU = "DEMO-MFG-FIN-SINK-01";

    private ManufacturingRecipeAssertions() {}

    static void assertRecipe(Actor actor, DemoRun run, PlatformService platform, CatalogService catalog,
                             BomRevisionService bomRevisions, RoutingService routings,
                             WorkCenterRateService rates, InventoryService inventory,
                             ProcurementService procurement) {
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(row -> row.code().equals("DEMO-MFG")).findFirst().orElseThrow();
        CatalogSku basin = sku(actor, entity, catalog, BASIN_SKU);
        CatalogSku bracket = sku(actor, entity, catalog, BRACKET_SKU);
        CatalogSku finished = sku(actor, entity, catalog, FINISHED_SKU);
        for (CatalogSku product : Set.of(basin, bracket, finished)) {
            assertEquals(CatalogLifecycle.ACTIVE, product.lifecycle());
            assertEquals(TrackingPolicy.LOT, product.trackingPolicy());
            assertEquals("EA", product.unitCode());
        }

        var bomRows = bomRevisions.searchRevisions(actor, entity.id(), finished.id(), "R1", 0, 10).entries();
        assertEquals(1, bomRows.size());
        assertEquals(run.historyStartsOn(), bomRows.getFirst().effectiveFrom());
        int assemblyUnits = new DemoLoadContext(actor, run.profile(), run.endDate(),
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), run.version(), ignored -> {})
                .random(ManufacturingRecipeSupplyPart.PART_KEY).nextInt(15, 17);
        BigDecimal basinQuantity = BigDecimal.valueOf(assemblyUnits * 2L);
        BigDecimal bracketQuantity = BigDecimal.valueOf(assemblyUnits);
        var explosion = bomRevisions.explode(actor, entity.id(), finished.id(), BigDecimal.ONE, run.endDate());
        assertEquals(2, explosion.components().size());
        Map<Long, BigDecimal> requirements = explosion.components().stream()
                .collect(java.util.stream.Collectors.toMap(ExplodedComponent::skuId,
                        ExplodedComponent::requiredQuantity));
        assertEquals(Set.of(basin.id(), bracket.id()), requirements.keySet());
        assertEquals(0, requirements.get(basin.id()).compareTo(new BigDecimal("2")));
        assertEquals(0, requirements.get(bracket.id()).compareTo(BigDecimal.ONE));

        var routingRows = routings.searchRoutingRevisions(actor, entity.id(), finished.id(), "R1", 0, 10).entries();
        assertEquals(1, routingRows.size());
        assertEquals(run.historyStartsOn(), routingRows.getFirst().effectiveFrom());
        var routing = routings.effectiveRouting(actor, entity.id(), finished.id(), run.endDate());
        assertEquals("R1", routing.revisionCode());
        assertEquals(2, routing.operations().size());
        var centers = routings.searchWorkCenters(actor, entity.id(), "DEMO-MFG-", 0, 10).entries();
        assertEquals(Set.of("DEMO-MFG-FORMING", "DEMO-MFG-ASSEMBLY"),
                centers.stream().map(center -> center.code()).collect(java.util.stream.Collectors.toSet()));
        for (var center : centers) {
            var rate = rates.rateInForce(actor, entity.id(), center.id(), run.endDate());
            boolean formingCenter = center.code().equals("DEMO-MFG-FORMING");
            assertEquals(run.historyStartsOn(), rate.effectiveFrom());
            assertEquals(entity.currency(), rate.currency());
            assertEquals(0, (formingCenter ? new BigDecimal("42") : new BigDecimal("36"))
                    .compareTo(rate.hourlyRate()));
            assertEquals(0, (formingCenter ? new BigDecimal("25") : new BigDecimal("20"))
                    .compareTo(rate.overheadPercent()));
        }

        var purchaseOrders = procurement.searchPurchaseOrders(actor, entity.id(), "DEMO-PO-REC-MFG-001",
                "", 0, 10).entries();
        assertEquals(1, purchaseOrders.size());
        var purchaseOrder = procurement.purchaseOrder(actor, entity.id(), purchaseOrders.getFirst().id());
        assertEquals(2, purchaseOrder.lines().size());
        for (var line : purchaseOrder.lines()) {
            BigDecimal remaining = line.orderedQuantity().subtract(line.receivedQuantity())
                    .subtract(line.returnedQuantity()).subtract(line.cancelledQuantity());
            assertEquals(0, remaining.signum());
        }
        var receipts = procurement.searchReceipts(actor, entity.id(), "DEMO-DELIVERY-MFG-REC-001", 0, 10).entries();
        assertEquals(1, receipts.size());
        assertEquals(ManufacturingRecipeSupplyPart.componentReceiptDate(run.historyStartsOn()),
                receipts.getFirst().receivedOn());
        assertEquals(2, receipts.getFirst().lines().size());
        assertEquals(0, basinQuantity.compareTo(receipts.getFirst().lines().getFirst().quantity()));
        assertEquals(0, bracketQuantity.compareTo(receipts.getFirst().lines().get(1).quantity()));
        assertEquals("DEMO-MFG-REC-BASIN-001", receipts.getFirst().lines().getFirst().lotCode());
        assertEquals("DEMO-MFG-REC-BRACKET-001", receipts.getFirst().lines().get(1).lotCode());

        BigDecimal consumedAssemblies = run.productionOrders() == 0 ? BigDecimal.ZERO
                : ManufacturingProductionHistoryPart.TOTAL_ASSEMBLY_UNITS;
        availableLot(actor, entity.id(), inventory, basin, "DEMO-MFG-REC-BASIN-001",
                basinQuantity.subtract(consumedAssemblies.multiply(new BigDecimal("2"))));
        availableLot(actor, entity.id(), inventory, bracket, "DEMO-MFG-REC-BRACKET-001",
                bracketQuantity.subtract(consumedAssemblies));
    }

    private static CatalogSku sku(Actor actor, LegalEntity entity, CatalogService catalog, String code) {
        return catalog.searchSkus(actor, entity.id(), code, null, null, null, null, 0, 10).entries().stream()
                .filter(candidate -> candidate.sku().equals(code)).findFirst().orElseThrow();
    }

    private static void availableLot(Actor actor, long entityId, InventoryService inventory, CatalogSku sku,
                                     String lotCode, BigDecimal expectedQuantity) {
        var balances = inventory.searchStock(actor, entityId, sku.sku(), null, null, 0, 100).entries().stream()
                .filter(balance -> balance.skuId() == sku.id() && lotCode.equals(balance.batchCode())).toList();
        if (expectedQuantity.signum() == 0 && balances.isEmpty()) {
            return;
        }
        assertEquals(1, balances.size());
        InventoryBalance balance = balances.getFirst();
        assertEquals(0, expectedQuantity.compareTo(balance.available()));
        assertEquals(0, expectedQuantity.compareTo(balance.onHand()));
        assertEquals(0, balance.reserved().signum());
        assertEquals(0, balance.qualityHeld().signum());
    }
}