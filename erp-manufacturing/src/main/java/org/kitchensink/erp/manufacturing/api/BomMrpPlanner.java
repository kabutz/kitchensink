// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Deterministic, non-posting pipeline from planned output through BOM explosion to MRP netting. */
public final class BomMrpPlanner {
    private final BomExplosionCalculator bomCalculator;
    private final MrpPlanner mrpPlanner;

    /** Creates a stateless BOM-to-MRP planner. */
    public BomMrpPlanner() {
        this.bomCalculator = new BomExplosionCalculator();
        this.mrpPlanner = new MrpPlanner();
    }

    /**
     * Explodes each planned output and nets the combined component demands against supplied snapshots.
     *
     * <p>Every level returned by the BOM explosion becomes a dated MRP demand. This includes intermediate
     * assemblies as well as their children: a {@link MrpPolicy} marked MAKE may therefore suggest an assembly
     * while its own component requirements are also planned. The caller supplies only usable stock and
     * confirmed future supply. All calculations are deterministic and exact except the documented BOM scrap
     * gross-up rounding; no order, reservation, movement or accounting entry is created.</p>
     *
     * @param request inclusive planning horizon, production requirements and caller-built snapshots
     * @return per-production BOM breakdowns and one combined SKU-sorted material MRP plan
     * @throws IllegalArgumentException if BOM effectivity/cycles/units, dates, MRP policies or supplies are invalid
     * @throws NullPointerException if the request or a required value is null
     */
    public BomMrpPlan plan(BomMrpPlanRequest request) {
        Objects.requireNonNull(request, "request");
        List<MrpDemand> materialDemands = new ArrayList<>();
        List<ProductionMaterialBreakdown> breakdowns = new ArrayList<>();
        List<ProductionRequirement> requirements = request.productionRequirements().stream()
                .sorted(Comparator.comparing(ProductionRequirement::reference)).toList();
        for (ProductionRequirement requirement : requirements) {
            BomExplosion explosion = bomCalculator.explode(new BomExplosionRequest(requirement.skuId(),
                    requirement.unitCode(), requirement.quantity(), requirement.componentsRequiredOn(),
                    request.revisions()));
            for (ComponentTotal total : explosion.totals()) {
                materialDemands.add(new MrpDemand(total.skuId(), total.unitCode(), total.requiredQuantity(),
                        requirement.componentsRequiredOn(), requirement.reference() + "/SKU-" + total.skuId()));
            }
            breakdowns.add(new ProductionMaterialBreakdown(requirement.reference(), explosion));
        }
        MrpPlan materialPlan = mrpPlanner.plan(new MrpPlanRequest(request.asOf(), request.through(),
                materialDemands, request.supplies(), request.policies()));
        return new BomMrpPlan(breakdowns, materialPlan);
    }
}