// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Verifies operator workbench pages render through MVC and Thymeleaf. */
@SpringBootTest(classes = FulfillmentTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:fulfillment_mvc;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FulfillmentControllerTest {
    @LocalServerPort private int port;

    /** Renders the warehouse board and returns appropriate errors for invalid filters and documents. */
    @Test
    void rendersWorkBenchAndValidatesSearchAndDetailRoutes() throws Exception {
        HttpURLConnection response = connection("/fulfillment");
        assertEquals(200, response.getResponseCode());
        String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains("Skip to main content"));
        assertTrue(page.contains("Warehouse fulfillment"));
        assertTrue(page.contains("Pick wave"));
        assertTrue(page.contains("Approved returns and quarantine receipts"));
        assertEquals(400, connection("/fulfillment?page=-1").getResponseCode());
        assertEquals(404, connection("/fulfillment/waves/999999").getResponseCode());
        assertEquals(404, connection("/fulfillment/shipments/999999").getResponseCode());
        assertEquals(400, connection("/fulfillment/packing-slips/999999").getResponseCode());
        assertEquals(404, connection("/fulfillment/returns/999999").getResponseCode());
    }

    private HttpURLConnection connection(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
