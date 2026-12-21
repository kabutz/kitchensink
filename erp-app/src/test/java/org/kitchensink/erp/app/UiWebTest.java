// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.net.URI;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the server-rendered UI routes and locally served design assets. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:ui_web_test;DB_CLOSE_DELAY=-1"
})
class UiWebTest {
    @LocalServerPort
    int port;

    @Test
    void dashboardRendersPlatformContextWithoutInventedBusinessMetrics() throws Exception {
        Response response = get("/dashboard");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Executive Dashboard"));
        assertTrue(response.body().contains("A real-time view across sales, operations, finance, service and risk."));
        assertFalse(response.body().contains("An entity-scoped ledger snapshot"));
        assertTrue(response.body().contains("Profit and loss"));
        assertTrue(response.body().contains("Balance sheet"));
        assertTrue(response.body().contains("Balance check"));
        assertTrue(response.body().contains("Revenue YTD"));
        assertTrue(response.body().contains("Open Orders"));
        assertTrue(response.body().contains("Inventory Value"));
        assertTrue(response.body().contains("Aging Receivables"));
        assertFalse(response.body().contains("Not available to this persona"));
        assertTrue(response.body().contains("ks-kpi-teal"));
        assertTrue(response.body().contains("No receivables are available in these aging buckets."));
        assertTrue(response.body().contains("Not yet reported"));
        assertTrue(response.body().contains("Sales Trend"));
        assertTrue(response.body().contains("Inventory Status"));
        assertTrue(response.body().contains("Receivables Aging"));
        assertTrue(response.body().contains("Recent Transactions"));
        assertTrue(response.body().contains("Workflow Tasks"));
        assertTrue(response.body().contains("Online Store"));
        assertFalse(response.body().contains("No reporting data is available"));
        assertFalse(response.body().contains("12,846,320"));
        assertFalse(response.body().contains("Storefront unavailable"));
        assertFalse(response.body().contains("Product availability and prices are provided"));
        assertTrue(response.body().contains("href=\"/storefront\""));
        assertTrue(response.body().contains("href=\"/workforce\""));
        assertTrue(response.body().contains("href=\"/projects\""));
        assertTrue(response.body().contains("Skip to main content"));
        assertTrue(response.body().contains("aria-current=\"page\""));
        assertTrue(response.body().contains("href=\"/notifications\""));
    }

    @Test
    void newlyIntegratedShellPagesRenderWithTheirNavigationEntry() throws Exception {
        for (String path : new String[] {"/storefront", "/assets", "/workforce", "/projects"}) {
            Response response = get(path);

            assertEquals(200, response.statusCode(), path);
            assertTrue(response.body().contains("aria-current=\"page\""), path);
            assertTrue(response.body().contains("Skip to main content"), path);
        }
    }


    @Test
    void salesPagesRenderInTheSharedShellWithSalesOrdersHighlighted() throws Exception {
        for (String path : new String[] {"/sales", "/sales/new", "/sales/backlog", "/sales/holds",
                "/sales/returns", "/sales/commissions", "/sales/billing"}) {
            Response response = get(path);

            assertEquals(200, response.statusCode(), path);
            assertTrue(response.body().contains("ks-app-shell"), path);
            assertTrue(response.body().contains("Skip to main content"), path);
            assertTrue(response.body().contains("aria-current=\"page\""), path);
            assertTrue(response.body().contains("Sales Orders"), path);
        }
    }

    @Test
    void deniedAndMissingRoutesUseTheSharedSafeErrorView() throws Exception {
        assertErrorPage("/personas/search", 403, "Access denied");
        assertErrorPage("/missing-ui-route", 404, "Page not found");
    }

    @Test
    void conflictAndUnexpectedFailuresUseSafeErrorCopy() throws Exception {
        Response conflict = get("/__test/ui-errors/conflict");
        assertEquals(409, conflict.statusCode());
        assertTrue(conflict.body().contains("This item has changed"));
        assertTrue(conflict.body().contains("Reload the page and review the current values"));
        assertFalse(conflict.body().contains("sensitive conflict detail"));

        Response failure = get("/__test/ui-errors/failure");
        assertEquals(500, failure.statusCode());
        assertTrue(failure.body().contains("Something went wrong"));
        assertTrue(failure.body().contains("The application could not complete this request"));
        assertFalse(failure.body().contains("sensitive failure detail"));
        assertFalse(failure.body().contains("IllegalStateException"));
    }

