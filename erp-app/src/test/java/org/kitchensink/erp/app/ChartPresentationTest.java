// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.inventory.api.InventoryCategoryValue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies server-side chart scaling, totals and non-misleading empty states. */
class ChartPresentationTest {
    @Test
    void galleryExamplesUseIndependentSeriesScalesAndReconciledTotals() {
        ChartPresentation.GalleryCharts charts = ChartPresentation.galleryExamples();

        assertEquals(2, charts.salesTrend().series().size());
        assertEquals("Revenue (EUR)", charts.salesTrend().series().getFirst().axisLabel());
        assertEquals("Orders (orders)", charts.salesTrend().series().getLast().axisLabel());
        assertFalse(charts.salesTrend().series().getFirst().gridLines().getLast().valueLabel()
                .equals(charts.salesTrend().series().getLast().gridLines().getLast().valueLabel()));
        assertEquals(charts.salesTrend().series().getFirst().points().getFirst().x(),
                charts.salesTrend().series().getLast().points().getFirst().x());
        assertEquals(4, charts.salesTrend().rows().size());
        assertEquals("EUR 140,000.00", charts.categories().totalText());
        assertTrue(charts.categories().rows().stream().anyMatch(row -> row.label().equals("Other")));
        assertEquals("12.9%", charts.categories().rows().getLast().shareText());
        assertEquals("EUR 14,800.00", charts.aging().totalText());
        assertEquals("14.8k", charts.aging().centerValue());
        assertEquals(5, charts.aging().segments().size());
    }

    @Test
    void denseTrendKeepsEveryTablePeriodAndUsesSparseAxisLabels() {
        List<String> periods = IntStream.range(0, 30).mapToObj(index -> "Day " + index).toList();
        List<BigDecimal> values = IntStream.range(0, 30).mapToObj(BigDecimal::valueOf).toList();
        ChartPresentation.TrendChart chart = ChartPresentation.trend("dense-trend", "Dense trend",
                "Daily example values.", periods, List.of(
                        new ChartPresentation.TrendSeriesInput("Revenue", "EUR", "blue", values),
                        new ChartPresentation.TrendSeriesInput("Orders", "orders", "teal", values)));

        assertEquals(periods, chart.rows().stream().map(ChartPresentation.TrendRow::period).toList());
        assertEquals(30, chart.series().getFirst().points().size());
        assertEquals(7, chart.series().getFirst().points().stream()
                .filter(point -> !point.period().isEmpty()).count());
    }
  
