// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Verifies quotation pipeline rendering and entity-scoped missing-document handling. */
@SpringBootTest(classes = QuotationTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:quotations_mvc;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class QuotationControllerTest {
    @LocalServerPort private int port;

    /** Renders the quote pipeline through the viewer persona without exposing write actions. */
    @Test
    void rendersPipelineForViewerAndValidatesSearchPage() throws Exception {
        HttpURLConnection response = connection("/quotations");
        assertEquals(200, response.getResponseCode());
        String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains("Quote pipeline"));
        assertTrue(page.contains("No matching quotations."));
        assertTrue(!page.contains("Build quotation"));
        assertEquals(400, connection("/quotations?page=-1").getResponseCode());
    }

    /** Returns not-found for a missing quote rather than exposing another entity's rows. */
    @Test
    void missingQuoteReturnsNotFound() throws Exception {
        assertEquals(404, connection("/quotations/999999").getResponseCode());
    }

    private HttpURLConnection connection(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
