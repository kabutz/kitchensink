// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.sales.api.SalesOrderStatus;

import static org.junit.jupiter.api.Assertions.*;

/** Profile-only volume, allocation and deterministic-sample checks; no demo database is seeded. */
class DemoProfileScalingTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END_DATE = LocalDate.of(2026, 1, 1);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void bigAndHugeTargetsMatchTheApprovedVolumeDefinitionsAndRemainUnavailable() {
        assertEquals(new DemoTargets(12_000, 8_000, 600, 300, 30_000, 6_000,
                1_200, 2_000, 300, 1_000, 1_000), DemoProfile.BIG.targets());
        assertEquals(new DemoTargets(60_000, 40_000, 3_000, 1_500, 150_000, 30_000,
                6_000, 10_000, 1_500, 5_000, 5_000), DemoProfile.HUGE.targets());
        assertFalse(DemoProfile.BIG.available());
        assertFalse(DemoProfile.HUGE.available());
    }

    @Test
    void evenlyDistributedTargetsHaveNoMissingOrDuplicateCompanyShare() {
        List<ToIntFunction<DemoTargets>> targetCounts = List.of(
                DemoTargets::products, DemoTargets::customers, DemoTargets::suppliers,
                DemoTargets::employees, DemoTargets::purchaseOrders, DemoTargets::serviceTickets,
                DemoTargets::projects, DemoTargets::subscriptions, DemoTargets::fixedAssets);
        for (DemoProfile profile : DemoProfile.values()) {
            for (ToIntFunction<DemoTargets> count : targetCounts) {
                int target = count.applyAsInt(profile.targets());
                int[] shares = IntStream.range(0, 3).map(index -> DemoTargets.share(target, index)).toArray();
                assertEquals(target, IntStream.of(shares).sum(), profile.name());
                assertTrue(IntStream.of(shares).max().orElseThrow() - IntStream.of(shares).min().orElseThrow() <= 1,
                        profile.name() + " company shares differ by more than one record");
            }
        }
    }

    @Test
    void salesTargetsKeepCompanyProportionsAndProfileVolumeRatios() {
        for (DemoProfile profile : DemoProfile.values()) {
            int totalSales = profile.targets().salesOrders();
            int manufacturing = profile.salesOrdersForCompany(0);
            int wholesale = profile.salesOrdersForCompany(1);
            int retail = profile.salesOrdersForCompany(2);
            assertEquals(Math.round(totalSales * 0.15), manufacturing, profile.name());
            assertEquals(Math.round(totalSales * 0.40), wholesale, profile.name());
            assertEquals(Math.round(totalSales * 0.45), retail, profile.name());
            assertEquals(totalSales, manufacturing + wholesale + retail, profile.name());
            assertEquals(totalSales / 5, profile.targets().purchaseOrders(), profile.name());
        }
        for (DemoProfile profile : List.of(DemoProfile.SMALL, DemoProfile.MEDIUM,
                DemoProfile.BIG, DemoProfile.HUGE)) {
            assertEquals(profile.targets().salesOrders() * 4 / 100, profile.targets().productionOrders(),
                    profile.name());
        }
        assertThrows(IllegalArgumentException.class, () -> DemoProfile.BIG.salesOrdersForCompany(-1));
        assertThrows(IllegalArgumentException.class, () -> DemoProfile.HUGE.salesOrdersForCompany(3));
    }

    @Test
    void companyWideOpenSalesPipelineMeetsR9ForEveryProfile() {
        for (DemoProfile profile : DemoProfile.values()) {
            int retailSalesTarget = profile.salesOrdersForCompany(2);
            int retailOpenOrderTarget = (int) Math.ceil((double) retailSalesTarget / 52);
            int additionalOpenOrders = RetailSalesHistoryPart.additionalOpenOrderCount(profile);
            int retailOpenOrders = DemoDataTestAssertions.expectedSalesOrderCounts(profile)
                    .get("DEMO-RETAIL").get(SalesOrderStatus.OPEN);
            int expectedAdditional = profile == DemoProfile.BIG || profile == DemoProfile.HUGE
                    ? retailOpenOrderTarget - 1 : 0;
            assertEquals(expectedAdditional, additionalOpenOrders, profile.name());
            assertEquals(1 + additionalOpenOrders, retailOpenOrders, profile.name());
            int totalOpenOrders = B2BSalesHistoryPart.openOrderCount(profile.salesOrdersForCompany(0))
                    + B2BSalesHistoryPart.openOrderCount(profile.salesOrdersForCompany(1)) + retailOpenOrders;
            double coverageWeeks = totalOpenOrders * 104.0 / profile.targets().salesOrders();
            assertTrue(coverageWeeks >= 1 && coverageWeeks <= 3,
                    profile.name() + " company-wide open-order coverage=" + coverageWeeks + " weeks");
            if (additionalOpenOrders > 0) {
                List<String> references = IntStream.rangeClosed(1, additionalOpenOrders)
                        .mapToObj(RetailSalesHistoryPart::openOrderReference).toList();
                assertEquals(additionalOpenOrders, references.stream().distinct().count(), profile.name());
                assertEquals("RETAIL-OPEN-00001", references.getFirst(), profile.name());
            }
        }
    }

    @Test
    void r9OpenSalesPurchaseAndReceivablesTargetsRemainScaleInvariant() {
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            int totalSalesOrders = profile.targets().salesOrders();
            for (int companyIndex : List.of(0, 1)) {
                int companySalesOrders = profile.salesOrdersForCompany(companyIndex);
                int openOrders = B2BSalesHistoryPart.openOrderCount(companySalesOrders);
                double coverageWeeks = openOrders * 104.0 / companySalesOrders;
                assertTrue(coverageWeeks >= 1 && coverageWeeks <= 3,
                        profile.name() + " B2B open-order coverage=" + coverageWeeks + " weeks");
            }

            BigDecimal annualCostOfSales = BigDecimal.valueOf(totalSalesOrders).multiply(new BigDecimal("1000"));
            BigDecimal openPurchaseValue = PurchaseHistoryPart.targetOpenPurchaseValue(annualCostOfSales);
            BigDecimal purchaseCoverageWeeks = openPurchaseValue.multiply(BigDecimal.valueOf(52))
                    .divide(annualCostOfSales, 4, RoundingMode.HALF_UP);
            assertEquals(new BigDecimal("6.0000"), purchaseCoverageWeeks, profile.name());

            BigDecimal currentReceivables = BigDecimal.valueOf(totalSalesOrders).multiply(new BigDecimal("1000"));
            assertEquals(new BigDecimal("20.00"), overdueSharePercent(currentReceivables,
                    B2BSalesHistoryPart.overdueTargetForCurrentBalance(currentReceivables)),
                    profile.name() + " B2B overdue share");
            assertEquals(new BigDecimal("20.00"), overdueSharePercent(currentReceivables,
                    RetailSalesHistoryPart.overdueTargetForCurrentBalance(currentReceivables)),
                    profile.name() + " Retail overdue share");
        }
    }

    @Test
    void highVolumeRetailMarginFitsR9WithoutChangingSmallOrMediumCostRates() {
        BigDecimal legacyRetailCostRate = new BigDecimal("0.48");
        for (DemoProfile profile : List.of(DemoProfile.TINY, DemoProfile.SMALL, DemoProfile.MEDIUM)) {
            assertEquals(legacyRetailCostRate, DemoProfileFinancialPlan.retailCostRate(profile), profile.name());
        }
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            BigDecimal retailCostRate = DemoProfileFinancialPlan.retailCostRate(profile);
            BigDecimal grossMargin = BigDecimal.ONE.subtract(retailCostRate);
            assertEquals(new BigDecimal("0.65"), retailCostRate, profile.name());
            assertTrue(grossMargin.compareTo(new BigDecimal("0.25")) >= 0
                            && grossMargin.compareTo(new BigDecimal("0.45")) <= 0,
                    profile.name() + " modeled Retail gross margin=" + grossMargin);
        }
    }

    @Test
    void highVolumeCompanyMarginAndStockTargetsFitR9() {
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            List<BigDecimal> grossMargins = List.of(B2BSalesHistoryPart.GROSS_MARGIN,
                    BigDecimal.ONE.subtract(DemoProfileFinancialPlan.retailCostRate(profile)));
            assertTrue(grossMargins.stream().allMatch(margin -> margin.compareTo(new BigDecimal("0.25")) >= 0
                            && margin.compareTo(new BigDecimal("0.45")) <= 0),
                    profile.name() + " modeled gross margins=" + grossMargins);

            List<BigDecimal> stockMonths = List.of(B2BSalesHistoryPart.MANUFACTURING_STOCK_MONTHS,
                    B2BSalesHistoryPart.WHOLESALE_STOCK_MONTHS, RetailSalesHistoryPart.STOCK_MONTHS);
            assertTrue(stockMonths.stream().allMatch(months -> months.compareTo(new BigDecimal("2")) >= 0
                            && months.compareTo(new BigDecimal("4")) <= 0),
                    profile.name() + " modeled stock months=" + stockMonths);
        }
    }

    @Test
    void bigAndHugeContentSamplesAreStableWithoutLoadingTheirDatasets() {
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            DemoLoadContext firstContext = context(profile);
            DemoLoadContext repeatContext = context(profile);
            List<DemoProductContent.Product> firstProducts = DemoProductContent.products(0, 40,
                    firstContext.random("MASTER-DEMO-MFG:products"));
            List<DemoProductContent.Product> repeatedProducts = DemoProductContent.products(0, 40,
                    repeatContext.random("MASTER-DEMO-MFG:products"));
            List<DemoPartyContent.Party> firstCustomers = DemoPartyContent.customers(0, 40,
                    firstContext.random("MASTER-DEMO-MFG:customers"));
            List<DemoPartyContent.Party> repeatedCustomers = DemoPartyContent.customers(0, 40,
                    repeatContext.random("MASTER-DEMO-MFG:customers"));
            assertEquals(firstProducts, repeatedProducts, profile.name() + " product sample");
            assertEquals(firstCustomers, repeatedCustomers, profile.name() + " customer sample");
            assertEquals(40, firstProducts.stream().map(DemoProductContent.Product::name).distinct().count());
            assertEquals(40, firstCustomers.stream().map(DemoPartyContent.Party::name).distinct().count());
        }
        assertEquals(12, SerialSalesAssetHistoryPart.serialOrderCount(DemoProfile.BIG));
        assertEquals(24, SerialSalesAssetHistoryPart.serialOrderCount(DemoProfile.HUGE));
    }

    @Test
    void productionRequestKeysStayStableAndUniqueAtBigAndHugeSequenceBounds() {
        assertEquals("M4BBO000001", ManufacturingProductionHistoryPart.requestKey(DemoProfile.BIG, 'O', 1));
        assertEquals("M4BBO001200", ManufacturingProductionHistoryPart.requestKey(DemoProfile.BIG, 'O', 1_200));
        assertEquals("M4BHO006000", ManufacturingProductionHistoryPart.requestKey(DemoProfile.HUGE, 'O', 6_000));
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            int orderCount = profile.targets().productionOrders();
            List<String> keys = IntStream.rangeClosed(1, orderCount)
                    .mapToObj(sequence -> ManufacturingProductionHistoryPart.requestKey(profile, 'O', sequence))
                    .toList();
            assertEquals(orderCount, keys.stream().distinct().count(), profile.name());
            assertEquals(orderCount, keys.size(), profile.name());
        }
    }

    private DemoLoadContext context(DemoProfile profile) {
        return new DemoLoadContext(ADMIN, profile, END_DATE, CLOCK, "profile-scaling-test-v1", ignored -> { });
    }

    private BigDecimal overdueSharePercent(BigDecimal currentBalance, BigDecimal overdueBalance) {
        return overdueBalance.multiply(new BigDecimal("100")).divide(currentBalance.add(overdueBalance), 2,
                RoundingMode.HALF_UP);
    }
}