    @Test
    void inventoryCategoriesRankExactValuesAndGroupTheRemainder() {
        ChartPresentation.CategoryBars chart = ChartPresentation.inventoryCategories(
                "inventory-categories", "Inventory by category", "EUR", List.of(
                        new InventoryCategoryValue("A", "Category A", new BigDecimal("40.00"), new BigDecimal("0.0816")),
                        new InventoryCategoryValue("B", "Category B", new BigDecimal("60.00"), new BigDecimal("0.1224")),
                        new InventoryCategoryValue("C", "Category C", new BigDecimal("100.00"), new BigDecimal("0.2041")),
                        new InventoryCategoryValue("D", "Category D", new BigDecimal("90.00"), new BigDecimal("0.1837")),
                        new InventoryCategoryValue("E", "Category E", new BigDecimal("50.00"), new BigDecimal("0.1020")),
                        new InventoryCategoryValue("F", "Category F", new BigDecimal("80.00"), new BigDecimal("0.1633")),
                        new InventoryCategoryValue("G", "Category G", new BigDecimal("70.00"), new BigDecimal("0.1429"))));

        assertEquals(List.of("Category C", "Category D", "Category F", "Category G", "Category B", "Other"),
                chart.rows().stream().map(ChartPresentation.CategoryBar::label).toList());
        assertEquals("EUR 90.00", chart.rows().getLast().valueText());
        assertEquals("18.4%", chart.rows().getLast().shareText());
        assertEquals("EUR 490.00", chart.totalText());
        assertEquals(new BigDecimal("490.00"), chart.rows().stream().map(ChartPresentation.CategoryBar::valueText)
                .map(value -> new BigDecimal(value.replace("EUR ", "").replace(",", "")))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void categoryAndAgingTotalsMatchTheDisplayedRows() {
        ChartPresentation.GalleryCharts charts = ChartPresentation.galleryExamples();
        BigDecimal categoryTotal = charts.categories().rows().stream()
                .map(ChartPresentation.CategoryBar::valueText)
                .map(value -> new BigDecimal(value.replace("EUR ", "").replace(",", "")))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal agingTotal = charts.aging().rows().stream()
                .map(ChartPresentation.AgingRow::valueText)
                .map(value -> new BigDecimal(value.replace("EUR ", "").replace(",", "")))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(new BigDecimal("140000.00"), categoryTotal);
        assertEquals(new BigDecimal("14800.00"), agingTotal);
        assertEquals("EUR 140,000.00", charts.categories().totalText());
        assertEquals("EUR 14,800.00", charts.aging().totalText());
    }

    @Test
    void trendScalesSinglePointsAndEmptyDataWithoutDivisionByZero() {
        ChartPresentation.TrendChart single = ChartPresentation.trend("single-chart", "Single point", "One sample point.",
                List.of("Apr"), List.of(new ChartPresentation.TrendSeriesInput("Revenue", "EUR", "blue",
                        List.of(new BigDecimal("1200")))));
        assertFalse(single.empty());
        assertEquals(1, single.series().getFirst().points().size());
        assertEquals(371.0, single.series().getFirst().points().getFirst().x(), 0.01);
        assertFalse(single.series().getFirst().hasArea());

        ChartPresentation.TrendChart empty = ChartPresentation.trend("empty-chart", "No series", "No sample values.",
                List.of(), List.of());
        assertTrue(empty.empty());
        assertEquals("No trend data is available.", empty.emptyMessage());
        assertThrows(IllegalArgumentException.class, () -> ChartPresentation.trend("bad-chart", "Mismatch", "Invalid input.",
                List.of("Jan", "Feb"), List.of(new ChartPresentation.TrendSeriesInput("Revenue", "EUR", "blue",
                        List.of(BigDecimal.ONE)))));
    }

    @Test
    void zeroAndNegativeCategoryAndAgingValuesRemainHonest() {
        ChartPresentation.CategoryBars zeroBars = ChartPresentation.categories("zero-bars", "Zero values", "EUR",
                List.of(new ChartPresentation.CategoryInput("Other", BigDecimal.ZERO, "blue")));
        assertTrue(zeroBars.empty());
        assertEquals("Not applicable", zeroBars.rows().getFirst().shareText());

        ChartPresentation.CategoryBars diverging = ChartPresentation.categories("net-bars", "Net values", "EUR",
                List.of(new ChartPresentation.CategoryInput("Credit", new BigDecimal("-20"), "blue"),
                        new ChartPresentation.CategoryInput("Debit", new BigDecimal("30"), "teal")));
        assertTrue(diverging.diverging());
        assertTrue(diverging.rows().getFirst().x() < diverging.zeroX());
        assertEquals("red", diverging.rows().getFirst().tone());
        assertEquals("-40.0% of absolute total", diverging.rows().getFirst().shareText());

        ChartPresentation.AgingDonut zeroDonut = ChartPresentation.aging("zero-donut", "No balances", "EUR",
                List.of(new ChartPresentation.AgingBucket("Current", BigDecimal.ZERO, "green")));
        assertTrue(zeroDonut.empty());
        assertTrue(zeroDonut.segments().isEmpty());

        ChartPresentation.AgingDonut negativeDonut = ChartPresentation.aging("negative-donut", "Credit balance", "EUR",
                List.of(new ChartPresentation.AgingBucket("Credit", new BigDecimal("-10"), "red")));
        assertTrue(negativeDonut.empty());
        assertTrue(negativeDonut.emptyMessage().contains("Negative values"));
    }

    @Test
    void sparklineSupportsOneValueAndNoData() {
        ChartPresentation.Sparkline single = ChartPresentation.sparkline("single-sparkline", "One point",
                "A single example value.", "EUR", "teal", List.of(new BigDecimal("3")));
        assertFalse(single.empty());
        assertEquals(1, single.points().size());
        assertEquals(60.0, single.points().getFirst().x(), 0.01);
        assertFalse(single.hasArea());

        ChartPresentation.Sparkline empty = ChartPresentation.sparkline("empty-sparkline", "No points",
                "No values.", "EUR", "blue", List.of());
        assertTrue(empty.empty());
        assertTrue(empty.points().isEmpty());
    }
}