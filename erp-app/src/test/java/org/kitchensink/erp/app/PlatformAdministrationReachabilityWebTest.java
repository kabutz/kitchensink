// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies rendered persona, organization-unit and Service RMA actions reach their HTTP handlers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:platform_administration_reachability_test;DB_CLOSE_DELAY=-1"
})
class PlatformAdministrationReachabilityWebTest {
    private static final Pattern CSRF_TOKEN = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @LocalServerPort
    int port;

    /** Administrator controls post successfully; search actions render results and retain role/entity boundaries. */
    @Test
    void renderedAdministrationActionsReachPersonaAndUnitRoutes() throws Exception {
        Response viewerDashboard = get("/", null);
        assertEquals(200, viewerDashboard.statusCode(), viewerDashboard.body());
        assertNotNull(viewerDashboard.cookie());
        Response selectedAdmin = post("/persona", viewerDashboard.cookie(),
                form(csrfToken(viewerDashboard.body()), "persona", "admin"));
        assertEquals(302, selectedAdmin.statusCode(), selectedAdmin.body());

        Response adminDashboard = get("/", selectedAdmin.cookie());
        assertEquals(200, adminDashboard.statusCode(), adminDashboard.body());
        assertTrue(adminDashboard.body().contains("href=\"/personas/search\""));
        assertTrue(adminDashboard.body().contains("href=\"/units/search\""));
        assertTrue(adminDashboard.body().contains("action=\"/personas\""));
        assertTrue(adminDashboard.body().contains("action=\"/units\""));

        Response createdPersona = post("/personas", adminDashboard.cookie(),
                form(csrfToken(adminDashboard.body()), "id", "reachability-persona",
                        "name", "Reachable persona", "role", "VIEWER"));
        assertEquals(302, createdPersona.statusCode(), createdPersona.body());
        Response dashboardAfterPersona = get("/", createdPersona.cookie());
        assertEquals(200, dashboardAfterPersona.statusCode(), dashboardAfterPersona.body());
        assertTrue(dashboardAfterPersona.body().contains("Reachable persona (reachability-persona, VIEWER)"));

        Response createdUnit = post("/units", dashboardAfterPersona.cookie(),
                form(csrfToken(dashboardAfterPersona.body()), "code", "WEB-REACH-UNIT", "name", "Reachable unit"));
        assertEquals(302, createdUnit.statusCode(), createdUnit.body());

        Response personaSearch = get("/personas/search?text=reachability-persona&status=ALL&page=0",
                createdUnit.cookie());
        assertEquals(200, personaSearch.statusCode(), personaSearch.body());
        assertTrue(personaSearch.body().contains("action=\"/personas/search\""));
        assertTrue(personaSearch.body().contains("Reachable persona (reachability-persona, VIEWER) ACTIVE"));

        Response unitSearch = get("/units/search?text=WEB-REACH-UNIT&status=ALL&page=0", createdUnit.cookie());
        assertEquals(200, unitSearch.statusCode(), unitSearch.body());
        assertTrue(unitSearch.body().contains("action=\"/units/search\""));
        assertTrue(unitSearch.body().contains("WEB-REACH-UNIT - Reachable unit"));
        assertTrue(unitSearch.body().contains("action=\"/units/move\""));

        Response dashboardBeforeViewer = get("/", createdUnit.cookie());
        Response selectedViewer = post("/persona", dashboardBeforeViewer.cookie(),
                form(csrfToken(dashboardBeforeViewer.body()), "persona", "viewer"));
        assertEquals(302, selectedViewer.statusCode(), selectedViewer.body());
        Response deniedPersonaSearch = get("/personas/search", selectedViewer.cookie());
        assertEquals(403, deniedPersonaSearch.statusCode());
        Response viewerUnitSearch = get("/units/search?text=WEB-REACH-UNIT&status=ALL&page=0",
                selectedViewer.cookie());
        assertEquals(200, viewerUnitSearch.statusCode(), viewerUnitSearch.body());
        assertTrue(viewerUnitSearch.body().contains("WEB-REACH-UNIT - Reachable unit"));
        assertFalse(viewerUnitSearch.body().contains("action=\"/units\""));
    }

