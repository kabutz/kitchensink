// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Verifies Sales pages render through the HTTP and Thymeleaf stack. */
@SpringBootTest(classes = SalesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:sales_mvc;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SalesControllerTest {
    @LocalServerPort private int port;

    /** Renders the operator pages and rejects invalid sorting, paging and missing details. */
    @Test
    void rendersSalesQueuesAndValidatesRequests() throws Exception {
        HttpURLConnection response = connection("/sales");
        assertEquals(200, response.getResponseCode());
        String page = new String(response.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains("Sales orders"));
        assertTrue(page.contains("Sales order pipeline"));
        assertTrue(page.contains("New order"));
        HttpURLConnection newOrder = connection("/sales/new");
        assertEquals(200, newOrder.getResponseCode());
        String entryPage = new String(newOrder.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(entryPage.contains("Direct order draft"));
        assertTrue(entryPage.contains("Accepted quotation conversion"));
        assertEquals(200, connection("/sales/holds").getResponseCode());
        assertEquals(200, connection("/sales/backlog").getResponseCode());
        assertEquals(200, connection("/sales/returns").getResponseCode());
        assertEquals(200, connection("/sales/commissions").getResponseCode());
        assertEquals(200, connection("/sales/billing").getResponseCode());
        assertEquals(400, connection("/sales?page=-1").getResponseCode());
        assertEquals(400, connection("/sales?size=20").getResponseCode());
        assertEquals(400, connection("/sales?sort=created_at%20DESC").getResponseCode());
        assertEquals(404, connection("/sales/orders/999999").getResponseCode());
        assertEquals(404, connection("/sales/returns/999999").getResponseCode());
    }

    private HttpURLConnection connection(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
