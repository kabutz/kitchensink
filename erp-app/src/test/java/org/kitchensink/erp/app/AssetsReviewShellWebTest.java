// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetActionReview;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies Asset review POST routes render through the application shell interceptor. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_review_shell_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class AssetsReviewShellWebTest {
    private static final LocalDate REVIEW_DATE = LocalDate.of(2028, 2, 1);
    private static final BigDecimal PROCEEDS = new BigDecimal("700.00");
    private static final BigDecimal CARRYING_VALUE = new BigDecimal("600.00");
    private static final Asset ASSET = new Asset(42L, 1L, "SHELL-ASSET-42", 7L, "SHELL-SKU-42",
            "Fictional equipment", "", "SHELL-ACQUISITION-42", REVIEW_DATE.minusYears(1),
            REVIEW_DATE.minusYears(1), new BigDecimal("1000.00"), new BigDecimal("100.00"), 12,
            DepreciationMethod.STRAIGHT_LINE, null, "EUR", null, AssetStatus.IN_SERVICE,
            AssetLedgerStatus.NOT_POSTED, null, null, null, Instant.parse("2027-02-01T00:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssetService assets;

    @Test
    void transferAndDisposalReviewsRenderWithAssetsNavigationCurrent() throws Exception {
        when(assets.reviewTransfer(any(Actor.class), eq(1L), eq(ASSET.id()), isNull(), eq(REVIEW_DATE)))
                .thenReturn(new AssetActionReview(ASSET, 1L, null));
        when(assets.reviewDisposal(any(Actor.class), eq(1L), eq(ASSET.id()), eq(REVIEW_DATE), eq(PROCEEDS)))
                .thenReturn(new AssetActionReview(ASSET, 2L, CARRYING_VALUE));

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        MvcResult dashboard = mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andReturn();
        CsrfToken csrf = (CsrfToken) dashboard.getRequest().getAttribute(CsrfToken.class.getName());
        assertNotNull(csrf);

        MvcResult transfer = mockMvc.perform(post("/assets/{assetId}/transfers", ASSET.id())
                        .session(session)
                        .param("transferredOn", REVIEW_DATE.toString())
                        .param("reason", "Fictional transfer review")
                        .param("idempotencyKey", "shell-transfer-review")
                        .param(csrf.getParameterName(), csrf.getToken()))
                .andExpect(status().isOk())
                .andReturn();
        assertReviewPage(transfer, "Transfer review");

        MvcResult disposal = mockMvc.perform(post("/assets/{assetId}/disposals", ASSET.id())
                        .session(session)
                        .param("disposedOn", REVIEW_DATE.toString())
                        .param("proceeds", PROCEEDS.toPlainString())
                        .param("reference", "SHELL-DISPOSAL-42")
                        .param("reason", "Fictional disposal review")
                        .param("idempotencyKey", "shell-disposal-review")
                        .param(csrf.getParameterName(), csrf.getToken()))
                .andExpect(status().isOk())
                .andReturn();
        assertReviewPage(disposal, "Disposal review");
    }

    private static void assertReviewPage(MvcResult result, String reviewTitle) throws Exception {
        assertNotNull(result.getModelAndView());
        ShellContext shell = (ShellContext) result.getModelAndView().getModel().get("shell");
        assertNotNull(shell);
        assertNotNull(shell.activeEntry());
        assertEquals("assets", shell.activeEntry().id());
        assertEquals("assets", shell.currentModule());
        String html = result.getResponse().getContentAsString();
        assertTrue(html.contains(reviewTitle));
        assertTrue(html.contains("aria-current=\"page\""));
    }
}