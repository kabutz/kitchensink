// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Verifies the shared persona and entity controls from every available module landing page. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:shell_context_switching_across_modules;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ShellContextSwitchingAcrossModulePagesTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final Set<String> MODULES = Set.of(
            "accounting", "assets", "catalog", "crm", "demo-data", "fulfillment", "inventory",
            "manufacturing", "payables", "platform", "pricing", "procurement", "projects", "quotations",
            "receivables", "reporting", "risk", "sales", "service", "storefront", "subscriptions",
            "treasury", "workforce");
    private static final String RESTRICTED_MARKER = "QA1196-PRIVATE";

    @Autowired MockMvc mockMvc;
    @Autowired PlatformService platform;
    @Autowired CrmService crm;
    @Autowired List<ModuleNavigationContributor> contributors;

    @Test
    void everyModuleLandingPageSwitchesEntityAndPersonaWithoutShowingRevokedEntityData() throws Exception {
        long restrictedEntityId = createRestrictedEntityWithSentinelAccount();
        NavigationRegistry registry = new NavigationRegistry(contributors);
        List<NavigationEntry> entries = registry.navigationEntries(ADMIN);
        Set<String> modulesToVisit = new HashSet<>(MODULES);
        if (entries.stream().anyMatch(entry -> entry.moduleId().equals("workflow")
                && entry.availability() == NavigationAvailability.AVAILABLE)) {
            modulesToVisit.add("workflow");
        }

        int visited = 0;
        for (String moduleId : modulesToVisit.stream().sorted().toList()) {
            NavigationEntry entry = entries.stream()
                    .filter(candidate -> candidate.moduleId().equals(moduleId))
                    .filter(candidate -> candidate.availability() == NavigationAvailability.AVAILABLE)
                    .filter(candidate -> !candidate.id().equals("dashboard"))
                    .findFirst().orElseThrow(() -> new AssertionError("No landing page for " + moduleId));
            verifyContextSwitchFrom(entry.href(), restrictedEntityId);
            visited++;
        }
        assertEquals(modulesToVisit.size(), visited);
    }

    private long createRestrictedEntityWithSentinelAccount() {
        String entityCode = "QA1196-PRIV-ENT";
        platform.createLegalEntity(ADMIN, entityCode, "Restricted QA context fixture", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        crm.createAccount(ADMIN, entityId, RESTRICTED_MARKER + "-ACCOUNT", "Restricted QA context account",
                AccountType.ORGANIZATION, null, null, null);
        return entityId;
    }

    private void verifyContextSwitchFrom(String route, long restrictedEntityId) throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);

        MvcResult initialPage = mockMvc.perform(get(route).param("page", "0").session(session)).andReturn();
        String initialHtml = initialPage.getResponse().getContentAsString();
        assertEquals(200, initialPage.getResponse().getStatus(), route + "\n" + initialHtml);
        assertTrue(initialHtml.contains("ks-app-shell"), route);
        assertTrue(initialHtml.contains("action=\"/persona\""), route + " persona switcher missing");
        assertTrue(initialHtml.contains("action=\"/entity/select\""), route + " entity switcher missing");
        assertEquals(1L, shell(initialPage, route).selectedEntity().id(), route);

        mockMvc.perform(post("/entity/select").session(session)
                        .param("_csrf", csrf(initialHtml)).param("id", Long.toString(restrictedEntityId)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is3xxRedirection());
        assertEquals(restrictedEntityId, session.getAttribute("entityId"), route);

        MvcResult selectedEntityPage = mockMvc.perform(get(route).param("page", "0").session(session)).andReturn();
        String selectedEntityHtml = selectedEntityPage.getResponse().getContentAsString();
        assertEquals(200, selectedEntityPage.getResponse().getStatus(), route + "\n" + selectedEntityHtml);
        assertEquals(restrictedEntityId, shell(selectedEntityPage, route).selectedEntity().id(), route);
        if (route.equals("/crm/accounts")) {
            assertTrue(selectedEntityHtml.contains(RESTRICTED_MARKER), selectedEntityHtml);
        }
        mockMvc.perform(post("/persona").session(session)
                        .param("_csrf", csrf(selectedEntityHtml))
                        .param("persona", "viewer"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is3xxRedirection());

        MvcResult viewerPage = mockMvc.perform(get(route).param("page", "0").session(session)).andReturn();
        int status = viewerPage.getResponse().getStatus();
        assertTrue(status == 200 || status == 403, route + ": unexpected viewer response " + status);
        assertEquals("viewer", session.getAttribute("persona"), route);
        assertEquals(1L, session.getAttribute("entityId"), route);
        assertFalse(viewerPage.getResponse().getContentAsString().contains(RESTRICTED_MARKER), route);
        if (status == 200) {
            ShellContext viewerShell = shell(viewerPage, route);
            assertEquals("viewer", viewerShell.actor().id(), route);
            assertEquals(1L, viewerShell.selectedEntity().id(), route);
            assertFalse(viewerShell.entities().stream().anyMatch(entity -> entity.id() == restrictedEntityId), route);
        }
    }

    private static ShellContext shell(MvcResult result, String route) {
        assertNotNull(result.getModelAndView(), route);
        Object shell = result.getModelAndView().getModel().get("shell");
        assertNotNull(shell, route);
        return (ShellContext) shell;
    }

    private static String csrf(String html) {
        Matcher matcher = CSRF.matcher(html);
        assertTrue(matcher.find(), "CSRF token missing from module page");
        return matcher.group(1);
    }
}