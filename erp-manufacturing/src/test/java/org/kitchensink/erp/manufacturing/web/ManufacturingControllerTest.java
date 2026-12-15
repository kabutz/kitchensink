// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.CapacityPlan;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.manufacturing.internal.ManufacturingTestApplication;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Verifies module-owned BOM, routing, scheduling and work-order pages and their safe operations. */
@SpringBootTest(classes = ManufacturingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:manufacturing_controller_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration"
})
@AutoConfigureMockMvc
class ManufacturingControllerTest {
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired CatalogService catalog;
    @Autowired BomRevisionService bomRevisions;
    @Autowired WorkOrderService workOrders;
    @Autowired RoutingService routings;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** MFG-WO-UI-01: renders the shared shell, validates search bounds and scopes detail reads. */
    @Test
    void rendersWorkOrderPagesAndReportsInvalidSearchAndMissingDetail() throws Exception {
        mvc.perform(get("/manufacturing/work-orders"))
                .andExpect(status().isOk())
                .andExpect(view().name("manufacturing/work-orders"))
                .andExpect(content().string(containsString("Production work orders")))
                .andExpect(content().string(containsString("Create a draft")))
                .andExpect(content().string(containsString("Only an administrator can create or cancel")))
                .andExpect(content().string(not(containsString("Save draft work order"))))
                .andExpect(content().string(containsString("/kitchensink/css/ks-theme.css")));
        mvc.perform(get("/manufacturing/work-orders").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/manufacturing/work-orders/999999"))
                .andExpect(status().isNotFound());
    }

    /** MFG-WO-UI-02: submits a draft, renders frozen BOM history and cancels via the actual MVC routes. */
    @Test
    void createsAndCancelsDraftFromTheRenderedWorkflow() throws Exception {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-WO-UI-FAM-" + suffix;
        String categoryCode = "MFG-WO-UI-CAT-" + suffix;
        catalog.createFamily(new Actor("admin", Actor.Role.ADMIN), 1, familyCode, "Manufacturing UI Family " + suffix);
        catalog.createCategory(new Actor("admin", Actor.Role.ADMIN), 1, categoryCode,
                "Manufacturing UI Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(new Actor("admin", Actor.Role.ADMIN), 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        long finishedSkuId = createActiveSku(admin, familyCode, categoryCode, "FINISHED", suffix);
        long componentSkuId = createActiveSku(admin, familyCode, categoryCode, "COMPONENT", suffix);
        bomRevisions.createRevision(admin, 1, new BomRevisionRequest("ui-bom-" + suffix, finishedSkuId,
                "A", java.time.LocalDate.of(2026, 1, 1), null,
                List.of(new BomComponent(1, componentSkuId, "EA", new BigDecimal("2"), BigDecimal.ZERO))));
        String reference = "WO-UI-" + suffix;

        mvc.perform(post("/manufacturing/work-orders")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "ui-request-" + suffix)
                        .param("reference", reference)
                        .param("skuId", Long.toString(finishedSkuId))
                        .param("quantity", "3")
                        .param("requiredOn", "2026-04-05"))
                .andExpect(status().is3xxRedirection());

        var saved = workOrders.searchWorkOrders(admin, 1, reference, "DRAFT", 0, 10).entries().getFirst();
        mvc.perform(get("/manufacturing/work-orders/{id}", saved.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L))
                .andExpect(status().isOk())
                .andExpect(view().name("manufacturing/work-order-detail"))
                .andExpect(content().string(containsString("Frozen BOM material lineage")))
                .andExpect(content().string(containsString("6 EA")))
                .andExpect(content().string(containsString("Cancel draft")));

        mvc.perform(post("/manufacturing/work-orders/{id}/cancel", saved.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reason", "  "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/work-orders"));
        assertEquals(WorkOrderState.DRAFT, workOrders.workOrder(admin, 1, saved.id()).state());
        mvc.perform(post("/manufacturing/work-orders/{id}/cancel", saved.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reason", "UI cancellation"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/work-orders/" + saved.id()));
        assertEquals(WorkOrderState.CANCELLED, workOrders.workOrder(admin, 1, saved.id()).state());
        mvc.perform(get("/manufacturing/work-orders/{id}", saved.id()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CANCELLED")))
                .andExpect(content().string(containsString("UI cancellation")));
    }

    /** MFG-BOM-UI-01: saves a multi-line revision and previews its persisted multilevel gross demand. */
    @Test
    void createsBomRevisionAndPreviewsMultilevelRequirements() throws Exception {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-BOM-UI-FAM-" + suffix;
        String categoryCode = "MFG-BOM-UI-CAT-" + suffix;
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        catalog.createFamily(admin, 1, familyCode, "Manufacturing BOM UI Family " + suffix);
        catalog.createCategory(admin, 1, categoryCode, "Manufacturing BOM UI Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(admin, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long finishedSkuId = createActiveSku(admin, familyCode, categoryCode, "FINISHED-BOM", suffix);
        long subassemblySkuId = createActiveSku(admin, familyCode, categoryCode, "SUBASSEMBLY", suffix);
        long componentSkuId = createActiveSku(admin, familyCode, categoryCode, "COMPONENT-BOM", suffix);

        mvc.perform(post("/manufacturing/boms")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "ui-bom-request-" + suffix)
                        .param("parentSkuId", Long.toString(finishedSkuId))
                        .param("revisionCode", "A")
                        .param("effectiveFrom", "2026-01-01")
                        .param("components", "1," + subassemblySkuId + ",EA,2,0\n2,"
                                + componentSkuId + ",EA,1,0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/boms?parentSkuId=" + finishedSkuId));
        bomRevisions.createRevision(admin, 1, new BomRevisionRequest("ui-bom-child-" + suffix,
                subassemblySkuId, "A", java.time.LocalDate.of(2026, 1, 1), null,
                List.of(new BomComponent(1, componentSkuId, "EA", new BigDecimal("1.5"), BigDecimal.ZERO))));

        mvc.perform(get("/manufacturing/boms").param("parentSkuId", Long.toString(finishedSkuId))
                        .sessionAttr("persona", "admin").sessionAttr("entityId", 1L))
                .andExpect(status().isOk())
                .andExpect(view().name("manufacturing/bom-revisions"))
                .andExpect(content().string(containsString("A")))
                .andExpect(content().string(containsString("SKU #" + finishedSkuId)))
                .andExpect(content().string(containsString("Component lines")));
        mvc.perform(get("/manufacturing/boms/explosion")
                        .param("rootSkuId", Long.toString(finishedSkuId))
                        .param("quantity", "3")
                        .param("requiredOn", "2026-04-05")
                        .sessionAttr("persona", "admin").sessionAttr("entityId", 1L))
                .andExpect(status().isOk())
                .andExpect(view().name("manufacturing/bom-explosion"))
                .andExpect(content().string(containsString("Aggregated gross requirements")))
                .andExpect(content().string(containsString("12.0 EA")));
    }

    /** MFG-BOM-UI-02: rejects malformed component rows and prevents viewer revision creation. */
    @Test
    void rejectsMalformedBomFormAndNonAdministratorCreation() throws Exception {
        mvc.perform(post("/manufacturing/boms")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "bad-bom-request")
                        .param("parentSkuId", "1")
                        .param("revisionCode", "A")
                        .param("effectiveFrom", "2026-01-01")
                        .param("components", "not-a-component-row"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attributeExists("error"));
        mvc.perform(post("/manufacturing/boms")
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "viewer-bom-request")
                        .param("parentSkuId", "1")
                        .param("revisionCode", "A")
                        .param("effectiveFrom", "2026-01-01")
                        .param("components", "1,2,EA,1,0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attributeExists("error"));
    }

    /** MFG-SCHED-UI-01: renders a persisted route's complete allocation and a capacity shortage from caller snapshots. */
    @Test
    void rendersPersistedRouteAllocationsAndCapacityShortage() throws Exception {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-SCHEDULE-FAM-" + suffix;
        String categoryCode = "MFG-SCHEDULE-CAT-" + suffix;
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        catalog.createFamily(admin, 1, familyCode, "Manufacturing Schedule Family " + suffix);
        catalog.createCategory(admin, 1, categoryCode, "Manufacturing Schedule Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(admin, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = createActiveSku(admin, familyCode, categoryCode, "SCHEDULED", suffix);
        String centerCode = "MFG-SCHEDULE-CENTER-" + suffix;
        mvc.perform(post("/manufacturing/work-centers").sessionAttr("persona", "admin").sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("code", centerCode).param("name", "Schedule preview cell " + suffix))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/schedule"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attributeExists("message"));
        WorkCenter center = routings.searchWorkCenters(admin, 1, centerCode, 0, 10).entries().getFirst();
        mvc.perform(post("/manufacturing/routings").sessionAttr("persona", "admin").sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "schedule-ui-" + suffix)
                        .param("skuId", Long.toString(skuId))
                        .param("revisionCode", "A")
                        .param("effectiveFrom", "2026-01-01")
                        .param("effectiveThrough", "")
                        .param("operations", "\n1," + center.id() + ",5,10\n\n"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/schedule"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attributeExists("message"));
        assertEquals(1, routings.searchRoutingRevisions(admin, 1, skuId, "A", 0, 10).entries().size());
        String reference = "WO-SCHEDULE-" + suffix;
        LocalDate asOf = LocalDate.of(2026, 4, 1);
        LocalDate dueDate = asOf.plusDays(1);
        long auditsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);

        mvc.perform(get("/manufacturing/schedule").sessionAttr("persona", "admin").sessionAttr("entityId", 1L))
                .andExpect(status().isOk())
                .andExpect(view().name("manufacturing/schedule-preview"))
                .andExpect(content().string(containsString("MFG-WO-UI-" + suffix + "-SCHEDULED")))
                .andExpect(content().string(containsString(Long.toString(center.id()))))
                .andExpect(content().string(containsString("Create an effective-dated routing revision")))
                .andExpect(content().string(containsString("Earliest production date (optional)")))
                .andExpect(content().string(containsString("caller-supplied")));

        MvcResult scheduledResult = mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", reference)
                        .param("skuId", Long.toString(skuId))
                        .param("quantity", "2")
                        .param("asOf", asOf.toString())
                        .param("routingEffectiveOn", asOf.toString())
                        .param("dueDate", dueDate.toString())
                        .param("capacities", "\n" + center.id() + "," + asOf + ",30,0\n\n"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/schedule"))
                .andReturn();
        CapacityPlan scheduledPlan = assertInstanceOf(CapacityPlan.class,
                scheduledResult.getFlashMap().get("schedulePlan"));
        assertTrue(scheduledPlan.workOrders().getFirst().scheduled());
        assertEquals(new BigDecimal("25"), scheduledPlan.workOrders().getFirst().operations().getFirst().requiredMinutes());
        assertEquals(asOf, scheduledPlan.workOrders().getFirst().operations().getFirst().startOn());
        mvc.perform(get("/manufacturing/schedule").sessionAttr("persona", "admin").sessionAttr("entityId", 1L)
                        .flashAttrs(scheduledResult.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SCHEDULED IN SUPPLIED SNAPSHOTS")))
                .andExpect(content().string(containsString("2026-04-01")));

        MvcResult releaseResult = mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", reference + "-RELEASE")
                        .param("skuId", Long.toString(skuId))
                        .param("quantity", "2")
                        .param("asOf", asOf.toString())
                        .param("routingEffectiveOn", asOf.toString())
                        .param("releaseOn", dueDate.toString())
                        .param("dueDate", dueDate.toString())
                        .param("capacities", center.id() + "," + asOf + ",30,0"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        CapacityPlan releasePlan = assertInstanceOf(CapacityPlan.class,
                releaseResult.getFlashMap().get("schedulePlan"));
        assertFalse(releasePlan.workOrders().getFirst().scheduled());
        assertEquals(BigDecimal.ZERO, releasePlan.workOrders().getFirst().conflicts().getFirst().availableMinutes());
        assertEquals(new BigDecimal("25"), releasePlan.workOrders().getFirst().conflicts().getFirst().shortageMinutes());

        MvcResult shortageResult = mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", reference + "-SHORT")
                        .param("skuId", Long.toString(skuId))
                        .param("quantity", "2")
                        .param("asOf", asOf.toString())
                        .param("routingEffectiveOn", asOf.toString())
                        .param("dueDate", dueDate.toString())
                        .param("capacities", center.id() + "," + asOf + ",10,0"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        CapacityPlan shortagePlan = assertInstanceOf(CapacityPlan.class,
                shortageResult.getFlashMap().get("schedulePlan"));
        assertFalse(shortagePlan.workOrders().getFirst().scheduled());
        assertEquals(new BigDecimal("15"), shortagePlan.workOrders().getFirst().conflicts().getFirst().shortageMinutes());
        mvc.perform(get("/manufacturing/schedule").sessionAttr("persona", "admin").sessionAttr("entityId", 1L)
                        .flashAttrs(shortageResult.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CAPACITY SHORTAGE")))
                .andExpect(content().string(containsString("15")));

        assertTrue(workOrders.searchWorkOrders(admin, 1, reference, "", 0, 10).entries().isEmpty());
        assertEquals(1, routings.searchRoutingRevisions(admin, 1, skuId, null, 0, 10).entries().size());
        assertEquals(auditsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
    }

    /** MFG-SCHED-UI-02: malformed capacity snapshots report input errors without a scheduling result. */
    @Test
    void rejectsMalformedCapacityWindowInput() throws Exception {
        MvcResult result = mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", "WO-SCHEDULE-BAD")
                        .param("skuId", "1")
                        .param("quantity", "1")
                        .param("asOf", "2026-04-01")
                        .param("routingEffectiveOn", "2026-04-01")
                        .param("dueDate", "2026-04-02")
                        .param("capacities", "not-a-capacity-window"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/schedule"))
                .andReturn();

        assertTrue(result.getFlashMap().containsKey("error"));
        assertFalse(result.getFlashMap().containsKey("schedulePlan"));
        assertTrue(workOrders.searchWorkOrders(new Actor("admin", Actor.Role.ADMIN), 1,
                "WO-SCHEDULE-BAD", "", 0, 10).entries().isEmpty());

        for (String[] invalid : List.of(
                new String[]{"R".repeat(101), "1", "1", ""},
                new String[]{"R", "1".repeat(21), "1", ""},
                new String[]{"R", "1", "1".repeat(41), ""},
                new String[]{"R", "1", "1", "x".repeat(16_001)},
                new String[]{"R", "1", "1", "1,2026-04-01,1,0\n".repeat(101)})) {
            MvcResult bounded = postSchedulePreview(invalid[0], invalid[1], invalid[2], invalid[3]);
            assertTrue(bounded.getFlashMap().containsKey("error"));
            assertFalse(bounded.getFlashMap().containsKey("schedulePlan"));
        }

        MvcResult defaultSession = mvc.perform(get("/manufacturing/schedule"))
                .andExpect(status().isOk())
                .andExpect(view().name("manufacturing/schedule-preview"))
                .andReturn();
        assertTrue(defaultSession.getModelAndView().getModel().containsKey("workCenters"));
    }

    /** MFG-SCHED-UI-03: malformed dates and invalid entity scope are mapped to safe request errors. */
    @Test
    void mapsInvalidScheduleDatesAndEntityScopeToRequestErrors() throws Exception {
        MvcResult invalidDate = mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", "WO-SCHEDULE-INVALID-DATE")
                        .param("skuId", "1")
                        .param("quantity", "1")
                        .param("asOf", "invalid-date")
                        .param("routingEffectiveOn", "2026-04-01")
                        .param("dueDate", "2026-04-02")
                        .param("capacities", ""))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertTrue(invalidDate.getFlashMap().containsKey("error"));
        assertFalse(invalidDate.getFlashMap().containsKey("schedulePlan"));

        MvcResult invalidReleaseDate = mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", "WO-SCHEDULE-INVALID-RELEASE")
                        .param("skuId", "1")
                        .param("quantity", "1")
                        .param("asOf", "2026-04-01")
                        .param("routingEffectiveOn", "2026-04-01")
                        .param("releaseOn", "2026-04-03")
                        .param("dueDate", "2026-04-02")
                        .param("capacities", ""))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertTrue(invalidReleaseDate.getFlashMap().containsKey("error"));
        assertFalse(invalidReleaseDate.getFlashMap().containsKey("schedulePlan"));

        mvc.perform(get("/manufacturing/schedule").sessionAttr("persona", "admin").sessionAttr("entityId", 0L))
                .andExpect(status().isBadRequest());

        int suffix = NEXT_FIXTURE.incrementAndGet();
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        String entityCode = "MFG-SCHED-DENY-" + suffix;
        platform.createLegalEntity(admin, entityCode, "Schedule access boundary " + suffix, "EUR");
        long foreignEntityId = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(admin, foreignEntityId, false);
        assertFalse(platform.viewerHasEntityAccess(admin, foreignEntityId));
        mvc.perform(get("/manufacturing/schedule").sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", foreignEntityId))
                .andExpect(status().isForbidden());
    }

    /** MFG-SCHED-UI-04: setup commands require an administrator and reject malformed route rows. */
    @Test
    void rejectsViewerWorkCenterCreationAndMalformedRoutingRevision() throws Exception {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String centerCode = "MFG-SCHEDULE-VIEWER-" + suffix;
        MvcResult viewerResult = mvc.perform(post("/manufacturing/work-centers")
                        .sessionAttr("persona", "viewer").sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("code", centerCode).param("name", "Unauthorized schedule center"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertTrue(viewerResult.getFlashMap().containsKey("error"));
        assertTrue(routings.searchWorkCenters(new Actor("admin", Actor.Role.ADMIN), 1,
                centerCode, 0, 10).entries().isEmpty());

        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        String familyCode = "MFG-SCHEDULE-BAD-FAM-" + suffix;
        String categoryCode = "MFG-SCHEDULE-BAD-CAT-" + suffix;
        catalog.createFamily(admin, 1, familyCode, "Schedule bad route family " + suffix);
        catalog.createCategory(admin, 1, categoryCode, "Schedule bad route category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(admin, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = createActiveSku(admin, familyCode, categoryCode, "BAD-ROUTE", suffix);
        MvcResult malformedRoute = mvc.perform(post("/manufacturing/routings")
                        .sessionAttr("persona", "admin").sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "schedule-bad-route-" + suffix)
                        .param("skuId", Long.toString(skuId))
                        .param("revisionCode", "A")
                        .param("effectiveFrom", "2026-01-01")
                        .param("effectiveThrough", "2026-12-31")
                        .param("operations", "1,2,5"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertTrue(malformedRoute.getFlashMap().containsKey("error"));
        assertTrue(routings.searchRoutingRevisions(admin, 1, skuId, null, 0, 10).entries().isEmpty());

        MvcResult invalidDate = postRoutingRevision("schedule-invalid-date-" + suffix, Long.toString(skuId),
                "A", "not-a-date", "", "1,1,1,1");
        assertTrue(invalidDate.getFlashMap().containsKey("error"));

        String tooManyOperations = "1,1,1,1\n".repeat(101);
        MvcResult operationsLimit = postRoutingRevision("schedule-operations-limit-" + suffix,
                Long.toString(skuId), "A", "2026-01-01", "", tooManyOperations);
        assertTrue(operationsLimit.getFlashMap().containsKey("error"));

        for (String[] invalid : List.of(
                new String[]{"R".repeat(81), Long.toString(skuId), "A", "2026-01-01", "", "1,1,1,1"},
                new String[]{"R", "1".repeat(21), "A", "2026-01-01", "", "1,1,1,1"},
                new String[]{"R", Long.toString(skuId), "V".repeat(41), "2026-01-01", "", "1,1,1,1"},
                new String[]{"R", Long.toString(skuId), "A", "X".repeat(11), "", "1,1,1,1"},
                new String[]{"R", Long.toString(skuId), "A", "2026-01-01", "X".repeat(11), "1,1,1,1"},
                new String[]{"R", Long.toString(skuId), "A", "2026-01-01", "", "x".repeat(16_001)})) {
            MvcResult bounded = postRoutingRevision(invalid[0], invalid[1], invalid[2], invalid[3], invalid[4],
                    invalid[5]);
            assertTrue(bounded.getFlashMap().containsKey("error"));
        }
    }

    private MvcResult postSchedulePreview(String reference, String skuId, String quantity, String capacities)
            throws Exception {
        return mvc.perform(post("/manufacturing/schedule/preview")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("reference", reference)
                        .param("skuId", skuId)
                        .param("quantity", quantity)
                        .param("asOf", "2026-04-01")
                        .param("routingEffectiveOn", "2026-04-01")
                        .param("dueDate", "2026-04-02")
                        .param("capacities", capacities))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/schedule"))
                .andReturn();
    }

    private MvcResult postRoutingRevision(String requestKey, String skuId, String revisionCode,
                                          String effectiveFrom, String effectiveThrough, String operations)
            throws Exception {
        return mvc.perform(post("/manufacturing/routings")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", requestKey)
                        .param("skuId", skuId)
                        .param("revisionCode", revisionCode)
                        .param("effectiveFrom", effectiveFrom)
                        .param("effectiveThrough", effectiveThrough)
                        .param("operations", operations))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manufacturing/schedule"))
                .andReturn();
    }

    private long createActiveSku(Actor actor, String familyCode, String categoryCode, String label, int suffix) {
        String code = "MFG-WO-UI-" + suffix + "-" + label;
        long id = catalog.createProduct(actor, 1, code, code, familyCode, categoryCode, "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(actor, 1, id, CatalogLifecycle.ACTIVE);
        return id;
    }
}