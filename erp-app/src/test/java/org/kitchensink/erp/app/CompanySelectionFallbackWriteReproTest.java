// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Deliberately reproduces a shell POST writing under the default after an invalid selection fallback. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:company_selection_fallback_write_repro_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class CompanySelectionFallbackWriteReproTest {
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final long INVALID_ENTITY_ID = Long.MAX_VALUE;

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void invalidSelectionOnShellPostDoesNotWriteToDefaultCompany() throws Exception {
        int worksheetsBefore = worksheetCountForDefaultEntity();
        MockHttpSession session = session(1L);
        MvcResult page = mockMvc.perform(get("/accounting/consolidation").session(session))
                .andExpect(status().isOk())
                .andReturn();
        CsrfToken csrfToken = (CsrfToken) page.getRequest().getAttribute(CsrfToken.class.getName());
        assertNotNull(csrfToken, "The shell page should expose a valid CSRF token");
        session.setAttribute("entityId", INVALID_ENTITY_ID);

        MvcResult result = mockMvc.perform(post("/accounting/consolidation")
                        .session(session)
                        .param(csrfToken.getParameterName(), csrfToken.getToken())
                        .param("entityIds", "1")
                        .param("groupCurrency", "EUR")
                        .param("asOf", DATE.toString()))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertAll("the stale selection must not be changed into a write against entity 1",
                () -> assertEquals("/accounting/consolidation", result.getResponse().getRedirectedUrl()),
                () -> assertEquals(INVALID_ENTITY_ID, session.getAttribute("entityId")),
                () -> assertEquals(worksheetsBefore, worksheetCountForDefaultEntity()));
    }

    private int worksheetCountForDefaultEntity() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_consolidation_worksheet WHERE owner_entity_id = 1",
                Integer.class);
    }

    private static MockHttpSession session(long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", entityId);
        return session;
    }
}