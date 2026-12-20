// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.inventory.internal.InventoryTestApplication;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** KS-06-002: real paged Inventory forms preserve existing physical and retry contracts. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_off_page;DB_CLOSE_DELAY=0",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class InventoryOffPageWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    @Autowired private MockMvc mvc;
    @Autowired private InventoryService inventory;
    @Autowired private CatalogService catalog;
    @Autowired private PlatformService platform;
    private long entity;
    private long sku;
    private long bin;

    /** Seeds the owning entity and active stock identity through real public contracts. */
    @BeforeEach
    void setUp() {
        platform.createLegalEntity(ADMIN, "INV-OFFPAGE", "Inventory off-page entity", "EUR");
        entity = platform.legalEntities(ADMIN).stream().filter(e -> e.code().equals("INV-OFFPAGE"))
                .findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entity, "OP-FAMILY", "Off-page parts");
        catalog.createCategory(ADMIN, entity, "OP-CATEGORY", "Off-page category", null);
        sku = activeSku("OP-SKU");
        long warehouse = inventory.createWarehouse(ADMIN, entity, "OP-WH", "Off-page warehouse", null);
        bin = inventory.createBin(ADMIN, entity, warehouse, "OP-BIN", "Off-page bin");
    }

    /** INV-UI-01: an active SKU after the first 100 remains searchable, selectable and receivable. */
    @Test
    void skuBeyondFirstCatalogPageIsSelectableAndSearchable() throws Exception {
        for (int i = 0; i < 100; i++) {
            activeSku("A%03d".formatted(i));
        }
        var session = session("admin");
        mvc.perform(get("/inventory").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Skip to main content")))
                .andExpect(content().string(containsString("skuPage=1")))
                .andExpect(content().string(not(containsString("OP-SKU -"))));
        mvc.perform(get("/inventory").session(session).param("skuPage", "1"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("OP-SKU -")));
        mvc.perform(get("/inventory").session(session).param("skuText", "OP-SKU"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("OP-SKU -")))
                .andExpect(content().string(not(containsString("A000 -"))));
        for (String page : List.of("-1", "1001")) {
            mvc.perform(get("/inventory").session(session).param("skuPage", page))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/inventory").session(session).param("skuText", "X".repeat(101)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/inventory/receipts").session(session).param("reference", "OP-RECEIVE")
                        .param("binId", Long.toString(bin)).param("date", DATE.toString())
                        .param("description", "Off-page receipt").param("skuId", Long.toString(sku))
                        .param("quantity", "2").param("unitCode", "EA").param("unitCost", "4"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        long receipt = inventory.searchReceipts(ADMIN, entity, "OP-RECEIVE", "DRAFT", 0, 10).entries().getFirst().id();
        mvc.perform(post("/inventory/receipts/" + receipt + "/post").session(session))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals(new BigDecimal("2.000000"), balance().onHand());
        assertEquals(new BigDecimal("8.00"), inventory.valuation(ADMIN, entity, null).totalValue());
    }

    /** INV-UI-02: older reservations remain reachable and real release/fulfil retries conserve stock. */
    @Test
    void reservationBeyondDashboardCanBeReadReleasedAndFulfilled() throws Exception {
        receive("20");
        long oldest = 0;
        long next = 0;
        for (int i = 0; i < 12; i++) {
            long id = inventory.reserve(ADMIN, entity, "OP-R%02d".formatted(i), sku, BigDecimal.ONE,
                    "EA", DATE, null, null);
            if (i == 0) oldest = id;
            if (i == 1) next = id;
        }
        var admin = session("admin");
        var viewer = session("viewer");
        mvc.perform(get("/inventory").session(viewer))
                .andExpect(status().isOk()).andExpect(content().string(containsString("/inventory/reservations")));
        mvc.perform(get("/inventory/reservations").session(viewer).param("status", "ACTIVE"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("page=1")))
                .andExpect(content().string(not(containsString("OP-R00"))));
        mvc.perform(get("/inventory/reservations").session(viewer).param("status", "ACTIVE").param("page", "1"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("OP-R00")))
                .andExpect(result -> assertFalse(((InventoryPage<?>) result.getModelAndView().getModel()
                        .get("reservations")).hasNext()));
        mvc.perform(post("/inventory/reservations/" + oldest + "/release").session(viewer).param("reason", "Replanned"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals(new BigDecimal("12.000000"), balance().reserved());
        mvc.perform(post("/inventory/reservations/" + oldest + "/release").session(admin).param("reason", "Replanned"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        var released = balance();
        mvc.perform(post("/inventory/reservations/" + oldest + "/release").session(admin).param("reason", "Replanned"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals(released, balance());
        mvc.perform(get("/inventory/reservations").session(viewer).param("text", "OP-R00").param("status", "released"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("RELEASED")));
        mvc.perform(post("/inventory/reservations/" + next + "/fulfill").session(admin))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        var fulfilled = balance();
        mvc.perform(post("/inventory/reservations/" + next + "/fulfill").session(admin))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals(fulfilled, balance());
        assertEquals(new BigDecimal("19.000000"), fulfilled.onHand());
        assertEquals(new BigDecimal("10.000000"), fulfilled.reserved());
        assertEquals(new BigDecimal("9.000000"), fulfilled.available());
        assertEquals(new BigDecimal("76.00"), inventory.valuation(ADMIN, entity, null).totalValue());
        long issued = inventory.searchMovements(ADMIN, entity, "RSV-OP-R01", 0, 10).entries().getFirst().id();
        mvc.perform(get("/inventory").session(admin).param("returnMovementId", Long.toString(issued))
                        .param("returnLineNumber", "1"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Return source: RSV-OP-R01")));
        mvc.perform(get("/inventory/reservations").session(viewer).param("text", "%"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("No matching reservations")));
        mvc.perform(get("/inventory/reservations").session(viewer).param("text", "<script>alert(1)</script>"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
        for (String[] invalid : List.of(new String[]{"page", "-1"}, new String[]{"page", "1001"},
                new String[]{"status", "POSTED"}, new String[]{"text", "X".repeat(101)})) {
            mvc.perform(get("/inventory/reservations").session(viewer).param(invalid[0], invalid[1]))
                    .andExpect(status().isBadRequest());
        }
    }

    /** INV-UI-03: an issued line on a later page drives the existing exact-cost partial-return form. */
    @Test
    void offPageIssueLinksToScopedReturnAndRetriesDoNotAddStockTwice() throws Exception {
        long receiptMovement = receive("30");
        long first = 0;
        for (int i = 0; i < 21; i++) {
            var issue = inventory.issue(ADMIN, entity, "OP-I%02d".formatted(i), bin, DATE,
                    "Off-page issue", List.of(item("1")));
            if (i == 0) first = issue.id();
        }
        var admin = session("admin");
        mvc.perform(get("/inventory/movements").session(admin).param("text", "OP-I").param("page", "1"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("returnMovementId=" + first)));
        var audit = platform.audit(ADMIN);
        mvc.perform(get("/inventory").session(admin).param("returnMovementId", Long.toString(first))
                        .param("returnLineNumber", "1"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Return source: OP-I00")))
                .andExpect(result -> assertEquals(1, result.getModelAndView().getModel().get("returnLineNumber")));
        assertEquals(audit, platform.audit(ADMIN));
        for (String[] source : List.of(new String[]{Long.toString(receiptMovement), "1"},
                new String[]{Long.toString(first), "99"}, new String[]{Long.toString(first), "0"},
                new String[]{Long.toString(Long.MAX_VALUE), "1"})) {
            mvc.perform(get("/inventory").session(admin).param("returnMovementId", source[0]).param("returnLineNumber", source[1]))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/inventory").session(admin).param("returnLineNumber", "1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/inventory").session(admin).param("returnMovementId", Long.toString(first)))
                .andExpect(status().isBadRequest());
        assertEquals(new BigDecimal("9.000000"), balance().onHand());
        returnForm(admin, first, "2").andExpect(flash().attributeExists("error"));
        assertTrue(inventory.searchMovements(ADMIN, entity, "OP-RETURN", 0, 10).entries().isEmpty());
        returnForm(session("viewer"), first, "0.5").andExpect(flash().attributeExists("error"));
        returnForm(admin, first, "0.5").andExpect(flash().attributeExists("message"));
        var returned = balance();
        var value = inventory.valuation(ADMIN, entity, null);
        returnForm(admin, first, "0.500000").andExpect(flash().attributeExists("message"));
        returnForm(admin, first, "0.75").andExpect(flash().attributeExists("error"));
        assertEquals(returned, balance());
        assertEquals(value, inventory.valuation(ADMIN, entity, null));
        assertEquals(new BigDecimal("9.500000"), returned.onHand());
        assertEquals(new BigDecimal("38.00"), value.totalValue());
        var movement = inventory.searchMovements(ADMIN, entity, "OP-RETURN", 0, 10).entries().getFirst();
        assertEquals(new BigDecimal("2.00"), movement.lines().getFirst().extendedCost());
        platform.createLegalEntity(ADMIN, "OP-OTHER", "Other books", "GBP");
        long other = platform.legalEntities(ADMIN).stream().filter(e -> e.code().equals("OP-OTHER")).findFirst().orElseThrow().id();
        var foreign = session("admin");
        foreign.setAttribute("entityId", other);
        mvc.perform(get("/inventory").session(foreign).param("returnMovementId", Long.toString(first)).param("returnLineNumber", "1"))
                .andExpect(status().isBadRequest());
        platform.setViewerEntityAccess(ADMIN, entity, false);
        mvc.perform(get("/inventory/reservations").session(session("viewer"))).andExpect(status().isForbidden());
        mvc.perform(get("/inventory").session(session("viewer"))).andExpect(status().isForbidden());
    }

    /** Posts the existing return form, exercising business errors and idempotent physical effects. */
    private org.springframework.test.web.servlet.ResultActions returnForm(MockHttpSession session, long source, String quantity) throws Exception {
        return mvc.perform(post("/inventory/returns").session(session).param("reference", "OP-RETURN")
                        .param("issueMovementId", Long.toString(source)).param("issueLineNumber", "1")
                        .param("destinationBinId", Long.toString(bin)).param("quantity", quantity)
                        .param("date", DATE.toString()).param("restockable", "true").param("reason", "Unused component"))
                .andExpect(status().is3xxRedirection());
    }

    /** Creates and activates one same-entity Catalog SKU. */
    private long activeSku(String code) {
        long id = catalog.createProduct(ADMIN, entity, code, "Off-page part", "OP-FAMILY", "OP-CATEGORY", "EA",
                TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entity, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    /** Receives exact four-euro stock and returns its stable physical movement ID. */
    private long receive(String quantity) {
        long id = inventory.createReceipt(ADMIN, entity, "OP-OPENING", bin, DATE, "Opening stock", List.of(item(quantity)));
        return inventory.postReceipt(ADMIN, entity, id);
    }

    /** Uses one supported base unit and four-euro cost without lot or serial selections. */
    private StockItemRequest item(String quantity) {
        return new StockItemRequest(sku, new BigDecimal(quantity), "EA", new BigDecimal("4"), null, null, List.of(), "Off-page fixture");
    }

    /** Reads physical balance without depending on repository internals. */
    private InventoryBalance balance() {
        return inventory.searchStock(ADMIN, entity, "OP-SKU", null, bin, 0, 10).entries().getFirst();
    }

    /** Selects a real local persona and the owning entity. */
    private MockHttpSession session(String persona) {
        var session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entity);
        return session;
    }
}
