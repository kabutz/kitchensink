// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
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
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.manufacturing.internal.ManufacturingTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies the module-owned Thymeleaf work-order queue and draft-only MVC commands. */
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

    private long createActiveSku(Actor actor, String familyCode, String categoryCode, String label, int suffix) {
        String code = "MFG-WO-UI-" + suffix + "-" + label;
        long id = catalog.createProduct(actor, 1, code, code, familyCode, categoryCode, "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(actor, 1, id, CatalogLifecycle.ACTIVE);
        return id;
    }
}