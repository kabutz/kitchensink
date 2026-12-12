// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.web;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import java.math.BigDecimal;
import java.util.Map;
import org.kitchensink.erp.inventory.internal.InventoryTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Renders inventory screens and checks visible authorization feedback. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class InventoryWebTest {
    @Autowired MockMvc mvc;
    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;

    /** Every operator screen renders using persisted entity data. */
    @Test
    void inventoryScreensRender() throws Exception {
        MockHttpSession session = session("admin");
        long warehouse = inventory.createWarehouse(
                new org.kitchensink.erp.foundation.api.Actor("admin",
                        org.kitchensink.erp.foundation.api.Actor.Role.ADMIN),
                1, "WEB-WH", "Web warehouse", null);
        inventory.createBin(new org.kitchensink.erp.foundation.api.Actor("admin",
                org.kitchensink.erp.foundation.api.Actor.Role.ADMIN), 1, warehouse, "WEB-BIN", "Web bin");

        mvc.perform(get("/inventory").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/index"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Stock dashboard")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-WH")));
        mvc.perform(get("/inventory/movements").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/movements"));
        mvc.perform(get("/inventory/valuation").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/valuation"));
        mvc.perform(get("/inventory/lots").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/lots"));
        mvc.perform(get("/inventory/serials").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/serials"));
    }

    /** INV-READ-02: the stock page links to later pages containing only reorder thresholds. */
    @Test
    void reorderOnlyDashboardHasReachableSecondPage() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "INV-WEB-PAGES", "Reorder page entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(row -> row.code().equals("INV-WEB-PAGES"))
                .findFirst().orElseThrow().id();
        catalog.createFamily(admin, entity, "PAGE-FAMILY", "Page fixtures");
        catalog.createCategory(admin, entity, "PAGE-CATEGORY", "Page category", null);
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        long sku = catalog.createProduct(admin, entity, "PAGE-SKU", "Reorder page SKU", "PAGE-FAMILY",
                "PAGE-CATEGORY", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "PAGE-WH", "Page warehouse", null);
        for (int i = 0; i < 21; i++) {
            long bin = inventory.createBin(admin, entity, warehouse, "P%02d".formatted(i), "Reorder bin " + i);
            inventory.setReorderPoint(admin, entity, bin, sku, BigDecimal.ONE);
        }
        MockHttpSession session = session("viewer");
        session.setAttribute("entityId", entity);
        mvc.perform(get("/inventory").session(session).param("warehouseId", Long.toString(warehouse)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("page=1")))
                .andExpect(result -> {
                    var page = (InventoryPage<?>) result.getModelAndView().getModel().get("stock");
                    assertEquals(20, page.entries().size());
                    assertTrue(page.hasNext());
                });
        mvc.perform(get("/inventory").session(session).param("warehouseId", Long.toString(warehouse))
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    var page = (InventoryPage<?>) result.getModelAndView().getModel().get("stock");
                    assertEquals(1, page.entries().size());
                    assertFalse(page.hasNext());
                });
    }

    /** INV-TRANSFER-04: real dispatch-return form enforces role/date rules and shows pending accounting. */
    @Test
    void dispatchedTransferCanBeReturnedThroughItsRealForm() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "INV-WEB-REV", "Transfer reversal entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(row -> row.code().equals("INV-WEB-REV"))
                .findFirst().orElseThrow().id();
        catalog.createFamily(admin, entity, "REV-FAMILY", "Reversal fixtures");
        catalog.createCategory(admin, entity, "REV-CATEGORY", "Reversal category", null);
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        long sku = catalog.createProduct(admin, entity, "REV-SKU", "Reversal SKU", "REV-FAMILY",
                "REV-CATEGORY", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "REV-WH", "Reversal warehouse", null);
        long source = inventory.createBin(admin, entity, warehouse, "SOURCE", "Source");
        long destination = inventory.createBin(admin, entity, warehouse, "DEST", "Destination");
        var date = java.time.LocalDate.of(2030, 6, 15);
        var line = new org.kitchensink.erp.inventory.api.StockItemRequest(sku, new BigDecimal("2"), "EA",
                new BigDecimal("4"), null, null, java.util.List.of(), "Reversal fixture");
        long receipt = inventory.createReceipt(admin, entity, "WEB-REV-RCV", source, date,
                "Receipt for dispatch", java.util.List.of(line));
        inventory.postReceipt(admin, entity, receipt);
        long transfer = inventory.createTransfer(admin, entity, "WEB-REV-XFER", source, destination, date,
                "Dispatch reversal", java.util.List.of(line));
        inventory.dispatchTransfer(admin, entity, transfer);
        MockHttpSession viewer = session("viewer");
        viewer.setAttribute("entityId", entity);
        MockHttpSession administrator = session("admin");
        administrator.setAttribute("entityId", entity);
        String path = "/inventory/transfers/" + transfer;
        mvc.perform(get(path).session(viewer)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("returnedOn")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Accounting remains pending")));
        mvc.perform(post(path + "/reverse").session(viewer).param("returnedOn", date.toString())
                        .param("reason", "Returned"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        mvc.perform(post(path + "/reverse").session(administrator)
                        .param("returnedOn", date.minusDays(1).toString()).param("reason", "Returned"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertEquals("DISPATCHED", inventory.transfer(admin, entity, transfer).status());
        mvc.perform(post(path + "/reverse").session(administrator).param("returnedOn", date.toString())
                        .param("reason", "Returned"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("CANCELLED", inventory.transfer(admin, entity, transfer).status());
        assertEquals(new BigDecimal("2.000000"), inventory.searchStock(admin, entity, "", warehouse,
                source, 0, 10).entries().getFirst().onHand());
        mvc.perform(get(path).session(administrator)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("returnedOn"))));
    }

    /** Viewer writes fail visibly and do not create a warehouse. */
    @Test
    void viewerWriteShowsError() throws Exception {
        mvc.perform(post("/inventory/warehouses").session(session("viewer"))
                        .param("code", "VIEW-DENY").param("name", "Denied warehouse"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"))
                .andExpect(result -> assertTrue(result.getFlashMap().get("error").toString()
                        .contains("administrator")));
    }

    private static MockHttpSession session(String persona) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", 1L);
        return session;
    }
}
