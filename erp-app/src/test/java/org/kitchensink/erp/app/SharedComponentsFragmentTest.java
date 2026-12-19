// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Renders the shared component fragments directly, with and without their optional arguments. */
class SharedComponentsFragmentTest {
    private static final String F = "~{platform/fragments/ui-components :: ";
    private static SpringTemplateEngine engine;

    record Crumb(String label, String href) {}
    record Column(String label, boolean numeric, String sortDirection, String sortUrl) {}
    record Kpi(String title, String icon, String tone, String value, String trend, String trendDirection,
               String comparator, String href, String unavailableReason) {}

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

    private static String render(String call) {
        return render(call, Map.of());
    }

    private static int count(String html, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(html);
        int n = 0;
        while (matcher.find()) {
            n++;
        }
        return n;
    }

    @Test
    void buttonRendersEachVariantAndState() {
        String primary = render("ksButton('Save', '/x', 'primary', null, 'normal')");
        assertTrue(primary.contains("btn-primary"), primary);
        assertTrue(render("ksButton('Save', '/x', 'danger', null, 'normal')").contains("btn-danger"));
        assertTrue(render("ksButton('Save', '/x', 'outline', null, 'normal')").contains("btn-outline-primary"));
        assertTrue(render("ksButton('Save', '/x', 'bogus', null, null)").contains("btn-secondary"));
        String link = render("ksButton('Open', '/x', 'primary', null, 'normal')");
        assertTrue(link.contains("<a ") && link.contains("href=\"/x\""));
        String disabled = render("ksButton('Open', '/x', 'primary', null, 'disabled')");
        assertTrue(disabled.contains("aria-disabled=\"true\"") && !disabled.contains("href="));
        String loading = render("ksButton('Saving', null, 'primary', null, 'loading')");
        assertTrue(loading.contains("<button") && loading.contains("disabled") && loading.contains("aria-busy=\"true\"")
                && loading.contains("ks-spinner"));
        String icon = render("ksButton('Find', null, 'secondary', 'search', 'normal')");
        assertTrue(icon.contains("sprite.svg#search") && icon.contains("Find"));
        String invalidIcon = render("ksButton('Find', null, 'secondary', ${icon}, 'normal')",
                Map.of("icon", "bad\"><x"));
        assertFalse(invalidIcon.contains("sprite.svg#bad"));
    }

    @Test
    void statusPillMapsTonesAndFallsBackToNeutral() {
        String approved = render("ksStatus('Approved')");
        assertTrue(approved.contains("ks-pill-green"), approved);
        assertTrue(render("ksStatus('On HOLD')").contains("ks-pill-amber"));
        assertTrue(render("ksStatus('In progress')").contains("ks-pill-blue"));
        assertTrue(render("ksStatus('Overdue')").contains("ks-pill-red"));
        assertTrue(render("ksStatus('Draft')").contains("ks-pill-neutral"));
        String unknown = render("ksStatus('Reconciling')");
        assertTrue(unknown.contains("ks-pill-neutral") && unknown.contains("Reconciling"));
        assertTrue(render("ksStatus(null)").contains("ks-pill-neutral"));
        assertTrue(render("ksStatusPill('Late', 'danger', null)").contains("ks-pill-red"));
        assertTrue(render("ksStatusPill('x', 'purple', null)").contains("ks-pill-purple"));
        String bad = render("ksStatusPill('x', ${tone}, null)", Map.of("tone", "red\" onclick=\"x"));
        assertTrue(bad.contains("ks-pill-neutral") && !bad.contains("onclick"));
        String escaped = render("ksStatusPill(${label}, 'green', null)", Map.of("label", "<b>Paid</b>"));
        assertTrue(escaped.contains("&lt;b&gt;Paid&lt;/b&gt;") && !escaped.contains("<b>"));
    }

