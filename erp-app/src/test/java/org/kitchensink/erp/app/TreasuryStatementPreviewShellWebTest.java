// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Verifies Treasury CSV preview uses the application shell interceptor on its POST route. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:treasury_statement_preview_shell_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class TreasuryStatementPreviewShellWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Pattern CSRF_INPUT = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");
    private static final Pattern ACTIVE_TREASURY_LINK = Pattern.compile(
            "(?s)<a\\b(?=[^>]*href=\"/treasury\")(?=[^>]*aria-current=\"page\")[^>]*>.*?"
                    + "<span class=\"ks-nav-label\">Treasury</span>.*?</a>");

    @Autowired private MockMvc mockMvc;
    @Autowired private TreasuryService treasury;

    @Test
    void statementCsvPreviewRendersInsideTreasuryShell() throws Exception {
        long bankAccountId = treasury.createBankAccount(ADMIN, 1L, "SHELL-PREVIEW",
                "Shell preview account", "EUR", "SIM-SHELL-PREVIEW");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "viewer");

        MvcResult treasuryPage = mockMvc.perform(get("/treasury").session(session))
                .andExpect(status().isOk())
                .andReturn();
        Matcher csrfToken = CSRF_INPUT.matcher(treasuryPage.getResponse().getContentAsString());
        assertTrue(csrfToken.find(), "Treasury page should render a CSRF token");

        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2024-06-01,2024-06-01,10.00,EUR,Customer,WEB-PAY,EXT-SHELL-PREVIEW
                """;
        String preview = mockMvc.perform(post("/treasury/statements/preview").session(session)
                        .param("_csrf", csrfToken.group(1))
                        .param("bankAccountId", Long.toString(bankAccountId))
                        .param("statementReference", "SHELL-STMT-1")
                        .param("statementDate", "2024-06-01")
                        .param("openingBalance", "0.00")
                        .param("closingBalance", "10.00")
                        .param("csvContent", csv)
                        .param("sourceKey", "shell-stmt-preview"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(preview.contains("class=\"ks-app-shell\""));
        assertTrue(ACTIVE_TREASURY_LINK.matcher(preview).find(),
                "Treasury should be the current shell navigation item");
        assertTrue(preview.contains("Statement CSV preview"));
    }
}