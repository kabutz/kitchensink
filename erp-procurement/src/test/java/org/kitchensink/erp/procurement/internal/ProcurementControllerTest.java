// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/** Renders procurement search screens and validates independent lifecycle filters. */
@SpringBootTest(classes = ProcurementTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:procurement_mvc;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProcurementControllerTest {
    @LocalServerPort private int port;

    @Test
    void rendersIndependentDocumentStatusFilters() throws Exception {
        HttpURLConnection response = connection("/procurement?requisitionStatus=SUBMITTED"
                + "&rfqStatus=OPEN&orderStatus=ACKNOWLEDGED");
        assertEquals(200, response.getResponseCode());
        String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains("Skip to main content"));
        assertTrue(page.contains("Requisition status"));
        assertTrue(page.contains("RFQ status"));
        assertTrue(page.contains("Purchase-order status"));
    }

    @Test
    void rejectsStatusThatDoesNotBelongToPurchaseOrderLifecycle() throws Exception {
        assertEquals(400, connection("/procurement?orderStatus=OPEN").getResponseCode());
    }

    @Test
    void detailRoutesReturnNotFoundForMissingDocuments() throws Exception {
        assertEquals(404, connection("/procurement/orders/999999").getResponseCode());
    }

    private HttpURLConnection connection(String path) throws Exception {
        var connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
