// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceEstimateRequest;
import org.kitchensink.erp.service.api.ServiceRma;
import org.kitchensink.erp.service.api.ServiceRmaCommand;
import org.kitchensink.erp.service.api.ServiceRmaRequest;
import org.kitchensink.erp.service.api.ServiceRmaService;
import org.kitchensink.erp.service.api.ServiceRmaStatus;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.WarrantyCoverageStatus;

/** Verifies the Service RMA workbench routes through the module's actual web configuration. */
@SpringBootTest(classes = InstalledAssetServiceTest.TestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:service_rma_workbench_web;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/service/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ServiceRmaWorkbenchWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 17;
    private static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");
    private static final AtomicLong NEXT_TICKET_ID = new AtomicLong(1000);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired ServiceTicketService tickets;
    @Autowired ServiceRmaService rmas;

    @org.junit.jupiter.api.BeforeEach
    void resetFixtures() {
        jdbc.update("DELETE FROM service_rma_event");
        jdbc.update("DELETE FROM service_rma_part");
        jdbc.update("DELETE FROM service_rma");
        jdbc.update("DELETE FROM service_ticket_event");
        jdbc.update("DELETE FROM service_ticket_skill_snapshot_requirement");
        jdbc.update("DELETE FROM service_ticket_skill_snapshot");
        jdbc.update("DELETE FROM service_ticket_holiday");
        jdbc.update("DELETE FROM service_ticket_working_day");
        jdbc.update("DELETE FROM service_ticket");
        jdbc.update("DELETE FROM service_installed_asset_event");
        jdbc.update("DELETE FROM service_installed_asset_exclusion");
        jdbc.update("DELETE FROM service_installed_asset");
        reset(platform, catalog);
        when(platform.localActor("admin")).thenReturn(ADMIN);
        when(platform.localActor("viewer")).thenReturn(VIEWER);
        when(platform.legalEntity(any(Actor.class), anyLong())).thenAnswer(invocation -> {
            long entityId = invocation.getArgument(1);
            return new LegalEntity(entityId, "ENTITY-" + entityId, "Entity " + entityId, "EUR");
        });
        when(platform.entityPageSize(any(Actor.class), anyLong())).thenReturn(1);
    }

    /** SRV-RMA-UI-01: viewers can search, filter and page entity-owned records without write controls. */
    @Test
    void searchesAndPagesRmasForReadOnlyViewer() throws Exception {
        ServiceTicket firstTicket = createTicket(ENTITY_ID, ServiceTicketState.OPEN);
        ServiceTicket secondTicket = createTicket(ENTITY_ID, ServiceTicketState.OPEN);
        openRma("web-open-first", "RMA-WEB-FIRST", firstTicket, "First return reason");
        openRma("web-open-second", "RMA-WEB-SECOND", secondTicket, "Second return reason");
        String otherPageReference = rmas.searchRmas(VIEWER, ENTITY_ID, "RMA-WEB", ServiceRmaStatus.REQUESTED,
                0, 1).entries().getFirst().reference();
        String targetPageReference = rmas.searchRmas(VIEWER, ENTITY_ID, "RMA-WEB", ServiceRmaStatus.REQUESTED,
                1, 1).entries().getFirst().reference();

        MvcResult result = mvc.perform(get("/service/rmas")
                        .param("text", "RMA-WEB")
                        .param("status", "REQUESTED")
                        .param("page", "1")
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isOk())
                .andExpect(view().name("service/rmas"))
                .andExpect(content().string(containsString(targetPageReference)))
                .andExpect(content().string(containsString("Viewer access is read-only")))
                .andExpect(content().string(not(containsString("Open Service return request"))))
                .andReturn();
        assertFalse(result.getResponse().getContentAsString().contains(otherPageReference));
        assertTrue(result.getResponse().getContentAsString().contains("aria-label=\"Service return pages\""));
    }

    /** SRV-RMA-UI-02: administrators open from ticket snapshots and use only legal lifecycle actions. */
    @Test
    void opensRmaAndAppliesAuthorizeReceiptAndCloseTransitions() throws Exception {
        ServiceTicket ticket = createTicket(ENTITY_ID, ServiceTicketState.OPEN);
        CatalogSku part = new CatalogSku(99001, ENTITY_ID, 99001, "PART-RMA-01", "STANDARD", "Replacement seal",
                "SERVICE-PARTS", "REPLACEMENT", "EA", TrackingPolicy.BULK, CatalogLifecycle.ACTIVE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        when(catalog.sku(ADMIN, ENTITY_ID, part.id())).thenReturn(part);
        MvcResult opened = mvc.perform(openRequest(ticket, "RMA-WEB-LIFECYCLE", "<script>alert(1)</script>", "admin")
                        .param("parts", "1," + part.id() + ",2,3.50"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String detailUrl = opened.getResponse().getRedirectedUrl();
        String partLine = "1," + part.id() + ",2,3.50";
        mvc.perform(openRequest(ticket, "RMA-WEB-LIFECYCLE", "<script>alert(1)</script>", "admin")
                        .param("parts", partLine))
                .andExpect(redirectedUrl(detailUrl));
        ServiceRma created = rmas.searchRmas(ADMIN, ENTITY_ID, "RMA-WEB-LIFECYCLE", null, 0, 10)
                .entries().getFirst();
        assertEquals(ServiceRmaStatus.REQUESTED, created.status());
        assertEquals(0, new BigDecimal("37.000").compareTo(created.estimatePreview().totalAmount().amount()));
        assertEquals(0, new BigDecimal("7.00").compareTo(
                created.estimatePreview().partLines().getFirst().extendedCharge().amount()));
        assertEquals(1, created.history().size());
        MvcResult conflictingOpen = mvc.perform(openRequest(ticket, "RMA-WEB-LIFECYCLE", "Changed return reason",
                        "admin").param("parts", partLine))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"))
                .andReturn();
        assertEquals("/service/rmas?ticketId=" + ticket.id(), conflictingOpen.getResponse().getRedirectedUrl());
        assertEquals("<script>alert(1)</script>", rmas.rma(ADMIN, ENTITY_ID, created.id()).reason());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM service_rma", Integer.class));

        mvc.perform(get(detailUrl).sessionAttr("persona", "viewer").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
                .andExpect(content().string(containsString("Warranty snapshot")))
                .andExpect(content().string(containsString("Service custody only")))
                .andExpect(content().string(not(containsString("name=\"command\""))));

        MvcResult invalid = transition(created, ServiceRmaCommand.RECORD_RECEIPT, "web-invalid-early", "admin")
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"))
                .andReturn();
        assertEquals("/service/rmas/" + created.id(), invalid.getResponse().getRedirectedUrl());
        assertEquals(ServiceRmaStatus.REQUESTED, rmas.rma(ADMIN, ENTITY_ID, created.id()).status());

        transition(created, ServiceRmaCommand.AUTHORIZE, "web-authorize", "admin")
                .andExpect(status().is3xxRedirection());
        transition(created, ServiceRmaCommand.AUTHORIZE, "web-authorize", "admin")
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("message"));
        assertEquals(2, rmas.rma(ADMIN, ENTITY_ID, created.id()).history().size());
        transition(created, ServiceRmaCommand.AUTHORIZE, "web-authorize", "Changed explanation", "admin")
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(2, rmas.rma(ADMIN, ENTITY_ID, created.id()).history().size());
        transition(created, ServiceRmaCommand.RECORD_RECEIPT, "web-receive", "admin")
                .andExpect(status().is3xxRedirection());
        transition(created, ServiceRmaCommand.CLOSE, "web-close", "admin")
                .andExpect(status().is3xxRedirection());
        ServiceRma closed = rmas.rma(ADMIN, ENTITY_ID, created.id());
        assertEquals(ServiceRmaStatus.CLOSED, closed.status());
        assertEquals(4, closed.history().size());

        mvc.perform(get("/service/rmas/{id}", created.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("name=\"command\""))))
                .andExpect(content().string(containsString("This closed return record has no further actions")));
    }

    /** SRV-RMA-UI-03: decline is available from the requested state and remains terminal. */
    @Test
    void declinesRequestedRmaWithoutShowingFurtherActions() throws Exception {
        ServiceTicket ticket = createTicket(ENTITY_ID, ServiceTicketState.COMPLETED_NO_PARTS);
        ServiceRma created = openRma("web-decline", "RMA-WEB-DECLINE", ticket, "Completed-ticket return");

        mvc.perform(get("/service/rmas/{id}", created.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Decline return request")))
                .andExpect(content().string(containsString("Authorize customer return")));
        transition(created, ServiceRmaCommand.DECLINE, "web-decline-command", "admin")
                .andExpect(status().is3xxRedirection());
        assertEquals(ServiceRmaStatus.DECLINED, rmas.rma(ADMIN, ENTITY_ID, created.id()).status());
    }

    /** SRV-RMA-UI-04: viewer writes, foreign records/SKUs, cancelled tickets and invalid form values fail safely. */
    @Test
    void rejectsUnauthorizedForeignAndInvalidRmaRequests() throws Exception {
        ServiceTicket ticket = createTicket(ENTITY_ID, ServiceTicketState.OPEN);
        ServiceRma ownRma = openRma("web-protected", "RMA-WEB-PROTECTED", ticket, "Protected return");
        MvcResult viewerWrite = transition(ownRma, ServiceRmaCommand.AUTHORIZE, "viewer-command", "viewer")
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"))
                .andReturn();
        assertEquals("/service/rmas/" + ownRma.id(), viewerWrite.getResponse().getRedirectedUrl());
        assertEquals(ServiceRmaStatus.REQUESTED, rmas.rma(ADMIN, ENTITY_ID, ownRma.id()).status());

        ServiceTicket cancelled = createTicket(ENTITY_ID, ServiceTicketState.CANCELLED);
        mvc.perform(openRequest(cancelled, "RMA-WEB-CANCELLED", "Cancelled ticket", "admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        ServiceTicket foreignTicket = createTicket(ENTITY_ID + 1, ServiceTicketState.OPEN);
        mvc.perform(openRequest(foreignTicket, "RMA-WEB-FOREIGN", "Foreign ticket", "admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        ServiceRma foreignRma = openRmaForEntity("web-foreign", "RMA-WEB-FOREIGN-OWNED", foreignTicket,
                "Foreign return");
        mvc.perform(get("/service/rmas/{id}", foreignRma.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isNotFound());
        mvc.perform(post("/service/rmas/{id}/transition", foreignRma.id())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", ENTITY_ID)
                        .param("requestKey", "foreign-rma-command")
                        .param("command", ServiceRmaCommand.AUTHORIZE.name())
                        .param("detail", "Must not change foreign entity"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(ServiceRmaStatus.REQUESTED,
                rmas.rma(ADMIN, ENTITY_ID + 1, foreignRma.id()).status());

        CatalogSku foreignPart = new CatalogSku(99002, ENTITY_ID + 1, 99002, "PART-FOREIGN", "STANDARD",
                "Foreign replacement seal", "SERVICE-PARTS", "REPLACEMENT", "EA", TrackingPolicy.BULK,
                CatalogLifecycle.ACTIVE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        when(catalog.sku(ADMIN, ENTITY_ID, foreignPart.id())).thenReturn(foreignPart);
        mvc.perform(openRequest(ticket, "RMA-WEB-FOREIGN-PART", "Foreign part", "admin")
                        .param("parts", "1," + foreignPart.id() + ",1,1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        mvc.perform(openRequest(ticket, "RMA-WEB-BAD-PART", "Bad part row", "admin")
                        .param("parts", "malformed"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM service_rma", Integer.class));

        mvc.perform(get("/service/rmas").param("page", "-1")
                        .sessionAttr("persona", "viewer").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/service/rmas").param("status", "NOT_A_STATUS")
                        .sessionAttr("persona", "viewer").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder openRequest(ServiceTicket ticket, String reference, String reason,
                                                      String persona) {
        return post("/service/rmas")
                .sessionAttr("persona", persona)
                .sessionAttr("entityId", ENTITY_ID)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("requestKey", "web-request-" + reference)
                .param("reference", reference)
                .param("ticketId", Long.toString(ticket.id()))
                .param("reason", reason)
                .param("priceEvidenceReference", "PRICE-EVIDENCE-" + reference)
                .param("laborHours", "1.5")
                .param("laborHourlyCharge", "20.00");
    }

    private ResultActions transition(ServiceRma rma, ServiceRmaCommand command, String requestKey, String persona)
            throws Exception {
        return transition(rma, command, requestKey, "Recorded from workbench", persona);
    }

    private ResultActions transition(ServiceRma rma, ServiceRmaCommand command, String requestKey, String detail,
                                     String persona) throws Exception {
        return mvc.perform(post("/service/rmas/{id}/transition", rma.id())
                .sessionAttr("persona", persona)
                .sessionAttr("entityId", ENTITY_ID)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("requestKey", requestKey)
                .param("command", command.name())
                .param("detail", detail));
    }

    private ServiceTicket createTicket(long entityId, ServiceTicketState state) {
        long id = NEXT_TICKET_ID.incrementAndGet();
        long assetId = 2000 + id;
        long skuId = 9000 + id;
        long orderId = 4000 + id;
        long shipmentId = 5000 + id;
        long customerId = 300 + id;
        LocalDate openedOn = LocalDate.of(2026, 3, 15);
        LocalDate coverageEnds = openedOn.plusDays(365);
        String serial = "SERIAL-RMA-WEB-" + id;
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, assetId, "asset-rma-web-" + id, customerId, "CUST-" + customerId, "RMA Customer",
                skuId, "SKU-" + skuId, "RMA Equipment", serial, orderId, "SO-" + orderId, shipmentId,
                "SHIP-" + shipmentId, Date.valueOf(openedOn.minusDays(365)), Date.valueOf(coverageEnds),
                "WARRANTY-" + id, ADMIN.id(), NOW.toString());
        jdbc.update("INSERT INTO service_ticket (entity_id, id, request_key, asset_id, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, issue_code, description, opened_at, opened_on, state, "
                        + "warranty_status, warranty_evidence_reference, warranty_coverage_starts_on, "
                        + "warranty_coverage_ends_on_inclusive, sla_target_seconds, sla_target_nanos, "
                        + "sla_zone_id, sla_opens_at, sla_closes_at, sla_evidence_reference) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, id, "ticket-rma-web-" + id, assetId, customerId, "CUST-" + customerId,
                "RMA Customer", skuId, "SKU-" + skuId, "RMA Equipment", serial, orderId, "SO-" + orderId,
                shipmentId, "SHIP-" + shipmentId, "MECHANICAL_FAILURE", "Equipment requires service",
                NOW.toString(), Date.valueOf(openedOn), state.name(), WarrantyCoverageStatus.COVERED.name(),
                "WARRANTY-" + id, Date.valueOf(openedOn.minusDays(365)), Date.valueOf(coverageEnds), 28800L, 0,
                "UTC", java.time.LocalTime.of(9, 0), java.time.LocalTime.of(17, 0), "SLA-" + id);
        for (DayOfWeek day : EnumSet.allOf(DayOfWeek.class)) {
            jdbc.update("INSERT INTO service_ticket_working_day (entity_id, ticket_id, day_of_week) VALUES (?, ?, ?)",
                    entityId, id, day.name());
        }
        jdbc.update("INSERT INTO service_ticket_event "
                        + "(entity_id, ticket_id, event_number, request_key, event_type, from_state, to_state, "
                        + "detail, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, id, 1, "ticket-open-" + id, "OPENED", null, state.name(),
                "Ticket fixture opened", ADMIN.id(), NOW.toString());
        return tickets.ticket(ADMIN, entityId, id);
    }

    private ServiceRma openRma(String requestKey, String reference, ServiceTicket ticket, String reason) {
        return openRmaForEntity(requestKey, reference, ticket, reason);
    }

    private ServiceRma openRmaForEntity(String requestKey, String reference, ServiceTicket ticket, String reason) {
        ServiceEstimateRequest estimate = new ServiceEstimateRequest("PRICE-" + reference,
                ticket.warrantyCoverage(), new BigDecimal("1.5"),
                new Money(new BigDecimal("20.00"), java.util.Currency.getInstance("EUR")), java.util.List.of());
        return rmas.openRma(ADMIN, ticket.entityId(),
                new ServiceRmaRequest(requestKey, reference, ticket.id(), reason, estimate));
    }
}