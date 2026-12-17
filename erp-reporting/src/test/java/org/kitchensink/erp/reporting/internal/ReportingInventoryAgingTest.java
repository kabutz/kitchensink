// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.risk.api.ObsoleteInventoryAssessment;
import org.kitchensink.erp.risk.api.ObsoleteInventoryLine;
import org.kitchensink.erp.risk.api.RiskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Verifies Risk delegation, entity authorization, and matching inventory-aging representations. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_inventory_aging_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingInventoryAgingTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final String ZONE = "Pacific/Kiritimati";
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;
    @Autowired private RiskService risk;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void resetRiskService() {
        reset(risk);
    }

    @Test
    void delegatesTheExactAssessmentInsideOneReadOnlyRepeatableReadSnapshot() {
        LegalEntity entity = createEntity("GBP");
        ObsoleteInventoryAssessment assessment = assessment(entity.id(), DATE, 180);
        when(risk.obsoleteInventory(ADMIN, entity.id(), DATE, 180)).thenAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertEquals(Connection.TRANSACTION_REPEATABLE_READ,
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
            return assessment;
        });
        long auditsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);

        var report = reporting.inventoryAging(ADMIN, entity.id(), DATE, 180);

        assertEquals(entity, report.entity());
        assertSame(assessment, report.assessment());
        assertEquals(assessment.totalValuation(), report.assessment().totalValuation());
        assertEquals(assessment.obsoleteValue(), report.assessment().obsoleteValue());
        assertEquals(auditsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
        verify(risk).obsoleteInventory(ADMIN, entity.id(), DATE, 180);
        verifyNoMoreInteractions(risk);
    }

    @Test
    void rejectsInvalidInputsAndInaccessibleEntitiesBeforeCallingRisk() {
        LegalEntity entity = createEntity("EUR");

        assertThrows(IllegalArgumentException.class,
                () -> reporting.inventoryAging(ADMIN, entity.id(), null, 180));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.inventoryAging(ADMIN, entity.id(), DATE, -1));
        platform.setViewerEntityAccess(ADMIN, entity.id(), false);
        assertThrows(SecurityException.class,
                () -> reporting.inventoryAging(VIEWER, entity.id(), DATE, 180));

        verifyNoInteractions(risk);
    }

    @Test
    void rendersTheSessionEntityAssessmentAsHtmlCsvAndPrint() throws Exception {
        LegalEntity selected = createEntity("GBP");
        LegalEntity other = createEntity("USD");
        platform.setEntityTimeZone(ADMIN, selected.id(), ZONE);
        when(risk.obsoleteInventory(eq(VIEWER), eq(selected.id()), any(LocalDate.class), anyInt()))
                .thenAnswer(invocation -> assessment(selected.id(), invocation.getArgument(2),
                        invocation.getArgument(3)));
        MockHttpSession session = session("viewer", selected.id());

        LocalDate dateBeforeRequest = LocalDate.now(ZoneId.of(ZONE));
        String defaultPage = mockMvc.perform(get("/reporting/inventory-aging")
                        .session(session)
                        .param("entityId", Long.toString(other.id())))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/inventory-aging"))
                .andReturn().getResponse().getContentAsString();
        LocalDate dateAfterRequest = LocalDate.now(ZoneId.of(ZONE));
        assertTrue(defaultPage.contains(dateBeforeRequest.toString())
                || defaultPage.contains(dateAfterRequest.toString()));
        assertTrue(defaultPage.contains("180"));
        assertTrue(defaultPage.contains("SKU-OLD"));
        assertTrue(defaultPage.contains("Yes"));
        verify(risk).obsoleteInventory(VIEWER, selected.id(),
                defaultPage.contains(dateBeforeRequest.toString()) ? dateBeforeRequest : dateAfterRequest, 180);

        clearInvocations(risk);
        String page = mockMvc.perform(get("/reporting/inventory-aging")
                        .session(session)
                        .param("entityId", Long.toString(other.id()))
                        .param("asOf", DATE.toString())
                        .param("daysSinceLastMovement", "90"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/inventory-aging"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/inventory-aging.csv")
                        .session(session)
                        .param("entityId", Long.toString(other.id()))
                        .param("asOf", DATE.toString())
                        .param("daysSinceLastMovement", "90"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/inventory-aging/print")
                        .session(session)
                        .param("entityId", Long.toString(other.id()))
                        .param("asOf", DATE.toString())
                        .param("daysSinceLastMovement", "90"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/inventory-aging-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains(selected.name()));
        assertFalse(page.contains(other.name()));
        assertTrue(page.contains("Functional currency:"));
        assertTrue(page.contains("GBP 25.00"));
        assertTrue(page.contains("days since last movement"));
        assertTrue(page.contains("Movement age unavailable for SKU-UNKNOWN"));
        assertTrue(page.contains("Unknown"));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertTrue(page.contains("inventory-aging.csv?asOf=" + DATE
                + "&amp;daysSinceLastMovement=90"));
        assertTrue(csv.contains("ASSESSMENT," + selected.id()));
        assertTrue(csv.contains("ageThresholdDays"));
        assertTrue(csv.contains("GBP"));
        assertTrue(csv.contains("25.00"));
        assertTrue(csv.contains("\"'=SUM(1,1)\""));
        assertTrue(csv.contains("\"Unknown\""));
        assertTrue(csv.contains("\"Movement age unavailable for SKU-UNKNOWN"));
        assertTrue(print.contains("GBP 25.00"));
        assertTrue(print.contains("SKU-OLD"));
        assertTrue(print.contains("Unknown"));
        assertTrue(print.contains("Movement age unavailable for SKU-UNKNOWN"));
        assertFalse(print.contains("<script>alert(1)</script>"));
        verify(risk, org.mockito.Mockito.times(3))
                .obsoleteInventory(VIEWER, selected.id(), DATE, 90);
        verifyNoMoreInteractions(risk);
    }

    @Test
    void rendersEmptyInventoryWithoutInventingRowsOrValues() throws Exception {
        LegalEntity entity = createEntity("USD");
        when(risk.obsoleteInventory(VIEWER, entity.id(), DATE, 180))
                .thenReturn(new ObsoleteInventoryAssessment(entity.id(), DATE, 180,
                        new BigDecimal("0.00"), new BigDecimal("0.00"),
                        "No inventory movement rows are available.", List.of()));

        String page = mockMvc.perform(get("/reporting/inventory-aging")
                        .session(session("viewer", entity.id()))
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("No inventory rows are available for this entity."));
        assertTrue(page.contains("USD 0.00"));
        verify(risk).obsoleteInventory(VIEWER, entity.id(), DATE, 180);
    }

    @Test
    void rejectsInvalidFiltersAndDeniesEveryRepresentationForAnInaccessibleEntity() throws Exception {
        LegalEntity entity = createEntity("EUR");
        MockHttpSession session = session("viewer", entity.id());
        List<String> paths = List.of("/reporting/inventory-aging", "/reporting/inventory-aging.csv",
                "/reporting/inventory-aging/print");

        for (String path : paths) {
            mockMvc.perform(get(path).session(session)
                            .param("asOf", DATE.toString())
                            .param("daysSinceLastMovement", "-1"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(get(paths.getFirst()).session(session).param("asOf", "not-a-date"))
                .andExpect(status().isBadRequest());

        platform.setViewerEntityAccess(ADMIN, entity.id(), false);
        for (String path : paths) {
            mockMvc.perform(get(path).session(session)
                            .param("asOf", DATE.toString())
                            .param("daysSinceLastMovement", "180"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(risk);
    }

    private LegalEntity createEntity(String currency) {
        String code = "REPORT-AGING-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Inventory aging " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private static ObsoleteInventoryAssessment assessment(long entityId, LocalDate asOf, int threshold) {
        return new ObsoleteInventoryAssessment(entityId, asOf, threshold,
                new BigDecimal("25.00"), new BigDecimal("25.00"),
                "Movement age unavailable for SKU-UNKNOWN; receipt age is approximated by movement history.",
                List.of(
                        new ObsoleteInventoryLine(101, "=SUM(1,1)", "<script>alert(1)</script>",
                                new BigDecimal("2.000000"), new BigDecimal("0.00"),
                                asOf.minusDays(30), 30, false),
                        new ObsoleteInventoryLine(102, "SKU-OLD", "Aged pump", BigDecimal.ONE,
                                new BigDecimal("25.00"), asOf.minusDays(180), 180, true),
                        new ObsoleteInventoryLine(103, "SKU-UNKNOWN", "Unknown age pump", BigDecimal.ONE,
                                new BigDecimal("0.00"), null, null, false)));
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}