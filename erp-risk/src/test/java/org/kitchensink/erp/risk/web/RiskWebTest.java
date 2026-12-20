// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.internal.RiskTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises risk screens and one administrator write with PRG. */
@SpringBootTest(classes = RiskTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:risk_web;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/risk/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class RiskWebTest {
    @Autowired MockMvc mvc;
    @Autowired RiskService risk;

    /** Renders risk home/FX/obsolete and posts a risk item create with redirect. */
    @Test
    void rendersRiskWorkbenchAndCreatesItem() throws Exception {
        mvc.perform(get("/risk").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(containsString("Risk")))
                .andExpect(content().string(containsString("illustrative")))
                .andExpect(content().string(containsString("FX sensitivity")))
                .andExpect(content().string(containsString("Obsolete inventory")));
        mvc.perform(get("/risk/concentration").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supplier concentration")));
        mvc.perform(get("/risk/fx").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FX sensitivity")));
        mvc.perform(get("/risk/obsolete").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Obsolete inventory")));
        mvc.perform(post("/risk/items").sessionAttr("persona", "admin")
                        .param("category", "CREDIT")
                        .param("title", "Web risk item")
                        .param("description", "Created from web test")
                        .param("inherentLikelihood", "40")
                        .param("inherentImpact", "50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/risk/items/*"));
        mvc.perform(get("/risk").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Web risk item")));
    }

    /** Exercises the approval forms and saved comparison creation/history/detail routes. */
    @Test
    void mitigationApprovalAndScenarioComparisonRoutesWork() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        LocalDate date = LocalDate.of(2030, 6, 15);
        long itemId = risk.createRiskItem(admin, 1, "OPS", "Web approval item", "Control review", 40, 50);
        risk.submitRiskItem(admin, 1, itemId);
        risk.approveRiskItem(admin, 1, itemId, "Approved for mitigation");
        long mitigationId = risk.createMitigation(admin, 1, itemId, "Review controls",
                "Review the control evidence", "admin", date.plusDays(5));

        mvc.perform(get("/risk/items/" + itemId).sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Request approval")));
        mvc.perform(post("/risk/mitigations/" + mitigationId + "/request-approval")
                        .sessionAttr("persona", "admin").param("riskItemId", Long.toString(itemId))
                        .param("note", "Review plan"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/risk/items/*"));
        mvc.perform(get("/risk/items/" + itemId).sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PENDING")));
        mvc.perform(post("/risk/mitigations/" + mitigationId + "/reject")
                        .sessionAttr("persona", "admin").param("riskItemId", Long.toString(itemId))
                        .param("reason", "Add an end date"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/risk/items/" + itemId).sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("REJECTED")));
        mvc.perform(post("/risk/mitigations/" + mitigationId + "/request-approval")
                        .sessionAttr("persona", "admin").param("riskItemId", Long.toString(itemId))
                        .param("note", "Updated plan"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/risk/mitigations/" + mitigationId + "/approve")
                        .sessionAttr("persona", "admin").param("riskItemId", Long.toString(itemId))
                        .param("note", "Approved"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/risk/mitigations/" + mitigationId + "/complete")
                        .sessionAttr("persona", "admin").param("riskItemId", Long.toString(itemId))
                        .param("evidenceNote", "Evidence attached"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/risk/items/" + itemId).sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("COMPLETED")));

        risk.configureWeights(admin, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
        long firstIncident = risk.createIncident(admin, 1, null, "Web baseline incident",
                "Baseline snapshot", 20, date);
        var baseline = risk.runStress(admin, 1, "WEB-CMP-BASE", date,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        risk.closeIncident(admin, 1, firstIncident);
        long secondIncident = risk.createIncident(admin, 1, null, "Web compared incident",
                "Compared snapshot", 50, date);
        var compared = risk.runStress(admin, 1, "WEB-CMP-COMPARED", date,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        mvc.perform(get("/risk/scenarios").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Compare saved scenarios")))
                .andExpect(content().string(containsString("Choose baseline")));
        mvc.perform(post("/risk/scenarios/compare").sessionAttr("persona", "admin")
                        .param("baselineScenarioId", Long.toString(baseline.id()))
                        .param("comparedScenarioId", Long.toString(compared.id())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/risk/scenario-comparisons/*"));
        mvc.perform(get("/risk/scenario-comparisons").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WEB-CMP-BASE")))
                .andExpect(content().string(containsString("WEB-CMP-COMPARED")));
        long comparisonId = risk.searchScenarioComparisons(admin, 1, "WEB-CMP", 0, 10)
                .entries().getFirst().id();
        mvc.perform(get("/risk/scenario-comparisons/" + comparisonId).sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("30.0000")))
                .andExpect(content().string(containsString("INCIDENT")));
        mvc.perform(post("/risk/scenarios/compare").sessionAttr("persona", "viewer")
                        .param("baselineScenarioId", Long.toString(baseline.id()))
                        .param("comparedScenarioId", Long.toString(compared.id())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/risk"));
        risk.closeIncident(admin, 1, secondIncident);
    }
}
