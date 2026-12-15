// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Deterministic MRP netting over explicit, immutable demand, supply and policy snapshots. */
public final class MrpPlanner {
    /** Creates a stateless MRP planner. */
    public MrpPlanner() {
    }

    /**
     * Nets available stock and confirmed dated supply against gross demand, creating only preview suggestions.
     *
     * <p>Only on-hand snapshots may be dated on or before {@code asOf}; confirmed purchase and firm work-order
     * supply must have a future availability date. On each later date, confirmed supply is added before same-day
     * demand. When projected balance falls below safety stock, the planner
     * suggests the smallest positive order multiple covering the shortage and policy minimum. The suggestion
     * is then included in the projection on its need date. All quantity arithmetic is exact and unrounded.</p>
     *
     * @param request inclusive horizon and caller-built input snapshots
     * @return SKU-sorted projected balances and need-date-sorted planned-order previews
     * @throws IllegalArgumentException if policies, units, references, horizon dates or supply dates disagree
     * @throws NullPointerException if the request or one of its rows is null
     */
    public MrpPlan plan(MrpPlanRequest request) {
        Objects.requireNonNull(request, "request");
        Map<Long, MrpPolicy> policies = indexPolicies(request.policies());
        Map<Long, String> units = new HashMap<>();
        Set<Long> referencedSkus = new TreeSet<>();
        Set<String> demandReferences = new HashSet<>();
        Set<String> supplyReferences = new HashSet<>();
        Map<Long, List<MrpDemand>> demandsBySku = new HashMap<>();
        Map<Long, List<MrpSupply>> suppliesBySku = new HashMap<>();

        for (MrpDemand demand : request.demands()) {
            Objects.requireNonNull(demand, "demand");
            if (demand.requiredOn().isBefore(request.asOf()) || demand.requiredOn().isAfter(request.through())) {
                throw new IllegalArgumentException("Demand date must fall within the inclusive MRP horizon");
            }
            registerUnit(units, demand.skuId(), demand.unitCode());
            if (!demandReferences.add(referenceKey(demand.skuId(), demand.sourceReference()))) {
                throw new IllegalArgumentException("Demand source references must be unique per SKU");
            }
            referencedSkus.add(demand.skuId());
            demandsBySku.computeIfAbsent(demand.skuId(), ignored -> new ArrayList<>()).add(demand);
        }
        for (MrpSupply supply : request.supplies()) {
            Objects.requireNonNull(supply, "supply");
            if (supply.availableOn().isAfter(request.through())) {
                throw new IllegalArgumentException("Supply date must not be after the MRP horizon");
            }
            if (supply.type() == MrpSupplyType.ON_HAND && supply.availableOn().isAfter(request.asOf())) {
                throw new IllegalArgumentException("On-hand supply must be available on or before the planning date");
            }
            if (supply.type() != MrpSupplyType.ON_HAND && !supply.availableOn().isAfter(request.asOf())) {
                throw new IllegalArgumentException("Confirmed supply must have a future availability date");
            }
            registerUnit(units, supply.skuId(), supply.unitCode());
            if (!supplyReferences.add(referenceKey(supply.skuId(), supply.sourceReference()))) {
                throw new IllegalArgumentException("Supply source references must be unique per SKU");
            }
            referencedSkus.add(supply.skuId());
            suppliesBySku.computeIfAbsent(supply.skuId(), ignored -> new ArrayList<>()).add(supply);
        }

        for (Map.Entry<Long, String> entry : units.entrySet()) {
            MrpPolicy policy = policies.get(entry.getKey());
            if (policy == null) {
                throw new IllegalArgumentException("MRP policy is required for SKU " + entry.getKey());
            }
            if (!policy.unitCode().equals(entry.getValue())) {
                throw new IllegalArgumentException("MRP policy unit does not match snapshots for SKU " + entry.getKey());
            }
        }

        List<MrpSkuPlan> plans = new ArrayList<>();
        for (long skuId : referencedSkus) {
            MrpPolicy policy = policies.get(skuId);
            plans.add(planSku(request, policy, demandsBySku.getOrDefault(skuId, List.of()),
                    suppliesBySku.getOrDefault(skuId, List.of())));
        }
        return new MrpPlan(request.asOf(), request.through(), plans);
    }

