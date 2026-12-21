// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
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
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.ServiceSlaBacklogSnapshot;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceEstimatePreview;
import org.kitchensink.erp.service.api.ServiceEstimateReviewStatus;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketPage;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketStateCount;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
    @Autowired ServiceTicketService tickets;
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
        jdbc.update("DELETE FROM service_ticket_event");
        jdbc.update("DELETE FROM service_ticket_skill_snapshot_requirement");
        jdbc.update("DELETE FROM service_ticket_skill_snapshot");
        jdbc.update("DELETE FROM service_ticket_holiday");
        jdbc.update("DELETE FROM service_ticket_working_day");
        jdbc.update("DELETE FROM service_ticket");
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
        assertEquals(1, assets.searchInstalledAssets(VIEWER, ENTITY_ID, null, 0, 10).entries().size());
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

    /** SRV-ASSET-09: exact entity request-key retries compare every immutable asset-request field. */
    @Test
    void rejectsEveryChangedInstalledAssetRetryField() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "ASSET-MATRIX-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAssetRegistrationRequest original = request("asset-matrix-" + fixture, shipmentId, serial);
        InstalledAsset created = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, original);

        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                new InstalledAssetRegistrationRequest(original.requestKey(), shipmentId + 1, serial,
                        COVERAGE_START, COVERAGE_END, original.excludedIssueCodes(),
                        original.warrantyEvidenceReference())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                new InstalledAssetRegistrationRequest(original.requestKey(), shipmentId, "OTHER-SERIAL",
                        COVERAGE_START, COVERAGE_END, original.excludedIssueCodes(),
                        original.warrantyEvidenceReference())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                new InstalledAssetRegistrationRequest(original.requestKey(), shipmentId, serial,
                        COVERAGE_START.plusDays(1), COVERAGE_END, original.excludedIssueCodes(),
                        original.warrantyEvidenceReference())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                new InstalledAssetRegistrationRequest(original.requestKey(), shipmentId, serial,
                        COVERAGE_START, COVERAGE_END.minusDays(1), original.excludedIssueCodes(),
                        original.warrantyEvidenceReference())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                new InstalledAssetRegistrationRequest(original.requestKey(), shipmentId, serial,
                        COVERAGE_START, COVERAGE_END, Set.of("OTHER"), original.warrantyEvidenceReference())));
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                new InstalledAssetRegistrationRequest(original.requestKey(), shipmentId, serial,
                        COVERAGE_START, COVERAGE_END, original.excludedIssueCodes(), "CHANGED-EVIDENCE")));
        assertEquals(created, assets.installedAsset(VIEWER, ENTITY_ID, created.id()));
        assertEquals(1, count("service_installed_asset"));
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
        assertThrows(IllegalArgumentException.class, () -> new ServiceEntityWriteLock(jdbc).lock(0));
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

    /** SRV-ASSET-10: independently rejects malformed Sales, CRM, effect, Catalog and trace snapshots. */
    @Test
    void rejectsAdditionalSourceSnapshotMismatches() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        rejectedSource(fixture, "ORDER-ENTITY-" + fixture, source -> stubOrder(source,
                orderWith(source.order(), source.order().id(), source.order().reference(), ENTITY_ID + 1,
                        source.order().lines())));
        rejectedSource(fixture + 1, "ORDER-ID-" + fixture, source -> stubOrder(source,
                orderWith(source.order(), source.order().id() + 1, source.order().reference(), ENTITY_ID,
                        source.order().lines())));
        rejectedSource(fixture + 2, "CRM-ID-" + fixture, source -> stubCustomer(source,
                crmAccount(ENTITY_ID, ACCOUNT_ID + 1, source.customer().reference(), source.customer().name())));
        rejectedSource(fixture + 3, "CRM-NULL-REF-" + fixture, source -> stubCustomer(source,
                crmAccount(ENTITY_ID, ACCOUNT_ID, null, source.customer().name())));
        rejectedSource(fixture + 4, "CRM-BLANK-REF-" + fixture, source -> stubCustomer(source,
                crmAccount(ENTITY_ID, ACCOUNT_ID, " ", source.customer().name())));
        rejectedSource(fixture + 5, "CRM-NULL-NAME-" + fixture, source -> stubCustomer(source,
                crmAccount(ENTITY_ID, ACCOUNT_ID, source.customer().reference(), null)));
        rejectedSource(fixture + 6, "CRM-BLANK-NAME-" + fixture, source -> stubCustomer(source,
                crmAccount(ENTITY_ID, ACCOUNT_ID, source.customer().reference(), " ")));
        rejectedSource(fixture + 7, "NON-ISSUE-" + fixture, source -> stubShipmentEffects(source, List.of(
                effectWithFields(source.effect(), ENTITY_ID, source.shipment().id(), null, SALES_LINE_NUMBER,
                        source.effect().sourceIssueMovementId(), source.effect().sourceIssueMovementLineNumber(), SKU_ID,
                        source.sku().sku(), "EA", source.effect().serialCode(), BigDecimal.ONE,
                        BigDecimal.ONE.negate(), StockEffectType.RETURN_RESTOCK))));
        rejectedSource(fixture + 8, "EFFECT-ENTITY-" + fixture, source -> stubShipmentEffects(source, List.of(
                effectWithFields(source.effect(), ENTITY_ID + 1, source.shipment().id(), null, SALES_LINE_NUMBER,
                        source.effect().sourceIssueMovementId(), source.effect().sourceIssueMovementLineNumber(), SKU_ID,
                        source.sku().sku(), "EA", source.effect().serialCode(), BigDecimal.ONE,
                        BigDecimal.ONE.negate(), StockEffectType.SHIPMENT_ISSUE))));
        rejectedSource(fixture + 9, "EFFECT-SHIPMENT-" + fixture, source -> stubShipmentEffects(source, List.of(
                effectWithFields(source.effect(), ENTITY_ID, source.shipment().id() + 1, null, SALES_LINE_NUMBER,
                        source.effect().sourceIssueMovementId(), source.effect().sourceIssueMovementLineNumber(), SKU_ID,
                        source.sku().sku(), "EA", source.effect().serialCode(), BigDecimal.ONE,
                        BigDecimal.ONE.negate(), StockEffectType.SHIPMENT_ISSUE))));
        rejectedSource(fixture + 10, "NULL-QUANTITY-" + fixture, source -> stubShipmentEffects(source, List.of(
                effectWithFields(source.effect(), ENTITY_ID, source.shipment().id(), null, SALES_LINE_NUMBER,
                        source.effect().sourceIssueMovementId(), source.effect().sourceIssueMovementLineNumber(), SKU_ID,
                        source.sku().sku(), "EA", source.effect().serialCode(), null, BigDecimal.ONE.negate(),
                        StockEffectType.SHIPMENT_ISSUE))));
        rejectedSource(fixture + 11, "NULL-STOCK-CHANGE-" + fixture, source -> stubShipmentEffects(source, List.of(
                effectWithFields(source.effect(), ENTITY_ID, source.shipment().id(), null, SALES_LINE_NUMBER,
                        source.effect().sourceIssueMovementId(), source.effect().sourceIssueMovementLineNumber(), SKU_ID,
                        source.sku().sku(), "EA", source.effect().serialCode(), BigDecimal.ONE, null,
                        StockEffectType.SHIPMENT_ISSUE))));
        rejectedSource(fixture + 12, "SOURCE-LINE-" + fixture, source -> stubShipmentEffects(source, List.of(
                effectWithFields(source.effect(), ENTITY_ID, source.shipment().id(), null, SALES_LINE_NUMBER,
                        source.effect().sourceIssueMovementId(), source.effect().sourceIssueMovementLineNumber() + 1,
                        SKU_ID, source.sku().sku(), "EA", source.effect().serialCode(), BigDecimal.ONE,
                        BigDecimal.ONE.negate(), StockEffectType.SHIPMENT_ISSUE))));
        rejectedSource(fixture + 13, "ORDER-LINE-SKU-" + fixture, source -> stubOrder(source,
                orderWith(source.order(), source.order().id(), source.order().reference(), ENTITY_ID,
                        List.of(salesOrderLine(SALES_LINE_NUMBER, SKU_ID + 1, source.sku().sku(), "EA")))));
        rejectedSource(fixture + 14, "SKU-ENTITY-" + fixture, source -> stubSku(source,
                catalogSku(ENTITY_ID + 1, SKU_ID, source.sku().sku(), "EA", TrackingPolicy.SERIAL)));
        rejectedSource(fixture + 15, "SKU-ID-" + fixture, source -> stubSku(source,
                catalogSku(ENTITY_ID, SKU_ID + 1, source.sku().sku(), "EA", TrackingPolicy.SERIAL)));
        rejectedSource(fixture + 16, "SKU-CODE-" + fixture, source -> stubSku(source,
                catalogSku(ENTITY_ID, SKU_ID, "OTHER-SKU", "EA", TrackingPolicy.SERIAL)));
        rejectedSource(fixture + 17, "SKU-UNIT-" + fixture, source -> stubSku(source,
                catalogSku(ENTITY_ID, SKU_ID, source.sku().sku(), "KG", TrackingPolicy.SERIAL)));
        rejectedSource(fixture + 18, "ORDER-LINE-CODE-" + fixture, source -> stubOrder(source,
                orderWith(source.order(), source.order().id(), source.order().reference(), ENTITY_ID,
                        List.of(salesOrderLine(SALES_LINE_NUMBER, SKU_ID, "OTHER-SKU", "EA")))));
        rejectedSource(fixture + 19, "ORDER-LINE-UNIT-" + fixture, source -> stubOrder(source,
                orderWith(source.order(), source.order().id(), source.order().reference(), ENTITY_ID,
                        List.of(salesOrderLine(SALES_LINE_NUMBER, SKU_ID, source.sku().sku(), "KG")))));
        rejectedSource(fixture + 20, "TRACE-ENTITY-" + fixture, source -> stubTrace(source,
                traceWithFields(source.trace(), ENTITY_ID + 1, source.trace().movementId(), MOVEMENT_LINE_NUMBER,
                        SKU_ID, source.trace().line().serialCode(), BigDecimal.ONE)));
        rejectedSource(fixture + 21, "TRACE-SKU-" + fixture, source -> stubTrace(source,
                traceWithFields(source.trace(), ENTITY_ID, source.trace().movementId(), MOVEMENT_LINE_NUMBER,
                        SKU_ID + 1, source.trace().line().serialCode(), BigDecimal.ONE)));
        rejectedSource(fixture + 22, "TRACE-SERIAL-" + fixture, source -> stubTrace(source,
                traceWithFields(source.trace(), ENTITY_ID, source.trace().movementId(), MOVEMENT_LINE_NUMBER,
                        SKU_ID, "OTHER-SERIAL", BigDecimal.ONE)));
        rejectedSource(fixture + 23, "TRACE-QUANTITY-" + fixture, source -> stubTrace(source,
                traceWithFields(source.trace(), ENTITY_ID, source.trace().movementId(), MOVEMENT_LINE_NUMBER,
                        SKU_ID, source.trace().line().serialCode(), new BigDecimal("2"))));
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

    /** SRV-TICKET-01: snapshots asset warranty/SLA evidence and preserves transition/reopen history. */
    @Test
    void opensTicketSnapshotsWarrantyAndSlaAndPreservesIdempotentHistory() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "TICKET-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("ticket-asset-" + fixture, shipmentId, serial));
        ServiceTicketOpenRequest request = ticketRequest("ticket-open-" + fixture, asset.id(), fixture);

        ServiceTicket opened = tickets.openTicket(ADMIN, ENTITY_ID, request);
        ServiceTicket replay = tickets.openTicket(ADMIN, ENTITY_ID, request);

        assertEquals(opened, replay);
        assertEquals(ServiceTicketState.OPEN, opened.state());
        assertEquals(asset.snapshot().customerAccountId(), opened.customerAccountId());
        assertEquals(asset.snapshot().sourceShipmentId(), opened.sourceShipmentId());
        assertEquals(serial, opened.serialCode());
        assertEquals("LEAK", opened.issueCode());
        assertEquals("WARRANTY-DOC-" + fixture, opened.warrantyEvidenceReference());
        assertEquals("SLA-AGREEMENT-" + fixture, opened.slaEvidenceReference());
        assertEquals(WarrantyCoverageStatus.COVERED, opened.warrantyCoverage().status());
        assertEquals(Set.of(LocalDate.of(2026, 3, 17)), opened.businessHoursCalendar().holidays());
        assertEquals(5, jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket_working_day", Integer.class));

        var exactBoundary = tickets.slaStatus(ADMIN, ENTITY_ID, opened.id(),
                Instant.parse("2026-03-16T11:00:00Z"));
        var breached = tickets.slaStatus(ADMIN, ENTITY_ID, opened.id(),
                Instant.parse("2026-03-16T11:00:01Z"));
        assertFalse(exactBoundary.evaluation().breached());
        assertEquals(Duration.ZERO, exactBoundary.evaluation().remainingBusinessTime());
        assertTrue(breached.evaluation().breached());
        assertThrows(IllegalArgumentException.class,
                () -> tickets.slaStatus(ADMIN, ENTITY_ID, opened.id(), opened.openedAt().minusSeconds(1)));

        ServiceTicketTransitionRequest start = transitionRequest("ticket-start-" + fixture,
                ServiceTicketCommand.START_WORK, "Begin diagnosis");
        ServiceTicket started = tickets.transition(ADMIN, ENTITY_ID, opened.id(), start);
        assertEquals(ServiceTicketState.IN_PROGRESS, started.state());
        assertEquals(started, tickets.transition(ADMIN, ENTITY_ID, opened.id(), start));
        assertThrows(IllegalArgumentException.class, () -> tickets.transition(ADMIN, ENTITY_ID, opened.id(),
                transitionRequest(start.requestKey(), ServiceTicketCommand.START_WORK, "Changed retry")));
        assertThrows(IllegalArgumentException.class, () -> tickets.transition(ADMIN, ENTITY_ID, opened.id(),
                transitionRequest(start.requestKey(), ServiceTicketCommand.CANCEL, "Begin diagnosis")));
        ServiceTicket waiting = tickets.transition(ADMIN, ENTITY_ID, opened.id(), transitionRequest(
                "ticket-wait-" + fixture, ServiceTicketCommand.WAIT_FOR_PARTS, "Parts handled outside Service"));
        assertEquals(ServiceTicketState.WAITING_FOR_PARTS, waiting.state());
        ServiceTicketWorkNoteRequest note = new ServiceTicketWorkNoteRequest("ticket-note-" + fixture,
                "No stock was reserved by this workflow.");
        ServiceTicket noted = tickets.addWorkNote(ADMIN, ENTITY_ID, opened.id(), note);
        assertEquals(noted, tickets.addWorkNote(ADMIN, ENTITY_ID, opened.id(), note));
        assertThrows(IllegalArgumentException.class, () -> tickets.addWorkNote(ADMIN, ENTITY_ID, opened.id(),
                new ServiceTicketWorkNoteRequest("ticket-wait-" + fixture, "Parts handled outside Service")));
        assertThrows(IllegalArgumentException.class, () -> tickets.addWorkNote(ADMIN, ENTITY_ID, opened.id(),
                new ServiceTicketWorkNoteRequest(note.requestKey(), "Changed note")));
        ServiceTicket resumed = tickets.transition(ADMIN, ENTITY_ID, opened.id(), transitionRequest(
                "ticket-resume-" + fixture, ServiceTicketCommand.RESUME_WORK, "Resume diagnosis"));
        assertEquals(ServiceTicketState.IN_PROGRESS, resumed.state());
        ServiceTicket completed = tickets.transition(ADMIN, ENTITY_ID, opened.id(), transitionRequest(
                "ticket-complete-" + fixture, ServiceTicketCommand.COMPLETE_NO_PARTS, "Diagnostic complete; no parts used"));
        assertEquals(ServiceTicketState.COMPLETED_NO_PARTS, completed.state());
        assertEquals(completed, tickets.transition(ADMIN, ENTITY_ID, opened.id(), transitionRequest(
                "ticket-complete-" + fixture, ServiceTicketCommand.COMPLETE_NO_PARTS,
                "Diagnostic complete; no parts used")));
        assertThrows(IllegalArgumentException.class, () -> tickets.transition(ADMIN, ENTITY_ID, opened.id(),
                transitionRequest("duplicate-completion-" + fixture, ServiceTicketCommand.COMPLETE_NO_PARTS,
                        "Do not complete twice")));
        ServiceTicket reopened = tickets.transition(ADMIN, ENTITY_ID, opened.id(), transitionRequest(
                "ticket-reopen-" + fixture, ServiceTicketCommand.REOPEN, "Additional diagnosis requested"));
        assertEquals(ServiceTicketState.OPEN, reopened.state());
        ServiceTicket cancelled = tickets.transition(ADMIN, ENTITY_ID, opened.id(), transitionRequest(
                "ticket-cancel-" + fixture, ServiceTicketCommand.CANCEL, "Customer withdrew request"));
        assertEquals(ServiceTicketState.CANCELLED, cancelled.state());
        assertThrows(IllegalArgumentException.class, () -> tickets.addWorkNote(ADMIN, ENTITY_ID, opened.id(),
                new ServiceTicketWorkNoteRequest("cancelled-note-" + fixture, "Should not be accepted")));
        assertThrows(IllegalArgumentException.class, () -> tickets.ticket(VIEWER, 2, opened.id()));
        assertEquals(8, cancelled.history().size());
        assertEquals("WORK_NOTE", cancelled.history().get(3).eventType());
        assertEquals(8, count("service_ticket_event"));
        assertEquals(1, count("service_ticket"));
        assertEquals(1, tickets.searchTickets(VIEWER, ENTITY_ID, serial, "CANCELLED", 0, 10).entries().size());
        assertTrue(tickets.searchTickets(VIEWER, 2, "", "", 0, 10).entries().isEmpty());
        verify(platform, times(9)).recordAuditEvent(eq(ADMIN), anyString());
    }

    /** SRV-TICKET-COUNTS-01: state counts include zeros in enum order and remain entity-scoped and read-only. */
    @Test
    void countsCurrentTicketsByStateForOnlyTheRequestedEntityWithoutMutation() {
        openTicketForStateCounts(ENTITY_ID);
        openTicketForStateCounts(ENTITY_ID);
        transitionForStateCounts(openTicketForStateCounts(ENTITY_ID), ServiceTicketCommand.START_WORK);
        ServiceTicket waiting = transitionForStateCounts(openTicketForStateCounts(ENTITY_ID),
                ServiceTicketCommand.START_WORK);
        transitionForStateCounts(waiting, ServiceTicketCommand.WAIT_FOR_PARTS);
        ServiceTicket completed = transitionForStateCounts(openTicketForStateCounts(ENTITY_ID),
                ServiceTicketCommand.START_WORK);
        transitionForStateCounts(completed, ServiceTicketCommand.COMPLETE_NO_PARTS);
        transitionForStateCounts(openTicketForStateCounts(ENTITY_ID), ServiceTicketCommand.CANCEL);
        openTicketForStateCounts(2);

        long ticketCountBefore = count("service_ticket");
        long eventCountBefore = count("service_ticket_event");
        List<String> ticketStatesBefore = ticketStates();
        List<ServiceTicketStateCount> viewerCounts = tickets.ticketCountsByState(VIEWER, ENTITY_ID);

        assertEquals(List.of(
                new ServiceTicketStateCount(ServiceTicketState.OPEN, 2),
                new ServiceTicketStateCount(ServiceTicketState.IN_PROGRESS, 1),
                new ServiceTicketStateCount(ServiceTicketState.WAITING_FOR_PARTS, 1),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_NO_PARTS, 1),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_WITH_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.CANCELLED, 1)),
                viewerCounts);
        assertEquals(viewerCounts, tickets.ticketCountsByState(ADMIN, ENTITY_ID));
        assertEquals(List.of(
                new ServiceTicketStateCount(ServiceTicketState.OPEN, 1),
                new ServiceTicketStateCount(ServiceTicketState.IN_PROGRESS, 0),
                new ServiceTicketStateCount(ServiceTicketState.WAITING_FOR_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_NO_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_WITH_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.CANCELLED, 0)),
                tickets.ticketCountsByState(VIEWER, 2));
        assertEquals(List.of(
                new ServiceTicketStateCount(ServiceTicketState.OPEN, 0),
                new ServiceTicketStateCount(ServiceTicketState.IN_PROGRESS, 0),
                new ServiceTicketStateCount(ServiceTicketState.WAITING_FOR_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_NO_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_WITH_PARTS, 0),
                new ServiceTicketStateCount(ServiceTicketState.CANCELLED, 0)),
                tickets.ticketCountsByState(VIEWER, 3));
        assertThrows(IllegalArgumentException.class, () -> tickets.ticketCountsByState(VIEWER, 0));
        when(platform.legalEntity(eq(VIEWER), eq(4L))).thenThrow(new SecurityException("Entity access denied"));
        assertThrows(SecurityException.class, () -> tickets.ticketCountsByState(VIEWER, 4));

        assertEquals(ticketCountBefore, count("service_ticket"));
        assertEquals(eventCountBefore, count("service_ticket_event"));
        assertEquals(ticketStatesBefore, ticketStates());
    }

    /** SRV-TICKET-SLA-POPULATION-01: reads active entity tickets at exact boundaries using saved SLA evidence. */
    @Test
    void snapshotsActiveTicketSlaPopulationUsingExactIntervalAndStoredCalendars() {
        Instant openedAtFrom = Instant.parse("2026-03-13T14:00:00Z");
        Instant openedAtBefore = Instant.parse("2026-03-15T10:00:00Z");
        ServiceTicket utcTicket = openTicketAt(ENTITY_ID, openedAtFrom);
        ServiceTicket berlinTicket = openTicketAt(ENTITY_ID, openedAtFrom);
        jdbc.update("UPDATE service_ticket SET sla_zone_id = ? WHERE entity_id = ? AND id = ?",
                "Europe/Berlin", ENTITY_ID, berlinTicket.id());
        transitionForStateCounts(berlinTicket, ServiceTicketCommand.START_WORK);

        ServiceTicket holidayTicket = openTicketAt(ENTITY_ID, openedAtFrom);
        ServiceTicket holidayInProgress = transitionForStateCounts(holidayTicket, ServiceTicketCommand.START_WORK);
        transitionForStateCounts(holidayInProgress, ServiceTicketCommand.WAIT_FOR_PARTS);
        jdbc.update("DELETE FROM service_ticket_holiday WHERE entity_id = ? AND ticket_id = ?",
                ENTITY_ID, holidayTicket.id());
        jdbc.update("INSERT INTO service_ticket_holiday (entity_id, ticket_id, holiday_date) VALUES (?, ?, ?)",
                ENTITY_ID, holidayTicket.id(), java.sql.Date.valueOf(LocalDate.of(2026, 3, 13)));

        openTicketAt(ENTITY_ID, openedAtFrom.minusNanos(1));
        openTicketAt(ENTITY_ID, openedAtBefore);
        openTicketAt(ENTITY_ID, openedAtBefore.minusNanos(1));
        ServiceTicket completed = openTicketAt(ENTITY_ID, openedAtFrom);
        ServiceTicket completing = transitionForStateCounts(completed, ServiceTicketCommand.START_WORK);
        transitionForStateCounts(completing, ServiceTicketCommand.COMPLETE_NO_PARTS);
        ServiceTicket cancelled = openTicketAt(ENTITY_ID, openedAtFrom);
        transitionForStateCounts(cancelled, ServiceTicketCommand.CANCEL);
        ServiceTicket completedWithParts = openTicketAt(ENTITY_ID, openedAtFrom);
        jdbc.update("UPDATE service_ticket SET state = ? WHERE entity_id = ? AND id = ?",
                ServiceTicketState.COMPLETED_WITH_PARTS.name(), ENTITY_ID, completedWithParts.id());
        openTicketAt(2, openedAtFrom);

        long ticketsBefore = count("service_ticket");
        long eventsBefore = count("service_ticket_event");
        ServiceSlaBacklogSnapshot snapshot = tickets.slaBacklog(VIEWER, ENTITY_ID, openedAtFrom,
                openedAtBefore, NOW);

        assertEquals(ENTITY_ID, snapshot.entityId());
        assertEquals(openedAtFrom, snapshot.openedAtFromInclusive());
        assertEquals(openedAtBefore, snapshot.openedAtBeforeExclusive());
        assertEquals(NOW, snapshot.measuredAt());
        assertEquals(NOW, snapshot.sourceSnapshotAt());
        assertEquals(4, snapshot.eligibleTicketCount());
        assertEquals(1, snapshot.breachedTicketCount());
        assertEquals(ticketsBefore, count("service_ticket"));
        assertEquals(eventsBefore, count("service_ticket_event"));
        assertEquals(ServiceTicketState.OPEN, utcTicket.state());
    }

    /** SRV-TICKET-SLA-POPULATION-02: shares one measurement instant and returns a valid zero-population result. */
    @Test
    void excludesTicketsOpenedAfterMeasurementAndReturnsZeroForNoEligibleTickets() {
        ServiceTicket beforeMeasurement = openTicketAt(ENTITY_ID, NOW.minusNanos(1));
        ServiceTicket atMeasurement = openTicketAt(ENTITY_ID, NOW);
        openTicketAt(ENTITY_ID, NOW.plusNanos(1));

        ServiceSlaBacklogSnapshot snapshot = tickets.slaBacklog(VIEWER, ENTITY_ID, NOW.minusSeconds(1),
                NOW.plusSeconds(2), NOW);
        assertEquals(2, snapshot.eligibleTicketCount());
        assertEquals(0, snapshot.breachedTicketCount());
        assertEquals(NOW, snapshot.measuredAt());
        assertEquals(NOW, snapshot.sourceSnapshotAt());
        assertTrue(beforeMeasurement.openedAt().isBefore(atMeasurement.openedAt()));

        ServiceSlaBacklogSnapshot empty = tickets.slaBacklog(VIEWER, ENTITY_ID,
                NOW.plusSeconds(10), NOW.plusSeconds(20), NOW);
        assertEquals(0, empty.eligibleTicketCount());
        assertEquals(0, empty.breachedTicketCount());
    }

    /** SRV-TICKET-SLA-POPULATION-03: rejects invalid access/ranges and fails closed on malformed SLA evidence. */
    @Test
    void rejectsInvalidSlaBacklogRangeDeniedEntityAndMalformedCalendar() {
        Instant openedAtFrom = NOW.minusSeconds(60);
        Instant openedAtBefore = NOW.plusSeconds(60);
        assertThrows(IllegalArgumentException.class,
                () -> tickets.slaBacklog(VIEWER, ENTITY_ID, NOW, NOW, NOW));
        assertThrows(NullPointerException.class,
                () -> tickets.slaBacklog(VIEWER, ENTITY_ID, null, openedAtBefore, NOW));
        when(platform.legalEntity(eq(VIEWER), eq(4L))).thenThrow(new SecurityException("Entity access denied"));
        assertThrows(SecurityException.class,
                () -> tickets.slaBacklog(VIEWER, 4, openedAtFrom, openedAtBefore, NOW));

        ServiceTicket malformed = openTicketAt(ENTITY_ID, openedAtFrom);
        jdbc.update("UPDATE service_ticket SET sla_zone_id = ? WHERE entity_id = ? AND id = ?",
                "Invalid/Service-Zone", ENTITY_ID, malformed.id());
        assertThrows(DateTimeException.class,
                () -> tickets.slaBacklog(VIEWER, ENTITY_ID, openedAtFrom, openedAtBefore, NOW));
    }

    /** SRV-TICKET-05: snapshots expired coverage as chargeable eligibility without creating any billing effect. */
    @Test
    void snapshotsExpiredWarrantyWhenOpeningTicketWithoutBilling() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "TICKET-EXPIRED-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAssetRegistrationRequest assetRequest = new InstalledAssetRegistrationRequest(
                "expired-asset-" + fixture, shipmentId, serial, COVERAGE_START, LocalDate.of(2026, 3, 14),
                Set.of(), "WARRANTY-EXPIRED-" + fixture);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID, assetRequest);

        ServiceTicket ticket = tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest(
                "expired-ticket-" + fixture, asset.id(), fixture));

        assertEquals(WarrantyCoverageStatus.EXPIRED, ticket.warrantyCoverage().status());
        assertEquals(LocalDate.of(2026, 3, 15), ticket.openedOn());
        assertEquals("WARRANTY-EXPIRED-" + fixture, ticket.warrantyEvidenceReference());
        assertEquals(1, count("service_ticket"));
        assertEquals(1, count("service_ticket_event"));
    }

    /** SRV-TICKET-04: rejects every changed opening snapshot, invalid role/entity/search input and duplicate bounds. */
    @Test
    void rejectsChangedTicketOpenSnapshotsAndInvalidTicketSearches() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "TICKET-BOUNDS-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("ticket-bounds-asset-" + fixture, shipmentId, serial));
        List<ServiceTicketOpenRequest> alteredRequests = List.of(
                ticketRequest("ignored", asset.id() + 1, "LEAK", "Customer reports a leak at the connection.",
                        new ServiceSlaPolicy(Duration.ofHours(2)), ticketRequest("template", asset.id(), fixture)
                                .businessHoursCalendar(), "SLA-AGREEMENT-" + fixture),
                ticketRequest("ignored", asset.id(), "DAMAGE", "Customer reports a leak at the connection.",
                        new ServiceSlaPolicy(Duration.ofHours(2)), ticketRequest("template", asset.id(), fixture)
                                .businessHoursCalendar(), "SLA-AGREEMENT-" + fixture),
                ticketRequest("ignored", asset.id(), "LEAK", "Changed description",
                        new ServiceSlaPolicy(Duration.ofHours(2)), ticketRequest("template", asset.id(), fixture)
                                .businessHoursCalendar(), "SLA-AGREEMENT-" + fixture),
                ticketRequest("ignored", asset.id(), "LEAK", "Customer reports a leak at the connection.",
                        new ServiceSlaPolicy(Duration.ofHours(3)), ticketRequest("template", asset.id(), fixture)
                                .businessHoursCalendar(), "SLA-AGREEMENT-" + fixture),
                ticketRequest("ignored", asset.id(), "LEAK", "Customer reports a leak at the connection.",
                        new ServiceSlaPolicy(Duration.ofHours(2)),
                        new BusinessHoursCalendar(ZoneId.of("UTC"), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), LocalTime.of(9, 0),
                                LocalTime.of(17, 0), Set.of(LocalDate.of(2026, 3, 18))),
                        "SLA-AGREEMENT-" + fixture),
                ticketRequest("ignored", asset.id(), "LEAK", "Customer reports a leak at the connection.",
                        new ServiceSlaPolicy(Duration.ofHours(2)), ticketRequest("template", asset.id(), fixture)
                                .businessHoursCalendar(), "CHANGED-SLA-AGREEMENT"));
        int variant = 0;
        for (ServiceTicketOpenRequest altered : alteredRequests) {
            String requestKey = "ticket-matrix-" + fixture + "-" + variant++;
            ServiceTicketOpenRequest baseline = ticketRequest(requestKey, asset.id(), fixture);
            tickets.openTicket(ADMIN, ENTITY_ID, baseline);
            ServiceTicketOpenRequest changed = ticketRequest(requestKey, altered.assetId(), altered.issueCode(),
                    altered.description(), altered.slaPolicy(), altered.businessHoursCalendar(),
                    altered.slaEvidenceReference());
            assertThrows(IllegalArgumentException.class, () -> tickets.openTicket(ADMIN, ENTITY_ID, changed));
        }

        ServiceTicket first = tickets.searchTickets(VIEWER, ENTITY_ID, null, null, 0, 5).entries().getFirst();
        ServiceTicketPage firstPage = tickets.searchTickets(VIEWER, ENTITY_ID, "SRV-", "OPEN", 0, 5);
        ServiceTicketPage lastPage = tickets.searchTickets(VIEWER, ENTITY_ID, "SRV-", "OPEN", 1, 5);
        assertTrue(firstPage.hasNext());
        assertEquals(1, lastPage.entries().size());
        assertFalse(lastPage.hasNext());
        assertTrue(tickets.searchTickets(VIEWER, ENTITY_ID, "%", null, 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> tickets.ticket(VIEWER, ENTITY_ID, 0));
        assertThrows(IllegalArgumentException.class,
                () -> tickets.slaStatus(VIEWER, ENTITY_ID, 0, NOW));
        assertThrows(IllegalArgumentException.class, () -> tickets.transition(ADMIN, ENTITY_ID, 0,
                transitionRequest("ticket-zero-transition", ServiceTicketCommand.START_WORK, "detail")));
        assertThrows(IllegalArgumentException.class, () -> tickets.addWorkNote(ADMIN, ENTITY_ID, 0,
                new ServiceTicketWorkNoteRequest("ticket-zero-note", "note")));
        assertThrows(IllegalArgumentException.class, () -> tickets.searchTickets(VIEWER, 0, "", "", 0, 10));
        when(platform.legalEntity(eq(VIEWER), eq(2L))).thenReturn(new LegalEntity(3, "OTHER", "Other", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> tickets.searchTickets(VIEWER, 2, "", "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> tickets.searchTickets(VIEWER, ENTITY_ID, "", "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> tickets.searchTickets(VIEWER, ENTITY_ID, "", "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> tickets.searchTickets(VIEWER, ENTITY_ID, "", "", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> tickets.searchTickets(VIEWER, ENTITY_ID, "", "", 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> tickets.searchTickets(VIEWER, ENTITY_ID, "x".repeat(101), "", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> tickets.searchTickets(VIEWER, ENTITY_ID, "", "not-a-state", 0, 10));
        assertThrows(SecurityException.class,
                () -> tickets.openTicket(VIEWER, ENTITY_ID, ticketRequest("viewer-ticket", asset.id(), fixture)));
        assertThrows(SecurityException.class, () -> tickets.transition(VIEWER, ENTITY_ID, first.id(),
                transitionRequest("viewer-transition", ServiceTicketCommand.START_WORK, "detail")));
        assertThrows(SecurityException.class, () -> tickets.addWorkNote(VIEWER, ENTITY_ID, first.id(),
                new ServiceTicketWorkNoteRequest("viewer-note", "note")));
        assertEquals(6, count("service_ticket"));
        assertEquals(6, count("service_ticket_event"));
        verify(platform, times(7)).recordAuditEvent(eq(ADMIN), anyString());
    }

    /** SRV-TICKET-02: asset, calendar and ticket event rows roll back together when Platform audit fails. */
    @Test
    void rollsBackTicketAndCalendarWhenAuditFails() {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "TICKET-ROLLBACK-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("ticket-rollback-asset-" + fixture, shipmentId, serial));
        doThrow(new IllegalStateException("audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(IllegalStateException.class, () -> tickets.openTicket(ADMIN, ENTITY_ID,
                ticketRequest("ticket-rollback-" + fixture, asset.id(), fixture)));

        assertEquals(0, count("service_ticket"));
        assertEquals(0, count("service_ticket_event"));
        assertEquals(0, count("service_ticket_working_day"));
        assertEquals(0, count("service_ticket_holiday"));
        assertEquals(1, count("service_installed_asset"));
    }

    /** SRV-TICKET-03: concurrent ticket creation with the same key returns one persisted ticket and audit. */
    @Test
    void concurrentIdenticalTicketRequestsCreateOneTicket() throws Exception {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "TICKET-CONCURRENT-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("ticket-concurrent-asset-" + fixture, shipmentId, serial));
        ServiceTicketOpenRequest request = ticketRequest("ticket-concurrent-open-" + fixture, asset.id(), fixture);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ServiceTicket> first = executor.submit(() -> openTicketAfterBarrier(ready, startGate, request));
            Future<ServiceTicket> second = executor.submit(() -> openTicketAfterBarrier(ready, startGate, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            startGate.countDown();
            ServiceTicket firstResult = first.get(10, TimeUnit.SECONDS);
            ServiceTicket secondResult = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
            assertEquals(1, count("service_ticket"));
            assertEquals(1, count("service_ticket_event"));
            verify(platform, times(2)).recordAuditEvent(eq(ADMIN), anyString());
        } finally {
            startGate.countDown();
            executor.shutdownNow();
        }
    }

    private ServiceTicket openTicketAfterBarrier(CountDownLatch ready, CountDownLatch startGate,
                                                 ServiceTicketOpenRequest request) {
        ready.countDown();
        try {
            if (!startGate.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent ticket registration start barrier timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrent ticket registration was interrupted", exception);
        }
        return tickets.openTicket(ADMIN, ENTITY_ID, request);
    }

    /** SRV-TICKET-UI-01: renders the Service Desk, opens from an installed asset and shows the live ticket snapshot. */
    @Test
    void rendersServiceDeskAndTicketDetailRoutes() throws Exception {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "TICKET-WEB-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("ticket-web-asset-" + fixture, shipmentId, serial));

        mvc.perform(get("/service/tickets").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(view().name("service/tickets"))
                .andExpect(content().string(containsString("Service Desk")))
                .andExpect(content().string(containsString("Only an administrator can open or change service tickets.")));
        mvc.perform(post("/service/tickets")
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "ticket-web-open-" + fixture)
                        .param("assetId", Long.toString(asset.id()))
                        .param("issueCode", "leak")
                        .param("description", "Customer reports a leak at the connection.")
                        .param("targetBusinessMinutes", "120")
                        .param("zoneId", "UTC")
                        .param("workingDays", "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY")
                        .param("opensAt", "09:00")
                        .param("closesAt", "17:00")
                        .param("holidays", "")
                        .param("slaEvidenceReference", "WEB-SLA-" + fixture))
                .andExpect(status().is3xxRedirection());
        ServiceTicket ticket = tickets.searchTickets(ADMIN, ENTITY_ID, serial, "OPEN", 0, 10)
                .entries().getFirst();
        mvc.perform(get("/service/tickets/{ticketId}", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isOk())
                .andExpect(view().name("service/ticket-detail"))
                .andExpect(content().string(containsString("SLA status")))
                .andExpect(content().string(containsString("WARRANTY-DOC-" + fixture)))
                .andExpect(content().string(containsString("WEB-SLA-" + fixture)))
                .andExpect(content().string(containsString("Start diagnostic work")))
                .andExpect(content().string(containsString("Non-posting estimate preview")));
        mvc.perform(post("/service/tickets/{ticketId}/transition", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "ticket-web-start-" + fixture)
                        .param("command", "START_WORK")
                        .param("detail", "Begin diagnosis"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/tickets/" + ticket.id()));
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, ENTITY_ID, ticket.id()).state());
        mvc.perform(get("/service/tickets").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/service/tickets").param("state", "not-a-state"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/service/tickets/{ticketId}", 999999))
                .andExpect(status().isNotFound());
        mvc.perform(openTicketPost("invalid-zone-" + fixture, asset.id(), "admin", "120", "Bad/Zone"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/tickets"));
        mvc.perform(openTicketPost("invalid-duration-" + fixture, asset.id(), "admin",
                        Long.toString(Long.MAX_VALUE), "UTC"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/tickets"));
        mvc.perform(openTicketPost("viewer-open-" + fixture, asset.id(), "viewer", "120", "UTC"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/tickets"));
        mvc.perform(post("/service/tickets/{ticketId}/transition", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "invalid-transition-" + fixture)
                        .param("command", "START_WORK")
                        .param("detail", "Start a second time"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/service/tickets/{ticketId}/transition", ticket.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "viewer-transition-" + fixture)
                        .param("command", "COMPLETE_NO_PARTS")
                        .param("detail", "Denied"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/service/tickets/{ticketId}/notes", ticket.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "viewer-note-" + fixture)
                        .param("note", "Denied"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/service/tickets/{ticketId}/notes", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("requestKey", "invalid-note-" + fixture)
                        .param("note", " "))
                .andExpect(status().is3xxRedirection());
        doThrow(new SecurityException("entity access denied"))
                .when(platform).legalEntity(eq(VIEWER), eq(ENTITY_ID));
        mvc.perform(get("/service/tickets").sessionAttr("persona", "viewer").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isForbidden());
        mvc.perform(get("/service/tickets/{ticketId}", ticket.id())
                        .sessionAttr("persona", "viewer").sessionAttr("entityId", ENTITY_ID))
                .andExpect(status().isForbidden());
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

    private void rejectedSource(int fixture, String serial, Consumer<SourceFixture> mutation) {
        long shipmentId = 1000L + fixture;
        SourceFixture source = source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        mutation.accept(source);
        assertThrows(IllegalArgumentException.class, () -> assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("source-reject-" + fixture, shipmentId, serial)));
    }

    private void stubOrder(SourceFixture source, SalesOrder order) {
        when(sales.order(eq(ADMIN), eq(ENTITY_ID), eq(source.order().id()))).thenReturn(order);
    }

    private void stubCustomer(SourceFixture source, CrmAccount customer) {
        when(crm.account(eq(ADMIN), eq(ENTITY_ID), eq(source.order().accountId()))).thenReturn(customer);
    }

    private void stubShipmentEffects(SourceFixture source, List<FulfillmentStockEffect> effects) {
        when(fulfillment.shipmentStockEffects(eq(ADMIN), eq(ENTITY_ID), eq(source.shipment().id()))).thenReturn(effects);
    }

    private void stubSku(SourceFixture source, CatalogSku sku) {
        when(catalog.sku(eq(ADMIN), eq(ENTITY_ID), eq(source.effect().skuId()))).thenReturn(sku);
    }

    private void stubTrace(SourceFixture source, InventoryTraceEntry trace) {
        when(inventory.traceBatch(eq(ADMIN), eq(ENTITY_ID), eq(source.sku().id()),
                eq(source.trace().line().serialCode()), eq(0), eq(100)))
                .thenReturn(new InventoryPage<>(List.of(trace), false));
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
        SalesOrderLine orderLine = salesOrderLine(SALES_LINE_NUMBER, SKU_ID, skuCode, "EA");
        SalesOrder order = new SalesOrder(orderId, entityId, "SO-" + orderId, ACCOUNT_ID, "Customer " + ACCOUNT_ID,
                SalesOrderStatus.FULFILLED, "EUR", MOVEMENT_DATE, 1, null, null, null, "APPROVED", null, "rep",
                BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, NOW, List.of(orderLine));
        CrmAccount customer = crmAccount(entityId, ACCOUNT_ID, "CUST-" + ACCOUNT_ID, "Customer " + ACCOUNT_ID);
        CatalogSku sku = catalogSku(entityId, SKU_ID, skuCode, "EA", policy);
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
        return orderWith(original, original.id(), reference, entityId, lines);
    }

    private SalesOrder orderWith(SalesOrder original, long id, String reference, long entityId,
                                 List<SalesOrderLine> lines) {
        return new SalesOrder(id, entityId, reference, original.accountId(), original.accountName(),
                original.status(), original.currency(), original.orderDate(), original.priceBookId(),
                original.quotationId(), original.quotationRevision(), original.quotationConversionId(),
                original.creditStatus(), original.holdReason(), original.salesRepId(), original.commissionRate(),
                original.commissionEstimate(), original.netAmount(), original.taxAmount(), original.grossAmount(),
                original.createdAt(), lines);
    }

    private FulfillmentStockEffect effectWith(FulfillmentStockEffect original, Long returnId,
                                              BigDecimal quantity, BigDecimal stockQuantityChange) {
        return effectWithFields(original, original.entityId(), original.shipmentId(), returnId,
                original.salesLineNumber(), original.sourceIssueMovementId(),
                original.sourceIssueMovementLineNumber(), original.skuId(), original.sku(), original.unitCode(),
                original.serialCode(), quantity, stockQuantityChange, original.type());
    }

    private FulfillmentStockEffect effectWithSourceMovement(FulfillmentStockEffect original) {
        return effectWithFields(original, original.entityId(), original.shipmentId(), original.returnId(),
                original.salesLineNumber(), original.sourceIssueMovementId() + 1,
                original.sourceIssueMovementLineNumber(), original.skuId(), original.sku(), original.unitCode(),
                original.serialCode(), original.quantity(), original.stockQuantityChange(), original.type());
    }

    private FulfillmentStockEffect effectWithFields(FulfillmentStockEffect original, long entityId, long shipmentId,
                                                    Long returnId, int salesLineNumber, long sourceIssueMovementId,
                                                    int sourceIssueLineNumber, long skuId, String skuCode,
                                                    String unitCode, String serialCode, BigDecimal quantity,
                                                    BigDecimal stockQuantityChange, StockEffectType type) {
        return new FulfillmentStockEffect(entityId, shipmentId, returnId, salesLineNumber,
                original.inventoryMovementId(), original.inventoryMovementLineNumber(), sourceIssueMovementId,
                sourceIssueLineNumber, skuId, skuCode, unitCode, original.batchCode(), serialCode, quantity,
                stockQuantityChange, original.stockValueChange(), original.currency(), original.movementDate(),
                original.binId(), type);
    }

    private SalesOrderLine salesOrderLine(int lineNumber, long skuId, String skuCode, String unitCode) {
        return new SalesOrderLine(lineNumber, skuId, skuCode, "Equipment", unitCode,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.TEN, "STANDARD", BigDecimal.ZERO, false, "DIRECT", null, null);
    }

    private CrmAccount crmAccount(long entityId, long accountId, String reference, String name) {
        return new CrmAccount(accountId, entityId, reference, name, AccountType.ORGANIZATION, null,
                reference, null, CreditStatus.APPROVED, false, null);
    }

    private CatalogSku catalogSku(long entityId, long skuId, String skuCode, String unitCode,
                                  TrackingPolicy trackingPolicy) {
        return new CatalogSku(skuId, entityId, 5, skuCode, "DEFAULT", "Serial Equipment", "EQUIPMENT",
                "MACHINERY", unitCode, trackingPolicy, CatalogLifecycle.ACTIVE, null, null, null, null);
    }

    private InventoryTraceEntry traceWithLineNumber(InventoryTraceEntry original, int lineNumber) {
        return traceWithFields(original, original.entityId(), original.movementId(), lineNumber,
                original.line().skuId(), original.line().serialCode(), original.line().quantity());
    }

    private InventoryTraceEntry traceWithFields(InventoryTraceEntry original, long entityId, long movementId,
                                                int lineNumber, long skuId, String serialCode,
                                                BigDecimal quantity) {
        InventoryMovementLine line = original.line();
        InventoryMovementLine changedLine = new InventoryMovementLine(lineNumber, skuId, line.sku(),
                line.productName(), line.unitCode(), line.fromBinId(), line.fromBinCode(), line.toBinId(),
                line.toBinCode(), line.batchCode(), serialCode, quantity, line.unitCost(),
                line.extendedCost(), line.memo());
        return new InventoryTraceEntry(entityId, movementId, original.reference(),
                original.sourceType(), original.sourceReference(), original.movementDate(), original.description(),
                original.currency(), original.expiresOn(), original.restockable(), original.sourceIssueMovementId(),
                original.sourceIssueMovementLineNumber(), changedLine);
    }

    private InstalledAssetRegistrationRequest request(String key, long shipmentId, String serial) {
        return new InstalledAssetRegistrationRequest(key, shipmentId, serial, COVERAGE_START, COVERAGE_END,
                Set.of("MISUSE"), "WARRANTY-DOC-" + key.substring(key.lastIndexOf('-') + 1));
    }

    private ServiceTicketOpenRequest ticketRequest(String key, long assetId, int fixture) {
        Set<DayOfWeek> weekdays = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
        BusinessHoursCalendar calendar = new BusinessHoursCalendar(ZoneId.of("UTC"), weekdays,
                LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of(LocalDate.of(2026, 3, 17)));
        return ticketRequest(key, assetId, "leak", "Customer reports a leak at the connection.",
                new ServiceSlaPolicy(Duration.ofHours(2)), calendar, "SLA-AGREEMENT-" + fixture);
    }

    private ServiceTicketOpenRequest ticketRequest(String key, long assetId, String issueCode, String description,
                                                   ServiceSlaPolicy policy, BusinessHoursCalendar calendar,
                                                   String slaEvidenceReference) {
        return new ServiceTicketOpenRequest(key, assetId, issueCode, description, policy, calendar,
                slaEvidenceReference);
    }

    private ServiceTicketTransitionRequest transitionRequest(String key, ServiceTicketCommand command, String detail) {
        return new ServiceTicketTransitionRequest(key, command, detail);
    }

    private ServiceTicket openTicketForStateCounts(long entityId) {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        long shipmentId = 1000L + fixture;
        String serial = "STATE-COUNT-" + entityId + "-" + fixture;
        source(entityId, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, entityId,
                request("state-count-asset-" + fixture, shipmentId, serial));
        return tickets.openTicket(ADMIN, entityId,
                ticketRequest("state-count-open-" + fixture, asset.id(), fixture));
    }

    /** Creates and reloads a persisted ticket with the requested opening instant for SLA population tests.
     * @param entityId owning legal entity
     * @param openedAt opening instant to store
     * @return the persisted ticket reloaded through the public Service API
     */
    private ServiceTicket openTicketAt(long entityId, Instant openedAt) {
        ServiceTicket ticket = openTicketForStateCounts(entityId);
        jdbc.update("UPDATE service_ticket SET opened_at = ? WHERE entity_id = ? AND id = ?",
                openedAt.toString(), entityId, ticket.id());
        return tickets.ticket(ADMIN, entityId, ticket.id());
    }

    private ServiceTicket transitionForStateCounts(ServiceTicket ticket, ServiceTicketCommand command) {
        String key = "state-count-" + ticket.entityId() + "-" + ticket.id() + "-" + command.name();
        return tickets.transition(ADMIN, ticket.entityId(), ticket.id(),
                transitionRequest(key, command, "State count fixture transition"));
    }

    private List<String> ticketStates() {
        return jdbc.query("SELECT state FROM service_ticket ORDER BY entity_id, id",
                (rs, row) -> rs.getString("state"));
    }

    /** SRV-ESTIMATE-UI-01: calculates from cited rates and Catalog parts without persisting or consuming stock. */
    @Test
    void previewsEvidenceBasedEstimateWithoutPersistingOrTouchingStock() throws Exception {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "ESTIMATE-WEB-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("estimate-web-asset-" + fixture, shipmentId, serial));
        ServiceTicket ticket = tickets.openTicket(ADMIN, ENTITY_ID,
                ticketRequest("estimate-web-ticket-" + fixture, asset.id(), fixture));
        long partSkuId = 8000L + fixture;
        CatalogSku partSku = catalogSku(ENTITY_ID, partSkuId, "PART-" + fixture, "EA", TrackingPolicy.BULK);
        when(catalog.sku(eq(ADMIN), eq(ENTITY_ID), eq(partSkuId))).thenReturn(partSku);

        long ticketCount = count("service_ticket");
        long eventCount = count("service_ticket_event");
        MvcResult result = mvc.perform(post("/service/tickets/{ticketId}/estimate-preview", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("priceEvidenceReference", "PRICE-SHEET-" + fixture)
                        .param("laborHours", "1.25")
                        .param("laborHourlyCharge", "80.00")
                        .param("parts", "2," + partSkuId + ",0.5,5.25\n1," + partSkuId + ",2,12.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/service/tickets/" + ticket.id()))
                .andReturn();

        ServiceEstimatePreview preview = assertInstanceOf(ServiceEstimatePreview.class,
                result.getFlashMap().get("estimatePreview"));
        assertEquals(new BigDecimal("100.0000"), preview.laborAmount().amount());
        assertEquals(new BigDecimal("27.625"), preview.partsAmount().amount());
        assertEquals(new BigDecimal("127.6250"), preview.totalAmount().amount());
        assertEquals(ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED, preview.reviewStatus());
        assertEquals(ticket.warrantyCoverage(), preview.warrantyCoverage());
        mvc.perform(get("/service/tickets/{ticketId}", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(view().name("service/ticket-detail"))
                .andExpect(content().string(containsString("Estimate amount for review")))
                .andExpect(content().string(containsString("127.6250 EUR")));
        assertEquals(ticketCount, count("service_ticket"));
        assertEquals(eventCount, count("service_ticket_event"));
        verify(platform, times(2)).recordAuditEvent(eq(ADMIN), anyString());
        verify(inventory, times(1)).traceBatch(eq(ADMIN), eq(ENTITY_ID), eq(SKU_ID), eq(serial), eq(0), eq(100));
    }

    /** SRV-ESTIMATE-UI-02: rejects viewer and inactive SKU previews without changing ticket state. */
    @Test
    void rejectsViewerAndInactiveSkuEstimatePreviewsWithoutSideEffects() throws Exception {
        int fixture = NEXT_FIXTURE.incrementAndGet();
        String serial = "ESTIMATE-REJECT-" + fixture;
        long shipmentId = 1000L + fixture;
        source(ENTITY_ID, shipmentId, serial, TrackingPolicy.SERIAL, "DELIVERED", null, true);
        InstalledAsset asset = assets.registerFromDeliveredShipment(ADMIN, ENTITY_ID,
                request("estimate-reject-asset-" + fixture, shipmentId, serial));
        ServiceTicket ticket = tickets.openTicket(ADMIN, ENTITY_ID,
                ticketRequest("estimate-reject-ticket-" + fixture, asset.id(), fixture));
        long partSkuId = 9000L + fixture;
        CatalogSku active = catalogSku(ENTITY_ID, partSkuId, "PART-INACTIVE-" + fixture, "EA", TrackingPolicy.BULK);
        CatalogSku inactive = new CatalogSku(active.id(), active.entityId(), active.productId(), active.sku(),
                active.variantKey(), active.name(), active.familyCode(), active.categoryCode(), active.unitCode(),
                active.trackingPolicy(), CatalogLifecycle.INACTIVE, active.lengthMm(), active.widthMm(),
                active.heightMm(), active.weightGrams());
        when(catalog.sku(eq(ADMIN), eq(ENTITY_ID), eq(partSkuId))).thenReturn(inactive);

        MvcResult viewerResult = mvc.perform(post("/service/tickets/{ticketId}/estimate-preview", ticket.id())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("priceEvidenceReference", "PRICE-SHEET")
                        .param("laborHours", "0")
                        .param("laborHourlyCharge", "0")
                        .param("parts", "1," + partSkuId + ",1,5.00"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertTrue(viewerResult.getFlashMap().containsKey("error"));
        assertFalse(viewerResult.getFlashMap().containsKey("estimatePreview"));

        MvcResult inactiveResult = mvc.perform(post("/service/tickets/{ticketId}/estimate-preview", ticket.id())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", ENTITY_ID)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("priceEvidenceReference", "PRICE-SHEET")
                        .param("laborHours", "0")
                        .param("laborHourlyCharge", "0")
                        .param("parts", "1," + partSkuId + ",1,5.00"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertTrue(inactiveResult.getFlashMap().containsKey("error"));
        assertFalse(inactiveResult.getFlashMap().containsKey("estimatePreview"));
        assertEquals(1, count("service_ticket"));
        assertEquals(1, count("service_ticket_event"));
    }

    private MockHttpServletRequestBuilder openTicketPost(String requestKey, long assetId, String persona,
                                                         String targetMinutes, String zoneId) {
        return post("/service/tickets")
                .sessionAttr("persona", persona)
                .sessionAttr("entityId", ENTITY_ID)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("requestKey", requestKey)
                .param("assetId", Long.toString(assetId))
                .param("issueCode", "LEAK")
                .param("description", "Customer reports a leak.")
                .param("targetBusinessMinutes", targetMinutes)
                .param("zoneId", zoneId)
                .param("workingDays", "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY")
                .param("opensAt", "09:00")
                .param("closesAt", "17:00")
                .param("holidays", "")
                .param("slaEvidenceReference", "SLA-EVIDENCE");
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
            org.kitchensink.erp.service.web.ServiceController.class, ServiceTestShellContextAdvice.class,
            org.kitchensink.erp.service.web.ServiceTicketController.class, TestBeans.class})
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