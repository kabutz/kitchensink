// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies the reporting and demo-data pages use the shared shell and preserve demo-data access behavior. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:shell_template_migration_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ShellTemplateMigrationWebTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void migratedPagesRenderInTheSharedShellWithTheirRegisteredEntryCurrent() throws Exception {
        MockHttpSession session = adminSession();
        String[][] pages = {
                {"/reporting/project-margin", "reporting", "Project margin estimates"},
                {"/reporting/financial-dashboard", "reporting", "Financial dashboard statements"},
                {"/reporting/inventory-aging", "reporting", "Inventory aging"},
                {"/reporting/overdue-balances", "reporting", "Overdue receivables and payables"},
                {"/demo-data", "demo-data", "Everything But the Kitchen Sink Ltd"}
        };

        for (String[] page : pages) {
            MvcResult result = mockMvc.perform(get(page[0]).session(session))
                    .andExpect(status().isOk())
                    .andReturn();
            String html = result.getResponse().getContentAsString();
            ShellContext shell = shell(result);

            assertTrue(html.contains("ks-app-shell"), page[0]);
            assertTrue(html.contains(page[2]), page[0]);
            assertNotNull(shell, page[0]);
            assertNotNull(shell.activeEntry(), page[0]);
            assertEquals(page[1], shell.activeEntry().id(), page[0]);
            if ("demo-data".equals(page[1])) {
                assertTrue(html.contains("href=\"/demo-data\""));
                assertTrue(html.contains("aria-current=\"page\""));
                assertTrue(shell.navigation().stream().anyMatch(entry -> entry.id().equals("demo-data")));
            }
        }
    }

    @Test
    void viewerCannotSeeDemoDataNavigationAndDirectRequestRemainsForbidden() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "viewer");

        MvcResult result = mockMvc.perform(get("/demo-data").session(session))
                .andExpect(status().isForbidden())
                .andReturn();
        String html = result.getResponse().getContentAsString();

        assertFalse(html.contains("href=\"/demo-data\""));
        assertFalse(html.contains("No navigation entry owns normal page route"));
        assertFalse(html.contains("Something went wrong"));
    }

    private static ShellContext shell(MvcResult result) {
        assertNotNull(result.getModelAndView());
        return (ShellContext) result.getModelAndView().getModel().get("shell");
    }

    private static MockHttpSession adminSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        return session;
    }
}