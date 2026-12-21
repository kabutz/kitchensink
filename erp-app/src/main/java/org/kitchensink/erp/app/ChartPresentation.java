// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.kitchensink.erp.inventory.api.InventoryCategoryValue;

/** Builds immutable, server-scaled presentation data for the local SVG chart fragments. */
public final class ChartPresentation {
    private static final Set<String> TONES = Set.of("blue", "teal", "green", "amber", "purple", "neutral", "red");
    private static final double TREND_LEFT = 82;
    private static final double TREND_RIGHT = 660;
    private static final double TREND_TOP = 35;
    private static final double TREND_PLOT_HEIGHT = 62;
    private static final double TREND_ROW_HEIGHT = 105;
    private static final double BAR_TRACK_X = 185;
    private static final double BAR_TRACK_WIDTH = 330;
    private static final int MAX_INVENTORY_CATEGORIES = 5;
    private static final List<String> INVENTORY_CATEGORY_TONES = List.of("blue", "teal", "green", "amber", "purple");
    private static final double DONUT_RADIUS = 70;
    private static final double DONUT_CIRCUMFERENCE = 2 * Math.PI * DONUT_RADIUS;

    private ChartPresentation() {}

    /** Gallery-only fixtures, explicitly labeled as examples by the page. */
    public record GalleryCharts(TrendChart salesTrend, CategoryBars categories, AgingDonut aging, Sparkline sparkline) {}

    /** Raw values for one aligned trend series. Values must match the period count. */
    public record TrendSeriesInput(String label, String unit, String tone, List<BigDecimal> values) {
        public TrendSeriesInput {
            label = required(label, "series label");
            unit = required(unit, "series unit");
            tone = ChartPresentation.tone(tone);
            values = List.copyOf(values);
        }
    }

    /** One SVG coordinate, retaining the source value for the accessible table. */
    public record TrendPoint(double x, double y, String period, String valueText) {}

    /** A labeled value on an independent trend-series axis. */
    public record GridLine(double y, String valueLabel) {}

    /** Scaled plot and table values for one trend series. */
    public record TrendSeries(String label, String axisLabel, String tone, double plotTop, String linePoints,
                              String areaPoints, boolean hasArea, List<TrendPoint> points,
                              List<GridLine> gridLines) {}

    /** One exact-value row shared by the trend chart's text alternative. */
    public record TrendRow(String period, List<String> values) {}

    /** Two aligned series with separate scales and one shared time axis. */
    public record TrendChart(String id, String title, String description, int svgHeight, boolean empty,
                             String emptyMessage, List<String> periods, List<TrendSeries> series,
                             List<TrendRow> rows) {}

    /** Raw category value. Negative values are rendered as diverging bars and use a signed absolute share. */
    public record CategoryInput(String label, BigDecimal value, String tone) {
        public CategoryInput {
            label = required(label, "category label");
            if (value == null) {
                throw new IllegalArgumentException("category value is required");
            }
            tone = ChartPresentation.tone(tone);
        }
    }

    /** One scaled category bar and its exact text values. */
    public record CategoryBar(String label, String valueText, String shareText, String chartShareText, String tone,
                              double x, double y, double width) {}

    /** Category bars, including the total and share denominator used in the accessible table. */
    public record CategoryBars(String id, String title, String unit, String totalText, String shareHeading,
                               double trackX, double trackWidth, double zeroX, int svgHeight,
                               boolean diverging, boolean empty, String emptyMessage,
                               List<CategoryBar> bars, List<CategoryBar> rows) {}

    /** Raw receivables-aging bucket for a donut. Negative amounts are not valid donut segments. */
    public record AgingBucket(String label, BigDecimal value, String tone) {
        public AgingBucket {
            label = required(label, "aging label");
            if (value == null) {
                throw new IllegalArgumentException("aging value is required");
            }
            tone = ChartPresentation.tone(tone);
        }
    }

    /** Donut segment geometry with exact table values. */
    public record DonutSegment(String label, String valueText, String shareText, String tone,
                               String dashArray, double dashOffset) {}

    /** A text alternative row for the aging donut. */
    public record AgingRow(String label, String valueText, String shareText) {}

    /** A server-scaled aging donut; invalid or zero totals render the explanatory empty state. */
    public record AgingDonut(String id, String title, String description, String unit, String totalText, String centerValue,
                             boolean empty, String emptyMessage, List<DonutSegment> segments, List<AgingRow> rows) {}

