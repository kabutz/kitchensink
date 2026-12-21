// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.web;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.inventory.api.StockItemRequest;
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
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** INV-RANGE-01/02: scalar and derived overflow are actionable form errors with unchanged draft/stock evidence. */
    @Test
    void oversizedReceiptValuesShowValidationErrorsWithoutPhysicalEffects() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "WEB-RANGE", "Range entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("WEB-RANGE"))
                .findFirst().orElseThrow().id();
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(admin, entity, "WEB-RANGE-F", "Range family");
        catalog.createCategory(admin, entity, "WEB-RANGE-C", "Range category", null);
        long sku = catalog.createProduct(admin, entity, "WEB-RANGE-SKU", "Range product", "WEB-RANGE-F",
                "WEB-RANGE-C", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "WEB-RANGE-WH", "Range warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "WEB-RANGE-BIN", "Range bin");
        MockHttpSession session = session("admin");
        session.setAttribute("entityId", entity);
        for (String[] values : java.util.List.of(new String[]{"10000000000000", "1"}, new String[]{"1", "10000000000000"})) {
            mvc.perform(post("/inventory/receipts").session(session).param("reference", "WEB-RANGE-RCV")
                            .param("binId", Long.toString(bin)).param("date", "2030-06-15")
                            .param("description", "Range form").param("skuId", Long.toString(sku))
                            .param("quantity", values[0]).param("unitCode", "EA").param("unitCost", values[1]))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        }
        assertTrue(inventory.searchReceipts(admin, entity, "WEB-RANGE-RCV", null, 0, 10).entries().isEmpty());
        long receipt = inventory.createReceipt(admin, entity, "WEB-RANGE-VALUE", bin, java.time.LocalDate.of(2030, 6, 15),
                "Derived value overflow", java.util.List.of(new org.kitchensink.erp.inventory.api.StockItemRequest(
                        sku, new BigDecimal("10001"), "EA", new BigDecimal("9999999999999.999999"), null, null,
                        java.util.List.of(), "Range")));
        mvc.perform(post("/inventory/receipts/" + receipt + "/post").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("line value exceeds")));
        assertEquals("DRAFT", inventory.receipt(admin, entity, receipt).status());
        assertTrue(inventory.searchStock(admin, entity, "", null, null, 0, 10).entries().isEmpty());
        assertTrue(inventory.searchMovements(admin, entity, "WEB-RANGE", 0, 10).entries().isEmpty());
    }

    /** INV-VALID-01: serialized quantity mismatch is a form error, and the same reference can recover. */
    @Test
    void fractionalSerialReceiptShowsValidationErrorAndAcceptsCorrectedQuantity() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "WEB-SQTY", "Serialized quantity entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("WEB-SQTY"))
                .findFirst().orElseThrow().id();
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(admin, entity, "WEB-SQ-F", "Serial family");
        catalog.createCategory(admin, entity, "WEB-SQ-C", "Serial category", null);
        long sku = catalog.createProduct(admin, entity, "WEB-SQ-SKU", "Serialized product", "WEB-SQ-F",
                "WEB-SQ-C", "EA", TrackingPolicy.SERIAL, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "WEB-SQ-WH", "Serial warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "WEB-SQ-BIN", "Serial bin");
        MockHttpSession session = session("admin");
        session.setAttribute("entityId", entity);
        for (String quantity : java.util.List.of("0.5", "2147483648")) {
            mvc.perform(post("/inventory/receipts").session(session).param("reference", "WEB-SQ-RECEIPT")
                            .param("binId", Long.toString(bin)).param("date", "2030-06-15")
                            .param("description", "Serial form receipt").param("skuId", Long.toString(sku))
                            .param("quantity", quantity).param("unitCode", "EA").param("unitCost", "11")
                            .param("serialNumbers", "WEB-SQ-SERIAL"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("Serialized quantity")));
        }
        assertTrue(inventory.searchReceipts(admin, entity, "WEB-SQ-RECEIPT", null, 0, 10).entries().isEmpty());
        mvc.perform(post("/inventory/receipts").session(session).param("reference", "WEB-SQ-RECEIPT")
                        .param("binId", Long.toString(bin)).param("date", "2030-06-15")
                        .param("description", "Serial form receipt").param("skuId", Long.toString(sku))
                        .param("quantity", "1").param("unitCode", "EA").param("unitCost", "11")
                        .param("serialNumbers", "WEB-SQ-SERIAL"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        long receipt = inventory.searchReceipts(admin, entity, "WEB-SQ-RECEIPT", "DRAFT", 0, 10).entries().getFirst().id();
        inventory.postReceipt(admin, entity, receipt);
        assertEquals(new BigDecimal("11.00"), inventory.valuation(admin, entity, warehouse).totalValue());
    }

    /** INV-ELIG-01: an inactive receipt destination can recover without duplicate effects. */
    @Test
    void inactiveReceiptDestinationRejectsPostingAndRecoversWithoutDuplicateEffects() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "WEB-RCV-ELIG", "Receiving eligibility entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("WEB-RCV-ELIG"))
                .findFirst().orElseThrow().id();
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(admin, entity, "WEB-ELIG-F", "Receiving family");
        catalog.createCategory(admin, entity, "WEB-ELIG-C", "Receiving category", null);
        long sku = catalog.createProduct(admin, entity, "WEB-ELIG-SKU", "Receiving product", "WEB-ELIG-F",
                "WEB-ELIG-C", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "WEB-ELIG-WH", "Receiving warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "WEB-ELIG-BIN", "Receiving bin");
        long receipt = inventory.createReceipt(admin, entity, "WEB-ELIG-RCV", bin, java.time.LocalDate.of(2030, 6, 15),
                "Receiving eligibility", java.util.List.of(new org.kitchensink.erp.inventory.api.StockItemRequest(
                        sku, BigDecimal.ONE, "EA", BigDecimal.TEN, null, null, java.util.List.of(), "Receipt")));
        MockHttpSession session = session("admin");
        session.setAttribute("entityId", entity);
        inventory.setWarehouseActive(admin, entity, warehouse, false);
        mvc.perform(post("/inventory/receipts/" + receipt + "/post").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("inactive")));
        assertEquals("DRAFT", inventory.receipt(admin, entity, receipt).status());
        assertTrue(inventory.searchMovements(admin, entity, "WEB-ELIG-RCV", 0, 10).entries().isEmpty());
        mvc.perform(get("/inventory/receipts/" + receipt).session(session))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("active storage")));
        inventory.setWarehouseActive(admin, entity, warehouse, true);
        mvc.perform(post("/inventory/receipts/" + receipt + "/post").session(session))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        inventory.setWarehouseActive(admin, entity, warehouse, false);
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.DISCONTINUED);
        mvc.perform(post("/inventory/receipts/" + receipt + "/post").session(session))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("message"));
        assertEquals("POSTED", inventory.receipt(admin, entity, receipt).status());
        assertEquals(1, inventory.searchMovements(admin, entity, "WEB-ELIG-RCV", 0, 10).entries().size());
        assertEquals(new BigDecimal("10.00"), inventory.valuation(admin, entity, warehouse).totalValue());
    }

    /** INV-SERIAL-04: posting an invalid saved receipt returns an actionable error without stock effects. */
    @Test
    void duplicateSerialReceiptPostingShowsErrorAndRetainsDraft() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "WEB-SER-LINES", "Serial receipt web entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("WEB-SER-LINES"))
                .findFirst().orElseThrow().id();
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(admin, entity, "WEB-SER-F", "Serial family");
        catalog.createCategory(admin, entity, "WEB-SER-C", "Serial category", null);
        long sku = catalog.createProduct(admin, entity, "WEB-SER-SKU", "Serialized product",
                "WEB-SER-F", "WEB-SER-C", "EA", TrackingPolicy.SERIAL,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "WEB-SER-WH", "Serial warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "WEB-SER-BIN", "Serial bin");
        long receipt = inventory.createReceipt(admin, entity, "WEB-SER-RCV", bin, java.time.LocalDate.of(2030, 6, 15),
                "Serial receipt", java.util.List.of(
                        new org.kitchensink.erp.inventory.api.StockItemRequest(sku, BigDecimal.ONE, "EA",
                                BigDecimal.TEN, null, null, java.util.List.of("WEB-SER-A"), "First serial"),
                        new org.kitchensink.erp.inventory.api.StockItemRequest(sku, BigDecimal.ONE, "EA",
                                BigDecimal.TEN, null, null, java.util.List.of("WEB-SER-B"), "Second serial")));
        // Model a previously saved invalid draft; no stock or foreign table is changed.
        jdbc.update("UPDATE inventory_receipt_serial SET serial_code = 'WEB-SER-A' "
                + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 2", entity, receipt);
        MockHttpSession session = session("admin");
        session.setAttribute("entityId", entity);
        mvc.perform(post("/inventory/receipts/" + receipt + "/post").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("more than once")));
        assertEquals("DRAFT", inventory.receipt(admin, entity, receipt).status());
        assertTrue(inventory.searchMovements(admin, entity, "WEB-SER-RCV", 0, 10).entries().isEmpty());
        mvc.perform(get("/inventory/receipts/" + receipt).session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/receipt"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("DRAFT")));
    }

    /** INV-DOC-HISTORY-01: all document detail pages render their persisted status timeline to viewers. */
    @Test
    void receiptTransferAndCountDetailsRenderStatusHistory() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "INV-WEB-HISTORY", "Document history entity", "EUR");
        long entity = platform.legalEntities(admin).stream()
                .filter(row -> row.code().equals("INV-WEB-HISTORY")).findFirst().orElseThrow().id();
        platform.setEntityTimeZone(admin, entity, "Europe/Paris");
        catalog.createFamily(admin, entity, "HISTORY-FAMILY", "History fixtures");
        catalog.createCategory(admin, entity, "HISTORY-CATEGORY", "History fixtures", null);
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        long sku = catalog.createProduct(admin, entity, "HISTORY-SKU", "History SKU", "HISTORY-FAMILY",
                "HISTORY-CATEGORY", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "HISTORY-WH", "History warehouse", null);
        long source = inventory.createBin(admin, entity, warehouse, "HISTORY-SRC", "History source");
        long destination = inventory.createBin(admin, entity, warehouse, "HISTORY-DST", "History destination");
        var date = java.time.LocalDate.of(2030, 6, 15);
        var line = new StockItemRequest(sku, BigDecimal.ONE, "EA", new BigDecimal("4"),
                null, null, java.util.List.of(), "History line");

        long receipt = inventory.createReceipt(admin, entity, "WEB-HISTORY-RCV", source, date,
                "History receipt", java.util.List.of(line));
        inventory.cancelReceipt(admin, entity, receipt, "Supplier cancellation reason");
        long transfer = inventory.createTransfer(admin, entity, "WEB-HISTORY-TR", source, destination, date,
                "History transfer", java.util.List.of(line));
        inventory.cancelTransfer(admin, entity, transfer, "Transfer cancellation reason");
        long count = inventory.createCount(admin, entity, "WEB-HISTORY-COUNT", source, date);
        inventory.cancelCount(admin, entity, count, "Count cancellation reason");

        MockHttpSession viewer = session("viewer");
        viewer.setAttribute("entityId", entity);
        mvc.perform(get("/inventory/receipts/" + receipt).session(viewer))
                .andExpect(status().isOk()).andExpect(view().name("inventory/receipt"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Document history")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Supplier cancellation reason")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("[Europe/Paris]")));
        mvc.perform(get("/inventory/transfers/" + transfer).session(viewer))
                .andExpect(status().isOk()).andExpect(view().name("inventory/transfer"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Transfer cancellation reason")));
        mvc.perform(get("/inventory/counts/" + count).session(viewer))
                .andExpect(status().isOk()).andExpect(view().name("inventory/count"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Count cancellation reason")));
    }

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

    /** Reorder threshold controls stay uniquely labelable and the stock table remains keyboard-scrollable. */
    @Test
    void serialStockRowsHaveUniqueThresholdIdsAndFocusableScrollRegion() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "INV-WEB-THRESHOLD", "Threshold entity", "EUR");
        long entity = platform.legalEntities(admin).stream()
                .filter(row -> row.code().equals("INV-WEB-THRESHOLD")).findFirst().orElseThrow().id();
        catalog.createFamily(admin, entity, "THRESHOLD-FAMILY", "Threshold fixtures");
        catalog.createCategory(admin, entity, "THRESHOLD-CATEGORY", "Threshold fixtures", null);
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        long sku = catalog.createProduct(admin, entity, "THRESHOLD-SKU", "Threshold serial SKU",
                "THRESHOLD-FAMILY", "THRESHOLD-CATEGORY", "EA", TrackingPolicy.SERIAL,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "THRESHOLD-WH", "Threshold warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "THRESHOLD-BIN", "Threshold bin");
        long receipt = inventory.createReceipt(admin, entity, "THRESHOLD-RCV", bin,
                java.time.LocalDate.of(2030, 6, 15), "Two serials", java.util.List.of(
                        new StockItemRequest(sku, BigDecimal.ONE, "EA", BigDecimal.TEN,
                                null, null, java.util.List.of("THRESHOLD-SERIAL-A"), "First serial"),
                        new StockItemRequest(sku, BigDecimal.ONE, "EA", BigDecimal.TEN,
                                null, null, java.util.List.of("THRESHOLD-SERIAL-B"), "Second serial")));
        inventory.postReceipt(admin, entity, receipt);
        inventory.setReorderPoint(admin, entity, bin, sku, BigDecimal.ONE);
        assertEquals(2, inventory.searchStock(admin, entity, "", null, bin, 0, 20).entries().size());

        MockHttpSession session = session("admin");
        session.setAttribute("entityId", entity);
        String html = mvc.perform(get("/inventory").session(session))
                .andExpect(status().isOk()).andExpect(view().name("inventory/index"))
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertAll(
                () -> assertTrue(html.contains("for=\"reorder0\""), "first row label must target its input"),
                () -> assertTrue(html.contains("id=\"reorder0\""), "first row input id must be unique"),
                () -> assertTrue(html.contains("for=\"reorder1\""), "second row label must target its input"),
                () -> assertTrue(html.contains("id=\"reorder1\""), "second row input id must be unique"),
                () -> assertTrue(html.contains("<div class=\"table-responsive\" role=\"region\" "
                        + "aria-label=\"Stock and reorder thresholds\" tabindex=\"0\">"),
                        "stock table scroll region must be named and keyboard-focusable"));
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

    /** INV-WIP-01: the ordinary return route rejects an unknown source before exact retry lookup. */
    @Test
    void returnRouteRejectsExactRetryForUnknownLegacySource() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "WEB-WIP-RET", "WIP return entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(row -> row.code().equals("WEB-WIP-RET"))
                .findFirst().orElseThrow().id();
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(admin, entity, "WEB-WIP-F", "WIP return family");
        catalog.createCategory(admin, entity, "WEB-WIP-C", "WIP return category", null);
        long sku = catalog.createProduct(admin, entity, "WEB-WIP-SKU", "WIP return SKU", "WEB-WIP-F",
                "WEB-WIP-C", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "WEB-WIP-WH", "WIP return warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "WEB-WIP-BIN", "WIP return bin");
        var date = java.time.LocalDate.of(2030, 6, 15);
        long receipt = inventory.createReceipt(admin, entity, "WEB-WIP-RCV", bin, date, "WIP return stock",
                java.util.List.of(new StockItemRequest(sku, BigDecimal.ONE, "EA", new BigDecimal("4"),
                        null, null, java.util.List.of(), "WIP stock")));
        inventory.postReceipt(admin, entity, receipt);
        var issue = inventory.issue(admin, entity, "WEB-WIP-ISS", bin, date, "WIP return issue",
                java.util.List.of(new StockItemRequest(sku, BigDecimal.ONE, "EA", BigDecimal.ZERO,
                        null, null, java.util.List.of(), "WIP source")));
        String reference = "WEB-WIP-RETURN";
        long original = inventory.receiveReturn(admin, entity, reference, issue.id(), 1, bin,
                BigDecimal.ONE, date.plusDays(1), true, "Legacy return replay");
        jdbc.update("DELETE FROM inventory_wip_disposition_state WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ?",
                entity, issue.id(), 1);
        int movementCount = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entity);
        int auditCount = platform.audit(admin).size();
        MockHttpSession session = session("admin");
        session.setAttribute("entityId", entity);

        mvc.perform(post("/inventory/returns").session(session).param("reference", reference)
                        .param("issueMovementId", Long.toString(issue.id())).param("issueLineNumber", "1")
                        .param("destinationBinId", Long.toString(bin)).param("quantity", "1")
                        .param("date", date.plusDays(1).toString()).param("restockable", "true")
                        .param("reason", "Legacy return replay"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("verified unlinked")));

        assertEquals(original, inventory.searchMovements(admin, entity, reference, 0, 10)
                .entries().getFirst().id());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_return WHERE entity_id = ?",
                Integer.class, entity));
        assertEquals(movementCount, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ?",
                Integer.class, entity));
        assertEquals(auditCount, platform.audit(admin).size());
    }

    /** INV-TRACE-02: real lot/serial links lead to exact mixed-document trace with currency and errors. */
    @Test
    void exactTracePageRendersMatchingLinesAndEntityErrors() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "INV-WEB-TRACE", "Trace page entity", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(row -> row.code().equals("INV-WEB-TRACE"))
                .findFirst().orElseThrow().id();
        catalog.createFamily(admin, entity, "TRACE-FAMILY", "Trace fixtures");
        catalog.createCategory(admin, entity, "TRACE-CATEGORY", "Trace category", null);
        catalog.createUnit(admin, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        long lotSku = catalog.createProduct(admin, entity, "TRACE-LOT-SKU", "Trace lot", "TRACE-FAMILY",
                "TRACE-CATEGORY", "EA", TrackingPolicy.LOT, null, null, null, null, null, Map.of());
        long serialSku = catalog.createProduct(admin, entity, "TRACE-SER-SKU", "Trace serial", "TRACE-FAMILY",
                "TRACE-CATEGORY", "EA", TrackingPolicy.SERIAL, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(admin, entity, lotSku, CatalogLifecycle.ACTIVE);
        catalog.changeLifecycle(admin, entity, serialSku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(admin, entity, "TRACE-WH", "Trace warehouse", null);
        long bin = inventory.createBin(admin, entity, warehouse, "TRACE-BIN", "Trace bin");
        var date = java.time.LocalDate.of(2030, 6, 15);
        var lot = new org.kitchensink.erp.inventory.api.StockItemRequest(lotSku, new BigDecimal("2"), "EA",
                new BigDecimal("4"), "TRACE.UI", date.plusDays(20), java.util.List.of(), "Lot receipt");
        var serial = new org.kitchensink.erp.inventory.api.StockItemRequest(serialSku, BigDecimal.ONE, "EA",
                new BigDecimal("7"), null, null, java.util.List.of("TRACE.UI"), "Serial receipt");
        long receipt = inventory.createReceipt(admin, entity, "WEB-TRACE-RCV", bin, date,
                "Mixed trace receipt", java.util.List.of(lot, serial));
        inventory.postReceipt(admin, entity, receipt);
        var issue = inventory.issue(admin, entity, "WEB-TRACE-ISS", bin, date, "Issue one lot unit", java.util.List.of(
                new org.kitchensink.erp.inventory.api.StockItemRequest(lotSku, BigDecimal.ONE, "EA",
                        BigDecimal.ZERO, "TRACE.UI", null, java.util.List.of(), "Lot issue")));
        inventory.receiveReturn(admin, entity, "WEB-TRACE-RET", issue.id(), 1, bin, BigDecimal.ONE,
                date.plusDays(1), true, "Resalable trace return");
        MockHttpSession session = session("viewer");
        session.setAttribute("entityId", entity);
        mvc.perform(get("/inventory/lots").session(session)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/inventory/trace?")));
        mvc.perform(get("/inventory/serials").session(session)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/inventory/trace?")));
        mvc.perform(get("/inventory/trace").session(session).param("skuId", Long.toString(lotSku))
                        .param("batchCode", "TRACE.UI"))
                .andExpect(status().isOk()).andExpect(view().name("inventory/trace"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Restock")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(issue.id() + ":1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("8.00 EUR")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("4.00 EUR")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("7.00 EUR"))));
        mvc.perform(get("/inventory/trace").session(session).param("skuId", Long.toString(lotSku))
                        .param("batchCode", "TRACE.UI").param("page", "1"))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("No movement lines on this page")));
        mvc.perform(get("/inventory/trace").session(session).param("skuId", Long.toString(lotSku))
                        .param("batchCode", "NO-SUCH")).andExpect(status().isNotFound());
        mvc.perform(get("/inventory/trace").session(session).param("skuId", Long.toString(lotSku))
                        .param("batchCode", "TRACE.UI").param("page", "-1")).andExpect(status().isBadRequest());
        platform.setViewerEntityAccess(admin, entity, false);
        mvc.perform(get("/inventory/trace").session(session).param("skuId", Long.toString(lotSku))
                        .param("batchCode", "TRACE.UI")).andExpect(status().isForbidden());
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
