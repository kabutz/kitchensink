// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Exercises CRM page rendering and every currently implemented HTTP command. */
@SpringBootTest(classes = CrmTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/crm/db/migration",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/"
})
@AutoConfigureMockMvc
class CrmWebTest {
    private static final Pattern ACCOUNT_PATH = Pattern.compile("/crm/accounts/(\\d+)");
    @Autowired MockMvc mvc;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** Renders the directory and performs account, contact, address and merge actions through HTTP. */
    @Test
    @Transactional
    void accountPagesAndCommands() throws Exception {
        MockHttpSession session = session("admin", 1L);
        mvc.perform(get("/crm/accounts").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("crm/accounts"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Create account")));

        long parentId = createAccount(session, "WEB-PARENT", "Example Kitchens", "");
        long sourceId = createAccount(session, "WEB-SOURCE", "Example Kitchens", "parentAccountId=" + parentId);
        long targetId = createAccount(session, "WEB-TARGET", "Example Kitchens", "");

        mvc.perform(post("/crm/accounts/rename").session(session).param("id", Long.toString(sourceId))
                        .param("name", "Example Kitchens North"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/crm/accounts/" + sourceId));
        mvc.perform(post("/crm/accounts/parent").session(session).param("id", Long.toString(sourceId))
                        .param("parentAccountId", ""))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/crm/accounts/parent").session(session).param("id", Long.toString(sourceId))
                        .param("parentAccountId", "not-an-id"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        mvc.perform(post("/crm/accounts/credit").session(session).param("id", Long.toString(sourceId))
                        .param("status", "APPROVED"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/crm/accounts/credit").session(session).param("id", Long.toString(sourceId))
                        .param("status", "ON_HOLD"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/crm/accounts/credit").session(session).param("id", Long.toString(sourceId))
                        .param("status", "UNASSESSED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/crm/accounts/consent").session(session).param("id", Long.toString(sourceId))
                        .param("allowed", "true"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/crm/contacts/create").session(session).param("accountId", Long.toString(sourceId))
                        .param("name", "Morgan Example").param("title", "Buyer")
                        .param("email", "morgan@example.invalid").param("phone", "000-000-0100"))
                .andExpect(status().is3xxRedirection());
        long contactId = jdbcContactId(sourceId);
        mvc.perform(post("/crm/contacts/update").session(session).param("accountId", Long.toString(sourceId))
                        .param("contactId", Long.toString(contactId)).param("name", "Morgan Example")
                        .param("title", "Purchasing").param("email", "morgan@example.invalid").param("phone", "000-000-0101"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/crm/contacts/consent").session(session).param("accountId", Long.toString(sourceId))
                        .param("contactId", Long.toString(contactId)).param("allowed", "true"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/crm/addresses/create").session(session).param("accountId", Long.toString(sourceId))
                        .param("type", "BILLING").param("line1", "1 Example Street").param("city", "London")
                        .param("postalCode", "N1 1AA").param("countryCode", "GB"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/crm/addresses/update").session(session).param("accountId", Long.toString(sourceId))
                        .param("addressId", "1").param("type", "BILLING").param("line1", "2 Example Street")
                        .param("city", "London").param("postalCode", "N1 1AA").param("countryCode", "GB"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/accounts/" + sourceId).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("crm/account"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Address history (1 prior revisions)")));

        mvc.perform(get("/crm/accounts/merge-preview").session(session)
                        .param("sourceId", Long.toString(sourceId)).param("targetId", Long.toString(targetId)))
                .andExpect(status().isOk())
                .andExpect(view().name("crm/merge-preview"));
        mvc.perform(post("/crm/accounts/merge").session(session).param("sourceId", Long.toString(sourceId))
                        .param("targetId", Long.toString(targetId)).param("confirm", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/crm/accounts/merge").session(session).param("sourceId", Long.toString(sourceId))
                        .param("targetId", Long.toString(targetId)).param("confirm", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/crm/accounts/" + targetId));
        mvc.perform(get("/crm/accounts/" + sourceId).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Merged into")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Account ID " + targetId)));
        mvc.perform(get("/crm/accounts").session(session).param("text", "WEB-SOURCE"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Merged into account " + targetId)));
    }

    /** Renders the workflow screens and exercises their local lifecycle commands through HTTP. */
    @Test
    @Transactional
    void workflowPagesAndCommands() throws Exception {
        MockHttpSession admin = session("admin", 1L);
        mvc.perform(get("/crm/leads").session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/leads"));
        mvc.perform(post("/crm/leads/create").session(admin)
                        .param("reference", "WEB-LEAD").param("name", "Jordan Example")
                        .param("accountType", "PERSON").param("email", "jordan@example.invalid"))
                .andExpect(status().is3xxRedirection()).andReturn();
        long leadId = jdbc.queryForObject("SELECT id FROM crm_lead WHERE reference = 'WEB-LEAD'", Long.class);
        mvc.perform(get("/crm/leads/" + leadId).session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/lead"));
        mvc.perform(post("/crm/leads/convert").session(admin).param("id", Long.toString(leadId)))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/crm/leads/qualify").session(admin).param("id", Long.toString(leadId))
                        .param("qualified", "true"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/leads/" + leadId + "/convert").session(admin))
                .andExpect(status().isOk()).andExpect(view().name("crm/lead-convert"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Customer identifier")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("LEAD-" + leadId)));
        MvcResult conversion = mvc.perform(post("/crm/leads/convert").session(admin)
                        .param("id", Long.toString(leadId)).param("confirm", "true"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        long convertedAccountId = jdbc.queryForObject(
                "SELECT converted_account_id FROM crm_lead WHERE id = ?", Long.class, leadId);
        assertEquals("/crm/accounts/" + convertedAccountId, conversion.getResponse().getRedirectedUrl());
        assertEquals("LEAD-" + leadId, jdbc.queryForObject(
                "SELECT customer_identifier FROM crm_account WHERE entity_id = 1 AND id = ?",
                String.class, convertedAccountId));

        long accountId = createAccount(admin, "WEB-WORKFLOW", "Workflow Account", "");
        mvc.perform(post("/crm/accounts/consent").session(admin).param("id", Long.toString(accountId))
                        .param("allowed", "true"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/opportunities").session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/opportunities"));
        mvc.perform(post("/crm/opportunities/create").session(admin).param("accountId", Long.toString(accountId))
                        .param("reference", "WEB-OPP").param("name", "Local installation")
                        .param("estimatedValue", "123.45").param("expectedCloseDate", "2027-06-30"))
                .andExpect(status().is3xxRedirection());
        long opportunityId = jdbc.queryForObject(
                "SELECT id FROM crm_opportunity WHERE reference = 'WEB-OPP'", Long.class);
        mvc.perform(post("/crm/opportunities/amend").session(admin).param("id", Long.toString(opportunityId))
                        .param("estimatedValue", "135.50").param("expectedCloseDate", "2027-07-31"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        mvc.perform(post("/crm/opportunities/stage").session(admin).param("id", Long.toString(opportunityId))
                        .param("stage", "QUALIFICATION"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/opportunities").session(admin).param("text", "WEB-OPP"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PROSPECTING -&gt; QUALIFICATION")));

        mvc.perform(get("/crm/activities").session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/activities"));
        mvc.perform(post("/crm/activities/create").session(admin).param("accountId", Long.toString(accountId))
                        .param("type", "FOLLOW_UP").param("subject", "Confirm installation")
                        .param("dueDate", "2027-06-01"))
                .andExpect(status().is3xxRedirection());
        long activityId = jdbc.queryForObject(
                "SELECT id FROM crm_activity WHERE subject = 'Confirm installation'", Long.class);
        mvc.perform(post("/crm/activities/complete").session(admin).param("id", Long.toString(activityId)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/activities").session(admin).param("text", "Confirm installation"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("OPEN -&gt; COMPLETED")));

        mvc.perform(get("/crm/territories").session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/territories"));
        mvc.perform(post("/crm/territories/create").session(admin)
                        .param("reference", "WEB-TERRITORY").param("name", "Web Territory"))
                .andExpect(status().is3xxRedirection());
        long territoryId = jdbc.queryForObject(
                "SELECT id FROM crm_territory WHERE reference = 'WEB-TERRITORY'", Long.class);
        mvc.perform(post("/crm/accounts/territory").session(admin).param("accountId", Long.toString(accountId))
                        .param("territoryId", Long.toString(territoryId)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/crm/territories/status").session(admin).param("id", Long.toString(territoryId))
                        .param("active", "false"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/territories").session(admin).param("text", "WEB-TERRITORY"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ACTIVE -&gt; INACTIVE")));

        mvc.perform(get("/crm/campaigns").session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/campaigns"));
        mvc.perform(post("/crm/campaigns/create").session(admin).param("reference", "WEB-CAMPAIGN")
                        .param("name", "Local consent review").param("targetType", "ORGANIZATION"))
                .andExpect(status().is3xxRedirection());
        long campaignId = jdbc.queryForObject(
                "SELECT id FROM crm_campaign WHERE reference = 'WEB-CAMPAIGN'", Long.class);
        mvc.perform(get("/crm/campaigns/" + campaignId).session(admin)).andExpect(status().isOk())
                .andExpect(view().name("crm/campaign"));
        mvc.perform(post("/crm/campaigns/activate").session(admin).param("id", Long.toString(campaignId)))
                .andExpect(status().is3xxRedirection());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_campaign_member "
                + "WHERE campaign_id = ? AND account_id = ?", Integer.class, campaignId, accountId));
        mvc.perform(post("/crm/campaigns/close").session(admin).param("id", Long.toString(campaignId)))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/crm/accounts/notes").session(admin).param("accountId", Long.toString(accountId))
                        .param("text", "HTTP note"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/crm/accounts/" + accountId).session(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("HTTP note")));
        mvc.perform(get("/crm/opportunities").session(session("viewer", 1L)))
                .andExpect(status().isOk());
        mvc.perform(post("/crm/activities/create").session(session("viewer", 1L))
                        .param("accountId", Long.toString(accountId)).param("type", "NOTE").param("subject", "Denied"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
    }

    /** Keeps the populated accounts table named and its horizontal scroll region keyboard-focusable. */
    @Test
    @Transactional
    void populatedAccountsTableIsNamedAndItsScrollRegionIsKeyboardFocusable() throws Exception {
        MockHttpSession admin = session("admin", 1L);
        createAccount(admin, "WEB-ACCESSIBLE", "Accessible Account", "");

        String html = mvc.perform(get("/crm/accounts").session(admin))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertTrue(html.contains("<caption class=\"visually-hidden\">CRM accounts</caption>"),
                "the accounts table should have an accessible name");
        assertTrue(html.contains("class=\"table-responsive\" tabindex=\"0\" role=\"region\" "
                        + "aria-label=\"Scrollable CRM accounts\""),
                "the accounts table scroll region should be named and keyboard-focusable");
    }

    /** Maps invalid requests and prevents unauthorized writes and cross-entity reads. */
    @Test
    @Transactional
    void roleEntityAndInputFailures() throws Exception {
        MockHttpSession admin = session("admin", 1L);
        long accountId = createAccount(admin, "WEB-SECURE", "Secure Account", "");
        MockHttpSession viewer = session("viewer", 1L);
        mvc.perform(get("/crm/accounts").session(viewer))
                .andExpect(status().isOk())
                .andExpect(view().name("crm/accounts"));
        mvc.perform(post("/crm/accounts/credit").session(viewer).param("id", Long.toString(accountId))
                        .param("status", "APPROVED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/crm/accounts/create").session(viewer).param("reference", "WEB-DENIED")
                        .param("name", "Denied").param("type", "PERSON"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        mvc.perform(get("/crm/accounts?page=-1").session(viewer)).andExpect(status().isBadRequest());
        mvc.perform(get("/crm/accounts/" + accountId).session(viewer)).andExpect(status().isOk());
        mvc.perform(get("/crm/accounts/99999").session(viewer)).andExpect(status().isNotFound());
        mvc.perform(get("/crm/accounts/merge-preview").session(viewer).param("sourceId", "99999").param("targetId", "1"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/crm/accounts/create").session(admin).param("reference", "WEB-BAD")
                        .param("name", " ").param("type", "ORGANIZATION"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        platform.createLegalEntity(new Actor("admin", Actor.Role.ADMIN), "CRM-WEB-OTHER", "Other CRM", "EUR");
        long otherId = platform.legalEntities(new Actor("admin", Actor.Role.ADMIN)).stream()
                .filter(entity -> entity.code().equals("CRM-WEB-OTHER")).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(new Actor("admin", Actor.Role.ADMIN), otherId, false);
        MockHttpSession deniedEntity = session("viewer", otherId);
        mvc.perform(get("/crm/accounts").session(deniedEntity)).andExpect(status().isForbidden());
        mvc.perform(get("/crm/accounts/" + accountId).session(deniedEntity))
                .andExpect(status().isForbidden());
        mvc.perform(get("/crm/accounts/merge-preview").session(deniedEntity)
                        .param("sourceId", Long.toString(accountId)).param("targetId", Long.toString(accountId)))
                .andExpect(status().isForbidden());

        MockHttpSession invalidPersona = session("inactive-persona", 1L);
        mvc.perform(get("/crm/accounts").session(invalidPersona)).andExpect(status().isBadRequest());
    }

    private long createAccount(MockHttpSession session, String reference, String name, String extra) throws Exception {
        var request = post("/crm/accounts/create").session(session).param("reference", reference)
                .param("name", name).param("type", "ORGANIZATION");
        if (!extra.isEmpty()) {
            String[] pair = extra.split("=", 2);
            request.param(pair[0], pair[1]);
        }
        MvcResult result = mvc.perform(request).andExpect(status().is3xxRedirection()).andReturn();
        Matcher matcher = ACCOUNT_PATH.matcher(result.getResponse().getRedirectedUrl());
        assertTrue(matcher.matches());
        return Long.parseLong(matcher.group(1));
    }

    private long jdbcContactId(long accountId) {
        return jdbc.queryForObject("SELECT id FROM crm_contact WHERE account_id = ?", Long.class, accountId);
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}
