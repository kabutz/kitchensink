// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies quotation pipeline and cancellation form rendering, actions and entity-scoped missing-document handling. */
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
@AutoConfigureMockMvc
class QuotationControllerTest {
    @LocalServerPort private int port;
    @Autowired private MockMvc mockMvc;
    @Autowired private QuotationService quotations;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;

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

    /** QT-012: The admin detail form records an immediate cancellation; Viewer remains read-only. */
    @Test
    void adminCanCancelDraftQuotation() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        long customerId = crm.createAccount(admin, 1, "QT-MVC-CANCEL-CUSTOMER", "MVC cancellation customer",
                AccountType.ORGANIZATION, null, "QT-MVC-CANCEL-CUSTOMER", null);
        catalog.createFamily(admin, 1, "QT-MVC-CANCEL-FAMILY", "MVC cancellation products");
        catalog.createCategory(admin, 1, "QT-MVC-CANCEL-CATEGORY", "MVC cancellation category", null);
        catalog.createUnit(admin, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(admin, 1, "QT-MVC-CANCEL-SKU", "MVC cancellation SKU",
                "QT-MVC-CANCEL-FAMILY", "QT-MVC-CANCEL-CATEGORY", "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, Map.of());
        catalog.changeLifecycle(admin, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(admin, 1, "QT-MVC-CANCEL-BOOK", "MVC cancellation book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(admin, 1, priceBookId, skuId, new BigDecimal("25.00"), "STANDARD");
        pricing.changePriceBookStatus(admin, 1, priceBookId, PricingStatus.ACTIVE);
        long quoteId = quotations.createQuote(admin, 1, "QT-MVC-CANCEL-QUOTE", customerId,
                LocalDate.now().plusDays(2), priceBookId, "DE", "BASE",
                List.of(new QuotationLineRequest("BASE", "Standard", skuId, BigDecimal.ONE,
                        "EA", false, 14, new BigDecimal("5.00"))));
        MockHttpSession adminSession = new MockHttpSession();
        adminSession.setAttribute("persona", "admin");

        String adminPage = mockMvc.perform(get("/quotations/{id}", quoteId).session(adminSession))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String viewerPage = mockMvc.perform(get("/quotations/{id}", quoteId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(adminPage.contains("Cancel quotation"));
        assertFalse(viewerPage.contains("Cancel quotation"));

        mockMvc.perform(post("/quotations/{id}/cancel", quoteId).session(adminSession)
                        .param("reason", "Customer withdrew from draft"))
                .andExpect(status().is3xxRedirection());

        assertEquals(QuotationStatus.CANCELLED, quotations.quote(admin, 1, quoteId).status());
        assertTrue(quotations.history(admin, 1, quoteId).stream()
                .anyMatch(event -> event.status() == QuotationStatus.CANCELLED
                        && event.note().contains("Customer withdrew from draft")));
    }

    private HttpURLConnection connection(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path)
                .toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
