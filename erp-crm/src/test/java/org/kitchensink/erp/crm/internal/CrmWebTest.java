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
