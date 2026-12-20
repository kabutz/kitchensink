// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityDispositionRequest;
import org.kitchensink.erp.quality.api.QualityDispositionType;
import org.kitchensink.erp.quality.api.QualityInspectionDisposition;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.quality.config.QualityConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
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

/** Verifies Quality quarantine/release decisions against real Inventory-owned holds. */
@SpringBootTest(classes = QualityInspectionDispositionServiceTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QualityInspectionDispositionServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant NOW = Instant.parse("2030-07-12T10:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2030, 7, 12);
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path tempDir;

    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @Autowired QualityInspectionPlanService inspections;
    @Autowired QualityInspectionDispositionService dispositions;
    @Autowired JdbcTemplate jdbc;
    @Autowired AuditFailureSwitch auditFailure;

    private long entityId;
    private long warehouseId;
    private long binId;
    private long lotSkuId;
    private String suffix;

    /** Creates a fresh entity, LOT SKU, warehouse and bin. */
    @BeforeEach
    void setUp() {
        auditFailure.failDisposition = false;
        suffix = Integer.toString(RUN.incrementAndGet());
        entityId = newEntity("QDISP-" + suffix);
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, "F" + suffix, "Family " + suffix);
        catalog.createCategory(ADMIN, entityId, "C" + suffix, "Category " + suffix, null);
        lotSkuId = product("LOT-SKU-" + suffix, TrackingPolicy.LOT);
        warehouseId = inventory.createWarehouse(ADMIN, entityId, "QWH", "Quality warehouse", null);
        binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA", "Quality receiving bin");
    }

    /** QLT-DISP-01: a finding-only plan can be quarantined; availability drops, on-hand stays, retry is exact. */
    @Test
    void quarantineHoldsWholeLineAndReplaysExactRetry() {
        QualityInspectionPlan plan = plan(lotReceipt("10"));
        QualityDispositionRequest request = quarantine("q1");

        QualityInspectionDisposition result = dispositions.record(ADMIN, entityId, plan.id(), request);

        assertEquals(new BigDecimal("10.000000"), result.quantity().setScale(6));
        assertEquals(1, result.effects().size());
        assertEquals("LOT-" + suffix, result.effects().getFirst().batchCode());
        assertEquals(new BigDecimal("0"), available(lotSkuId).stripTrailingZeros().max(BigDecimal.ZERO)
                .setScale(0));
        assertEquals(0, new BigDecimal("10").compareTo(onHand(lotSkuId)));
        assertEquals(result, dispositions.record(ADMIN, entityId, plan.id(), request));
        assertEquals(1, count("quality_inspection_disposition"));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                new QualityDispositionRequest(request.requestKey(), QualityDispositionType.QUARANTINE, null,
                        "OTHER-EVIDENCE", "changed")));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                quarantine("q2")));
        assertEquals(List.of(result), dispositions.dispositions(VIEWER, entityId, plan.id()));
    }

    /** QLT-DISP-02: release needs an acceptable finding and a quarantine; a rejected plan stays held. */
    @Test
    void releaseRequiresAcceptableFindingAndQuarantine() {
        QualityInspectionPlan plan = plan(lotReceipt("10"));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                release("r0", "1")));
        dispositions.record(ADMIN, entityId, plan.id(), quarantine("q1"));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                release("r1", "1")));
        inspections.recordResult(ADMIN, entityId, plan.id(), result("rejected", 3, 3));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                release("r2", "1")));
        assertEquals(0, BigDecimal.ZERO.compareTo(available(lotSkuId)));
    }

    /** QLT-DISP-03: partial releases are exact, bounded and replay their original results. */
    @Test
    void partialReleasesAreBoundedAndReplayOriginalResult() {
        QualityInspectionPlan plan = plan(lotReceipt("10"));
        dispositions.record(ADMIN, entityId, plan.id(), quarantine("q1"));
        assertEquals(QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE,
                inspections.recordResult(ADMIN, entityId, plan.id(), result("accepted", 5, 1)).status());

        QualityDispositionRequest first = release("r1", "4");
        QualityInspectionDisposition released = dispositions.record(ADMIN, entityId, plan.id(), first);
        dispositions.record(ADMIN, entityId, plan.id(), release("r2", "5"));

        assertEquals(0, new BigDecimal("9").compareTo(available(lotSkuId)));
        assertEquals(released, dispositions.record(ADMIN, entityId, plan.id(), first));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                release("r1", "3")));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                release("r3", "2")));
        dispositions.record(ADMIN, entityId, plan.id(), release("r4", "1"));
        assertEquals(0, new BigDecimal("10").compareTo(available(lotSkuId)));
        assertEquals(4, dispositions.dispositions(ADMIN, entityId, plan.id()).size());
    }

    /** QLT-DISP-04: serialized stock fans out to one hold per serial and releases in canonical order. */
    @Test
    void serialStockUsesOneHoldPerSerial() {
        long serialSku = product("SER-SKU-" + suffix, TrackingPolicy.SERIAL);
        long receiptId = inventory.createReceipt(ADMIN, entityId, "SER-" + suffix, binId, DATE, "Serial receipt",
                List.of(new StockItemRequest(serialSku, new BigDecimal("3"), "EA", new BigDecimal("4.00"),
                        null, null, List.of("S-" + suffix + "-C", "S-" + suffix + "-A", "S-" + suffix + "-B"),
                        "Serial lot")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        QualityInspectionPlan plan = inspections.openPlan(ADMIN, entityId, new QualityInspectionPlanRequest(
                key("serial-plan"), receiptId, 1, new InspectionSamplingPolicy(2, 0, 1), "SOP", "Serial plan"));

        QualityInspectionDisposition held = dispositions.record(ADMIN, entityId, plan.id(), quarantine("q1"));

        assertEquals(List.of("S-" + suffix + "-A", "S-" + suffix + "-B", "S-" + suffix + "-C"),
                held.effects().stream().map(effect -> effect.batchCode()).toList());
        assertEquals(0, BigDecimal.ZERO.compareTo(available(serialSku)));
        inspections.recordResult(ADMIN, entityId, plan.id(), result("serial-ok", 2, 0));
        QualityInspectionDisposition released = dispositions.record(ADMIN, entityId, plan.id(), release("r1", "2"));
        assertEquals(2, released.effects().size());
        assertEquals(0, new BigDecimal("2").compareTo(available(serialSku)));
    }

    /** QLT-DISP-05: only administrators write, entities are isolated and audit failure rolls everything back. */
    @Test
    void enforcesPermissionsEntityScopeAndRollsBackOnAuditFailure() {
        QualityInspectionPlan plan = plan(lotReceipt("10"));
        long foreign = newEntity("QDISP-OTHER-" + suffix);
        assertThrows(SecurityException.class, () -> dispositions.record(VIEWER, entityId, plan.id(),
                quarantine("q1")));
        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, foreign, plan.id(),
                quarantine("q1")));
        assertThrows(IllegalArgumentException.class, () -> dispositions.dispositions(ADMIN, foreign, plan.id()));

        auditFailure.failDisposition = true;
        assertThrows(IllegalStateException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                quarantine("q1")));
        auditFailure.failDisposition = false;

        assertEquals(0, count("quality_inspection_disposition"));
        assertEquals(0, count("quality_disposition_hold_effect"));
        assertEquals(0, new BigDecimal("10").compareTo(available(lotSkuId)));
        dispositions.record(ADMIN, entityId, plan.id(), quarantine("q1"));
    }

    /** QLT-DISP-06: Inventory refuses a hold over reserved stock and Quality records nothing. */
    @Test
    void reservedStockCannotBeQuarantinedAndLeavesNoDisposition() {
        QualityInspectionPlan plan = plan(lotReceipt("10"));
        inventory.reserve(ADMIN, entityId, "RES-" + suffix, lotSkuId, new BigDecimal("4"), "EA", DATE,
                "LOT-" + suffix, null);

        assertThrows(IllegalArgumentException.class, () -> dispositions.record(ADMIN, entityId, plan.id(),
                quarantine("q1")));

        assertEquals(0, count("quality_inspection_disposition"));
    }

    private long newEntity(String code) {
        platform.createLegalEntity(ADMIN, code, "Disposition test " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    private long product(String code, TrackingPolicy policy) {
        long id = catalog.createProduct(ADMIN, entityId, code, "Product " + code, "F" + suffix, "C" + suffix,
                "EA", policy, null, null, null, null, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, entityId, id, CatalogLifecycle.ACTIVE);
        return id;
    }

    private long lotReceipt(String quantity) {
        long receiptId = inventory.createReceipt(ADMIN, entityId, "RECEIPT-" + suffix, binId, DATE, "Lot receipt",
                List.of(new StockItemRequest(lotSkuId, new BigDecimal(quantity), "EA", new BigDecimal("2.50"),
                        "LOT-" + suffix, DATE.plusDays(120), List.of(), "Incoming lot")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        return receiptId;
    }

    private QualityInspectionPlan plan(long receiptId) {
        return inspections.openPlan(ADMIN, entityId, new QualityInspectionPlanRequest(key("plan-" + receiptId),
                receiptId, 1, new InspectionSamplingPolicy(5, 1, 3), "SOP-QA-" + suffix, "Sample plan"));
    }

    private QualityDispositionRequest quarantine(String label) {
        return new QualityDispositionRequest(key(label), QualityDispositionType.QUARANTINE, null,
                "DISP-" + suffix, "Hold pending inspection " + label);
    }

    private QualityDispositionRequest release(String label, String quantity) {
        return new QualityDispositionRequest(key(label), QualityDispositionType.RELEASE, new BigDecimal(quantity),
                "DISP-" + suffix, "Release after acceptance " + label);
    }

    private QualityInspectionResultRequest result(String label, int inspected, int defects) {
        return new QualityInspectionResultRequest(key(label), inspected, defects, "RESULT-" + suffix, label);
    }

    private static String key(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    private BigDecimal available(long skuId) {
        return inventory.searchStock(ADMIN, entityId, "", warehouseId, binId, 0, 100).entries().stream()
                .filter(row -> row.skuId() == skuId).map(InventoryBalance::available)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal onHand(long skuId) {
        return inventory.searchStock(ADMIN, entityId, "", warehouseId, binId, 0, 100).entries().stream()
                .filter(row -> row.skuId() == skuId).map(InventoryBalance::onHand)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Long.class, entityId);
    }

    /** Imports the real owner services and Quality composition. */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, InventoryConfiguration.class,
            QualityConfiguration.class, TestPorts.class})
    static class TestApplication {}

    /** Supplies the Procurement port, a fixed clock and an audit failpoint. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        @Bean AuditFailureSwitch auditFailureSwitch() { return new AuditFailureSwitch(); }
        @Bean ProcurementService testProcurementService() { return org.mockito.Mockito.mock(ProcurementService.class); }

        @Bean
        @Primary
        PlatformService auditedPlatformService(@Qualifier("platformService") PlatformService delegate,
                                               AuditFailureSwitch auditFailureSwitch) {
            return (PlatformService) Proxy.newProxyInstance(PlatformService.class.getClassLoader(),
                    new Class<?>[]{PlatformService.class}, (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(delegate, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                        if ("recordAuditEvent".equals(method.getName()) && auditFailureSwitch.failDisposition
                                && args != null && args.length == 2 && args[1] instanceof String message
                                && message.contains("disposition")) {
                            throw new IllegalStateException("Quality disposition audit unavailable");
                        }
                        return result;
                    });
        }

        @Bean
        @Primary
        Clock fixedQualityClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    /** Uses a disposable file-backed H2 database. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + tempDir.resolve("quality-disposition").toAbsolutePath());
    }

    /** Test-only switch used to fail the shared Platform audit participant. */
    static class AuditFailureSwitch {
        volatile boolean failDisposition;
    }
}
