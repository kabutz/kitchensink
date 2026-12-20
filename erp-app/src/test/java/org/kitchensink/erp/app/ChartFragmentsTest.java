// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Renders the chart fragments and checks their SVG and text alternatives. */
class ChartFragmentsTest {
    private static final String F = "~{platform/fragments/charts :: ";
    private static SpringTemplateEngine engine;

    @BeforeAll
    static void engine() {
        ClassLoaderTemplateResolver classpath = new ClassLoaderTemplateResolver();
        classpath.setPrefix("META-INF/kitchensink/templates/");
        classpath.setSuffix(".html");
        classpath.setCheckExistence(true);
        classpath.setOrder(1);
        StringTemplateResolver inline = new StringTemplateResolver();
        inline.setOrder(2);
        engine = new SpringTemplateEngine();
        engine.addTemplateResolver(classpath);
        engine.addTemplateResolver(inline);
    }

    private static String render(String call, Map<String, Object> variables) {
        Context context = new Context();
        context.setVariables(variables);
        return engine.process("<div th:replace=\"" + F + call + "}\"></div>", context);
    }

    @Test
    void trendShowsIndependentAxesSeriesAndExactValues() {
        String html = render("ksTrendChart(${chart})", Map.of("chart", ChartPresentation.galleryExamples().salesTrend()));

        assertTrue(html.contains("role=\"img\"") && html.contains("aria-labelledby=\"gallery-sales-trend-svg-title"), html);
        assertTrue(html.contains("Revenue (EUR)") && html.contains("Orders (orders)"), html);
        assertTrue(html.contains("ks-chart-grid") && html.contains("ks-chart-point") && html.contains("ks-chart-area"), html);
        assertTrue(html.contains("View exact trend values") && html.contains("EUR 12,000.00")
                && html.contains("82 orders"), html);
        assertFalse(html.contains("<script"), html);
    }

    @Test
    void categoryBarsExposeOtherTotalAndZeroBasedLabels() {
        String html = render("ksCategoryBars(${chart})", Map.of("chart", ChartPresentation.galleryExamples().categories()));

        assertTrue(html.contains("Electronics") && html.contains("Other") && html.contains("EUR 18,000.00"), html);
        assertTrue(html.contains("44.3%") && html.contains("12.9%") && html.contains("EUR 140,000.00"), html);
        assertTrue(html.contains("ks-chart-bar-track") && html.contains("Bars start at zero"), html);
        assertTrue(html.contains("role=\"region\"") && html.contains("tabindex=\"0\""), html);
    }

    @Test
    void agingDonutShowsLegendAndZeroTotalUsesAnEmptyState() {
        String html = render("ksAgingDonut(${chart})", Map.of("chart", ChartPresentation.galleryExamples().aging()));

        assertTrue(html.contains("ks-chart-donut-segment") && html.contains("Current")
                && html.contains("Over 90 days overdue") && html.contains("EUR 14,800.00"), html);
        assertTrue(html.contains("View exact aging values") && html.contains("67.6%"), html);

        ChartPresentation.AgingDonut zero = ChartPresentation.aging("empty-donut", "No balances", "EUR",
                List.of(new ChartPresentation.AgingBucket("Current", BigDecimal.ZERO, "green")));
        String empty = render("ksAgingDonut(${chart})", Map.of("chart", zero));
        assertTrue(empty.contains("role=\"status\"") && empty.contains("No receivables are available"), empty);
        assertFalse(empty.contains("<svg"), empty);
    }

    @Test
    void sparklineHasRingedPointsAndAFullValueAlternative() {
        String html = render("ksSparkline(${chart})", Map.of("chart", ChartPresentation.galleryExamples().sparkline()));

        assertTrue(html.contains("role=\"img\"") && html.contains("ks-chart-sparkline-point")
                && html.contains("ks-chart-sparkline-area"), html);
        assertTrue(html.contains("Illustrative monthly revenue values") && html.contains("EUR 12,000.00")
                && html.contains("EUR 24,000.00"), html);
    }

    @Test
    void emptyAndSinglePointChartsKeepTheirTextAlternatives() {
        ChartPresentation.TrendChart singleTrend = ChartPresentation.trend("single-trend", "Single trend",
                "One point only.", List.of("Apr"), List.of(new ChartPresentation.TrendSeriesInput(
                        "Revenue", "EUR", "blue", List.of(BigDecimal.ONE))));
        String singleTrendHtml = render("ksTrendChart(${chart})", Map.of("chart", singleTrend));
        assertTrue(singleTrendHtml.contains("ks-chart-point") && singleTrendHtml.contains("View exact trend values"), singleTrendHtml);
        assertFalse(singleTrendHtml.contains("ks-chart-line"), singleTrendHtml);

        ChartPresentation.TrendChart noTrend = ChartPresentation.trend("no-trend", "No trend", "No values.",
                List.of(), List.of());
        String noTrendHtml = render("ksTrendChart(${chart})", Map.of("chart", noTrend));
        assertTrue(noTrendHtml.contains("role=\"status\"") && !noTrendHtml.contains("<svg"), noTrendHtml);

        ChartPresentation.CategoryBars zeroBars = ChartPresentation.categories("zero-bars", "Zero categories", "EUR",
                List.of(new ChartPresentation.CategoryInput("Other", BigDecimal.ZERO, "neutral")));
        String zeroBarsHtml = render("ksCategoryBars(${chart})", Map.of("chart", zeroBars));
        assertTrue(zeroBarsHtml.contains("No category values are available") && !zeroBarsHtml.contains("<svg"), zeroBarsHtml);

        ChartPresentation.Sparkline singleSparkline = ChartPresentation.sparkline("single-sparkline", "One value",
                "Single value only.", "EUR", "teal", List.of(BigDecimal.ONE));
        String singleSparklineHtml = render("ksSparkline(${chart})", Map.of("chart", singleSparkline));
        assertTrue(singleSparklineHtml.contains("ks-chart-sparkline-point")
                && singleSparklineHtml.contains("EUR 1.00"), singleSparklineHtml);

        ChartPresentation.Sparkline noSparkline = ChartPresentation.sparkline("no-sparkline", "No values",
                "No data.", "EUR", "teal", List.of());
        String noSparklineHtml = render("ksSparkline(${chart})", Map.of("chart", noSparkline));
        assertTrue(noSparklineHtml.contains("role=\"status\"") && !noSparklineHtml.contains("<svg"), noSparklineHtml);
    }

    @Test
    void hostileSeriesLabelsAreEscapedInTheSvgAndAccessibleTable() {
        ChartPresentation.TrendChart chart = ChartPresentation.trend("escaped-chart", "Escaping example", "Example only.",
                List.of("Apr"), List.of(new ChartPresentation.TrendSeriesInput("<script>bad</script>", "EUR", "blue",
                        List.of(BigDecimal.ONE))));
        String html = render("ksTrendChart(${chart})", Map.of("chart", chart));

        assertTrue(html.contains("&lt;script&gt;bad&lt;/script&gt;") && !html.contains("<script>bad"), html);
    }
}