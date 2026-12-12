// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.Parcel;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryTraceEntry;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetHistoryEntry;
import org.kitchensink.erp.service.api.InstalledAssetPage;
import org.kitchensink.erp.service.api.InstalledAssetRegistrationRequest;
import org.kitchensink.erp.service.api.InstalledAssetSnapshot;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.WarrantyCoverageStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies persisted Service assets against public source DTO contracts and transaction boundaries. */
@SpringBootTest(classes = InstalledAssetServiceTest.TestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:service_installed_asset_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/service/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class InstalledAssetServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1;
    private static final long ACCOUNT_ID = 22;
    private static final long SKU_ID = 33;
    private static final int SALES_LINE_NUMBER = 2;
    private static final int MOVEMENT_LINE_NUMBER = 3;
    private static final LocalDate MOVEMENT_DATE = LocalDate.of(2026, 3, 10);
    private static final LocalDate COVERAGE_START = LocalDate.of(2026, 1, 1);
    private static final LocalDate COVERAGE_END = LocalDate.of(2026, 12, 31);
    private static final Instant NOW = Instant.parse("2026-03-15T10:15:30Z");
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired InstalledAssetService assets;
    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired CrmService crm;
    @Autowired SalesService sales;
    @Autowired FulfillmentService fulfillment;
    @Autowired InventoryService inventory;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @BeforeEach
    void resetFixtures() {
        jdbc.update("DELETE FROM service_installed_asset_event");
        jdbc.update("DELETE FROM service_installed_asset_exclusion");
        jdbc.update("DELETE FROM service_installed_asset");
        reset(platform, catalog, crm, sales, fulfillment, inventory);
        when(platform.legalEntity(any(Actor.class), anyLong())).thenAnswer(invocation -> {
            long entityId = invocation.getArgument(1);
            return new LegalEntity(entityId, "ENTITY-" + entityId, "Entity " + entityId, "EUR");
        });
        when(platform.localActor("admin")).thenReturn(ADMIN);
        when(platform.localActor("viewer")).thenReturn(VIEWER);
        when(platform.entityPageSize(any(Actor.class), anyLong())).thenReturn(25);
    }

    /** SRV-ASSET-01: snapshots exact delivered shipment lineage and evaluates stored inclusive warranty dates. */
    @Test
    void registersDeliveredSerialAndReturnsExactRetryWithoutAnotherAudit() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "UNIT-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAssetRegistrationRequest request = request("asset-request-" + fixture, shipmentId, serial);

        InstalledAsset created = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, request);
        InstalledAsset replay = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, request);

        assertEquals(created, replay);
        assertEquals(created, assets.installedAsset(VIEWER, ENTITY_ID, created.id()));
        assertEquals(ACCOUNT_ID, created.snapshot().customerAccountId());
        assertEquals(SKU_ID, created.snapshot().skuId());
        assertEquals(shipmentId + 2000, created.snapshot().sourceSalesOrderId());
        assertEquals(shipmentId, created.snapshot().sourceShipmentId());
        assertEquals("CUST-" + ACCOUNT_ID, created.customerReference());
        assertEquals("SKU-SERIAL-EQUIPMENT", created.skuCode());
        assertEquals("WARRANTY-DOC-" + fixture, created.warrantyEvidenceReference());
        assertEquals(NOW, created.registeredAt());
        assertEquals(1, created.history().size());
        assertEquals("REGISTERED", created.history().getFirst().eventType());
        assertEquals(Set.of("MISUSE"), created.snapshot().excludedIssueCodes());
        assertEquals(WarrantyCoverageStatus.COVERED,
                assets.evaluateWarranty(VIEWER, ENTITY_ID, created.id(), COVERAGE_START, "NORMAL").status());
        assertEquals(WarrantyCoverageStatus.COVERED,
                assets.evaluateWarranty(VIEWER, ENTITY_ID, created.id(), COVERAGE_END, "NORMAL").status());
        assertEquals(WarrantyCoverageStatus.EXCLUDED,
                assets.evaluateWarranty(VIEWER, ENTITY_ID, created.id(), COVERAGE_END, "misuse").status());
        assertEquals(List.of(serial), assets.searchInstalledAssets(VIEWER, ENTITY_ID, serial, 0, 10)
                .entries().stream().map(asset -> asset.snapshot().serialCode()).toList());
        assertTrue(assets.searchInstalledAssets(VIEWER, ENTITY_ID, "%", 0, 10).entries().isEmpty());
        verify(platform, times(1)).recordAuditEvent(eq(ADMIN), anyString());
        verify(fulfillment, times(1)).shipment(eq(ADMIN), eq(ENTITY_ID), eq(shipmentId));
    }

    /** SRV-ASSET-02: rejects changed request-key content and a second key for the same entity/SKU/serial. */
    @Test
    void rejectsChangedRetryAndDuplicateInstalledSerial() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "DUPLICATE-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAssetRegistrationRequest request = request("asset-request-" + fixture, shipmentId, serial);
        InstalledAsset created = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, request);
        InstalledAssetRegistrationRequest changed = new InstalledAssetRegistrationRequest(request.requestKey(),
                shipmentId, serial, COVERAGE_START, COVERAGE_END.plusDays(1), Set.of("MISUSE"),
                request.warrantyEvidenceReference());

        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, changed));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("different-key-" + fixture, shipmentId, serial)));
        assertEquals(created, assets.installedAsset(ADMIN, ENTITY_ID, created.id()));
        assertEquals(1, count("service_installed_asset"));
        assertEquals(1, count("service_installed_asset_event"));
        verify(platform, times(1)).recordAuditEvent(eq(ADMIN), anyString());
    }

    /** SRV-ASSET-CONTRACT-01: rejects malformed public requests, snapshots, history and pages. */
    @Test
    void rejectsInvalidAssetRequestsAndPublicValueObjects() {
        String serial = "CONTRACT-1";
        InstalledAssetRegistrationRequest validRequest = request("contract-request", 77, serial);
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("bad key", 77,
                serial, COVERAGE_START, COVERAGE_END, Set.of(), "warranty-doc"));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("bad-shipment", 0,
                serial, COVERAGE_START, COVERAGE_END, Set.of(), "warranty-doc"));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("bad-serial", 77,
                "serial with spaces", COVERAGE_START, COVERAGE_END, Set.of(), "warranty-doc"));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("bad-dates", 77,
                serial, COVERAGE_END, COVERAGE_START, Set.of(), "warranty-doc"));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("no-evidence", 77,
                serial, COVERAGE_START, COVERAGE_END, Set.of(), " "));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("long-evidence", 77,
                serial, COVERAGE_START, COVERAGE_END, Set.of(), "E".repeat(161)));
        Set<String> excessiveExclusions = IntStream.range(0, 101).mapToObj(index -> "ISSUE-" + index)
                .collect(Collectors.toSet());
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("too-many-issues", 77,
                serial, COVERAGE_START, COVERAGE_END, excessiveExclusions, "warranty-doc"));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetRegistrationRequest("bad-issue", 77,
                serial, COVERAGE_START, COVERAGE_END, Set.of("issue code"), "warranty-doc"));
        assertEquals(serial, validRequest.serialCode());

        InstalledAssetSnapshot snapshot = validSnapshot(serial);
        InstalledAssetHistoryEntry event = new InstalledAssetHistoryEntry(1, "REGISTERED", "registration", "admin", NOW);
        List<InstalledAssetHistoryEntry> history = List.of(event);
        assertInvalidAsset(0, snapshot, "CRM-1", "Customer", "SKU-1", "Equipment", "SO-1", "SHIP-1",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, " ", "Customer", "SKU-1", "Equipment", "SO-1", "SHIP-1",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, "CRM-1", " ", "SKU-1", "Equipment", "SO-1", "SHIP-1",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, "CRM-1", "Customer", " ", "Equipment", "SO-1", "SHIP-1",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, "CRM-1", "Customer", "SKU-1", " ", "SO-1", "SHIP-1",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, "CRM-1", "Customer", "SKU-1", "Equipment", " ", "SHIP-1",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, "CRM-1", "Customer", "SKU-1", "Equipment", "SO-1", " ",
                "warranty-doc", history);
        assertInvalidAsset(1, snapshot, "CRM-1", "Customer", "SKU-1", "Equipment", "SO-1", "SHIP-1",
                " ", history);
        assertInvalidAsset(1, snapshot, "CRM-1", "Customer", "SKU-1", "Equipment", "SO-1", "SHIP-1",
                "warranty-doc", List.of());

        assertThrows(IllegalArgumentException.class,
                () -> new InstalledAssetHistoryEntry(0, "REGISTERED", "detail", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new InstalledAssetHistoryEntry(1, " ", "detail", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new InstalledAssetHistoryEntry(1, "REGISTERED", " ", "admin", NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new InstalledAssetHistoryEntry(1, "REGISTERED", "detail", " ", NOW));

        InstalledAsset validAsset = assetValue(1, snapshot, "CRM-1", "Customer", "SKU-1", "Equipment",
                "SO-1", "SHIP-1", "warranty-doc", history);
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetPage(List.of(validAsset), -1, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetPage(List.of(validAsset), 1001, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetPage(List.of(validAsset), 0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetPage(List.of(validAsset), 0, 101, false));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetPage(List.of(validAsset, validAsset), 0, 1, false));
    }

    /** SRV-ASSET-06: invalid entity, identity, page and literal-search bounds fail before returning data. */
    @Test
    void rejectsSearchBoundsAndInvalidEntityIdentity() {
        assertThrows(IllegalArgumentException.class, () -> assets.searchInstalledAssets(VIEWER, 0, "", 0, 10));
        when(platform.legalEntity(eq(VIEWER), eq(2L))).thenReturn(new LegalEntity(3, "OTHER", "Other", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> assets.searchInstalledAssets(VIEWER, 2, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.searchInstalledAssets(VIEWER, ENTITY_ID, "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.searchInstalledAssets(VIEWER, ENTITY_ID, "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.searchInstalledAssets(VIEWER, ENTITY_ID, "", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> assets.searchInstalledAssets(VIEWER, ENTITY_ID, "", 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> assets.searchInstalledAssets(VIEWER, ENTITY_ID, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.installedAsset(VIEWER, ENTITY_ID, 0));
    }

    /** SRV-ASSET-07: rejects inconsistent order/customer/effect/trace data instead of persisting guessed ownership. */
    @Test
    void rejectsInconsistentSalesCrmAndInventoryLineage() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        long shipmentId = 1000L + fixture;
        String serial = "SOURCE-" + fixture;
        SourceFixture source = source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        when(sales.order(eq(ADMIN), eq(ENTITY_ID), eq(source.order().id())))
                .thenReturn(orderWith(source.order(), "WRONG-ORDER", ENTITY_ID, source.order().lines()));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("wrong-order-" + fixture, shipmentId, serial)));

        long foreignShipmentId = shipmentId + 10;
        String foreignSerial = "FOREIGN-SHIPMENT-" + fixture;
        source(ENTITY_ID, foreignShipmentId, foreignSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true,
                ENTITY_ID + 1, foreignShipmentId);
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("foreign-shipment-" + fixture, foreignShipmentId, foreignSerial)));

        long mismatchedShipmentId = shipmentId + 11;
        String mismatchedSerial = "MISMATCHED-SHIPMENT-" + fixture;
        source(ENTITY_ID, mismatchedShipmentId, mismatchedSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true,
                ENTITY_ID, mismatchedShipmentId + 1);
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("mismatched-shipment-" + fixture, mismatchedShipmentId, mismatchedSerial)));

        long secondShipment = shipmentId + 1;
        String secondSerial = "BUYER-" + fixture;
        SourceFixture buyer = source(ENTITY_ID, secondShipment, secondSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        CrmAccount foreignBuyer = new CrmAccount(buyer.customer().id(), ENTITY_ID + 1, buyer.customer().reference(),
                buyer.customer().name(), buyer.customer().type(), buyer.customer().parentAccountId(),
                buyer.customer().customerIdentifier(), buyer.customer().supplierIdentifier(), buyer.customer().creditStatus(),
                buyer.customer().marketingConsent(), buyer.customer().mergedIntoAccountId());
        when(crm.account(eq(ADMIN), eq(ENTITY_ID), eq(ACCOUNT_ID))).thenReturn(foreignBuyer);
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("foreign-buyer-" + fixture, secondShipment, secondSerial)));

        long thirdShipment = shipmentId + 2;
        String thirdSerial = "AMBIGUOUS-" + fixture;
        SourceFixture duplicate = source(ENTITY_ID, thirdShipment, thirdSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(ENTITY_ID), eq(thirdShipment)))
                .thenReturn(List.of(duplicate.effect(), duplicate.effect()));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("duplicate-effect-" + fixture, thirdShipment, thirdSerial)));

        long fourthShipment = shipmentId + 3;
        String fourthSerial = "RETURNED-" + fixture;
        SourceFixture returned = source(ENTITY_ID, fourthShipment, fourthSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(ENTITY_ID), eq(fourthShipment)))
                .thenReturn(List.of(effectWith(returned.effect(), 700L, BigDecimal.ONE, BigDecimal.ONE.negate())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("returned-effect-" + fixture, fourthShipment, fourthSerial)));

        long fifthShipment = shipmentId + 4;
        String fifthSerial = "QUANTITY-" + fixture;
        SourceFixture wrongQuantity = source(ENTITY_ID, fifthShipment, fifthSerial, TrackingPolicy.SERIAL,
                "DELIVERED", null, true);
        when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(ENTITY_ID), eq(fifthShipment)))
                .thenReturn(List.of(effectWith(wrongQuantity.effect(), null, new BigDecimal("2"), new BigDecimal("-2"))));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("wrong-quantity-" + fixture, fifthShipment, fifthSerial)));

        long sixthShipment = shipmentId + 5;
        String sixthSerial = "NO-LINE-" + fixture;
        SourceFixture noSalesLine = source(ENTITY_ID, sixthShipment, sixthSerial, TrackingPolicy.SERIAL,
                "DELIVERED", null, true);
        when(sales.order(eq(ADMIN), eq(ENTITY_ID), eq(noSalesLine.order().id())))
                .thenReturn(orderWith(noSalesLine.order(), noSalesLine.order().reference(), ENTITY_ID, List.of()));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("no-sales-line-" + fixture, sixthShipment, sixthSerial)));

        long seventhShipment = shipmentId + 6;
        String seventhSerial = "NO-TRACE-" + fixture;
        source(ENTITY_ID, seventhShipment, seventhSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        when(inventory.traceBatch(eq(ADMIN), eq(ENTITY_ID), eq(SKU_ID), eq(seventhSerial), eq(0), eq(100)))
                .thenReturn(new InventoryPage<>(List.of(), false));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("no-trace-" + fixture, seventhShipment, seventhSerial)));

        long eighthShipment = shipmentId + 7;
        String eighthSerial = "ZERO-CHANGE-" + fixture;
        SourceFixture zeroChange = source(ENTITY_ID, eighthShipment, eighthSerial, TrackingPolicy.SERIAL,
                "DELIVERED", null, true);
        when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(ENTITY_ID), eq(eighthShipment)))
                .thenReturn(List.of(effectWith(zeroChange.effect(), null, BigDecimal.ONE, BigDecimal.ZERO)));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("zero-change-" + fixture, eighthShipment, eighthSerial)));

        long ninthShipment = shipmentId + 8;
        String ninthSerial = "SOURCE-MOVEMENT-" + fixture;
        SourceFixture wrongSourceMovement = source(ENTITY_ID, ninthShipment, ninthSerial, TrackingPolicy.SERIAL,
                "DELIVERED", null, true);
        when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(ENTITY_ID), eq(ninthShipment)))
                .thenReturn(List.of(effectWithSourceMovement(wrongSourceMovement.effect())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("wrong-source-movement-" + fixture, ninthShipment, ninthSerial)));

        long tenthShipment = shipmentId + 9;
        String tenthSerial = "TRACE-LINE-" + fixture;
        SourceFixture wrongTraceLine = source(ENTITY_ID, tenthShipment, tenthSerial, TrackingPolicy.SERIAL,
                "DELIVERED", null, true);
        InventoryTraceEntry wrongLine = traceWithLineNumber(wrongTraceLine.trace(), MOVEMENT_LINE_NUMBER + 1);
        when(inventory.traceBatch(eq(ADMIN), eq(ENTITY_ID), eq(SKU_ID), eq(tenthSerial), eq(0), eq(100)))
                .thenReturn(new InventoryPage<>(List.of(wrongLine), false));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("wrong-trace-line-" + fixture, tenthShipment, tenthSerial)));
        assertEquals(0, count("service_installed_asset"));
        verify(platform, times(0)).recordAuditEvent(any(Actor.class), anyString());
    }

    /** SRV-ASSET-08: concurrent exact request retries persist one asset and one audit event. */
    @Test
    void concurrentIdenticalRequestsProduceOneInstalledAsset() throws Exception {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        long shipmentId = 1000L + fixture;
        String serial = "CONCURRENT-" + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAssetRegistrationRequest request = request("concurrent-request-" + fixture, shipmentId, serial);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<InstalledAsset> first = executor.submit(() -> registerAfterBarrier(ready, startGate, request));
            Future<InstalledAsset> second = executor.submit(() -> registerAfterBarrier(ready, startGate, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            startGate.countDown();
            InstalledAsset firstResult = first.get(10, TimeUnit.SECONDS);
            InstalledAsset secondResult = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
            assertEquals(1, count("service_installed_asset"));
            assertEquals(1, count("service_installed_asset_event"));
            verify(platform, times(1)).recordAuditEvent(eq(ADMIN), anyString());
            verify(fulfillment, times(1)).shipment(eq(ADMIN), eq(ENTITY_ID), eq(shipmentId));
        } finally {
            startGate.countDown();
            executor.shutdownNow();
        }
    }

    private InstalledAsset registerAfterBarrier(CountDownLatch ready, CountDownLatch startGate,
                                                InstalledAssetRegistrationRequest request) {
        ready.countDown();
        try {
            if (!startGate.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent registration start barrier timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrent registration was interrupted", exception);
        }
        return assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, request);
    }

    /** SRV-ASSET-03: rejects missing, stale or non-serialized physical source evidence before persistence. */
    @Test
    void rejectsUndeliveredMissingAndStaleOrBulkShipmentEvidence() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        assertRejected(fixture, "UNDL-" + fixture, "IN_TRANSIT", null, true, TrackingPolicy.SERIAL);
        assertRejected(fixture + 1, "MISS-" + fixture, "DELIVERED", null, false, TrackingPolicy.SERIAL);
        assertRejected(fixture + 2, "STALE-" + fixture, "DELIVERED", 900_001L, true, TrackingPolicy.SERIAL);
        assertRejected(fixture + 3, "BULK-" + fixture, "DELIVERED", null, true, TrackingPolicy.BULK);
        assertEquals(0, count("service_installed_asset"));
        verify(platform, times(0)).recordAuditEvent(any(Actor.class), anyString());
    }

    /** SRV-ASSET-04: entity and role checks, literal search pagination and immutable source isolation. */
    @Test
    void enforcesEntityRoleAndLiteralBoundedSearch() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        long firstShipment = 1000L + fixture;
        long secondShipment = firstShipment + 1;
        String firstSerial = "PAGE-A-" + fixture;
        String secondSerial = "PAGE-B-" + fixture;
        source(ENTITY_ID, firstShipment, firstSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset first = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("page-first-" + fixture, firstShipment, firstSerial));
        source(ENTITY_ID, secondShipment, secondSerial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("page-second-" + fixture, secondShipment, secondSerial));

        var firstPage = assets.searchInstalledAssets(VIEWER, ENTITY_ID, "PAGE-", 0, 1);
        var secondPage = assets.searchInstalledAssets(VIEWER, ENTITY_ID, "PAGE-", 1, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.entries().size());
        assertFalse(secondPage.hasNext());
        assertThrows(IllegalArgumentException.class, () -> assets.installedAsset(VIEWER, 2, first.id()));
        assertTrue(assets.searchInstalledAssets(VIEWER, 2, "", 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> assets.searchInstalledAssets(VIEWER, ENTITY_ID, "", 0, 101));
        assertThrows(SecurityException.class, () -> assets.registerFromDeliveredShipment(VIEWER, ENTITY_ID,
                request("viewer-request-" + fixture, firstShipment, firstSerial)));
    }

    /** SRV-ASSET-05: audit failure rolls back the asset, exclusions and initial history atomically. */
    @Test
    void rollsBackAssetAndHistoryWhenAuditFails() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "ROLLBACK-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        doThrow(new IllegalStateException("audit unavailable"))
                .when(platform).recordAuditEvent(any(Actor.class), anyString());

        assertThrows(IllegalStateException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("rollback-request-" + fixture, shipmentId, serial)));

        assertEquals(0, count("service_installed_asset"));
        assertEquals(0, count("service_installed_asset_exclusion"));
        assertEquals(0, count("service_installed_asset_event"));
    }

    /** SRV-ASSET-UI-01: renders the real asset workbench, persists the admin form, and previews warranty. */
    @Test
    void rendersAssetPagesAndRegistersThroughTheActualServiceRoute() throws Exception {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "WEB-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);

        mvc.perform(get("/service/assets"))
                .andExpect(status().isOk())
                .andExpect(view().name("service/installed-assets"))
                .andExpect(content().string(containsString("Installed equipment")))
                .andExpect(content().string(containsString("Only an administrator can register installed equipment.")));
        mvc.perform(get("/service/assets").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Register installed equipment")));

        mvc.perform(post("/service/assets")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "web-request-" + fixture)
                        .param("shipmentId", Long.toString(shipmentId))
                        .param("serialCode", serial)
                        .param("coverageStartsOn", COVERAGE_START.toString())
                        .param("coverageEndsOnInclusive", COVERAGE_END.toString())
                        .param("excludedIssueCodes", "MISUSE")
                        .param("warrantyEvidenceReference", "WEB-WARRANTY-" + fixture))
                .andExpect(status().is3xxRedirection());

        InstalledAsset asset = assets.searchInstalledAssets(ADMIN, ENTITY_ID, serial, 0, 10).entries().getFirst();
        mvc.perform(get("/service/assets/{assetId}", asset.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID)
                        .param("ticketOpenedOn", COVERAGE_END.toString())
                        .param("issueCode", "NORMAL"))
                .andExpect(status().isOk())
                .andExpect(view().name("service/installed-asset-detail"))
                .andExpect(content().string(containsString("Warranty eligibility preview")))
                .andExpect(content().string(containsString("COVERED")))
                .andExpect(content().string(containsString("WEB-WARRANTY-" + fixture)));
        mvc.perform(get("/service/assets/{assetId}", asset.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID)
                        .param("ticketOpenedOn", COVERAGE_END.toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/service/assets/{assetId}", asset.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID)
                        .param("ticketOpenedOn", "not-a-date")
                        .param("issueCode", "NORMAL"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/service/assets")
                        .sessionAttr("persona", "admin")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "bad-date-" + fixture)
                        .param("shipmentId", Long.toString(shipmentId))
                        .param("serialCode", "BAD-DATE-" + fixture)
                        .param("coverageStartsOn", "not-a-date")
                        .param("coverageEndsOnInclusive", COVERAGE_END.toString())
                        .param("warrantyEvidenceReference", "BAD-DATE-EVIDENCE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/assets"));
        mvc.perform(post("/service/assets")
                        .sessionAttr("persona", "viewer")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "viewer-web-" + fixture)
                        .param("shipmentId", Long.toString(shipmentId))
                        .param("serialCode", "VIEWER-WEB-" + fixture)
                        .param("coverageStartsOn", COVERAGE_START.toString())
                        .param("coverageEndsOnInclusive", COVERAGE_END.toString())
                        .param("warrantyEvidenceReference", "VIEWER-EVIDENCE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/assets"));
        mvc.perform(get("/service/assets").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/service/assets/{assetId}", 999999))
                .andExpect(status().isNotFound());
        doThrow(new SecurityException("entity access denied"))
                .when(platform).legalEntity(eq(VIEWER), eq(ENTITY_ID));
        mvc.perform(get("/service/assets/{assetId}", asset.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isForbidden());
        mvc.perform(get("/service/assets").sessionAttr("persona", "viewer").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isForbidden());
    }

    private void assertRejected(int fixture, String serial, String shipmentStatus, Long latestMovement,
                                boolean includeEffect, TrackingPolicy policy) {
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, policy, shipmentStatus, latestMovement, includeEffect);
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("reject-request-" + fixture, shipmentId, serial)));
    }

    private SourceFixture source(long entityId, long shipmentId, String serial, TrackingPolicy policy,
                                 String shipmentStatus, Long latestMovementOverride, boolean includeEffect) {
        return source(entityId, shipmentId, serial, policy, shipmentStatus, latestMovementOverride, includeEffect,
                entityId, shipmentId);
    }

    private SourceFixture source(long entityId, long shipmentId, String serial, TrackingPolicy policy,
                                 String shipmentStatus, Long latestMovementOverride, boolean includeEffect,
                                 long shipmentEntityId, long shipmentRecordId) {
        long orderId = shipmentId + 2000;
        long movementId = shipmentId + 4000;
        String skuCode = "SKU-SERIAL-EQUIPMENT";
        Shipment shipment = new Shipment(shipmentRecordId, shipmentEntityId, "SHIP-" + shipmentId, shipmentId + 1,
                "WAVE-" + shipmentId, orderId, "SO-" + orderId, shipmentStatus, "Recipient", "1 Main Street",
                "Town", "10000", "US", "LOCAL", "STANDARD", "EUR", null, "TRACK-" + shipmentId, NOW,
                List.of(new Parcel(1, "BOX", "", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                        BigDecimal.ONE, List.of())), List.of(), List.of(), List.of(), List.of());
        SalesOrderLine orderLine = new SalesOrderLine(SALES_LINE_NUMBER, SKU_ID, skuCode, "Equipment", "EA",
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.TEN, "STANDARD", BigDecimal.ZERO, false, "DIRECT", null, null);
        SalesOrder order = new SalesOrder(orderId, entityId, "SO-" + orderId, ACCOUNT_ID, "Customer " + ACCOUNT_ID,
                SalesOrderStatus.FULFILLED, "EUR", MOVEMENT_DATE, 1, null, null, null, "APPROVED", null, "rep",
                BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, NOW, List.of(orderLine));
        CrmAccount customer = new CrmAccount(ACCOUNT_ID, entityId, "CUST-" + ACCOUNT_ID, "Customer " + ACCOUNT_ID,
                AccountType.ORGANIZATION, null, "CUST-" + ACCOUNT_ID, null, CreditStatus.APPROVED, false, null);
        CatalogSku sku = new CatalogSku(SKU_ID, entityId, 5, skuCode, "DEFAULT", "Serial Equipment", "EQUIPMENT",
                "MACHINERY", "EA", policy, CatalogLifecycle.ACTIVE, null, null, null, null);
        when(fulfillment.shipment(eq(ADMIN), eq(entityId), eq(shipmentId))).thenReturn(shipment);
        when(sales.order(eq(ADMIN), eq(entityId), eq(orderId))).thenReturn(order);
        when(crm.account(eq(ADMIN), eq(entityId), eq(ACCOUNT_ID))).thenReturn(customer);
        when(catalog.sku(eq(ADMIN), eq(entityId), eq(SKU_ID))).thenReturn(sku);

        FulfillmentStockEffect effect = new FulfillmentStockEffect(entityId, shipmentId, null, SALES_LINE_NUMBER,
                movementId, MOVEMENT_LINE_NUMBER, movementId, MOVEMENT_LINE_NUMBER, SKU_ID, skuCode, "EA", serial,
                serial, BigDecimal.ONE, BigDecimal.ONE.negate(), new BigDecimal("-10.00"), "EUR", MOVEMENT_DATE,
                7, StockEffectType.SHIPMENT_ISSUE);
        if (includeEffect) {
            when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(entityId), eq(shipmentId))).thenReturn(List.of(effect));
        } else {
            when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(entityId), eq(shipmentId))).thenReturn(List.of());
        }

        long traceMovement = latestMovementOverride == null ? movementId : latestMovementOverride;
        InventoryMovementLine movementLine = new InventoryMovementLine(MOVEMENT_LINE_NUMBER, SKU_ID, skuCode,
                "Serial Equipment", "EA", 7L, "BIN-7", null, null, serial, serial, BigDecimal.ONE,
                new BigDecimal("10.000000"), new BigDecimal("10.00"), "Shipment issue");
        InventoryTraceEntry trace = new InventoryTraceEntry(entityId, traceMovement, "INV-" + traceMovement,
                "SHIPMENT", "SHIP-" + shipmentId, MOVEMENT_DATE, "Shipment issue", "EUR", null, null,
                null, null, movementLine);
        when(inventory.traceBatch(eq(ADMIN), eq(entityId), eq(SKU_ID), eq(serial), eq(0), eq(100)))
                .thenReturn(new InventoryPage<>(List.of(trace), false));
        return new SourceFixture(shipment, order, customer, sku, effect, trace);
    }

    private SalesOrder orderWith(SalesOrder original, String reference, long entityId, List<SalesOrderLine> lines) {
        return new SalesOrder(original.id(), entityId, reference, original.accountId(), original.accountName(),
                original.status(), original.currency(), original.orderDate(), original.priceBookId(),
                original.quotationId(), original.quotationRevision(), original.quotationConversionId(),
                original.creditStatus(), original.holdReason(), original.salesRepId(), original.commissionRate(),
                original.commissionEstimate(), original.netAmount(), original.taxAmount(), original.grossAmount(),
                original.createdAt(), lines);
    }

    private FulfillmentStockEffect effectWith(FulfillmentStockEffect original, Long returnId,
                                              BigDecimal quantity, BigDecimal stockQuantityChange) {
        return new FulfillmentStockEffect(original.entityId(), original.shipmentId(), returnId,
                original.salesLineNumber(), original.inventoryMovementId(), original.inventoryMovementLineNumber(),
                original.sourceIssueMovementId(), original.sourceIssueMovementLineNumber(), original.skuId(),
                original.sku(), original.unitCode(), original.batchCode(), original.serialCode(), quantity,
                stockQuantityChange, original.stockValueChange(), original.currency(), original.movementDate(),
                original.binId(), original.type());
    }

    private FulfillmentStockEffect effectWithSourceMovement(FulfillmentStockEffect original) {
        return new FulfillmentStockEffect(original.entityId(), original.shipmentId(), original.returnId(),
                original.salesLineNumber(), original.inventoryMovementId(), original.inventoryMovementLineNumber(),
                original.sourceIssueMovementId() + 1, original.sourceIssueMovementLineNumber(), original.skuId(),
                original.sku(), original.unitCode(), original.batchCode(), original.serialCode(), original.quantity(),
                original.stockQuantityChange(), original.stockValueChange(), original.currency(),
                original.movementDate(), original.binId(), original.type());
    }

    private InventoryTraceEntry traceWithLineNumber(InventoryTraceEntry original, int lineNumber) {
        InventoryMovementLine line = original.line();
        InventoryMovementLine changedLine = new InventoryMovementLine(lineNumber, line.skuId(), line.sku(),
                line.productName(), line.unitCode(), line.fromBinId(), line.fromBinCode(), line.toBinId(),
                line.toBinCode(), line.batchCode(), line.serialCode(), line.quantity(), line.unitCost(),
                line.extendedCost(), line.memo());
        return new InventoryTraceEntry(original.entityId(), original.movementId(), original.reference(),
                original.sourceType(), original.sourceReference(), original.movementDate(), original.description(),
                original.currency(), original.expiresOn(), original.restockable(), original.sourceIssueMovementId(),
                original.sourceIssueMovementLineNumber(), changedLine);
    }

    private InstalledAssetRegistrationRequest request(String key, long shipmentId, String serial) {
        return new InstalledAssetRegistrationRequest(key, shipmentId, serial, COVERAGE_START, COVERAGE_END,
                Set.of("MISUSE"), "WARRANTY-DOC-" + key.substring(key.lastIndexOf('-') + 1));
    }

    private InstalledAssetSnapshot validSnapshot(String serial) {
        return new InstalledAssetSnapshot(ENTITY_ID, ACCOUNT_ID, SKU_ID, serial, 44, 55,
                COVERAGE_START, COVERAGE_END, Set.of());
    }

    private InstalledAsset assetValue(long id, InstalledAssetSnapshot snapshot, String customerReference,
                                      String customerName, String skuCode, String skuName,
                                      String orderReference, String shipmentReference, String evidence,
                                      List<InstalledAssetHistoryEntry> history) {
        return new InstalledAsset(id, snapshot, customerReference, customerName, skuCode, skuName,
                orderReference, shipmentReference, evidence, NOW, history);
    }

    private void assertInvalidAsset(long id, InstalledAssetSnapshot snapshot, String customerReference,
                                    String customerName, String skuCode, String skuName,
                                    String orderReference, String shipmentReference, String evidence,
                                    List<InstalledAssetHistoryEntry> history) {
        assertThrows(IllegalArgumentException.class, () -> assetValue(id, snapshot, customerReference,
                customerName, skuCode, skuName, orderReference, shipmentReference, evidence, history));
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private record SourceFixture(Shipment shipment, SalesOrder order, CrmAccount customer, CatalogSku sku,
                                 FulfillmentStockEffect effect, InventoryTraceEntry trace) {}

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({org.kitchensink.erp.service.config.ServiceConfiguration.class,
            org.kitchensink.erp.service.web.ServiceController.class, TestBeans.class})
    static class TestApplication {}

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean PlatformService testPlatformService() { return org.mockito.Mockito.mock(PlatformService.class); }
        @Bean CatalogService testCatalogService() { return org.mockito.Mockito.mock(CatalogService.class); }
        @Bean CrmService testCrmService() { return org.mockito.Mockito.mock(CrmService.class); }
        @Bean SalesService testSalesService() { return org.mockito.Mockito.mock(SalesService.class); }
        @Bean FulfillmentService testFulfillmentService() { return org.mockito.Mockito.mock(FulfillmentService.class); }
        @Bean InventoryService testInventoryService() { return org.mockito.Mockito.mock(InventoryService.class); }

        @Bean
        @Primary
        @Qualifier("serviceClock")
        Clock fixedServiceClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}