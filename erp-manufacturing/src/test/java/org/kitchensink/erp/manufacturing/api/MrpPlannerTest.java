// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MrpPlannerTest {
    private final MrpPlanner planner = new MrpPlanner();

    @Test
    void netsOpeningAndSameDayConfirmedSupplyBeforeDemand() {
        MrpPlan result = planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "10", "2026-04-05", "SO-1/1")),
                List.of(supply(100, "EA", "3", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-1"),
                        supply(100, "EA", "5", "2026-04-05", MrpSupplyType.CONFIRMED_PURCHASE, "PO-1/1"),
                        supply(100, "EA", "2", "2026-04-05", MrpSupplyType.FIRM_WORK_ORDER, "WO-1/1")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 2, "0", "0", "1"))));

        MrpSkuPlan skuPlan = result.skuPlans().getFirst();
        decimal("3", skuPlan.openingAvailable());
        decimal("7", skuPlan.confirmedHorizonSupply());
        decimal("10", skuPlan.grossDemand());
        decimal("0", skuPlan.projectedEnding());
        assertTrue(skuPlan.suggestions().isEmpty());
    }

    @Test
    void suggestsSmallestLotMultipleToCoverSafetyShortageAndMarksExpedite() {
        MrpPlan result = planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(200, "EA", "7", "2026-04-05", "SO-2/1")),
                List.of(supply(200, "EA", "2", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-2")),
                List.of(policy(200, "EA", MrpSourcingMethod.MAKE, 10, "1", "5", "4"))));

        MrpOrderSuggestion suggestion = result.skuPlans().getFirst().suggestions().getFirst();
        decimal("8", suggestion.quantity());
        decimal("6", suggestion.shortageBeforeOrder());
        assertEquals(MrpSourcingMethod.MAKE, suggestion.sourcingMethod());
        assertEquals(LocalDate.parse("2026-04-05"), suggestion.needOn());
        assertEquals(LocalDate.parse("2026-03-26"), suggestion.releaseOn());
        assertTrue(suggestion.expedite());
        assertEquals(List.of("SO-2/1"), suggestion.sourceReferences());
        decimal("3", result.skuPlans().getFirst().projectedEnding());
    }

    @Test
    void exactLeadTimeBoundaryIsNotExpeditedAndRepeatedPlanningIsDeterministic() {
        MrpPlanRequest input = request("2026-04-01", "2026-04-30",
                List.of(demand(200, "EA", "2", "2026-04-04", "SO-3/1")), List.of(),
                List.of(policy(200, "EA", MrpSourcingMethod.BUY, 3, "0", "0", "1")));

        MrpPlan first = planner.plan(input);
        MrpPlan second = planner.plan(input);

        assertEquals(first, second);
        assertEquals(LocalDate.parse("2026-04-01"), first.skuPlans().getFirst().suggestions().getFirst().releaseOn());
        assertFalse(first.skuPlans().getFirst().suggestions().getFirst().expedite());
    }

    @Test
    void emitsDatedSuggestionsAndCarriesEarlierSuggestionsIntoLaterNetting() {
        MrpPlan result = planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "5", "2026-04-02", "SO-4/1"),
                        demand(100, "EA", "5", "2026-04-03", "SO-4/2")),
                List.of(), List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1"))));

        List<MrpOrderSuggestion> suggestions = result.skuPlans().getFirst().suggestions();
        assertEquals(2, suggestions.size());
        decimal("5", suggestions.get(0).quantity());
        decimal("5", suggestions.get(1).quantity());
        assertEquals(LocalDate.parse("2026-04-02"), suggestions.get(0).needOn());
        assertEquals(LocalDate.parse("2026-04-03"), suggestions.get(1).needOn());
        decimal("0", result.skuPlans().getFirst().projectedEnding());
    }

    @Test
    void replenishesSafetyStockEvenWhenThereIsNoDatedDemand() {
        MrpPlan result = planner.plan(request("2026-04-01", "2026-04-30", List.of(),
                List.of(supply(100, "EA", "3", "2026-03-31", MrpSupplyType.ON_HAND, "BIN-3")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 1, "5", "0", "1"))));

        MrpOrderSuggestion suggestion = result.skuPlans().getFirst().suggestions().getFirst();
        decimal("2", suggestion.quantity());
        assertEquals(LocalDate.parse("2026-04-01"), suggestion.needOn());
        assertTrue(suggestion.expedite());
        assertTrue(suggestion.sourceReferences().isEmpty());
        decimal("5", result.skuPlans().getFirst().projectedEnding());
    }

    @Test
    void preservesExactFractionalQuantitiesAndSortsSkuPlans() {
        MrpPlan result = planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(300, "KG", "0.2", "2026-04-02", "SO-6/1"),
                        demand(100, "EA", "1", "2026-04-02", "SO-5/1")),
                List.of(supply(300, "KG", "0.1", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-4")),
                List.of(policy(300, "KG", MrpSourcingMethod.BUY, 0, "0", "0", "0.05"),
                        policy(100, "EA", MrpSourcingMethod.MAKE, 0, "0", "0", "1"))));

        assertEquals(List.of(100L, 300L), result.skuPlans().stream().map(MrpSkuPlan::skuId).toList());
        decimal("0.1", result.skuPlans().get(1).suggestions().getFirst().quantity());
    }

    @Test
    void rejectsInvalidHorizonPoliciesReferencesUnitsAndUnavailableDates() {
        assertThrows(IllegalArgumentException.class, () -> request("2026-04-02", "2026-04-01",
                List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-03-31", "SO-7/1")), List.of(),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(), List.of(supply(100, "EA", "1", "2026-05-01", MrpSupplyType.CONFIRMED_PURCHASE, "PO-7/1")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(), List.of(supply(100, "EA", "1", "2026-04-02", MrpSupplyType.ON_HAND, "BIN-7")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(), List.of(supply(100, "EA", "1", "2026-03-31", MrpSupplyType.CONFIRMED_PURCHASE, "PO-7/1")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-04-02", "SO-7/1")), List.of(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-04-02", "SO-7/1")), List.of(),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1"),
                        policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-04-02", "SO-7/1"),
                        demand(100, "EA", "2", "2026-04-03", "SO-7/1")), List.of(),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-04-02", "SO-7/1")),
                List.of(supply(100, "KG", "1", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-7")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-04-02", "SO-7/1")), List.of(),
                List.of(policy(100, "KG", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(request("2026-04-01", "2026-04-30",
                List.of(), List.of(supply(100, "EA", "1", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-7"),
                        supply(100, "EA", "2", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-7")),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")))));
        assertThrows(IllegalArgumentException.class, () -> new MrpPolicy(100, "EA", MrpSourcingMethod.BUY,
                -1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new MrpPolicy(100, "EA", MrpSourcingMethod.BUY,
                0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Test
    void rejectsMalformedSnapshotsAndMismatchedResultRows() {
        LocalDate date = LocalDate.parse("2026-04-01");
        BigDecimal one = BigDecimal.ONE;
        BigDecimal zero = BigDecimal.ZERO;
        MrpSkuPlan validSkuPlan = new MrpSkuPlan(100, "EA", zero, zero, zero, zero, List.of());

        assertThrows(IllegalArgumentException.class, () -> demand(0, "EA", "1", "2026-04-01", "SO-8/1"));
        assertThrows(IllegalArgumentException.class, () -> demand(100, "EA", "0", "2026-04-01", "SO-8/1"));
        assertThrows(IllegalArgumentException.class, () -> demand(100, "EA", "1", "2026-04-01", " "));
        assertThrows(IllegalArgumentException.class, () -> supply(0, "EA", "1", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-8"));
        assertThrows(IllegalArgumentException.class, () -> supply(100, "EA", "0", "2026-04-01", MrpSupplyType.ON_HAND, "BIN-8"));
        assertThrows(IllegalArgumentException.class, () -> supply(100, "EA", "1", "2026-04-01", MrpSupplyType.ON_HAND, " "));
        assertThrows(IllegalArgumentException.class, () -> new MrpPolicy(0, "EA", MrpSourcingMethod.BUY,
                0, zero, zero, one));
        assertThrows(IllegalArgumentException.class, () -> new MrpPolicy(100, "EA", MrpSourcingMethod.BUY,
                0, new BigDecimal("-1"), zero, one));
        assertThrows(IllegalArgumentException.class, () -> new MrpPolicy(100, "EA", MrpSourcingMethod.BUY,
                0, zero, new BigDecimal("-1"), one));
        assertThrows(IllegalArgumentException.class, () -> new MrpOrderSuggestion(0, "EA", MrpSourcingMethod.BUY,
                one, one, date, date, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpOrderSuggestion(100, "EA", MrpSourcingMethod.BUY,
                zero, one, date, date, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpOrderSuggestion(100, "EA", MrpSourcingMethod.BUY,
                one, zero, date, date, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpOrderSuggestion(100, "EA", MrpSourcingMethod.BUY,
                one, one, date, date, false, List.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> new MrpSkuPlan(0, "EA", zero, zero, zero, zero, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpSkuPlan(100, "EA",
                new BigDecimal("-1"), zero, zero, zero, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpSkuPlan(100, "EA",
                zero, new BigDecimal("-1"), zero, zero, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpSkuPlan(100, "EA",
                zero, zero, new BigDecimal("-1"), zero, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpSkuPlan(100, "EA",
                zero, zero, zero, new BigDecimal("-1"), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MrpSkuPlan(100, "EA",
                zero, zero, zero, zero, List.of(suggestion(200, date))));
        assertThrows(IllegalArgumentException.class,
                () -> new MrpPlan(date, date, List.of(validSkuPlan, validSkuPlan)));

        MrpPlanRequest request = request("2026-04-01", "2026-04-30",
                List.of(demand(100, "EA", "1", "2026-04-02", "SO-8/1")), List.of(),
                List.of(policy(100, "EA", MrpSourcingMethod.BUY, 0, "0", "0", "1")));
        assertThrows(UnsupportedOperationException.class, () -> request.demands().clear());
    }

    private MrpPlanRequest request(String asOf, String through, List<MrpDemand> demands,
                                  List<MrpSupply> supplies, List<MrpPolicy> policies) {
        return new MrpPlanRequest(LocalDate.parse(asOf), LocalDate.parse(through), demands, supplies, policies);
    }

    private MrpDemand demand(long skuId, String unit, String quantity, String requiredOn, String reference) {
        return new MrpDemand(skuId, unit, new BigDecimal(quantity), LocalDate.parse(requiredOn), reference);
    }

    private MrpSupply supply(long skuId, String unit, String quantity, String availableOn,
                             MrpSupplyType type, String reference) {
        return new MrpSupply(skuId, unit, new BigDecimal(quantity), LocalDate.parse(availableOn), type, reference);
    }

    private MrpPolicy policy(long skuId, String unit, MrpSourcingMethod sourcing, int leadTime,
                             String safety, String minimum, String multiple) {
        return new MrpPolicy(skuId, unit, sourcing, leadTime, new BigDecimal(safety),
                new BigDecimal(minimum), new BigDecimal(multiple));
    }

    private MrpOrderSuggestion suggestion(long skuId, LocalDate date) {
        return new MrpOrderSuggestion(skuId, "EA", MrpSourcingMethod.BUY, BigDecimal.ONE,
                BigDecimal.ONE, date, date, false, List.of("SO-1/1"));
    }

    private void decimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}