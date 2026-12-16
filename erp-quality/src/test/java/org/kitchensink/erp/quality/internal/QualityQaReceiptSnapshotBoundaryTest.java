// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityReceiptLineSnapshot;
import org.kitchensink.erp.quality.config.QualityConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Independently checks receipt-line snapshot values exposed by Quality's public plan API. */
@SpringBootTest(classes = QualityQaReceiptSnapshotBoundaryTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QualityQaReceiptSnapshotBoundaryTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final String ENTITY_CODE = "QA-SNAPSHOT-469";
    private static final String SKU_CODE = "QA-SNAPSHOT-SKU";
    private static final String PRODUCT_NAME = "Receipt Snapshot QA Item";
    private static final String UNIT_CODE = "QAE";
    private static final String LOT_CODE = "QA-LOT-469";
    private static final LocalDate RECEIPT_DATE = LocalDate.of(2032, 2, 28);
    private static final LocalDate EXPIRY_DATE = LocalDate.of(2032, 2, 29);
    private static final Instant NOW = Instant.parse("2032-02-28T12:00:00Z");
    private static final InspectionSamplingPolicy POLICY = new InspectionSamplingPolicy(5, 1, 3);
    private static final String PLAN_EVIDENCE = "SOP-QA-SNAPSHOT-469";
    private static final String PLAN_NOTE = "Snapshot date and quantity boundary";

    @TempDir
    static Path tempDir;

    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @Autowired QualityInspectionPlanService inspections;
    @Autowired JdbcTemplate jdbc;

    /** QLT-INSPECT-QA-10: posted receipt quantities and expiry survive Quality persistence/reload. */
    @Test
    void persistsReceiptDateQuantityAndCriteriaSnapshotAcrossRestart() {
        platform.createLegalEntity(ADMIN, ENTITY_CODE, "Quality snapshot boundary test", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(ENTITY_CODE)).findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, entityId, UNIT_CODE, "QA each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, "QASF", "Quality snapshot family");
        catalog.createCategory(ADMIN, entityId, "QASC", "Quality snapshot category", null);
        long skuId = catalog.createProduct(ADMIN, entityId, SKU_CODE, PRODUCT_NAME, "QASF", "QASC", UNIT_CODE,
                TrackingPolicy.LOT, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QASW", "QA snapshot warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "QASB", "QA snapshot bin");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "QA-RECEIPT-469", binId, RECEIPT_DATE,
                "QA receipt snapshot", List.of(new StockItemRequest(skuId, new BigDecimal("10.000"), UNIT_CODE,
                        new BigDecimal("2.50"), LOT_CODE, EXPIRY_DATE, List.of(), "Snapshot boundary")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        InventoryReceipt receipt = inventory.receipt(ADMIN, entityId, receiptId);
        String requestKey = UUID.nameUUIDFromBytes("quality-qa-snapshot-469".getBytes(StandardCharsets.UTF_8))
                .toString();
        QualityInspectionPlanRequest request = new QualityInspectionPlanRequest(requestKey, receiptId, 1, POLICY,
                PLAN_EVIDENCE, PLAN_NOTE);

        QualityInspectionPlan created = inspections.openPlan(ADMIN, entityId, request);
        assertSnapshot(receipt, created, entityId, skuId);
        jdbc.execute("SHUTDOWN");

        QualityInspectionPlan reloaded = inspections.plan(ADMIN, entityId, created.id());

        assertEquals(created, reloaded);
        assertSnapshot(receipt, reloaded, entityId, skuId);
    }

    /** Confirms the public Quality snapshot retains posted receipt details and plan criteria. */
    private static void assertSnapshot(InventoryReceipt receipt, QualityInspectionPlan plan,
                                       long entityId, long skuId) {
        InventoryReceiptLine receiptLine = receipt.lines().getFirst();
        QualityReceiptLineSnapshot snapshot = plan.sourceLine();
        assertEquals("POSTED", receipt.status());
        assertEquals(RECEIPT_DATE, receipt.receiptDate());
        assertEquals(entityId, snapshot.entityId());
        assertEquals(receipt.id(), snapshot.receiptId());
        assertEquals(receipt.reference(), snapshot.receiptReference());
        assertEquals(receipt.status(), snapshot.receiptStatus());
        assertEquals(receiptLine.lineNumber(), snapshot.lineNumber());
        assertEquals(skuId, snapshot.skuId());
        assertEquals(SKU_CODE, snapshot.skuCode());
        assertEquals(PRODUCT_NAME, snapshot.productName());
        assertEquals(UNIT_CODE, snapshot.unitCode());
        assertEquals(0, new BigDecimal("10.000").compareTo(snapshot.quantity()));
        assertEquals(0, new BigDecimal("10.000").compareTo(snapshot.baseQuantity()));
        assertEquals(LOT_CODE, snapshot.lotCode());
        assertEquals(EXPIRY_DATE, snapshot.expiresOn());
        assertEquals(List.of(), snapshot.serialNumbers());
        assertEquals(10, plan.lotUnitCount());
        assertEquals(POLICY, plan.policy());
        assertEquals(PLAN_EVIDENCE, plan.planEvidenceReference());
        assertEquals(PLAN_NOTE, plan.note());
    }

    /** Imports the real service modules while supplying only Quality's unrelated Procurement port. */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, InventoryConfiguration.class,
            QualityConfiguration.class, TestPorts.class})
    static class TestApplication {}

    /** Supplies a deterministic clock and the unused Quality-owned Procurement dependency. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        @Bean
        ProcurementService testProcurementService() {
            return org.mockito.Mockito.mock(ProcurementService.class);
        }

        @Bean
        @Primary
        Clock fixedQualityClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    /** Configures a disposable file-backed H2 database for restart verification. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + tempDir.resolve("quality-qa-snapshot").toAbsolutePath());
    }
}