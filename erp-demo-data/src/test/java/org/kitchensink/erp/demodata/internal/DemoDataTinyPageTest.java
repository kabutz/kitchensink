// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.foundation.api.Actor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Normal-build page flow on the test-only TINY size: permissions, size choices, load and completed manifest. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-tiny-page;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
                + "classpath:META-INF/kitchensink/demodata/db/migration",
        "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true"})
@AutoConfigureMockMvc
class DemoDataTinyPageTest {
    @Autowired MockMvc mvc;
    @Autowired DemoDataService demo;

    /** The page never offers TINY, but the service accepts it in tests and the page then shows the manifest. */
    @Test
    void pageLoadsTinyAndShowsManifest() throws Exception {
        mvc.perform(get("/demo-data")).andExpect(status().isForbidden());
        String empty = mvc.perform(get("/demo-data").sessionAttr("persona", "admin")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(empty.contains("Small (default)") && empty.contains("Load fictional demo data"));
        assertFalse(empty.contains("TINY"));
        mvc.perform(post("/demo-data").sessionAttr("persona", "admin").param("profile", "TINY")
                .param("endDate", "2026-01-01")).andExpect(status().is3xxRedirection());
        var run = demo.current(new Actor("admin", Actor.Role.ADMIN)).orElseThrow();
        assertEquals(66, run.skus());
        String done = mvc.perform(get("/demo-data").sessionAttr("persona", "admin")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ");
        assertTrue(done.contains("26 guided scenarios") && done.contains("Reserved sink demand"), done);
        assertTrue(done.contains("Only a balanced opening cash-in-hand/equity journal is posted")
                && done.contains("stock differs from its ledger account")
                && done.contains("profit has no cost of sales"), done);
    }
}