    @Test
    void pageHeaderRendersWithAndWithoutOptionalArguments() {
        String full = render("ksPageHeader('Work orders', 'Subtitle', 'manufacturing', ${crumbs}, 'In progress', 'info',"
                + " ${primary}, ${secondary})", Map.of(
                "crumbs", List.of(new Crumb("Operations", "/ops"), new Crumb("Work orders", null)),
                "primary", new Crumb("Create", "/create"),
                "secondary", List.of(new Crumb("Export", "/export"))));
        assertEquals(1, count(full, "<h1"));
        assertTrue(full.contains("aria-label=\"Breadcrumb\"") && full.contains("href=\"/ops\""));
        assertFalse(full.contains("aria-current"), "breadcrumb must not add a second aria-current");
        assertTrue(full.contains("ks-icon-tile") && full.contains("ks-pill-blue") && full.contains("btn-primary")
                && full.contains("More actions") && full.contains("Subtitle"), full);
        String minimal = render("ksPageHeader('Only title', null, null, null, null, null, null, null)");
        assertTrue(minimal.contains("Only title"));
        assertFalse(minimal.contains("ks-breadcrumb") || minimal.contains("ks-icon-tile") || minimal.contains("ks-pill")
                || minimal.contains("ks-page-head-actions") || minimal.contains("ks-page-subtitle"));
    }

    @Test
    void kpiRendersValueTrendUnavailableAndOptionalSlots() {
        Kpi normal = new Kpi("Open orders", "orders", "teal", "128", "+4%", "up", "vs last month", "/orders", null);
        String html = render("ksKpi(${kpi}, ~{::#spark})", Map.of("kpi", normal));
        assertTrue(html.contains("ks-kpi-teal") && html.contains("128") && html.contains("+4%") && html.contains("(up)")
                && html.contains("vs last month") && html.contains("href=\"/orders\"") && html.contains("sprite.svg#orders"));
        Kpi plain = new Kpi("Orders", null, "weird", "5", null, null, null, null, null);
        String bare = render("ksKpi(${kpi}, null)", Map.of("kpi", plain));
        assertTrue(bare.contains("ks-kpi-teal") && !bare.contains("ks-kpi-trend") && !bare.contains("ks-kpi-link")
                && !bare.contains("ks-kpi-spark"));
        Kpi gone = new Kpi("Margin", "reports", "purple", "SECRET", "+1%", "up", "cmp", "/m", "No data connected.");
        String unavailable = render("ksKpi(${kpi}, null)", Map.of("kpi", gone));
        assertTrue(unavailable.contains("Not available") && unavailable.contains("No data connected.")
                && !unavailable.contains("SECRET") && !unavailable.contains("ks-kpi-trend"));
        String mappedTone = render("ksKpi(${kpi}, null)", Map.of("kpi", Map.of("title", "T", "icon", "reports",
                "tone", "danger", "value", "1", "trend", "0", "trendDirection", "flat", "comparator", "vs",
                "href", "/m", "unavailableReason", "No data")));
        assertTrue(mappedTone.contains("ks-kpi-red"));
    }

    @Test
    void panelRendersWithAndWithoutFooter() {
        String template = "<main><div th:replace=\"" + F + "ksPanel('Heading', 'About', 'search', ~{::#body}, FOOT)}\"></div>"
                + "<div th:remove=\"all\"><p id=\"body\">Body text</p><p id=\"foot\">Footer text</p></div></main>";
        String with = engine.process(template.replace("FOOT", "~{::#foot}"), new Context());
        assertTrue(with.contains("Heading") && with.contains("About") && with.contains("Body text")
                && with.contains("Footer text") && with.contains("sprite.svg#search"));
        String without = engine.process(template.replace("FOOT", "null"), new Context());
        assertTrue(without.contains("Body text") && !without.contains("Footer text") && !without.contains("ks-panel-footer"));
    }

    @Test
    void toolbarEscapesQueryAndHidesOptionalParts() {
        String bare = render("ksToolbar('orders', '/orders', 'q', ${q}, null, null, null, null)",
                Map.of("q", "\"><script>x"));
        assertTrue(bare.contains("role=\"search\"") && bare.contains("name=\"q\"") && bare.contains("for=\"ks-q-q\""));
        assertFalse(bare.contains("<script>") || bare.contains("Clear filters") || bare.contains("ks-toolbar-count"));
        String full = render("ksToolbar('orders', '/orders', 'q', 'abc', null, '/orders', '12 results', null)");
        assertTrue(full.contains("Clear filters") && full.contains("href=\"/orders\"") && full.contains("12 results")
                && full.contains("value=\"abc\""));
    }

