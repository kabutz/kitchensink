// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Exercises the Assets operator workbench and explicit confirmation routes through MVC. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class AssetsWorkbenchMvcTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired
    private AssetService assets;
    @Autowired
    private CatalogService catalog;
    @Autowired
    private AccountingService accounting;
    @Autowired
    private PlatformService platform;
    @Autowired
    private MockMvc mvc;

    @Test
    void filtersAndPagersExposeOffPageAssetsAndSkusWithoutLosingFilters() throws Exception {
        long entityId = newEntity();
        String suffix = suffix();
        List<Long> skuIds = activeSkus(entityId, 101, suffix);
        String lastAssetReference = null;
        String lastSkuReference = "PAGE-SKU-100-" + suffix;
        for (int i = 0; i < 101; i++) {
            lastAssetReference = "PAGE-AST-%03d-%s".formatted(i, suffix);
            assets.registerAcquisition(ADMIN, entityId, lastAssetReference, skuIds.get(i), null,
                    reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("100.00"), BigDecimal.ZERO,
                    12, DepreciationMethod.STRAIGHT_LINE, null, null,
                    "page-acquisition-" + UUID.randomUUID());
        }
        String matchingActiveAsset = "PAGE-AST-ACTIVE-" + suffix;
        long activeAssetId = assets.registerAcquisition(ADMIN, entityId, matchingActiveAsset, skuIds.getFirst(), null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("100.00"), BigDecimal.ZERO,
                12, DepreciationMethod.STRAIGHT_LINE, null, null, "page-active-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, activeAssetId, LocalDate.of(2028, 1, 1), "Fictional page sentinel");
        String unfilteredAsset = "UNFILTERED-DRAFT-" + suffix;
        assets.registerAcquisition(ADMIN, entityId, unfilteredAsset, skuIds.getFirst(), null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("100.00"), BigDecimal.ZERO,
                12, DepreciationMethod.STRAIGHT_LINE, null, null, "page-unfiltered-" + UUID.randomUUID());

        MockHttpSession session = session(entityId);
        String firstPage = assetPage(session, 0, 0, "PAGE-AST", "PAGE-SKU");
        assertFalse(firstPage.contains(lastAssetReference));
        assertFalse(firstPage.contains(lastSkuReference));
        assertTrue(firstPage.contains("id=\"asset-next-page\""));
        assertTrue(firstPage.contains("id=\"sku-next-page\""));
        assertTrue(firstPage.contains("for=\"sku-search\""));
        assertTrue(firstPage.contains("for=\"asset-status\""));
        assertTrue(firstPage.contains("status=DRAFT"));
        assertTrue(firstPage.contains("page=1"));
        assertTrue(firstPage.contains("skuPage=1"));

        String lastAssetPage = followPageLink(firstPage, "asset-next-page", session);
        assertTrue(lastAssetPage.contains(lastAssetReference));
        assertFalse(lastAssetPage.contains(matchingActiveAsset));
        assertFalse(lastAssetPage.contains(unfilteredAsset));
        assertTrue(lastAssetPage.contains("value=\"PAGE-AST\""));
        assertTrue(lastAssetPage.contains("value=\"PAGE-SKU\""));
        assertTrue(lastAssetPage.contains("status=DRAFT"));
        assertTrue(lastAssetPage.contains("id=\"asset-previous-page\""));
        assertTrue(lastAssetPage.contains("id=\"sku-next-page\""));

        String lastPage = followPageLink(lastAssetPage, "sku-next-page", session);
        assertTrue(lastPage.contains(lastAssetReference));
        assertTrue(lastPage.contains(lastSkuReference));
        assertTrue(lastPage.contains("value=\"" + skuIds.getLast() + "\""));
        assertTrue(lastPage.contains("Asset page <span>2</span>"));
        assertTrue(lastPage.contains("End of matching assets"));
        assertTrue(lastPage.contains("End of matching SKUs"));
        assertTrue(lastPage.contains("id=\"asset-previous-page\""));
        assertTrue(lastPage.contains("id=\"sku-previous-page\""));
        assertFalse(lastPage.contains("id=\"asset-next-page\""));
        assertFalse(lastPage.contains("id=\"sku-next-page\""));

        String firstAssetLastSkuPage = followPageLink(lastPage, "asset-previous-page", session);
        assertFalse(firstAssetLastSkuPage.contains(lastAssetReference));
        assertTrue(firstAssetLastSkuPage.contains(lastSkuReference));
        String firstPageAgain = followPageLink(firstAssetLastSkuPage, "sku-previous-page", session);
        assertFalse(firstPageAgain.contains(lastAssetReference));
        assertFalse(firstPageAgain.contains(lastSkuReference));

        String empty = mvc.perform(get("/assets").session(session(entityId))
                        .param("q", "NO-SUCH-ASSET").param("status", AssetStatus.DRAFT.name())
                        .param("skuQ", "NO-SUCH-SKU"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(empty.contains("No assets match these filters."));
        assertTrue(empty.contains("No active Catalog SKUs match this search."));
        assertTrue(empty.contains("disabled"));
    }

    @Test
    void assetDetailsRenderHistoriesAndAllowOnlyAuthorizedImpairmentAcceptance() throws Exception {
        long entityId = newEntity();
        long otherEntity = newEntity();
        long currentCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Service Center");
        long targetCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Workshop");
        long assetId = activeAsset(entityId, currentCenter);
        long blankAssetId = activeAsset(entityId, null);
        long otherAssetId = activeAsset(otherEntity, null);
        String assetReference = assets.asset(ADMIN, entityId, assetId).reference();
        String blankAssetReference = assets.asset(ADMIN, entityId, blankAssetId).reference();
        String otherAssetReference = assets.asset(ADMIN, otherEntity, otherAssetId).reference();

        var december = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 12, 1), LocalDate.of(2028, 12, 31), "history-december-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, december.id());
        assets.transferAsset(ADMIN, entityId, assetId, targetCenter, LocalDate.of(2029, 1, 15),
                "Fictional workshop transfer", "history-transfer-" + UUID.randomUUID());
        assets.recordMaintenance(ADMIN, entityId, assetId, LocalDate.of(2029, 1, 20), "INSPECTION",
                "Fictional service record", "AP-MAINT-HISTORY", "history-maintenance-" + UUID.randomUUID());
        assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2029, 1, 1), new BigDecimal("100.00"),
                12, DepreciationMethod.STRAIGHT_LINE, null, "Fictional residual update",
                "history-revision-" + UUID.randomUUID());
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2029, 1, 1),
                new BigDecimal("100.00"), reference("IMP"), "Fictional damage <script>alert(1)</script>",
                "history-impairment-" + UUID.randomUUID());

        MockHttpSession adminSession = session(entityId);
        String page = mvc.perform(get("/assets").session(adminSession))
                .andExpect(status().isOk()).andExpect(view().name("assets/index"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("ks-app-shell"), page);
        assertTrue(page.contains("Impairment history"), page);
        assertTrue(page.contains("Estimate revision history"), page);
        assertTrue(page.contains("Transfer history"), page);
        assertTrue(page.contains("Maintenance history"), page);
        assertTrue(page.contains("2029-01-01"), page);
        assertTrue(page.contains("EUR 100.00"), page);
        assertTrue(page.contains("Fictional residual update"), page);
        assertTrue(page.contains("Fictional Service Center"), page);
        assertTrue(page.contains("Fictional Workshop"), page);
        assertTrue(page.contains("Fictional workshop transfer"), page);
        assertTrue(page.contains("AP-MAINT-HISTORY"), page);
        assertTrue(page.contains("Fictional service record"), page);
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"), page);
        assertFalse(page.contains("<script>alert(1)</script>"), page);
        assertTrue(page.contains(blankAssetReference));
        assertTrue(page.contains("No depreciation history."), page);
        assertTrue(page.contains("No impairment history."), page);
        assertTrue(page.contains("No estimate revision history."), page);
        assertTrue(page.contains("No transfer history."), page);
        assertTrue(page.contains("No maintenance history."), page);
        assertFalse(page.contains(otherAssetReference));
        assertTrue(page.contains("/assets/impairments/" + impairment.id() + "/approve"), page);
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());

        MockHttpSession viewerSession = session(entityId);
        viewerSession.setAttribute("persona", "viewer");
        String viewerPage = mvc.perform(get("/assets").session(viewerSession))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(viewerPage.contains(assetReference));
        assertFalse(viewerPage.contains("Impairment history"));
        mvc.perform(post("/assets/impairments/{id}/approve", impairment.id()).session(viewerSession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals("PREVIEW", assets.impairmentPreviews(ADMIN, entityId, assetId).getFirst().status().name());

        MockHttpSession otherEntitySession = session(otherEntity);
        mvc.perform(post("/assets/impairments/{id}/approve", impairment.id()).session(otherEntitySession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals("PREVIEW", assets.impairmentPreviews(ADMIN, entityId, assetId).getFirst().status().name());

        mvc.perform(post("/assets/impairments/{id}/approve", impairment.id()).session(adminSession))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/assets"))
                .andExpect(flash().attributeExists("message"));
        String acceptedPage = mvc.perform(get("/assets").session(adminSession))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(acceptedPage.contains("APPROVED_PREVIEW"), acceptedPage);
        assertFalse(acceptedPage.contains("/assets/impairments/" + impairment.id() + "/approve"), acceptedPage);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "history-january-" + UUID.randomUUID());
        assertEquals(new BigDecimal("100.00"), january.impairmentAmount());
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
    }

    @Test
    void transfersRequireReviewCanBeCancelledAndConfirmOnlyOnce() throws Exception {
        long entityId = newEntity();
        long otherEntity = newEntity();
        long currentCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Current test center");
        long targetCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Target test center");
        long assetId = activeAsset(entityId, currentCenter);
        MockHttpSession session = session(entityId);

        String review = reviewTransfer(assetId, targetCenter, session);
        assertTrue(review.contains("ks-app-shell"), review);
        assertTrue(review.contains("Transfer review"));
        assertTrue(review.contains("Current test center"));
        assertTrue(review.contains("Target test center"));
        assertTrue(review.contains("2029-01-10"));
        assertTrue(review.contains("does not create an Accounting journal or alter capitalization evidence"));
        assertFalse(review.contains("name=\"targetCostCenterId\""));
        assertTrue(assets.transfers(ADMIN, entityId, assetId).isEmpty());
        assertEquals(currentCenter, assets.asset(ADMIN, entityId, assetId).costCenterId());

        mvc.perform(post("/assets/cancel-review").session(session))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/assets"));
        assertTrue(assets.transfers(ADMIN, entityId, assetId).isEmpty());

        String wrongEntityReview = reviewTransfer(assetId, targetCenter, session);
        String wrongEntityToken = confirmationToken(wrongEntityReview);
        session.setAttribute("entityId", otherEntity);
        mvc.perform(post("/assets/confirm").session(session).param("confirmationToken", wrongEntityToken))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertTrue(assets.transfers(ADMIN, entityId, assetId).isEmpty());
        session.setAttribute("entityId", entityId);

        String roleReview = reviewTransfer(assetId, targetCenter, session);
        String wrongRoleToken = confirmationToken(roleReview);
        session.setAttribute("persona", "viewer");
        mvc.perform(post("/assets/confirm").session(session).param("confirmationToken", wrongRoleToken))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertTrue(assets.transfers(ADMIN, entityId, assetId).isEmpty());
        session.setAttribute("persona", "admin");
        assertTrue(roleReview.contains("Transfer review"));

        String confirmPage = reviewTransfer(assetId, targetCenter, session);
        String token = confirmationToken(confirmPage);
        assertTrue(confirmPage.contains("Confirm transfer"));
        mvc.perform(post("/assets/confirm").session(session).param("confirmationToken", token))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/assets"))
                .andExpect(flash().attributeExists("message"));
        mvc.perform(post("/assets/confirm").session(session).param("confirmationToken", token))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals(1, assets.transfers(ADMIN, entityId, assetId).size());
        assertEquals(targetCenter, assets.asset(ADMIN, entityId, assetId).costCenterId());
    }

    @Test
    void disposalReviewIsReadOnlyAndStaleConfirmationIsRejected() throws Exception {
        long entityId = newEntity();
        long assetId = activeAsset(entityId, null);
        var depreciation = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 12, 1), LocalDate.of(2028, 12, 31), "disposal-month-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
        MockHttpSession session = session(entityId);
        String disposalReference = reference("DSP");
        MvcResult result = mvc.perform(post("/assets/{assetId}/disposals", assetId).session(session)
                        .param("disposedOn", "2028-12-31").param("proceeds", "125.00")
                        .param("reference", disposalReference).param("reason", "Fictional asset disposal")
                        .param("idempotencyKey", "disposal-review-" + UUID.randomUUID()))
                .andExpect(status().isOk()).andExpect(view().name("assets/confirm")).andReturn();
        String review = result.getResponse().getContentAsString();
        String token = confirmationToken(review);
        assertTrue(review.contains("Disposal review"));
        assertTrue(review.contains(disposalReference));
        assertTrue(review.contains("Carrying value"));
        assertTrue(review.contains("Estimated gain/loss"));
        assertTrue(review.contains("EUR 1110.00"), review);
        assertTrue(review.contains("EUR -985.00"), review);
        assertTrue(review.contains("does not create an Accounting journal or alter capitalization evidence"));
        assertFalse(review.contains("name=\"proceeds\""));
        assertEquals(AssetStatus.IN_SERVICE, assets.asset(ADMIN, entityId, assetId).status());
        assertNull(assets.disposalPreview(ADMIN, entityId, assetId));

        mvc.perform(post("/assets/cancel-review").session(session))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/assets"));
        assertEquals(AssetStatus.IN_SERVICE, assets.asset(ADMIN, entityId, assetId).status());
        assertNull(assets.disposalPreview(ADMIN, entityId, assetId));

        result = mvc.perform(post("/assets/{assetId}/disposals", assetId).session(session)
                        .param("disposedOn", "2028-12-31").param("proceeds", "125.00")
                        .param("reference", disposalReference).param("reason", "Fictional asset disposal")
                        .param("idempotencyKey", "disposal-review-" + UUID.randomUUID()))
                .andExpect(status().isOk()).andExpect(view().name("assets/confirm")).andReturn();
        review = result.getResponse().getContentAsString();
        token = confirmationToken(review);

        assets.recordMaintenance(ADMIN, entityId, assetId, LocalDate.of(2028, 12, 20), "INSPECTION",
                "Fictional revision after disposal review", reference("AP"), "stale-review-" + UUID.randomUUID());
        mvc.perform(post("/assets/confirm").session(session).param("confirmationToken", token))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals(AssetStatus.IN_SERVICE, assets.asset(ADMIN, entityId, assetId).status());
        assertNull(assets.disposalPreview(ADMIN, entityId, assetId));
    }

    private String assetPage(MockHttpSession session, int assetPage, int skuPage, String assetQuery, String skuQuery)
            throws Exception {
        return mvc.perform(get("/assets").session(session).param("q", assetQuery)
                        .param("status", AssetStatus.DRAFT.name()).param("page", Integer.toString(assetPage))
                        .param("skuQ", skuQuery).param("skuPage", Integer.toString(skuPage)))
                .andExpect(status().isOk()).andExpect(view().name("assets/index"))
                .andReturn().getResponse().getContentAsString();
    }

    private String followPageLink(String page, String linkId, MockHttpSession session) throws Exception {
        Matcher matcher = Pattern.compile("<a[^>]*id=\"" + Pattern.quote(linkId)
                + "\"[^>]*href=\"([^\"]+)\"").matcher(page);
        assertTrue(matcher.find(), page);
        return mvc.perform(get(matcher.group(1).replace("&amp;", "&")).session(session))
                .andExpect(status().isOk()).andExpect(view().name("assets/index"))
                .andReturn().getResponse().getContentAsString();
    }

    private String reviewTransfer(long assetId, long targetCenter, MockHttpSession session) throws Exception {
        return mvc.perform(post("/assets/{assetId}/transfers", assetId).session(session)
                        .param("targetCostCenterId", Long.toString(targetCenter))
                        .param("transferredOn", "2029-01-10").param("reason", "Fictional register transfer")
                        .param("idempotencyKey", "transfer-" + UUID.randomUUID()))
                .andExpect(status().isOk()).andExpect(view().name("assets/confirm"))
                .andReturn().getResponse().getContentAsString();
    }

    private String confirmationToken(String page) {
        Matcher matcher = Pattern.compile("name=\"confirmationToken\"\\s+value=\"([^\"]+)\"")
                .matcher(page);
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    private long activeAsset(long entityId, Long costCenterId) {
        long skuId = activeSkus(entityId, 1, suffix()).getFirst();
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 12, 1), new BigDecimal("1200.00"),
                new BigDecimal("120.00"), 12, DepreciationMethod.STRAIGHT_LINE, null,
                costCenterId, "active-asset-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 12, 1), "Fictional activation");
        return assetId;
    }

    private List<Long> activeSkus(long entityId, int count, String suffix) {
        String family = "F-" + suffix;
        String category = "C-" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "Fictional workbench family");
        catalog.createCategory(ADMIN, entityId, category, "Fictional workbench category", null);
        try {
            catalog.unit(ADMIN, entityId, "EA");
        } catch (IllegalArgumentException ex) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String sku = "PAGE-SKU-%03d-%s".formatted(i, suffix);
            long id = catalog.createProduct(ADMIN, entityId, sku, "Fictional workbench asset " + i,
                    family, category, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
            catalog.changeLifecycle(ADMIN, entityId, id, CatalogLifecycle.ACTIVE);
            ids.add(id);
        }
        return ids;
    }

    private long newEntity() {
        String code = "AST-WB-" + suffix();
        platform.createLegalEntity(ADMIN, code, "Fictional Assets workbench entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private MockHttpSession session(long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", entityId);
        return session;
    }

    private static String reference(String prefix) {
        return prefix + "-" + suffix();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}