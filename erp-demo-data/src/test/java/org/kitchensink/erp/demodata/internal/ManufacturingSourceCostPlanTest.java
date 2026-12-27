// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoTargets;

import static org.junit.jupiter.api.Assertions.*;

/** Deterministic profile budgets and complete-month boundary coverage for Manufacturing source history. */
class ManufacturingSourceCostPlanTest {
    @Test
    void partialWindowUsesInRangeMonthEndsAndOmitsTheIncompleteFinalMonth() {
        LocalDate startsOn = LocalDate.of(2023, 11, 16);
        LocalDate endsOn = LocalDate.of(2025, 11, 15);

        List<YearMonth> months = ManufacturingSourceCostPart.completeMonths(startsOn, endsOn);

        assertEquals(24, months.size());
        assertEquals(YearMonth.of(2023, 11), months.getFirst());
        assertEquals(YearMonth.of(2025, 10), months.getLast());
        assertTrue(months.stream().map(YearMonth::atEndOfMonth).allMatch(date ->
                !date.isBefore(startsOn) && !date.isAfter(endsOn)));
    }

    @Test
    void productionTargetsAreEvenlyAssignedAndEachMonthlySourceHasTheAgreedMargin() {
        List<YearMonth> months = java.util.stream.IntStream.range(0, 24)
                .mapToObj(index -> YearMonth.of(2023, 12).plusMonths(index)).toList();
        List<DemoProfile> profiles = List.of(DemoProfile.TINY, DemoProfile.SMALL, DemoProfile.MEDIUM,
                DemoProfile.BIG, DemoProfile.HUGE);
        int[] maximumOrders = {1, 3, 13, 50, 250};
        int[] manufacturingEmployees = {2, 10, 34, 100, 500};
        String[] minimumPayroll = {"97.50", "292.50", "1267.50", "4875.00", "24375.00"};
        String[] minimumOverhead = {"22.13", "66.38", "287.63", "1106.25", "5531.25"};
        int[] minimumHours = {2, 13, 67, 267, 1351};

        for (int index = 0; index < profiles.size(); index++) {
            DemoProfile profile = profiles.get(index);
            List<ManufacturingSourceCostPart.MonthBudget> budgets = ManufacturingSourceCostPart.monthlyBudgets(
                    profile, months);
            assertEquals(manufacturingEmployees[index], DemoTargets.share(profile.targets().employees(), 0));
            assertEquals(24, budgets.size());
            assertEquals(profile.targets().productionOrders(),
                    budgets.stream().mapToInt(ManufacturingSourceCostPart.MonthBudget::orders).sum());
            assertEquals(maximumOrders[index], budgets.stream()
                    .mapToInt(ManufacturingSourceCostPart.MonthBudget::orders).max().orElseThrow());
            ManufacturingSourceCostPart.MonthBudget busiest = budgets.stream()
                    .max(java.util.Comparator.comparingInt(ManufacturingSourceCostPart.MonthBudget::orders))
                    .orElseThrow();
            assertEquals(new BigDecimal(minimumPayroll[index]), busiest.minimumPayrollGross());
            assertEquals(new BigDecimal(minimumOverhead[index]), busiest.minimumOverheadNet());
            assertEquals(minimumHours[index], ManufacturingSourceCostPart.minimumSupplementalHours(busiest.orders()));
        }
    }

    @Test
    void productionOrdersConserveSupplyAtThreeDecimalPrecisionForEveryProfile() {
        String[] firstOrderQuantities = {"5.000", "0.250", "0.050", "0.015", "0.005"};
        String[] firstPartialOutputs = {"4.000", "0.200", "0.040", "0.012", "0.004"};
        int profileIndex = 0;
        for (DemoProfile profile : DemoProfile.values()) {
            int orderCount = profile.targets().productionOrders();
            List<BigDecimal> quantities = java.util.stream.IntStream.rangeClosed(1, orderCount)
                    .mapToObj(sequence -> ManufacturingProductionHistoryPart.quantityForOrder(orderCount, sequence))
                    .toList();
            BigDecimal firstQuantity = quantities.getFirst();
            assertEquals(new BigDecimal(firstOrderQuantities[profileIndex++]), firstQuantity);
            assertEquals(ManufacturingProductionHistoryPart.TOTAL_ASSEMBLY_UNITS,
                    quantities.stream().reduce(BigDecimal.ZERO, BigDecimal::add), profile.name());
            assertTrue(quantities.stream().allMatch(quantity -> quantity.signum() > 0 && quantity.scale() == 3),
                    profile.name());
            assertEquals(new BigDecimal(firstPartialOutputs[profileIndex - 1]),
                    ManufacturingProductionHistoryPart.outputQuantity(firstQuantity, true), profile.name());
            assertEquals(quantities, java.util.stream.IntStream.rangeClosed(1, orderCount)
                    .mapToObj(sequence -> ManufacturingProductionHistoryPart.quantityForOrder(orderCount, sequence))
                    .toList(), profile.name() + " stable sequence distribution");
        }
        assertThrows(IllegalArgumentException.class, () -> ManufacturingProductionHistoryPart.quantityForOrder(0, 1));
        assertThrows(IllegalArgumentException.class, () -> ManufacturingProductionHistoryPart.quantityForOrder(1, 0));
        assertThrows(IllegalArgumentException.class, () -> ManufacturingProductionHistoryPart.quantityForOrder(1, 2));
    }
}