    /** One sparkline point with a full value for its accessible data table. */
    public record SparklinePoint(double x, double y, String label, String valueText) {}

    /** Small server-rendered SVG trend with a textual table alternative. */
    public record Sparkline(String id, String title, String description, String unit, String tone, boolean empty,
                            boolean hasArea, List<SparklinePoint> points, String linePoints, String areaPoints) {}

    /**
     * Creates deterministic chart examples without querying business modules or inventing dashboard values.
     * @return sample charts used only by the UI gallery
     */
    public static GalleryCharts galleryExamples() {
        List<String> periods = List.of("Jan · example", "Feb · example", "Mar · example", "Apr · example");
        TrendChart trend = trend("gallery-sales-trend", "Example monthly sales trend",
                "Example revenue and order count are shown in separate aligned plots with independent scales.", periods,
                List.of(
                        new TrendSeriesInput("Revenue", "EUR", "blue", decimals("12000", "18500", "17000", "24000")),
                        new TrendSeriesInput("Orders", "orders", "teal", decimals("40", "64", "59", "82"))));
        CategoryBars categories = categories("gallery-category-bars", "Example inventory categories", "EUR", List.of(
                new CategoryInput("Electronics", new BigDecimal("62000"), "blue"),
                new CategoryInput("Furniture", new BigDecimal("38000"), "teal"),
                new CategoryInput("Maintenance", new BigDecimal("22000"), "green"),
                new CategoryInput("Other", new BigDecimal("18000"), "neutral")));
        AgingDonut aging = aging("gallery-aging-donut", "Example receivables aging", "EUR", List.of(
                new AgingBucket("Current", new BigDecimal("10000"), "green"),
                new AgingBucket("1–30 days overdue", new BigDecimal("3000"), "amber"),
                new AgingBucket("31–60 days overdue", new BigDecimal("1200"), "red"),
                new AgingBucket("61–90 days overdue", new BigDecimal("400"), "purple"),
                new AgingBucket("Over 90 days overdue", new BigDecimal("200"), "red")));
        Sparkline sparkline = sparkline("gallery-sales-sparkline", "Example revenue sparkline",
                "Illustrative monthly revenue values; no business data is queried.", "EUR", "teal",
                decimals("12000", "18500", "17000", "24000"));
        return new GalleryCharts(trend, categories, aging, sparkline);
    }

