// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BomMrpPlannerTest {
    private static final LocalDate AS_OF = LocalDate.parse("2026-04-01");
    private static final LocalDate REQUIRED_ON = LocalDate.parse("2026-04-05");
    private final BomMrpPlanner planner = new BomMrpPlanner();

    @Test
    void explodesMultilevelProductionDemandAndNetsAllMaterialLevels() {
        BomMrpPlanRequest request = request(List.of(production("WO-42", 100, "EA", "2", REQUIRED_ON)),
                List.of(revision(101, 100, "EA", component(1, 200, "EA", "1.5", "0.25"),
                                component(2, 300, "EA", "3", "0")),
                        revision(201, 200, "EA", component(1, 400, "KG", "2.5", "0"))),
                List.of(supply(200, "EA", "1", MrpSupplyType.ON_HAND, "BIN-SUB"),
                        supply(300, "EA", "6", MrpSupplyType.ON_HAND, "BIN-FASTENER"),
                        supply(400, "KG", "4", MrpSupplyType.ON_HAND, "BIN-RAW")),
                List.of(policy(200, "EA", MrpSourcingMethod.MAKE, "1"),
                        policy(300, "EA", MrpSourcingMethod.BUY, "1"),
                        policy(400, "KG", MrpSourcingMethod.BUY, "4")));

        BomMrpPlan result = planner.plan(request);
        ProductionMaterialBreakdown breakdown = result.productionBreakdowns().getFirst();
        assertEquals("WO-42", breakdown.productionReference());
        assertEquals(3, breakdown.explosion().components().size());
        assertEquals(List.of(200L, 300L, 400L), breakdown.explosion().totals().stream()
                .map(ComponentTotal::skuId).toList());
        decimal("4", breakdown.explosion().totals().get(0).requiredQuantity());
        decimal("6", breakdown.explosion().totals().get(1).requiredQuantity());
        decimal("10", breakdown.explosion().totals().get(2).requiredQuantity());

        assertEquals(List.of(200L, 300L, 400L), result.materialPlan().skuPlans().stream()
                .map(MrpSkuPlan::skuId).toList());
        MrpOrderSuggestion makeSuggestion = result.materialPlan().skuPlans().get(0).suggestions().getFirst();
        assertEquals(MrpSourcingMethod.MAKE, makeSuggestion.sourcingMethod());
        decimal("3", makeSuggestion.quantity());
        assertEquals(List.of("WO-42/SKU-200"), makeSuggestion.sourceReferences());
        assertTrue(result.materialPlan().skuPlans().get(1).suggestions().isEmpty());
        MrpOrderSuggestion buySuggestion = result.materialPlan().skuPlans().get(2).suggestions().getFirst();
        decimal("8", buySuggestion.quantity());
        decimal("6", buySuggestion.shortageBeforeOrder());
        assertEquals(List.of("WO-42/SKU-400"), buySuggestion.sourceReferences());
        assertEquals(result, planner.plan(request));
    }

    @Test
    void combinesSameSkuRequirementsWithStableSourceReferences() {
        BomRevision root = revision(101, 100, "EA", component(1, 200, "EA", "2", "0"));
        BomMrpPlan result = planner.plan(request(
                List.of(production("WO-B", 100, "EA", "1", REQUIRED_ON),
                        production("WO-A", 100, "EA", "2", REQUIRED_ON)),
                List.of(root), List.of(), List.of(policy(200, "EA", MrpSourcingMethod.BUY, "1"))));

        assertEquals(List.of("WO-A", "WO-B"), result.productionBreakdowns().stream()
                .map(ProductionMaterialBreakdown::productionReference).toList());
        MrpOrderSuggestion suggestion = result.materialPlan().skuPlans().getFirst().suggestions().getFirst();
        decimal("6", suggestion.quantity());
        assertEquals(List.of("WO-A/SKU-200", "WO-B/SKU-200"), suggestion.sourceReferences());
    }

    @Test
    void rejectsDuplicateReferencesOutOfHorizonDemandsCyclesAndMissingPolicies() {
        ProductionRequirement first = production("WO-DUP", 100, "EA", "1", REQUIRED_ON);
        ProductionRequirement duplicate = production("WO-DUP", 100, "EA", "2", REQUIRED_ON);
        assertThrows(IllegalArgumentException.class,
                () -> request(List.of(first, duplicate), List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(List.of(production("WO-OLD", 100, "EA", "1", AS_OF.minusDays(1))),
                        List.of(), List.of(), List.of()));

        BomRevision cyclicRoot = revision(101, 100, "EA", component(1, 200, "EA", "1", "0"));
        BomRevision cycle = revision(201, 200, "EA", component(1, 100, "EA", "1", "0"));
        BomMrpPlanRequest cycleRequest = request(List.of(first), List.of(cyclicRoot, cycle), List.of(),
                List.of(policy(200, "EA", MrpSourcingMethod.MAKE, "1"),
                        policy(100, "EA", MrpSourcingMethod.MAKE, "1")));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(cycleRequest));

        BomMrpPlanRequest noPolicy = request(List.of(first), List.of(cyclicRoot), List.of(), List.of());
        assertThrows(IllegalArgumentException.class, () -> planner.plan(noPolicy));
    }

    @Test
    void validatesProductionSnapshotsAndDefensivelyCopiesCollections() {
        assertThrows(IllegalArgumentException.class,
                () -> production(" ", 100, "EA", "1", REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> production("WO-1", 100, "EA", "0", REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> production("WO-1", 100, "éA", "1", REQUIRED_ON));
        assertThrows(IllegalArgumentException.class, () -> new BomMrpPlanRequest(AS_OF, AS_OF.minusDays(1),
                List.of(), List.of(), List.of(), List.of()));

        List<ProductionRequirement> requirements = new ArrayList<>(
                List.of(production("WO-1", 100, "EA", "1", REQUIRED_ON)));
        BomMrpPlanRequest request = request(requirements, List.of(), List.of(), List.of());
        requirements.clear();
        assertEquals(1, request.productionRequirements().size());
        assertThrows(UnsupportedOperationException.class, () -> request.productionRequirements().clear());
    }

    private BomMrpPlanRequest request(List<ProductionRequirement> requirements, List<BomRevision> revisions,
                                      List<MrpSupply> supplies, List<MrpPolicy> policies) {
        return new BomMrpPlanRequest(AS_OF, LocalDate.parse("2026-04-30"), requirements,
                revisions, supplies, policies);
    }

    private ProductionRequirement production(String reference, long skuId, String unit, String quantity,
                                             LocalDate requiredOn) {
        return new ProductionRequirement(reference, skuId, unit, new BigDecimal(quantity), requiredOn);
    }

    private BomRevision revision(long id, long parentSkuId, String outputUnit, BomComponent... components) {
        return new BomRevision(id, parentSkuId, "A", outputUnit, LocalDate.parse("2026-01-01"), null,
                List.of(components));
    }

    private BomComponent component(int lineNumber, long skuId, String unit, String quantityPer, String scrap) {
        return new BomComponent(lineNumber, skuId, unit, new BigDecimal(quantityPer), new BigDecimal(scrap));
    }

    private MrpSupply supply(long skuId, String unit, String quantity, MrpSupplyType type, String reference) {
        return new MrpSupply(skuId, unit, new BigDecimal(quantity), AS_OF, type, reference);
    }

    private MrpPolicy policy(long skuId, String unit, MrpSourcingMethod method, String orderMultiple) {
        return new MrpPolicy(skuId, unit, method, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal(orderMultiple));
    }

    private void decimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}