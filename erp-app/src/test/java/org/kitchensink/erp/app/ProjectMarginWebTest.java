// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Verifies the production app composes the owner API for project margin HTML, print, and CSV. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:project_margin_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ProjectMarginWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();
    private static final AtomicInteger REFERENCE_SEQUENCE = new AtomicInteger();

    @Autowired MockMvc mockMvc;
    @Autowired PlatformService platform;
    @Autowired CrmService crm;
    @Autowired ProjectsService projects;

    /** Runs the report in the application with an actual, zero-cost Projects record. */
    @Test
    void rendersActualProjectEstimateThroughAllRepresentations() throws Exception {
        LegalEntity entity = createEntity("EUR");
        String customerReference = reference("CUS-WEB");
        long customerId = crm.createAccount(ADMIN, entity.id(), customerReference,
                "Customer web project", AccountType.ORGANIZATION, null, customerReference + "-ID", null);
        String projectReference = reference("PRJ-WEB");
        String projectName = "=SUM(1,1), <script>alert(1)</script>";
        projects.createProject(ADMIN, entity.id(), projectReference, projectName, customerId,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31),
                new BigDecimal("2000.00"), "reporting-web-project:" + projectReference);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", entity.id());

        String page = mockMvc.perform(get("/reporting/project-margin")
                        .session(session).param("status", "ACTIVE").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/project-margin"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/project-margin.csv")
                        .session(session).param("status", "ACTIVE").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/project-margin/print")
                        .session(session).param("status", "ACTIVE").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/project-margin-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains(projectReference));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertTrue(page.contains("2000.00"));
        assertTrue(page.contains("0.00"));
        assertTrue(page.contains("not accounting profit"));
        assertTrue(csv.contains("CURRENCY_TOTAL"));
        assertTrue(csv.contains("\"'=SUM(1,1), <script>alert(1)</script>\""));
        assertTrue(csv.contains("2000.00"));
        assertTrue(print.contains(projectReference));
        assertTrue(print.contains("2000.00"));
        assertTrue(print.contains("not accounting profit"));
    }

    /** Creates a legal entity with its own currency context. */
    private LegalEntity createEntity(String currency) {
        String code = "PMWEB-" + currency + "-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Project margin web " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(candidate -> candidate.code().equals(code))
                .findFirst().orElseThrow();
    }

    /** Generates readable test references. */
    private static String reference(String prefix) {
        return prefix + "-" + REFERENCE_SEQUENCE.incrementAndGet();
    }
}