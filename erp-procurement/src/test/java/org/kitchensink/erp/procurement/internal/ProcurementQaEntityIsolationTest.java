// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Independently checks that purchase orders cannot mix records from different entities. */
@SpringBootTest(classes = ProcurementTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:procurement_qa_entity_isolation;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration"
})
class ProcurementQaEntityIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate ORDER_DATE = LocalDate.of(2025, 1, 15);

    @Autowired private ProcurementService procurement;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private JdbcTemplate jdbc;

    /** Foreign suppliers and SKUs reject without leaving partial order records. */
    @Test
    void purchaseOrderRejectsSupplierAndSkuFromAnotherEntityWithoutPersistence() {
        platform.createLegalEntity(ADMIN, "QA-PROC-OTHER", "Procurement QA other books", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-PROC-OTHER"))
                .findFirst().orElseThrow().id();
        long localSupplier = supplier(1, "QA-PROC-LOCAL-SUP", "Local supplier", "QA-LOCAL-VENDOR");
        long foreignSupplier = supplier(otherEntity, "QA-PROC-FOREIGN-SUP", "Foreign supplier",
                "QA-FOREIGN-VENDOR");
        long localSku = sku(1, "LOCAL");
        long foreignSku = sku(otherEntity, "FOREIGN");

        int ordersBefore = count("SELECT COUNT(*) FROM procurement_purchase_order WHERE entity_id = 1");
        int linesBefore = count("SELECT COUNT(*) FROM procurement_purchase_order_line WHERE entity_id = 1");
        int historyBefore = count("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'ORDER'");

        assertThrows(IllegalArgumentException.class, () -> procurement.createPurchaseOrder(ADMIN, 1,
                "QA-PROC-FOREIGN-SUPPLIER", foreignSupplier, "EUR", ORDER_DATE,
                List.of(new PurchaseOrderLineRequest(localSku, BigDecimal.ONE, "EA",
                        new BigDecimal("2.00"), "Foreign supplier reference"))));
        assertThrows(IllegalArgumentException.class, () -> procurement.createPurchaseOrder(ADMIN, 1,
                "QA-PROC-FOREIGN-SKU", localSupplier, "EUR", ORDER_DATE,
                List.of(new PurchaseOrderLineRequest(foreignSku, BigDecimal.ONE, "EA",
                        new BigDecimal("2.00"), "Foreign SKU reference"))));

        assertEquals(ordersBefore, count("SELECT COUNT(*) FROM procurement_purchase_order WHERE entity_id = 1"));
        assertEquals(linesBefore, count("SELECT COUNT(*) FROM procurement_purchase_order_line WHERE entity_id = 1"));
        assertEquals(historyBefore, count("SELECT COUNT(*) FROM procurement_history "
                + "WHERE entity_id = 1 AND document_type = 'ORDER'"));
    }

    private long supplier(long entityId, String reference, String name, String identifier) {
        return crm.createAccount(ADMIN, entityId, reference, name, AccountType.ORGANIZATION,
                null, null, identifier);
    }

    private long sku(long entityId, String suffix) {
        String familyCode = "QA-PROC-FAM-" + suffix;
        String categoryCode = "QA-PROC-CAT-" + suffix;
        String skuCode = "QA-PROC-SKU-" + suffix;
        catalog.createFamily(ADMIN, entityId, familyCode, "Procurement QA " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "Procurement QA category " + suffix, null);
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, skuCode, "Procurement QA item " + suffix,
                familyCode, categoryCode, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}