    /** Service RMA forms render the global CSRF token and reject missing or invalid tokens. */
    @Test
    void serviceRmaFormRetainsCanonicalApplicationCsrfProtection() throws Exception {
        Response dashboard = get("/", null);
        assertEquals(200, dashboard.statusCode(), dashboard.body());
        Response selectedAdmin = post("/persona", dashboard.cookie(),
                form(csrfToken(dashboard.body()), "persona", "admin"));
        assertEquals(302, selectedAdmin.statusCode(), selectedAdmin.body());

        Response rmaPage = get("/service/rmas", selectedAdmin.cookie());
        assertEquals(200, rmaPage.statusCode(), rmaPage.body());
        assertTrue(rmaPage.body().contains("Open a return request"));
        String csrfToken = csrfToken(rmaPage.body());
        Response denied = post("/service/rmas", selectedAdmin.cookie(),
                "requestKey=csrf-check&reference=RMA-CSRF-CHECK&ticketId=999999"
                        + "&reason=CSRF+check&priceEvidenceReference=PRICE-CSRF"
                        + "&laborHours=1&laborHourlyCharge=1");
        assertEquals(403, denied.statusCode(), denied.body());
        Response invalid = post("/service/rmas", selectedAdmin.cookie(), form("invalid-token",
                "requestKey", "csrf-invalid-check", "reference", "RMA-CSRF-INVALID", "ticketId", "999999",
                "reason", "Invalid CSRF check", "priceEvidenceReference", "PRICE-CSRF",
                "laborHours", "1", "laborHourlyCharge", "1"));
        assertEquals(403, invalid.statusCode(), invalid.body());

        Response accepted = post("/service/rmas", selectedAdmin.cookie(), form(csrfToken,
                "requestKey", "csrf-check", "reference", "RMA-CSRF-CHECK", "ticketId", "999999",
                "reason", "CSRF check", "priceEvidenceReference", "PRICE-CSRF",
                "laborHours", "1", "laborHourlyCharge", "1"));
        assertEquals(302, accepted.statusCode(), accepted.body());
    }

    /** Performs a GET using the test server's local address. */
    private Response get(String path, String cookie) throws Exception {
        return request(path, "GET", cookie, null);
    }

    /** Submits an URL-encoded form using the session and CSRF token rendered by the page. */
    private Response post(String path, String cookie, String body) throws Exception {
        return request(path, "POST", cookie, body);
    }

    private Response request(String path, String method, String cookie, String body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod(method);
        connection.setRequestProperty("Accept", "text/html");
        if (cookie != null) {
            connection.setRequestProperty("Cookie", cookie);
        }
        if (body != null) {
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            connection.setDoOutput(true);
            try (var output = connection.getOutputStream()) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        try {
            int status = connection.getResponseCode();
            var input = status < 400 ? connection.getInputStream() : connection.getErrorStream();
            String responseBody = input == null ? "" : new String(input.readAllBytes(), StandardCharsets.UTF_8);
            String setCookie = connection.getHeaderField("Set-Cookie");
            String nextCookie = setCookie == null ? cookie : setCookie.split(";", 2)[0];
            return new Response(status, responseBody, nextCookie);
        } finally {
            connection.disconnect();
        }
    }

    private static String csrfToken(String html) {
        Matcher token = CSRF_TOKEN.matcher(html);
        assertTrue(token.find(), "Rendered page did not contain a CSRF token");
        return token.group(1);
    }

    private static String form(String csrfToken, String... parameters) {
        StringJoiner body = new StringJoiner("&");
        for (int i = 0; i < parameters.length; i += 2) {
            body.add(encode(parameters[i]) + "=" + encode(parameters[i + 1]));
        }
        body.add("_csrf=" + encode(csrfToken));
        return body.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private record Response(int statusCode, String body, String cookie) {
    }
}