    /**
     * Scales each trend series independently while aligning its time points horizontally.
     * @param id safe unique HTML id prefix
     * @param title accessible chart title
     * @param description concise description of the separate scales
     * @param periods shared chronological labels
     * @param inputs server-provided values, one per period
     * @return a responsive SVG view model
     */
    public static TrendChart trend(String id, String title, String description, List<String> periods,
                                   List<TrendSeriesInput> inputs) {
        id = id(id);
        title = required(title, "chart title");
        description = required(description, "chart description");
        List<String> labels = List.copyOf(periods);
        List<TrendSeriesInput> source = List.copyOf(inputs);
        if (labels.isEmpty()) {
            if (source.stream().anyMatch(input -> !input.values().isEmpty())) {
                throw new IllegalArgumentException("Trend values require matching period labels");
            }
            return new TrendChart(id, title, description, 180, true, "No trend data is available.",
                    labels, List.of(), List.of());
        }
        if (source.isEmpty()) {
            return new TrendChart(id, title, description, 180, true, "No trend data is available.",
                    labels, List.of(), List.of());
        }
        for (TrendSeriesInput input : source) {
            if (input.values().size() != labels.size()) {
                throw new IllegalArgumentException("Every trend series must have one value for each period");
            }
        }
        List<TrendSeries> series = new ArrayList<>();
        for (int seriesIndex = 0; seriesIndex < source.size(); seriesIndex++) {
            TrendSeriesInput input = source.get(seriesIndex);
            BigDecimal minimum = input.values().stream().min(BigDecimal::compareTo).orElse(BigDecimal.ZERO).min(BigDecimal.ZERO);
            BigDecimal maximum = input.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO).max(BigDecimal.ZERO);
            if (minimum.compareTo(maximum) == 0) {
                maximum = minimum.add(BigDecimal.ONE);
            }
            double low = minimum.doubleValue();
            double range = maximum.subtract(minimum).doubleValue();
            double plotTop = TREND_TOP + seriesIndex * TREND_ROW_HEIGHT;
            double zeroY = plotTop + TREND_PLOT_HEIGHT - (0 - low) / range * TREND_PLOT_HEIGHT;
            List<TrendPoint> points = new ArrayList<>();
            for (int pointIndex = 0; pointIndex < labels.size(); pointIndex++) {
                double fraction = labels.size() == 1 ? 0.5 : (double) pointIndex / (labels.size() - 1);
                double x = TREND_LEFT + fraction * (TREND_RIGHT - TREND_LEFT);
                BigDecimal value = input.values().get(pointIndex);
                double y = plotTop + TREND_PLOT_HEIGHT
                        - (value.doubleValue() - low) / range * TREND_PLOT_HEIGHT;
                points.add(new TrendPoint(x, y, trendAxisLabel(labels.get(pointIndex), pointIndex, labels.size()),
                        formatValue(value, input.unit())));
            }
            List<GridLine> gridLines = new ArrayList<>();
            for (int tick = 0; tick <= 2; tick++) {
                double fraction = tick / 2.0;
                BigDecimal value = minimum.add(maximum.subtract(minimum)
                        .multiply(BigDecimal.valueOf(fraction)));
                double y = plotTop + TREND_PLOT_HEIGHT - fraction * TREND_PLOT_HEIGHT;
                gridLines.add(new GridLine(y, formatTick(value)));
            }
            String linePoints = pointsString(points);
            String areaPoints = points.size() < 2 ? "" : linePoints + " "
                    + coordinate(points.getLast().x()) + "," + coordinate(zeroY) + " "
                    + coordinate(points.getFirst().x()) + "," + coordinate(zeroY);
            series.add(new TrendSeries(input.label(), input.label() + " (" + input.unit() + ")", input.tone(),
                    plotTop, linePoints, areaPoints, points.size() > 1, List.copyOf(points), List.copyOf(gridLines)));
        }
        List<TrendRow> rows = new ArrayList<>();
        for (int periodIndex = 0; periodIndex < labels.size(); periodIndex++) {
            List<String> rowValues = new ArrayList<>();
            for (TrendSeriesInput input : source) {
                rowValues.add(formatValue(input.values().get(periodIndex), input.unit()));
            }
            rows.add(new TrendRow(labels.get(periodIndex), List.copyOf(rowValues)));
        }
        int height = (int) Math.ceil(TREND_TOP + (source.size() - 1) * TREND_ROW_HEIGHT
                + TREND_PLOT_HEIGHT + 48);
        return new TrendChart(id, title, description, height, false, "", labels, List.copyOf(series), List.copyOf(rows));
    }

    /**
     * Selects the five largest exact inventory categories and groups the remainder for dashboard display.
     * @param id safe unique HTML id prefix
     * @param title accessible chart title
     * @param unit value unit shown by the chart and table
     * @param exactValues complete FIFO category values from Inventory
     * @return ranked category bars with an exact Other total when more than five categories exist
     */
    public static CategoryBars inventoryCategories(String id, String title, String unit,
                                                   List<InventoryCategoryValue> exactValues) {
        List<InventoryCategoryValue> ranked = exactValues.stream()
                .sorted(Comparator.comparing(InventoryCategoryValue::value).reversed()
                        .thenComparing(InventoryCategoryValue::categoryCode))
                .toList();
        int visibleCount = Math.min(MAX_INVENTORY_CATEGORIES, ranked.size());
        List<CategoryInput> inputs = new ArrayList<>();
        for (int index = 0; index < visibleCount; index++) {
            InventoryCategoryValue category = ranked.get(index);
            inputs.add(new CategoryInput(category.categoryName(), category.value(),
                    INVENTORY_CATEGORY_TONES.get(index)));
        }
        if (ranked.size() > visibleCount) {
            BigDecimal otherValue = ranked.stream().skip(visibleCount).map(InventoryCategoryValue::value)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            inputs.add(new CategoryInput("Other", otherValue, "neutral"));
        }
        return categories(id, title, unit, inputs);
    }

    /**
     * Builds zero-based category bars and shares computed from the sum of absolute input values.
     * @param id safe unique HTML id prefix
     * @param title chart title
     * @param unit value unit shown by the chart and table
     * @param categories pre-aggregated server values, including an Other bucket when appropriate
     * @return category bars and reconciled total
     */
    public static CategoryBars categories(String id, String title, String unit, List<CategoryInput> categories) {
        id = id(id);
        title = required(title, "chart title");
        unit = required(unit, "chart unit");
        List<CategoryInput> source = List.copyOf(categories);
        BigDecimal total = source.stream().map(CategoryInput::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal absoluteTotal = source.stream().map(input -> input.value().abs()).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean diverging = source.stream().anyMatch(input -> input.value().signum() < 0);
        boolean empty = source.isEmpty() || absoluteTotal.signum() == 0;
        BigDecimal maximum = source.stream().map(input -> input.value().abs()).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        double zeroX = diverging ? BAR_TRACK_X + BAR_TRACK_WIDTH / 2 : BAR_TRACK_X;
        double maxWidth = diverging ? BAR_TRACK_WIDTH / 2 : BAR_TRACK_WIDTH;
        List<CategoryBar> bars = new ArrayList<>();
        for (int index = 0; index < source.size(); index++) {
            CategoryInput input = source.get(index);
            BigDecimal magnitude = input.value().abs();
            double width = empty || maximum.signum() == 0 ? 0
                    : magnitude.divide(maximum, 8, RoundingMode.HALF_UP).doubleValue() * maxWidth;
            double x = input.value().signum() < 0 ? zeroX - width : zeroX;
            BigDecimal share = absoluteTotal.signum() == 0 ? BigDecimal.ZERO
                    : input.value().multiply(BigDecimal.valueOf(100))
                            .divide(absoluteTotal, 1, RoundingMode.HALF_UP);
            String chartShareText = absoluteTotal.signum() == 0 ? "—" : formatPercent(share);
            String shareText = absoluteTotal.signum() == 0 ? "Not applicable"
                    : chartShareText + (diverging ? " of absolute total" : "");
            String barTone = input.value().signum() < 0 ? "red" : input.tone();
            bars.add(new CategoryBar(input.label(), formatValue(input.value(), unit), shareText, chartShareText, barTone,
                    x, 30 + index * 36, width));
        }
        String message = diverging ? "Negative category values need a diverging bar chart, not a share distribution."
                : "No category values are available.";
        return new CategoryBars(id, title, unit, formatValue(total, unit),
                diverging ? "Share of absolute values" : "Share", BAR_TRACK_X, BAR_TRACK_WIDTH, zeroX,
                Math.max(100, source.size() * 36 + 48), diverging, empty, message,
                List.copyOf(bars), List.copyOf(bars));
    }

    /**
     * Builds a donut only for non-negative buckets with a positive total.
     * @param id safe unique HTML id prefix
     * @param title chart title
     * @param unit bucket unit
     * @param buckets server-provided values
     * @return an aging donut or an explanatory empty state
     */
    public static AgingDonut aging(String id, String title, String unit, List<AgingBucket> buckets) {
        id = id(id);
        title = required(title, "chart title");
        unit = required(unit, "chart unit");
        List<AgingBucket> source = List.copyOf(buckets);
        BigDecimal total = source.stream().map(AgingBucket::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean hasNegative = source.stream().anyMatch(bucket -> bucket.value().signum() < 0);
        boolean empty = source.isEmpty() || hasNegative || total.signum() <= 0;
        String emptyMessage = hasNegative
                ? "Negative values cannot be represented by an aging donut; use a diverging bar chart."
                : "No receivables are available in these aging buckets.";
        List<DonutSegment> segments = new ArrayList<>();
        List<AgingRow> rows = new ArrayList<>();
        BigDecimal cumulative = BigDecimal.ZERO;
        for (AgingBucket bucket : source) {
            BigDecimal share = total.signum() > 0 && !hasNegative
                    ? bucket.value().multiply(BigDecimal.valueOf(100)).divide(total, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            String shareText = total.signum() > 0 && !hasNegative ? formatPercent(share) : "Not applicable";
            String valueText = formatValue(bucket.value(), unit);
            rows.add(new AgingRow(bucket.label(), valueText, shareText));
            if (!empty) {
                double length = share.doubleValue() * DONUT_CIRCUMFERENCE / 100;
                double gap = Math.min(1.5, length * 0.2);
                double visibleLength = Math.max(0, length - gap);
                double offset = -cumulative.doubleValue() / total.doubleValue() * DONUT_CIRCUMFERENCE;
                segments.add(new DonutSegment(bucket.label(), valueText, shareText, bucket.tone(),
                        coordinate(visibleLength) + " " + coordinate(DONUT_CIRCUMFERENCE - visibleLength), offset));
                cumulative = cumulative.add(bucket.value());
            }
        }
        return new AgingDonut(id, title, title + "; the table lists every exact bucket value.", unit,
                formatValue(total, unit), compact(total), empty, emptyMessage,
                List.copyOf(segments), List.copyOf(rows));
    }

    /**
     * Scales a compact line to the supplied values without relying on browser-side code.
     * @param id safe unique HTML id prefix
     * @param title accessible chart title
     * @param description text alternative summary
     * @param tone validated palette tone
     * @param values ordered sample or server values
     * @return a sparkline with exact values for its accessible table
     */
    public static Sparkline sparkline(String id, String title, String description, String unit, String tone,
                                      List<BigDecimal> values) {
        id = id(id);
        title = required(title, "sparkline title");
        description = required(description, "sparkline description");
        unit = unit == null ? "" : unit;
        tone = tone(tone);
        List<BigDecimal> source = List.copyOf(values);
        if (source.isEmpty()) {
            return new Sparkline(id, title, description, unit, tone, true, false,
                    List.of(), "", "");
        }
        BigDecimal minimum = source.stream().min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maximum = source.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        if (minimum.compareTo(maximum) == 0) {
            minimum = minimum.subtract(BigDecimal.ONE);
            maximum = maximum.add(BigDecimal.ONE);
        }
        double low = minimum.doubleValue();
        double range = maximum.subtract(minimum).doubleValue();
        List<SparklinePoint> points = new ArrayList<>();
        for (int index = 0; index < source.size(); index++) {
            double fraction = source.size() == 1 ? 0.5 : (double) index / (source.size() - 1);
            double x = 2 + fraction * 116;
            double y = 28 - (source.get(index).doubleValue() - low) / range * 24;
            points.add(new SparklinePoint(x, y, "Point " + (index + 1), formatValue(source.get(index), unit)));
        }
        String linePoints = pointsString(points.stream().map(point -> new TrendPoint(point.x(), point.y(),
                point.label(), point.valueText())).toList());
        String areaPoints = points.size() < 2 ? "" : linePoints + " 118,30 2,30";
        return new Sparkline(id, title, description, unit, tone, false, points.size() > 1,
                List.copyOf(points), linePoints, areaPoints);
    }

    private static List<BigDecimal> decimals(String... values) {
        return java.util.Arrays.stream(values).map(BigDecimal::new).toList();
    }

    private static String pointsString(List<TrendPoint> points) {
        return points.stream().map(point -> coordinate(point.x()) + "," + coordinate(point.y()))
                .reduce((first, second) -> first + " " + second).orElse("");
    }

    private static String formatValue(BigDecimal value, String unit) {
        DecimalFormat format = new DecimalFormat("EUR".equals(unit) ? "#,##0.00;−#,##0.00" : "#,##0.##;−#,##0.##",
                DecimalFormatSymbols.getInstance(Locale.US));
        format.setRoundingMode(RoundingMode.HALF_UP);
        String formatted = format.format(value);
        return "EUR".equals(unit) ? "EUR " + formatted : unit == null || unit.isBlank() ? formatted : formatted + " " + unit;
    }

    private static String trendAxisLabel(String label, int index, int count) {
        int interval = Math.max(1, (count + 5) / 6);
        return index % interval == 0 || index == count - 1 ? label : "";
    }

    private static String formatTick(BigDecimal value) {
        BigDecimal magnitude = value.abs();
        if (magnitude.compareTo(BigDecimal.valueOf(1_000_000)) >= 0) {
            return value.divide(BigDecimal.valueOf(1_000_000), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "M";
        }
        if (magnitude.compareTo(BigDecimal.valueOf(1_000)) >= 0) {
            return value.divide(BigDecimal.valueOf(1_000), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "k";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private static String compact(BigDecimal value) {
        BigDecimal magnitude = value.abs();
        if (magnitude.compareTo(BigDecimal.valueOf(1_000_000)) >= 0) {
            return value.divide(BigDecimal.valueOf(1_000_000), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "M";
        }
        if (magnitude.compareTo(BigDecimal.valueOf(1_000)) >= 0) {
            return value.divide(BigDecimal.valueOf(1_000), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "k";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private static String formatPercent(BigDecimal value) {
        return value.setScale(1, RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private static String coordinate(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String required(String value, String description) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(description + " is required");
        }
        return value;
    }

    private static String id(String value) {
        if (value == null || !value.matches("[a-z][a-z0-9-]*")) {
            throw new IllegalArgumentException("Chart ids must be lowercase HTML id tokens");
        }
        return value;
    }

    private static String tone(String value) {
        return TONES.contains(value) ? value : "neutral";
    }
}