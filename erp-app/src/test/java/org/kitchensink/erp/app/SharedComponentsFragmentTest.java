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
    record WorkflowStep(String label, String state, String href, String icon) {}
    record TimelineEvent(String date, String dateTime, String actor, String action, String reference,
                         String href, String note) {}
    record SummaryLine(String label, String value, String kind) {}
    record FormError(String id, String label, String message) {}
    record UrlTab(String label, String href) {}
    record InPageTab(String id, String label) {}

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

    @Test
    void workflowStepperShowsEachStateAndOnlyLinksAvailableStages() {
        String html = render("ksWorkflowStepper(${steps}, 'Order progress')", Map.of("steps", List.of(
                new WorkflowStep("Quoted", "completed", "/quotes/1", "check"),
                new WorkflowStep("Confirmed", "current", "/orders/1", "orders"),
                new WorkflowStep("Fulfilment", "pending", "/shipments/1", "fulfillment"),
                new WorkflowStep("Cancelled", "blocked", "/orders/blocked", "document"),
                new WorkflowStep("Unknown state", "unknown", null, "bad\"><x"))));

        assertTrue(html.contains("aria-label=\"Order progress\"") && html.contains("aria-current=\"step\""), html);
        assertTrue(html.contains("Completed") && html.contains("Current") && html.contains("Pending")
                && html.contains("Blocked"), html);
        assertTrue(html.contains("Quoted") && html.contains("Confirmed") && html.contains("Fulfilment"), html);
        assertFalse(html.contains("href=\"/orders/blocked\"") || html.contains("sprite.svg#bad"), html);
    }

    @Test
    void timelineAndSummaryRenderEscapedReadOnlyServerValues() {
        String timeline = render("ksTimeline('Audit history', ${events})", Map.of("events", List.of(
                new TimelineEvent("2026-03-09", "2026-03-09T14:00:00Z", "Alex Example", "Quote created",
                        "QT-1042", null, "Fictional audit note."),
                new TimelineEvent("2026-03-10", "2026-03-10T09:30:00Z", "<script>bad</script>", "Order confirmed",
                        "SO-1042", "/orders/1042", "Customer confirmed the example order."))));
        assertTrue(timeline.contains("aria-label=\"Audit history\"") && timeline.contains("SO-1042")
                && timeline.contains("href=\"/orders/1042\"") && timeline.contains("2026-03-10T09:30:00Z"), timeline);
        assertTrue(timeline.indexOf("2026-03-09") < timeline.indexOf("2026-03-10"), timeline);
        assertTrue(timeline.contains("&lt;script&gt;bad&lt;/script&gt;") && !timeline.contains("<script>bad"), timeline);

        String summary = render("ksSummary('Order summary', ${lines})", Map.of("lines", List.of(
                new SummaryLine("Line totals", "EUR 72,300.00", "lines"),
                new SummaryLine("Discount", "−EUR 1,000.00", "discount"),
                new SummaryLine("Tax", "EUR 15,183.00", "tax"),
                new SummaryLine("Shipping", "EUR 0.00", "shipping"),
                new SummaryLine("Total", "EUR 86,483.00", "total"))));
        assertTrue(summary.contains("EUR 72,300.00") && summary.contains("−EUR 1,000.00")
                && summary.contains("EUR 15,183.00") && summary.contains("EUR 0.00")
                && summary.contains("EUR 86,483.00"), summary);
        assertTrue(summary.contains("server") || summary.contains("Server"), summary);
    }

    @Test
    void formFragmentsRetainValuesDescribeErrorsAndLinkTheSummary() {
        String field = render("ksField('reference', 'reference', 'Reference', 'EX-1042', 'Use the customer reference.', true, ${errors})",
                Map.of("errors", List.of("Reference is required.")));
        assertTrue(field.contains("<label") && field.contains("for=\"reference\"")
                && field.contains("Reference") && field.contains("required"), field);
        assertTrue(field.contains("value=\"EX-1042\"") && field.contains("aria-invalid=\"true\"")
                && field.contains("aria-describedby=\"reference-help reference-errors\""), field);
        assertTrue(field.contains("Use the customer reference.") && field.contains("Reference is required."), field);

        String summary = render("ksErrorSummary('Correct these fields', ${issues})", Map.of("issues", List.of(
                new FormError("reference", "Reference", "Reference is required."),
                new FormError("amount", "Amount", "Enter a valid amount."))));
        assertTrue(summary.contains("role=\"alert\"") && summary.contains("href=\"#reference\"")
                && summary.contains("href=\"#amount\"") && summary.contains("Enter a valid amount."), summary);

        String fieldsetTemplate = "<fieldset th:replace=\"" + F
                + "ksFieldset('Document details', 'Example only', ~{::#fieldset-content})}\"></fieldset>"
                + "<div th:remove=\"all\"><div id=\"fieldset-content\"><p>Retained field content</p></div></div>";
        String fieldset = engine.process(fieldsetTemplate, new Context());
        assertTrue(fieldset.contains("<fieldset") && fieldset.contains("<legend")
                && fieldset.contains("Document details") && fieldset.contains("Retained field content"), fieldset);
    }

    @Test
    void alertAndEmptyStateFragmentsShowOptionalAndPersistentStates() {
        String success = render("ksAlert('success', 'Saved', 'Example only.', true)");
        assertTrue(success.contains("role=\"status\"") && success.contains("data-bs-dismiss=\"alert\"")
                && success.contains("Saved"), success);
        String error = render("ksAlert('error', 'Unable to save', 'Correct the highlighted fields.', true)");
        assertTrue(error.contains("role=\"alert\"") && !error.contains("data-bs-dismiss=\"alert\"")
                && error.contains("Correct the highlighted fields."), error);

        String plain = render("ksEmptyState('No records', 'Nothing has been created.', null, null, false)");
        assertTrue(plain.contains("No records") && !plain.contains("kitchensink-duck.webp"), plain);
        String friendly = render("ksEmptyState('No activity', 'A friendly example.', '/ui-gallery#timeline', 'View timeline', true)");
        assertTrue(friendly.contains("kitchensink-duck.webp") && friendly.contains("alt=\"\"")
                && friendly.contains("href=\"/ui-gallery#timeline\"") && friendly.contains("View timeline"), friendly);
    }

    @Test
    void modalDrawerAndTabsExposeDialogAndNavigationSemantics() {
        String modalTemplate = "<section th:replace=\"" + F
                + "ksModal('example-modal', 'Example confirmation', 'Review the example only.', ~{::#modal-body}, ~{::#modal-footer})}\"></section>"
                + "<div th:remove=\"all\"><p id=\"modal-body\">Dialog body</p><div id=\"modal-footer\">"
                + "<button type=\"button\" data-bs-dismiss=\"modal\">Cancel</button></div></div>";
        String modal = engine.process(modalTemplate, new Context());
        assertTrue(modal.contains("id=\"example-modal\"") && modal.contains("tabindex=\"-1\"")
                && modal.contains("aria-labelledby=\"example-modal-title\"")
                && modal.contains("data-bs-dismiss=\"modal\"") && modal.contains("Dialog body"), modal);

        String drawerTemplate = "<aside th:replace=\"" + F
                + "ksDrawer('example-drawer', 'Example details', 'Read-only preview.', ~{::#drawer-body}, null)}\"></aside>"
                + "<div th:remove=\"all\"><p id=\"drawer-body\">Drawer body</p></div>";
        String drawer = engine.process(drawerTemplate, new Context());
        assertTrue(drawer.contains("offcanvas") && drawer.contains("id=\"example-drawer\"")
                && drawer.contains("tabindex=\"-1\"") && drawer.contains("aria-labelledby=\"example-drawer-title\"")
                && drawer.contains("data-bs-dismiss=\"offcanvas\"") && drawer.contains("Drawer body"), drawer);

        String urlTabs = render("ksUrlTabs('Order sections', ${tabs}, '/orders/1/activity')", Map.of("tabs", List.of(
                new UrlTab("Overview", "/orders/1"), new UrlTab("Activity", "/orders/1/activity"))));
        assertTrue(urlTabs.contains("aria-label=\"Order sections\"") && urlTabs.contains("href=\"/orders/1\"")
                && urlTabs.contains("aria-current=\"page\"") && !urlTabs.contains("role=\"tablist\""), urlTabs);

        String tabsTemplate = "<nav th:replace=\"" + F
                + "ksInPageTabs('Order detail sections', ${tabs}, 'overview', ~{::#tab-panels})}\"></nav>"
                + "<div th:remove=\"all\"><div id=\"tab-panels\" class=\"tab-content\">"
                + "<section id=\"overview\" class=\"tab-pane fade show active\" role=\"tabpanel\" aria-labelledby=\"overview-tab\" tabindex=\"0\">Overview body</section>"
                + "<section id=\"activity\" class=\"tab-pane fade\" role=\"tabpanel\" aria-labelledby=\"activity-tab\" tabindex=\"0\">Activity body</section></div></div>";
        Context tabsContext = new Context();
        tabsContext.setVariable("tabs", List.of(
                new InPageTab("overview", "Overview"), new InPageTab("activity", "Activity")));
        String tabs = engine.process(tabsTemplate, tabsContext);
        assertTrue(tabs.contains("role=\"tablist\"") && tabs.contains("aria-label=\"Order detail sections\"")
                && tabs.contains("role=\"tab\"") && tabs.contains("aria-controls=\"overview\"")
                && tabs.contains("aria-selected=\"true\"") && tabs.contains("Activity body"), tabs);
    }

    @Test
    void productCardRendersLocalArtworkAndOptionalRealActions() {
        String local = render("ksProductCard('Valve assembly', 'KS-302', '/kitchensink/img/kitchensink-duck.webp',"
                        + " 'EUR 25.00', 'In stock', '/catalog/products/KS-302', '/cart/items', 'Add to cart')");
        assertTrue(local.contains("Valve assembly") && local.contains("KS-302") && local.contains("EUR 25.00")
                && local.contains("In stock") && local.contains("kitchensink-duck.webp")
                && local.contains("href=\"/catalog/products/KS-302\"") && local.contains("Add to cart"), local);
        String external = render("ksProductCard('Sample product', 'EX-1', 'https://example.invalid/image.png',"
                + " 'EUR 1.00', 'Availability not connected', null, null, null)");
        assertFalse(external.contains("https://example.invalid"), external);
        assertTrue(external.contains("Sample product") && !external.contains("href=\"/catalog/products"), external);
    }

    @Test
    void errorTemplateUsesStandaloneSafeLayoutWithoutShellContext() {
        Context context = new Context();
        context.setVariable("status", 404);
        context.setVariable("originalRequestUri", "/missing-ui-route");
        context.setVariable("originalStatus", 404);

        String html = engine.process("error", context);

        assertTrue(html.contains("Page not found"), html);
        assertTrue(html.contains("/missing-ui-route") && html.contains("HTTP 404"), html);
        assertTrue(html.contains("Return to dashboard"), html);
        assertFalse(html.contains("ks-app-shell"), html);
        assertFalse(html.contains("moduleHeader"), html);
        assertFalse(html.contains("java.lang."), html);
    }
}
