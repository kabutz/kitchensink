// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.web;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.catalog.internal.CatalogTestApplication;
import org.kitchensink.erp.foundation.api.Actor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Renders catalog templates and exercises the local command routes with selected personas. */
@SpringBootTest(classes = CatalogTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:catalog_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(CatalogTestCsrfAdvice.class)
class CatalogWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired MockMvc mvc;
    @Autowired CatalogService catalog;
    @Autowired JdbcTemplate jdbc;

    /** Checks rendered product, SKU, comparison, publication, channel and import pages. */
    @Test
    void catalogScreensRenderFromPersistedData() throws Exception {
        MockHttpSession session = adminSession();
        mvc.perform(get("/catalog").session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/index"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Product catalog")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("webjars/bootstrap")));
        mvc.perform(get("/catalog/publications").session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/publications"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("New draft catalog")));
        mvc.perform(get("/catalog/import").session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/import"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Validate only")));
        mvc.perform(get("/catalog/convert").session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/convert"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Unit conversion")));

        long familyId = catalog.createFamily(ADMIN, 1, "WEB-FAMILY", "Web Product Family");
        long categoryId = catalog.createCategory(ADMIN, 1, "WEB-CAT", "Web Products", null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        catalog.createAttributeDefinition(ADMIN, 1, familyId, "COLOR", "Color", true, "RED,BLUE");
        long first = catalog.createProduct(ADMIN, 1, "WEB-1", "Web Pump", "WEB-FAMILY", "WEB-CAT",
                "EA", TrackingPolicy.BULK, BigDecimal.ONE, new BigDecimal("2"), BigDecimal.TEN,
                BigDecimal.ONE, "", Map.of("COLOR", "RED"));
        long second = catalog.createProduct(ADMIN, 1, "WEB-2", "Web Valve", "WEB-FAMILY", "WEB-CAT",
                "EA", TrackingPolicy.BULK, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, "", Map.of("COLOR", "BLUE"));
        mvc.perform(get("/catalog/sku/{id}", first).session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/sku"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Add product variant")));
        mvc.perform(get("/catalog/compare").param("ids", first + "," + second).session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/compare"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Product comparison")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("COLOR")));

        catalog.changeLifecycle(ADMIN, 1, first, org.kitchensink.erp.catalog.api.CatalogLifecycle.ACTIVE);
        long publication = catalog.createPublication(ADMIN, 1, "WEB-PUB", "Web Catalog", CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publication, first);
        mvc.perform(get("/catalog/publications/{id}", publication).session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/publication"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Web Catalog")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-1")));
        catalog.changePublicationStatus(ADMIN, 1, publication,
                org.kitchensink.erp.catalog.api.PublicationStatus.ACTIVE);
        mvc.perform(get("/catalog/channel").param("channel", "B2C").session(session))
                .andExpect(status().isOk()).andExpect(view().name("catalog/channel"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-1")));
        mvc.perform(get("/catalog/convert").param("quantity", "2.5").param("fromCode", "EA")
                        .param("toCode", "EA").session(session))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("2.5 EA = 2.500000 EA")));
        assertEquals(categoryId, catalog.categories(new Actor("viewer", Actor.Role.VIEWER), 1)
                .stream().filter(category -> category.code().equals("WEB-CAT")).findFirst().orElseThrow().id());
    }

    /** Confirms a viewer write is rejected with a visible redirect error and does not persist. */
    @Test
    void viewerCannotCreateCatalogMasterRecords() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "viewer");
        session.setAttribute("entityId", 1L);
        mvc.perform(post("/catalog/families").session(session).param("code", "VIEWER-FAMILY")
                        .param("name", "Denied family"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM catalog_family WHERE entity_id = 1 AND code = 'VIEWER-FAMILY'",
                Integer.class));
    }

    private static MockHttpSession adminSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        return session;
    }
}
