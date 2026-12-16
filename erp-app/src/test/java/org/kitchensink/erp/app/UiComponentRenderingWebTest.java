// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies shared Thymeleaf fragments through their rendered HTML. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:ui_component_rendering_test;DB_CLOSE_DELAY=-1"
})
class UiComponentRenderingWebTest {
    @LocalServerPort
    int port;

    @Test
    void sharedFragmentsEscapeTextAndRenderEmptyAndPaginationBoundaries() throws Exception {
        Response response = get("/__test/ui-components");

        assertEquals(200, response.statusCode());

        String emptyErrors = section(response.body(), "empty-errors");
        assertFalse(emptyErrors.contains("ks-field-errors"));

        String fieldErrors = section(response.body(), "field-errors");
        assertTrue(fieldErrors.contains("id=\"line-item-errors\""));
        assertTrue(fieldErrors.contains("aria-live=\"polite\""));
        assertTrue(fieldErrors.contains("&lt;script&gt;invalid&lt;/script&gt;"));
        assertTrue(fieldErrors.contains("Quantity &amp; unit are required"));
        assertFalse(fieldErrors.contains("<script>"));

        String emptyPagination = section(response.body(), "empty-pagination");
        assertFalse(emptyPagination.contains("ks-pagination"));

        String firstPage = section(response.body(), "first-page");
        assertTrue(firstPage.contains("Page 1 of 3"));
        assertFalse(firstPage.contains("Previous page"));
        assertTrue(firstPage.contains("Next page"));
        assertTrue(firstPage.contains("href=\"/items?page=2&amp;status=OPEN\""));
        assertTrue(firstPage.contains("Showing &lt;first&gt; &amp; current results"));

        String middlePage = section(response.body(), "middle-page");
        assertTrue(middlePage.contains("Page 2 of 3"));
        assertTrue(middlePage.contains("Previous page"));
        assertTrue(middlePage.contains("Next page"));
        assertTrue(middlePage.contains("href=\"/items?page=2&amp;status=OPEN\""));

        String terminalPage = section(response.body(), "terminal-page");
        assertTrue(terminalPage.contains("Page 3 of 3"));
        assertTrue(terminalPage.contains("Previous page"));
        assertFalse(terminalPage.contains("Next page"));
        assertTrue(terminalPage.contains("href=\"/items?page=2&amp;status=OPEN\""));

        String statusBadges = section(response.body(), "status-badges");
        assertTrue(statusBadges.contains("ks-status-success"));
        assertTrue(statusBadges.contains("ks-status-warning"));
        assertTrue(statusBadges.contains("ks-status-danger"));
        assertTrue(statusBadges.contains("ks-status-info"));
        assertTrue(statusBadges.contains("ks-status-neutral"));
        assertTrue(statusBadges.contains("&lt;script&gt;unknown&lt;/script&gt;"));
        assertFalse(statusBadges.contains("<script>"));
        assertFalse(statusBadges.contains("ks-status-unsafe"));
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
            return new Response(status, body);
        } finally {
            connection.disconnect();
        }
    }

    private String section(String html, String id) {
        String openingTag = "<section id=\"" + id + "\">";
        int start = html.indexOf(openingTag);
        assertTrue(start >= 0, "Missing section " + id);
        int end = html.indexOf("</section>", start);
        assertTrue(end > start, "Unclosed section " + id);
        return html.substring(start, end);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ComponentTestConfiguration {
        @Bean
        ComponentTestController componentTestController() {
            return new ComponentTestController();
        }
    }

    @Controller
    static class ComponentTestController {
        @GetMapping("/__test/ui-components")
        String components(Model model) {
            model.addAttribute("emptyErrors", List.of());
            model.addAttribute("lineItemErrors", List.of("<script>invalid</script>", "Quantity & unit are required"));
            model.addAttribute("firstNextUrl", "/items?page=2&status=OPEN");
            model.addAttribute("lastPreviousUrl", "/items?page=2&status=OPEN");
            model.addAttribute("firstRangeText", "Showing <first> & current results");
            model.addAttribute("lastRangeText", "Showing final results");
            model.addAttribute("unsafeStatusLabel", "<script>unknown</script>");
            return "app/ui-component-rendering-test";
        }
    }

    private record Response(int statusCode, String body) {}
}