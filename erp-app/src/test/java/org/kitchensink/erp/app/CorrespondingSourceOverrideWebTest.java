// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies that a deployment-specific corresponding-source URL replaces the repository default. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:corresponding_source_override_test;DB_CLOSE_DELAY=-1",
        "erp.license.corresponding-source-url=https://example.org/source/deployment-7"
})
class CorrespondingSourceOverrideWebTest {
    @LocalServerPort
    int port;

    @Test
    void deploymentOverrideWinsOverRepositoryDefault() throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) URI.create("http://127.0.0.1:" + port + "/about").toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestProperty("Accept", "text/html");
        try {
            assertEquals(200, connection.getResponseCode());
            String body = new String(connection.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(body.contains(
                    "<a href=\"https://example.org/source/deployment-7\">Corresponding source for this deployment</a>"));
            assertFalse(body.contains(
                    "<a href=\"https://github.com/kabutz/kitchensink\">Corresponding source for this deployment</a>"));
            assertFalse(body.contains("has not been configured"));
            assertTrue(body.contains("<a href=\"https://github.com/kabutz/kitchensink\">Upstream project</a>"));
        } finally {
            connection.disconnect();
        }
    }
}
