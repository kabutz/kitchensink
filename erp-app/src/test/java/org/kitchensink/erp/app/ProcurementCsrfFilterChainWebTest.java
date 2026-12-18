// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementHistory;
import org.kitchensink.erp.procurement.api.ProcurementRequestLine;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/** Verifies Procurement detail writes through the application's CSRF filter chain. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:procurement_csrf_filter_chain_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ProcurementCsrfFilterChainWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final String VIEWER_ID = "qa-csrf-viewer";
    private static final String APPROVER_ID = "qa-csrf-approver";
    private static final LocalDate ORDER_DATE = LocalDate.of(2025, 1, 15);
    private static final LocalDate REQUIRED_BY = LocalDate.of(2035, 1, 15);
    private static final Pattern CSRF_INPUT = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private ProcurementService procurement;

    /** Exercises missing, malformed and valid tokens on every requisition and order action. */
    @Test
    void detailSubmitAndDecisionRequireCsrfAndPreserveAuthorizationAndHistory() throws Exception {
        platform.createLegalEntity(ADMIN, "QA-CSRF-ENTITY", "Procurement CSRF test", "EUR");
        platform.createLegalEntity(ADMIN, "QA-CSRF-OTHER", "Procurement CSRF other entity", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-CSRF-ENTITY"))
                .findFirst().orElseThrow().id();
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-CSRF-OTHER"))
                .findFirst().orElseThrow().id();
        platform.createLocalPersona(ADMIN, VIEWER_ID, "Procurement CSRF viewer", Actor.Role.VIEWER);
        platform.setPersonaEntityAccess(ADMIN, entityId, VIEWER_ID, true);
        platform.createLocalPersona(ADMIN, APPROVER_ID, "Procurement CSRF approver", Actor.Role.ADMIN);

        long supplierId = crm.createAccount(ADMIN, entityId, "QA-CSRF-SUPPLIER", "CSRF test supplier",
                AccountType.ORGANIZATION, null, null, "QA-CSRF-VENDOR");
        catalog.createFamily(ADMIN, entityId, "QA-CSRF-FAMILY", "CSRF test family");
        catalog.createCategory(ADMIN, entityId, "QA-CSRF-CATEGORY", "CSRF test category", null);
        catalog.createUnit(ADMIN, entityId, "QA-CSRF-EA", "CSRF test each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, "QA-CSRF-SKU", "CSRF test item",
                "QA-CSRF-FAMILY", "QA-CSRF-CATEGORY", "QA-CSRF-EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        procurement.configure(ADMIN, entityId, new BigDecimal("15.00"), BigDecimal.ZERO);

        long requisitionId = procurement.createRequisition(ADMIN, entityId, "QA-CSRF-REQ",
                REQUIRED_BY, "EUR", List.of(new ProcurementRequestLine(skuId, BigDecimal.ONE,
                        "QA-CSRF-EA", new BigDecimal("10.00"))));
        long orderId = procurement.createPurchaseOrder(ADMIN, entityId, "QA-CSRF-ORDER", supplierId,
                "EUR", ORDER_DATE, List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE,
                        "QA-CSRF-EA", new BigDecimal("20.00"), "Above configured approval limit")));

        MockHttpSession adminSession = session("admin", entityId);
        MockHttpSession approverSession = session(APPROVER_ID, entityId);
        String requisitionPath = "/procurement/requisitions/" + requisitionId;
        String requisitionSubmit = requisitionPath + "/submit";
        String requisitionDecision = requisitionPath + "/decision";

        String token = csrfToken(adminSession, requisitionPath);
        assertCsrfRejected(post(requisitionSubmit).session(adminSession), entityId,
                "REQUISITION", requisitionId, "DRAFT");
        assertCsrfRejected(post(requisitionSubmit).session(adminSession).param("_csrf", "malformed-token"),
                entityId, "REQUISITION", requisitionId, "DRAFT");

        assertViewerRejected(adminSession, post(requisitionSubmit).session(adminSession).param("_csrf", token),
                entityId, "REQUISITION", requisitionId, "DRAFT");

        adminSession.setAttribute("entityId", otherEntityId);
        assertApplicationRejected(post(requisitionSubmit).session(adminSession)
                        .param("_csrf", token),
                entityId, "REQUISITION", requisitionId, "DRAFT");
        adminSession.setAttribute("entityId", entityId);

        token = csrfToken(adminSession, requisitionPath);
        mockMvc.perform(post(requisitionSubmit).session(adminSession).param("_csrf", token))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("SUBMITTED", procurement.requisition(ADMIN, entityId, requisitionId).status());

        assertCsrfRejected(post(requisitionDecision).session(approverSession)
                        .param("decision", "APPROVE").param("note", "Within configured limit"),
                entityId, "REQUISITION", requisitionId, "SUBMITTED");
        assertCsrfRejected(post(requisitionDecision).session(approverSession).param("_csrf", "malformed-token")
                        .param("decision", "APPROVE").param("note", "Within configured limit"),
                entityId, "REQUISITION", requisitionId, "SUBMITTED");
        token = csrfToken(adminSession, requisitionPath);
        assertViewerRejected(adminSession, post(requisitionDecision).session(adminSession).param("_csrf", token)
                        .param("decision", "APPROVE").param("note", "Viewer must not approve"),
                entityId, "REQUISITION", requisitionId, "SUBMITTED");

        token = csrfToken(approverSession, requisitionPath);
        mockMvc.perform(post(requisitionDecision).session(approverSession).param("_csrf", token)
                        .param("decision", "APPROVE").param("note", "Within configured limit"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("APPROVED", procurement.requisition(ADMIN, entityId, requisitionId).status());
        assertEquals(List.of("DRAFT", "SUBMITTED", "APPROVED"), statuses(entityId, "REQUISITION", requisitionId));

        String orderPath = "/procurement/orders/" + orderId;
        String orderSubmit = orderPath + "/submit";
        String orderDecision = orderPath + "/decision";
        token = csrfToken(adminSession, orderPath);
        assertCsrfRejected(post(orderSubmit).session(adminSession), entityId, "ORDER", orderId, "DRAFT");
        assertCsrfRejected(post(orderSubmit).session(adminSession).param("_csrf", "malformed-token"),
                entityId, "ORDER", orderId, "DRAFT");
        assertViewerRejected(adminSession, post(orderSubmit).session(adminSession).param("_csrf", token),
                entityId, "ORDER", orderId, "DRAFT");

        token = csrfToken(adminSession, orderPath);
        mockMvc.perform(post(orderSubmit).session(adminSession).param("_csrf", token))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("SUBMITTED", procurement.purchaseOrder(ADMIN, entityId, orderId).status());

        assertCsrfRejected(post(orderDecision).session(approverSession).param("decision", "APPROVE")
                        .param("note", "Exceeds configured limit"),
                entityId, "ORDER", orderId, "SUBMITTED");
        assertCsrfRejected(post(orderDecision).session(approverSession).param("_csrf", "malformed-token")
                        .param("decision", "APPROVE").param("note", "Exceeds configured limit"),
                entityId, "ORDER", orderId, "SUBMITTED");
        token = csrfToken(adminSession, orderPath);
        assertViewerRejected(adminSession, post(orderDecision).session(adminSession).param("_csrf", token)
                        .param("decision", "REJECT").param("note", "Viewer must not reject"),
                entityId, "ORDER", orderId, "SUBMITTED");

        token = csrfToken(approverSession, orderPath);
        List<ProcurementHistory> historyBeforeLimitedApproval =
                procurement.history(ADMIN, entityId, "ORDER", orderId);
        mockMvc.perform(post(orderDecision).session(approverSession).param("_csrf", token)
                        .param("decision", "APPROVE").param("note", "Exceeds configured limit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString(
                        "Purchase order exceeds the configured administrator approval limit")));
        assertEquals("SUBMITTED", procurement.purchaseOrder(ADMIN, entityId, orderId).status());
        assertEquals(historyBeforeLimitedApproval, procurement.history(ADMIN, entityId, "ORDER", orderId));

        token = csrfToken(adminSession, orderPath);
        mockMvc.perform(post(orderDecision).session(adminSession).param("_csrf", token)
                        .param("decision", "REJECT").param("note", "Approval limit exceeded"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("REJECTED", procurement.purchaseOrder(ADMIN, entityId, orderId).status());
        assertEquals(List.of("DRAFT", "SUBMITTED", "REJECTED"), statuses(entityId, "ORDER", orderId));
    }

    private MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private String csrfToken(MockHttpSession session, String pagePath) throws Exception {
        String page = mockMvc.perform(get(pagePath).session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher matcher = CSRF_INPUT.matcher(page);
        assertTrue(matcher.find(), "Rendered form should contain a CSRF token");
        return matcher.group(1);
    }

    private void assertCsrfRejected(RequestBuilder request, long entityId, String documentType,
                                   long documentId, String expectedStatus) throws Exception {
        List<ProcurementHistory> historyBefore = procurement.history(ADMIN, entityId, documentType, documentId);
        mockMvc.perform(request).andExpect(status().isForbidden());
        assertUnchanged(entityId, documentType, documentId, expectedStatus, historyBefore);
    }

    private void assertApplicationRejected(RequestBuilder request, long entityId, String documentType,
                                           long documentId, String expectedStatus) throws Exception {
        List<ProcurementHistory> historyBefore = procurement.history(ADMIN, entityId, documentType, documentId);
        mockMvc.perform(request).andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertUnchanged(entityId, documentType, documentId, expectedStatus, historyBefore);
    }

    private void assertViewerRejected(MockHttpSession session, RequestBuilder request, long entityId,
                                      String documentType, long documentId, String expectedStatus) throws Exception {
        session.setAttribute("persona", VIEWER_ID);
        try {
            assertApplicationRejected(request, entityId, documentType, documentId, expectedStatus);
        } finally {
            session.setAttribute("persona", "admin");
        }
    }

    private void assertUnchanged(long entityId, String documentType, long documentId, String expectedStatus,
                                 List<ProcurementHistory> historyBefore) {
        assertEquals(expectedStatus, documentStatus(entityId, documentType, documentId));
        assertEquals(historyBefore, procurement.history(ADMIN, entityId, documentType, documentId));
    }

    private String documentStatus(long entityId, String documentType, long documentId) {
        return switch (documentType) {
            case "REQUISITION" -> procurement.requisition(ADMIN, entityId, documentId).status();
            case "ORDER" -> procurement.purchaseOrder(ADMIN, entityId, documentId).status();
            default -> throw new IllegalArgumentException("Unsupported document type: " + documentType);
        };
    }

    private List<String> statuses(long entityId, String documentType, long documentId) {
        return procurement.history(ADMIN, entityId, documentType, documentId).stream()
                .map(ProcurementHistory::status).toList();
    }
}