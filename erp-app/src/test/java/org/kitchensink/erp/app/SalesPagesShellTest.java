// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Verifies Sales pages render in the integrated shell with one active module navigation item. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_pages_shell_test;DB_CLOSE_DELAY=-1"
})
class SalesPagesShellTest {
    @LocalServerPort
    int port;

    /** Checks list and entry routes retain the Sales Orders navigation context. */
    @Test
    void salesListAndEntryPagesHaveOneCurrentNavigationEntry() throws Exception {
        for (String path : new String[] {"/sales", "/sales/new", "/sales/backlog", "/sales/holds",
                "/sales/returns", "/sales/commissions", "/sales/billing"}) {
            HttpURLConnection response = connection(path);
            assertEquals(200, response.getResponseCode(), path);
            String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            String navigation = primaryNavigation(page, path);
            assertEquals(1, count(navigation, "aria-current=\"page\""), path);
            assertCurrentSalesLink(navigation, path);
        }
    }

    private HttpURLConnection connection(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }

    private String primaryNavigation(String page, String path) {
        int start = page.indexOf("<nav class=\"ks-primary-nav\"");
        assertTrue(start >= 0, "primary navigation should render for " + path);
        int end = page.indexOf("</nav>", start);
        assertTrue(end > start, "primary navigation should close for " + path);
        return page.substring(start, end);
    }

    private void assertCurrentSalesLink(String navigation, String path) {
        int href = navigation.indexOf("href=\"/sales\"");
        assertTrue(href >= 0, "Sales Orders link should render for " + path);
        int start = navigation.lastIndexOf("<a ", href);
        int end = navigation.indexOf('>', href);
        assertTrue(start >= 0 && end > href, "Sales Orders link should be complete for " + path);
        assertTrue(navigation.substring(start, end).contains("aria-current=\"page\""),
                "Sales Orders should be the active navigation item for " + path);
    }

    private long count(String value, String token) {
        return Pattern.compile(Pattern.quote(token)).matcher(value).results().count();
    }
}