    @Test
    void galleryMarksItsSampleContentAsEducationalExamples() throws Exception {
        Response response = get("/ui-gallery");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("EDUCATIONAL EXAMPLES ONLY"));
        assertTrue(response.body().contains("View example chart values"));
        assertTrue(response.body().contains("Buttons are disabled here"));
        assertTrue(response.body().contains("Example validation message"));
        assertTrue(response.body().contains("Pagination example"));
        assertTrue(response.body().contains("Showing example 11–15 of 50"));
    }

    @Test
    void galleryShowsTokensTypeScaleSurfacesAndColorMeaningsAsExamples() throws Exception {
        String body = get("/ui-gallery").body();

        assertTrue(body.contains("Design tokens"));
        assertTrue(body.contains("<code>--ks-primary</code>"));
        assertTrue(body.contains("Type scale"));
        assertTrue(body.contains("Surfaces and depth"));
        assertTrue(body.contains("Meaning of color"));
        for (String tone : new String[] {"teal", "blue", "green", "amber", "red", "purple", "neutral"}) {
            assertTrue(body.contains("ks-metric-" + tone), tone + " KPI tone");
        }
        assertTrue(body.contains("tone · example"));
    }

    @Test
    void licenseAndSourceInformationAreAvailable() throws Exception {
        Response about = get("/about");
        Response license = get("/license");
        assertEquals(200, about.statusCode());
        assertTrue(about.body().contains("GNU AGPL v3 or later"));
        assertTrue(about.body().contains(
                "<a href=\"https://github.com/kabutz/kitchensink\">Corresponding source for this deployment</a>"));
        assertFalse(about.body().contains("has not been configured"));
        assertTrue(about.body().contains("https://github.com/kabutz/kitchensink"));
        assertEquals(200, license.statusCode());
        assertTrue(license.contentType().contains("text/plain"));
        assertTrue(license.body().contains("GNU AFFERO GENERAL PUBLIC LICENSE"));
        assertTrue(license.body().contains("END OF TERMS AND CONDITIONS"));
    }

    @Test
    void featurePagesUseTheSharedBrandAndLocalTheme() throws Exception {
        Response response = get("/crm/accounts");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("KitchenSink <strong>ERP</strong>"));
        assertTrue(response.body().contains("/kitchensink/css/ks-shell.css"));
        assertTrue(response.body().contains("aria-label=\"Main navigation\""));
        assertTrue(response.body().contains("/crm/accounts"));
    }

    @Test
    void servicePagesRenderInTheCanonicalApplication() throws Exception {
        for (String[] page : new String[][] {
                {"/service/assets", "Installed equipment"},
                {"/service/tickets", "Service Desk"},
                {"/service/rmas", "Service returns (RMA)"},
                {"/service/maintenance", "Preventive maintenance"}
        }) {
            Response response = get(page[0]);

            assertEquals(200, response.statusCode(), page[0]);
            assertTrue(response.body().contains("<h1>" + page[1] + "</h1>"), page[0]);
        }
    }

    @Test
    void sharedNavigationToggleDeclaresItsControlledSidebarAndInitialState() throws Exception {
        Response response = get("/dashboard");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("aria-controls=\"ks-sidebar\""));
        assertTrue(response.body().contains("aria-expanded=\"true\""));
        assertTrue(response.body().contains("Quality"));
        assertTrue(response.body().contains("aria-disabled=\"true\""));
        assertFalse(response.body().contains("href=\"/quality\""));
    }

    @Test
    void localThemeAndBrandAssetsAreServed() throws Exception {
        Response css = get("/kitchensink/css/ks-theme.css");
        Response moduleCss = get("/kitchensink/css/ks-module-pages.css");
        Response shellJs = get("/kitchensink/js/shell.js");
        Response logo = get("/kitchensink/img/kitchensink-icon.svg");

        assertEquals(200, css.statusCode());
        assertTrue(css.contentType().contains("text/css"));
        assertTrue(css.body().contains("--ks-bg: #0b1220"));
        assertTrue(css.body().contains("@media (max-width: 991.98px)"));
        assertFalse(css.body().contains("https://"));
        assertEquals(200, moduleCss.statusCode());
        assertTrue(moduleCss.contentType().contains("text/css"));
        assertTrue(moduleCss.body().contains(".ks-module-header"));
        assertEquals(200, shellJs.statusCode());
        assertTrue(shellJs.contentType().contains("javascript"));
        assertTrue(shellJs.body().contains("matchMedia(\"(max-width: 991.98px)\")"));
        assertEquals(200, logo.statusCode());
        assertTrue(logo.contentType().contains("image/svg+xml"));
        assertTrue(logo.body().contains("<svg"));
        assertTrue(css.body().contains("../fonts/inter-latin-variable.woff2"));
        assertTrue(css.body().contains("font-display: swap"));
        assertFalse(css.body().contains("https://"));
    }

    @Test
    void localFontsAndArtworkAreServedAsBinaryResources() throws Exception {
        assertBinary("/kitchensink/fonts/inter-latin-variable.woff2", "wOF2");
        assertBinary("/kitchensink/fonts/inter-latin-ext-variable.woff2", "wOF2");
        assertBinary("/kitchensink/img/kitchensink-logo.webp", "RIFF");
        assertBinary("/kitchensink/img/kitchensink-duck.webp", "RIFF");
        assertBinary("/kitchensink/img/kitchen-banner.webp", "RIFF");
    }

    @Test
    void spriteGivesEveryNavigationEntryItsOwnIconAndTheGalleryListsThem() throws Exception {
        String sprite = get("/kitchensink/icons/sprite.svg").body();
        String gallery = get("/ui-gallery").body();
        java.util.regex.Matcher symbols = java.util.regex.Pattern
                .compile("<symbol id=\"([^\"]+)\"[^>]*>(.*?)</symbol>").matcher(sprite);
        java.util.Map<String, String> bodies = new java.util.HashMap<>();
        while (symbols.find()) {
            assertEquals(null, bodies.put(symbols.group(1), symbols.group(2)), "duplicate id " + symbols.group(1));
        }
        assertEquals(bodies.size(), new java.util.HashSet<>(bodies.values()).size(), "two icons share a drawing");

        // One icon per section 5 entry, including Manufacturing, Quality, Service and Reports.
        String[] entries = {"dashboard", "tasks", "crm", "catalog", "pricing", "quotations", "sales-orders",
                "orders", "subscriptions", "inventory", "procurement", "fulfillment", "manufacturing", "quality",
                "service", "receivables", "payables", "ledger", "treasury", "assets", "workforce", "projects",
                "risk", "workflow", "reports", "settings", "personas", "entity", "audit", "about"};
        assertEquals(entries.length, new java.util.HashSet<>(java.util.Arrays.asList(entries)).size());
        for (String id : entries) {
            assertTrue(bodies.containsKey(id), "sprite symbol " + id);
            assertTrue(gallery.contains("sprite.svg#" + id + "\""), "gallery lists " + id);
        }
        java.util.regex.Matcher used = java.util.regex.Pattern.compile("sprite\\.svg#([\\w-]+)").matcher(gallery);
        while (used.find()) {
            assertTrue(bodies.containsKey(used.group(1)), "gallery references missing symbol " + used.group(1));
        }
        assertTrue(gallery.contains("ks-icon-tile"));
        assertTrue(gallery.contains("Icon set"));
        assertTrue(gallery.contains("Shared components II") && gallery.contains("Example order stages"), gallery);
        assertTrue(gallery.contains("Completed") && gallery.contains("Current") && gallery.contains("Pending")
                && gallery.contains("Blocked"), gallery);
        assertTrue(gallery.contains("EUR 72,300.00") && gallery.contains("EUR 15,183.00")
                && gallery.contains("EUR 87,483.00"), gallery);
        assertTrue(gallery.contains("aria-describedby=\"gallery-reference-help gallery-reference-errors\"")
                && gallery.contains("href=\"#gallery-amount\""), gallery);
        assertTrue(gallery.contains("data-bs-target=\"#sc2-example-modal\"")
                && gallery.contains("data-bs-target=\"#sc2-example-drawer\""), gallery);
        assertTrue(gallery.contains("role=\"tablist\"") && gallery.contains("aria-labelledby=\"sc2-activity-tab\"")
                && gallery.contains("href=\"/about\""), gallery);
        assertTrue(gallery.contains("class=\"ks-product-card\"") && gallery.contains("Availability not connected"), gallery);
    }

    private void assertBinary(String path, String magic) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path).toURL().openConnection();
        try {
            assertEquals(200, connection.getResponseCode(), path);
            byte[] bytes = connection.getInputStream().readAllBytes();
            assertTrue(bytes.length > 1000, path);
            assertEquals(magic, new String(bytes, 0, 4, StandardCharsets.ISO_8859_1), path);
        } finally {
            connection.disconnect();
        }
    }

    private Response get(String path) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path).toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestProperty("Accept", "text/html");
        try {
            int status = connection.getResponseCode();
            var input = status < 400 ? connection.getInputStream() : connection.getErrorStream();
            String body = input == null ? "" : new String(input.readAllBytes(), StandardCharsets.UTF_8);
            return new Response(status, connection.getContentType() == null ? "" : connection.getContentType(), body);
        } finally {
            connection.disconnect();
        }
    }

    private void assertErrorPage(String path, int expectedStatus, String title) throws Exception {
        Response response = get(path);

        assertEquals(expectedStatus, response.statusCode(), path);
        assertTrue(response.contentType().contains("text/html"), path);
        assertTrue(response.body().contains(title), path);
        assertTrue(response.body().contains("Return to dashboard"), path);
        assertTrue(response.body().contains("Skip to main content"), path);
        assertTrue(response.body().contains("ks-app-shell"), path);
        assertTrue(response.body().contains(path) && response.body().contains("HTTP " + expectedStatus), path);
        assertFalse(response.body().contains("aria-current=\"page\""), path);
        assertTrue(response.body().contains("AI-generated educational example for design patterns exercises."), path);
        assertFalse(response.body().contains("Whitelabel Error Page"), path);
        assertFalse(response.body().contains("java.lang."), path);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class UiErrorTestConfiguration {
        @Bean
        UiErrorTestController uiErrorTestController() {
            return new UiErrorTestController();
        }
    }

    @RestController
    static class UiErrorTestController {
        @GetMapping("/__test/ui-errors/conflict")
        void conflict() {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "sensitive conflict detail");
        }

        @GetMapping("/__test/ui-errors/failure")
        void failure() {
            throw new IllegalStateException("sensitive failure detail");
        }
    }

    private record Response(int statusCode, String contentType, String body) {}
}
