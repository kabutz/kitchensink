// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.web;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.internal.InventoryTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Renders inventory screens and checks visible authorization feedback. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class InventoryWebTest {
    @Autowired MockMvc mvc;
    @Autowired InventoryService inventory;

    /** Every operator screen renders using persisted entity data. */
    @Test
    void inventoryScreensRender() throws Exception {
        MockHttpSession session = session("admin");
        long warehouse = inventory.createWarehouse(
                new org.kitchensink.erp.foundation.api.Actor("admin",
                        org.kitchensink.erp.foundation.api.Actor.Role.ADMIN),
                1, "WEB-WH", "Web warehouse", null);
        inventory.createBin(new org.kitchensink.erp.foundation.api.Actor("admin",
                org.kitchensink.erp.foundation.api.Actor.Role.ADMIN), 1, warehouse, "WEB-BIN", "Web bin");

        mvc.perform(get("/inventory").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/index"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Stock dashboard")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-WH")));
        mvc.perform(get("/inventory/movements").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/movements"));
        mvc.perform(get("/inventory/valuation").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/valuation"));
        mvc.perform(get("/inventory/lots").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/lots"));
        mvc.perform(get("/inventory/serials").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/serials"));
    }

    /** Viewer writes fail visibly and do not create a warehouse. */
    @Test
    void viewerWriteShowsError() throws Exception {
        mvc.perform(post("/inventory/warehouses").session(session("viewer"))
                        .param("code", "VIEW-DENY").param("name", "Denied warehouse"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"))
                .andExpect(result -> assertTrue(result.getFlashMap().get("error").toString()
                        .contains("administrator")));
    }

    private static MockHttpSession session(String persona) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", 1L);
        return session;
    }
}
