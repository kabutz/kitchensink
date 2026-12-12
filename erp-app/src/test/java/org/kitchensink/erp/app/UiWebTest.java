// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.net.URI;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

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
        assertTrue(response.body().contains("Not available"));
        assertTrue(response.body().contains("No reporting data is available"));
        assertFalse(response.body().contains("12,846,320"));
        assertFalse(response.body().contains("Storefront unavailable"));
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
    void galleryMarksItsSampleContentAsEducationalExamples() throws Exception {
        Response response = get("/ui-gallery");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("EDUCATIONAL EXAMPLES ONLY"));
        assertTrue(response.body().contains("View example chart values"));
        assertTrue(response.body().contains("Buttons are disabled here"));
    }

    @Test
    void featurePagesUseTheSharedBrandAndLocalTheme() throws Exception {
        Response response = get("/crm/accounts");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("KitchenSink <strong>ERP</strong>"));
        assertTrue(response.body().contains("/kitchensink/css/ks-module-pages.css"));
        assertTrue(response.body().contains("aria-label=\"Main navigation\""));
        assertTrue(response.body().contains("/crm/accounts"));
    }

    @Test
    void localThemeAndBrandAssetsAreServed() throws Exception {
        Response css = get("/kitchensink/css/ks-theme.css");
        Response moduleCss = get("/kitchensink/css/ks-module-pages.css");
        Response logo = get("/kitchensink/img/kitchensink-mark.svg");

        assertEquals(200, css.statusCode());
        assertTrue(css.contentType().contains("text/css"));
        assertTrue(css.body().contains("--ks-bg: #0b1220"));
        assertFalse(css.body().contains("https://"));
        assertEquals(200, moduleCss.statusCode());
        assertTrue(moduleCss.contentType().contains("text/css"));
        assertTrue(moduleCss.body().contains(".ks-module-header"));
        assertEquals(200, logo.statusCode());
        assertTrue(logo.contentType().contains("image/svg+xml"));
        assertTrue(logo.body().contains("<svg"));
    }

    private Response get(String path) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path).toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try {
            int status = connection.getResponseCode();
            var input = status < 400 ? connection.getInputStream() : connection.getErrorStream();
            String body = input == null ? "" : new String(input.readAllBytes(), StandardCharsets.UTF_8);
            return new Response(status, connection.getContentType() == null ? "" : connection.getContentType(), body);
        } finally {
            connection.disconnect();
        }
    }

    private record Response(int statusCode, String contentType, String body) {}
}
