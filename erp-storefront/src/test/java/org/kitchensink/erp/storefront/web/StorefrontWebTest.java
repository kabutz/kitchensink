// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.web;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.storefront.internal.StorefrontTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Checks that storefront catalog and checkout history render through MVC. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class StorefrontWebTest {
    @Autowired private MockMvc mvc;

    @Test
    void catalogAndCheckoutHistoryRenderForViewer() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "viewer");
        session.setAttribute("entityId", 1L);

        mvc.perform(get("/storefront").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("storefront/index"))
                .andExpect(content().string(containsString("Online Store")))
                .andExpect(content().string(containsString("All families")))
                .andExpect(content().string(containsString("All categories")))
                .andExpect(content().string(containsString("No active B2C products match this search")));
        mvc.perform(get("/storefront/orders").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("storefront/orders"))
                .andExpect(content().string(containsString("Checkout history")))
                .andExpect(content().string(containsString("No checkout simulations have been recorded")));
        mvc.perform(get("/storefront?text=&page=-1").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/storefront?familyCode=.").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/storefront/orders?page=1001").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/storefront/products/999999").session(session))
                .andExpect(status().isNotFound());
        mvc.perform(get("/storefront/checkout?priceBookId=1&countryCode=DE").session(session))
                .andExpect(status().isBadRequest());
    }
}