    private Map<Long, MrpPolicy> indexPolicies(List<MrpPolicy> rows) {
        Map<Long, MrpPolicy> policies = new TreeMap<>();
        for (MrpPolicy policy : rows) {
            Objects.requireNonNull(policy, "policy");
            if (policies.putIfAbsent(policy.skuId(), policy) != null) {
                throw new IllegalArgumentException("MRP policies must be unique per SKU");
            }
        }
        return policies;
    }

    private void registerUnit(Map<Long, String> units, long skuId, String unitCode) {
        String previousUnit = units.putIfAbsent(skuId, unitCode);
        if (previousUnit != null && !previousUnit.equals(unitCode)) {
            throw new IllegalArgumentException("MRP snapshots use inconsistent base units for SKU " + skuId);
        }
    }

    private String referenceKey(long skuId, String sourceReference) {
        return skuId + "\u0000" + sourceReference;
    }

    private MrpSkuPlan planSku(MrpPlanRequest request, MrpPolicy policy,
                               List<MrpDemand> demands, List<MrpSupply> supplies) {
        BigDecimal openingAvailable = sum(supplies.stream()
                .filter(supply -> supply.type() == MrpSupplyType.ON_HAND)
                .map(MrpSupply::quantity).toList());
        BigDecimal confirmedHorizonSupply = sum(supplies.stream()
                .filter(supply -> supply.type() != MrpSupplyType.ON_HAND)
                .map(MrpSupply::quantity).toList());
        BigDecimal grossDemand = sum(demands.stream().map(MrpDemand::quantity).toList());
        Map<LocalDate, List<MrpDemand>> demandsByDate = new HashMap<>();
        Map<LocalDate, List<MrpSupply>> suppliesByDate = new HashMap<>();
        TreeSet<LocalDate> eventDates = new TreeSet<>();
        eventDates.add(request.asOf());
        for (MrpDemand demand : demands) {
            demandsByDate.computeIfAbsent(demand.requiredOn(), ignored -> new ArrayList<>()).add(demand);
            eventDates.add(demand.requiredOn());
        }
        for (MrpSupply supply : supplies) {
            if (supply.availableOn().isAfter(request.asOf())) {
                suppliesByDate.computeIfAbsent(supply.availableOn(), ignored -> new ArrayList<>()).add(supply);
                eventDates.add(supply.availableOn());
            }
        }

        BigDecimal projected = openingAvailable;
        List<MrpOrderSuggestion> suggestions = new ArrayList<>();
        for (LocalDate eventDate : eventDates) {
            if (eventDate.isAfter(request.asOf())) {
                projected = projected.add(sum(suppliesByDate.getOrDefault(eventDate, List.of()).stream()
                        .map(MrpSupply::quantity).toList()));
            }
            List<MrpDemand> datedDemands = demandsByDate.getOrDefault(eventDate, List.of());
            projected = projected.subtract(sum(datedDemands.stream().map(MrpDemand::quantity).toList()));
            if (projected.compareTo(policy.safetyStock()) < 0) {
                BigDecimal shortage = policy.safetyStock().subtract(projected);
                BigDecimal quantity = orderQuantity(shortage, policy);
                LocalDate releaseOn = eventDate.minusDays(policy.leadTimeDays());
                List<String> references = datedDemands.stream().map(MrpDemand::sourceReference).sorted().toList();
                suggestions.add(new MrpOrderSuggestion(policy.skuId(), policy.unitCode(), policy.sourcingMethod(),
                        quantity, shortage, eventDate, releaseOn, releaseOn.isBefore(request.asOf()), references));
                projected = projected.add(quantity);
            }
        }
        return new MrpSkuPlan(policy.skuId(), policy.unitCode(), openingAvailable, confirmedHorizonSupply,
                grossDemand, projected, suggestions);
    }

    private BigDecimal orderQuantity(BigDecimal shortage, MrpPolicy policy) {
        BigDecimal target = shortage.max(policy.minimumOrderQuantity());
        return target.divide(policy.orderMultiple(), 0, RoundingMode.CEILING).multiply(policy.orderMultiple());
    }

    private BigDecimal sum(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}