    @Test
    void tableMarksOnlyTheSortedColumnAndLabelsTheScrollRegion() {
        List<Column> columns = List.of(new Column("Order", false, "ascending", "/s?by=order&dir=descending"),
                new Column("Status", false, null, "/s?by=status"), new Column("Qty", true, null, null));
        String template = "<main><div th:replace=\"" + F + "ksTable('Orders', 'Orders table region', ${cols}, ~{::#rows}, "
                + "${sticky}, ${state}, ${msg})}\"></div><table th:remove=\"all\"><tbody id=\"rows\"><tr><th scope=\"row\">"
                + "<a class=\"ks-row-link\" href=\"/o/1\">O-1</a></th><td>A</td><td class=\"ks-num\">1</td></tr></tbody></table></main>";
        Context context = new Context();
        context.setVariable("cols", columns);
        context.setVariable("sticky", true);
        context.setVariable("state", "normal");
        context.setVariable("msg", null);
        String html = engine.process(template, context);
        assertEquals(1, count(html, "aria-sort="));
        assertTrue(html.contains("aria-sort=\"ascending\"") && html.contains("Sort Order descending")
                && html.contains("Sort Status ascending"));
        assertTrue(html.contains("role=\"region\"") && html.contains("tabindex=\"0\"") && html.contains("aria-label=\"Orders table region\"")
                && html.contains("ks-table-sticky") && html.contains("<caption>Orders</caption>"));
        assertEquals(3, count(html, "scope=\"col\""));
        assertTrue(html.contains("ks-num") && html.contains("O-1"));
        context.setVariable("sticky", false);
        assertFalse(engine.process(template, context).contains("ks-table-sticky"));
        context.setVariable("state", "empty");
        context.setVariable("msg", "Nothing yet.");
        String empty = engine.process(template, context);
        assertTrue(empty.contains("Nothing yet.") && empty.contains("colspan=\"3\"") && !empty.contains("O-1")
                && !empty.contains("role=\"alert\""));
        context.setVariable("state", "error");
        String error = engine.process(template, context);
        assertTrue(error.contains("role=\"alert\"") && error.contains("is-error") && !error.contains("O-1"));
    }

    @Test
    void paginationBoundsNumbersAndHasOneCurrentPage() {
        String middle = render("ksPagination(7, 10, 134, '/orders', 'q=a%20b')");
        assertEquals(1, count(middle, "aria-current"));
        assertTrue(middle.contains("aria-current=\"page\"") && middle.contains("Showing 61–70 of 134"));
        assertTrue(middle.contains("href=\"/orders?q=a%20b&amp;page=6&amp;size=10\"") && middle.contains("rel=\"next\""));
        // window of five numbers plus first and last, never all 14 pages
        assertTrue(count(middle, "aria-label=\"Page ") <= 7);
        assertTrue(middle.contains("…"));
        String first = render("ksPagination(1, 25, 134, '/orders', null)");
        assertTrue(first.contains("Showing 1–25 of 134") && first.contains("is-disabled") && first.contains("href=\"/orders?page=2&amp;size=25\""));
        String last = render("ksPagination(6, 25, 134, '/orders', null)");
        assertTrue(last.contains("Showing 126–134 of 134"));
        assertEquals(1, count(last, "aria-current"));
        String none = render("ksPagination(1, 25, 0, '/orders', null)");
        assertTrue(none.contains("No results") && count(none, "aria-current") == 1);
        String invalid = render("ksPagination(1, 33, 100, '/orders', null)");
        assertTrue(invalid.contains("Showing 1–25 of 100") && invalid.contains("size=25"));
        assertTrue(invalid.contains("Show 10 rows per page") && invalid.contains("Show 100 rows per page")
                && invalid.contains("25</span><span class=\"visually-hidden\"> rows per page, selected"));
        assertTrue(render("ksPagination(99, 10, 30, '/o', null)").contains("Showing 21–30 of 30"));
        assertTrue(render("ksPagination(0, 10, 30, '/o', null)").contains("Showing 1–10 of 30"));
    }
}
