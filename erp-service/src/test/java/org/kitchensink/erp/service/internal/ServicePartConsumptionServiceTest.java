// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionPage;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServicePartLineRequest;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableInvoiceLink;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceChargeAuthorization;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationService;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketSlaStatus;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketHistoryEntry;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;
import org.kitchensink.erp.service.api.WarrantyCoverageStatus;
import org.kitchensink.erp.service.loader.ServiceTicketLoaderService;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies ticket-linked parts issues, billing evidence, retries and transaction recovery. */
@SpringBootTest(classes = ServicePartConsumptionServiceTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/service/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ServicePartConsumptionServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant NOW = Instant.parse("2030-06-15T10:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path tempDir;

    @Autowired PlatformService platform;
    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @Autowired ServiceTicketService tickets;
    @Autowired ServiceTicketLoaderService ticketLoader;
    @Autowired ServicePartConsumptionService consumptions;
    @Autowired ServiceChargeAuthorizationService authorizations;
    @Autowired ServiceBillableWorkService billableWork;
    @Autowired CrmService crm;
    @Autowired JdbcTemplate jdbc;
    @Autowired AuditFailureSwitch auditFailure;

    private long entityId;
    private long warehouseId;
    private long binId;
    private long equipmentSkuId;
    private long bulkSkuId;
    private long lotSkuId;
    private long serialSkuId;
    private long ticketId;
    private long customerAccountId;
    private long billingAddressId;
    private String suffix;
    private int nextReceiptNumber;
    private int nextAssetSequence;

    /** Creates a fresh Platform/Catalog/Inventory/Service source scope before every regression. */
    @BeforeEach
    void setUp() {
        auditFailure.failServicePartsAudit = false;
        auditFailure.failServiceAuthorizationAudit = false;
        auditFailure.failServiceWorkAudit = false;
        reset(crm);
        suffix = Integer.toString(RUN.incrementAndGet());
        nextReceiptNumber = 0;
        nextAssetSequence = 0;
        String entityCode = "PARTS-TEST-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Service parts test entity " + suffix, "USD");
        entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(entityCode))
                .findFirst().orElseThrow().id();
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = ? AND code = 'EA'",
                Integer.class, entityId) == 0) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String familyCode = "SPF" + suffix;
        String categoryCode = "SPC" + suffix;
        catalog.createFamily(ADMIN, entityId, familyCode, "Service part family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "Service part category " + suffix, null);
        bulkSkuId = createSku("BULK-PART", familyCode, categoryCode, TrackingPolicy.BULK);
        lotSkuId = createSku("LOT-PART", familyCode, categoryCode, TrackingPolicy.LOT);
        serialSkuId = createSku("SERIAL-PART", familyCode, categoryCode, TrackingPolicy.SERIAL);
        equipmentSkuId = createSku("SERVICE-EQUIPMENT", familyCode, categoryCode, TrackingPolicy.SERIAL);
        customerAccountId = 300L + RUN.get();
        billingAddressId = 80_000L + RUN.get();
        when(crm.addresses(ADMIN, entityId, customerAccountId)).thenReturn(List.of(new CrmAddress(billingAddressId,
                entityId, customerAccountId, AddressType.BILLING, "10 Service Road", "Suite 2", "Rotterdam",
                "South Holland", "3011AA", "NL", 1)));
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "RWH", "Service returns warehouse", null);
        this.warehouseId = warehouseId;
        binId = inventory.createBin(ADMIN, entityId, warehouseId, "MAIN", "Main parts bin");
        ticketId = createTicket();
    }

    /** Validates explicit ticket business dates through the exported ticket-service contract. */
    @Test
    void validatesAsOfBusinessDatesThroughPublicTicketService() {
        tickets.validateAsOfBusinessDate(ADMIN, entityId, ticketId, DATE);

        assertThrows(IllegalArgumentException.class,
                () -> tickets.validateAsOfBusinessDate(ADMIN, entityId, ticketId, DATE.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> tickets.validateAsOfBusinessDate(ADMIN, entityId, ticketId, DATE.plusDays(1)));
    }

    /** SVP-01: actual FIFO issue, exact cost snapshot, ticket progress and idempotent retry after SKU deactivation. */
    @Test
    void postsFifoConsumptionAndRetriesWithoutReissuingStock() {
        receive(bulkSkuId, "5", "4", null, null, List.of());
        receive(bulkSkuId, "4", "6", null, null, List.of());
        ServiceTicketSlaStatus beforeSla = tickets.slaStatus(ADMIN, entityId, ticketId, NOW.plus(Duration.ofMinutes(30)));
        ServicePartConsumptionRequest request = request("fifo", List.of(part(bulkSkuId, "7", null, List.of())));

        ServicePartConsumption created = consumptions.consumeParts(ADMIN, entityId, ticketId, request);

        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertTrue(created.inventoryReference().startsWith("SVP"));
        assertTrue(created.inventoryReference().length() <= 20);
        assertEquals("ISSUE", created.inventoryMovement().sourceType());
        assertEquals("POSTED", created.inventoryMovement().status());
        assertEquals(1, created.inventoryMovement().lines().size());
        assertEquals(new BigDecimal("32.00"), created.inventoryMovement().lines().stream()
                .map(line -> line.extendedCost()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(beforeSla, tickets.slaStatus(ADMIN, entityId, ticketId, NOW.plus(Duration.ofMinutes(30))));
        assertEquals(new BigDecimal("2.000000"), onHand(bulkSkuId));

        catalog.changeLifecycle(ADMIN, entityId, bulkSkuId, CatalogLifecycle.INACTIVE);
        assertEquals(created, consumptions.consumeParts(ADMIN, entityId, ticketId, request));

        assertEquals(1, countForEntity("service_part_consumption"));
        assertEquals(1, movements(created.inventoryReference()).size());
        assertEquals(new BigDecimal("2.000000"), onHand(bulkSkuId));
    }

    /** SVP-02: passes exact selected lot/serial identities to Inventory and returns their movement lines. */
    @Test
    void consumesExplicitLotAndSerialSelectionsThroughInventory() {
        String lotCode = "LOT-" + suffix;
        String serialCode = "PART-SERIAL-" + suffix;
        receive(lotSkuId, "3", "5", lotCode, DATE.plusDays(90), List.of());
        receive(serialSkuId, "1", "12.50", null, null, List.of(serialCode));
        ServicePartConsumptionRequest request = request("tracked",
                List.of(part(lotSkuId, "2", lotCode, List.of()),
                        part(serialSkuId, "1", null, List.of(serialCode))));

        ServicePartConsumption created = consumptions.consumeParts(ADMIN, entityId, ticketId, request);

        assertEquals(2, created.inventoryMovement().lines().size());
        assertTrue(created.inventoryMovement().lines().stream().anyMatch(line -> lotCode.equals(line.batchCode())));
        assertTrue(created.inventoryMovement().lines().stream().anyMatch(line -> serialCode.equals(line.serialCode())));
        assertEquals(1, countForEntity("service_part_consumption"));
    }

    /** SVP-03: a later-line stock failure rolls back the earlier FIFO allocation and leaves the ticket waiting. */
    @Test
    void rollsBackPartialIssueAndRecoversAfterMissingStockArrives() {
        receive(bulkSkuId, "1", "4", null, null, List.of());
        tickets.transition(ADMIN, entityId, ticketId, transition("start-" + suffix,
                ServiceTicketCommand.START_WORK, "Begin diagnosis"));
        tickets.transition(ADMIN, entityId, ticketId, transition("wait-" + suffix,
                ServiceTicketCommand.WAIT_FOR_PARTS, "Waiting for two required SKUs"));
        ServicePartConsumptionRequest request = request("partial-failure", List.of(
                part(bulkSkuId, "1", null, List.of()), part(lotSkuId, "1", "LOT-" + suffix, List.of())));

        assertThrows(IllegalArgumentException.class,
                () -> consumptions.consumeParts(ADMIN, entityId, ticketId, request));

        assertEquals(ServiceTicketState.WAITING_FOR_PARTS, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(0, countForEntity("service_part_consumption"));
        assertEquals(0, issueMovementCount());
        assertEquals(new BigDecimal("1.000000"), onHand(bulkSkuId));

        receive(lotSkuId, "1", "5", "LOT-" + suffix, DATE.plusDays(90), List.of());
        ServicePartConsumption recovered = consumptions.consumeParts(ADMIN, entityId, ticketId, request);
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(2, recovered.inventoryMovement().lines().size());
        assertEquals(1, countForEntity("service_part_consumption"));
    }

    /** SVP-04: Platform audit failure rolls back Inventory movement, Service link and ticket transition together. */
    @Test
    void rollsBackInventoryAndTicketWhenServiceAuditFailsThenRecovers() {
        receive(bulkSkuId, "3", "4.25", null, null, List.of());
        ServicePartConsumptionRequest request = request("audit-recovery", List.of(part(bulkSkuId, "1", null, List.of())));
        auditFailure.failServicePartsAudit = true;

        assertThrows(IllegalStateException.class,
                () -> consumptions.consumeParts(ADMIN, entityId, ticketId, request));

        assertEquals(ServiceTicketState.OPEN, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(0, countForEntity("service_part_consumption"));
        assertEquals(0, issueMovementCount());
        assertEquals(new BigDecimal("3.000000"), onHand(bulkSkuId));

        auditFailure.failServicePartsAudit = false;
        ServicePartConsumption recovered = consumptions.consumeParts(ADMIN, entityId, ticketId, request);
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(1, countForEntity("service_part_consumption"));
        assertEquals(1, issueMovementCount());
        assertEquals(new BigDecimal("2.000000"), onHand(bulkSkuId));
        assertTrue(recovered.inventoryMovementId() > 0);
    }

    /** SVP-05: changed retry payload, inactive SKU and non-admin writes cannot issue additional stock. */
    @Test
    void rejectsChangedRetryInactiveSkuAndViewerWithoutSideEffects() {
        receive(bulkSkuId, "5", "4", null, null, List.of());
        ServicePartConsumptionRequest request = request("changed", List.of(part(bulkSkuId, "1", null, List.of())));
        ServicePartConsumption created = consumptions.consumeParts(ADMIN, entityId, ticketId, request);
        ServicePartConsumptionRequest changed = new ServicePartConsumptionRequest(request.requestKey(), binId,
                request.consumedOn(), request.description(), List.of(part(bulkSkuId, "2", null, List.of())));

        assertThrows(IllegalArgumentException.class,
                () -> consumptions.consumeParts(ADMIN, entityId, ticketId, changed));
        assertThrows(SecurityException.class,
                () -> consumptions.consumeParts(VIEWER, entityId, ticketId,
                        request("viewer", List.of(part(bulkSkuId, "1", null, List.of())))));
        assertThrows(IllegalArgumentException.class,
                () -> consumptions.consumeParts(ADMIN, entityId + 999, ticketId, request));
        catalog.changeLifecycle(ADMIN, entityId, bulkSkuId, CatalogLifecycle.INACTIVE);
        assertThrows(IllegalArgumentException.class, () -> consumptions.consumeParts(ADMIN, entityId, ticketId,
                request("inactive", List.of(part(bulkSkuId, "1", null, List.of())))));
        assertEquals(created, consumptions.consumeParts(ADMIN, entityId, ticketId, request));

        assertEquals(1, countForEntity("service_part_consumption"));
        assertEquals(1, movements(created.inventoryReference()).size());
        assertEquals(new BigDecimal("4.000000"), onHand(bulkSkuId));
    }

    /** SVP-06: inventory-linked history is entity/ticket scoped and pages newest-first. */
    @Test
    void readsTicketConsumptionHistoryWithStablePaging() {
        receive(bulkSkuId, "10", "3", null, null, List.of());
        ServicePartConsumption first = consumptions.consumeParts(ADMIN, entityId, ticketId,
                request("history-1", List.of(part(bulkSkuId, "1", null, List.of()))));
        ServicePartConsumption second = consumptions.consumeParts(ADMIN, entityId, ticketId,
                request("history-2", List.of(part(bulkSkuId, "2", null, List.of()))));

        ServicePartConsumptionPage firstPage = consumptions.history(ADMIN, entityId, ticketId, 0, 1);
        ServicePartConsumptionPage secondPage = consumptions.history(ADMIN, entityId, ticketId, 1, 1);
        assertEquals(2, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(second.id(), firstPage.entries().getFirst().id());
        assertFalse(secondPage.hasNext());
        assertEquals(first.id(), secondPage.entries().getFirst().id());
        assertEquals(second, consumptions.consumption(ADMIN, entityId, ticketId, second.id()));
        assertThrows(IllegalArgumentException.class,
                () -> consumptions.consumption(ADMIN, entityId + 1, ticketId, second.id()));
        assertThrows(IllegalArgumentException.class,
                () -> consumptions.history(ADMIN, entityId, ticketId, 0, 101));
    }

    /** SVP-07: concurrent exact requests serialize to one Inventory movement and one Service link. */
    @Test
    void serializesConcurrentExactConsumptionRetries() throws Exception {
        receive(bulkSkuId, "8", "2.50", null, null, List.of());
        ServicePartConsumptionRequest request = request("concurrent", List.of(part(bulkSkuId, "3", null, List.of())));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ServicePartConsumption> first = executor.submit(() -> consumeWhenReleased(ready, start, request));
            Future<ServicePartConsumption> second = executor.submit(() -> consumeWhenReleased(ready, start, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS).id(), second.get(15, TimeUnit.SECONDS).id());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(1, countForEntity("service_part_consumption"));
        assertEquals(1, issueMovementCount());
        assertEquals(new BigDecimal("5.000000"), onHand(bulkSkuId));
    }

    /** SRV-LOADER-01: historical opening uses the calendar date for warranty and retains actual opening time. */
    @Test
    void opensTicketAsOfWithWarrantyBoundaryAndTicketZoneDate() {
        LocalDate beforeCoverage = LocalDate.of(2028, 12, 31);
        long beforeCoverageId = createTicketAsOf(beforeCoverage, ZoneId.of("Europe/Amsterdam"));
        ServiceTicket beforeCoverageTicket = tickets.ticket(ADMIN, entityId, beforeCoverageId);
        assertEquals(beforeCoverage, beforeCoverageTicket.openedOn());
        assertEquals(NOW, beforeCoverageTicket.openedAt());
        assertEquals(WarrantyCoverageStatus.NOT_YET_ACTIVE, beforeCoverageTicket.warrantyCoverage().status());
        assertEquals(beforeCoverage, beforeCoverageTicket.history().getFirst().businessDate().orElseThrow());
        assertEquals(NOW, beforeCoverageTicket.history().getFirst().occurredAt());

        long coverageStartId = createTicketAsOf(LocalDate.of(2029, 1, 1), ZoneId.of("UTC"));
        assertEquals(WarrantyCoverageStatus.COVERED,
                tickets.ticket(ADMIN, entityId, coverageStartId).warrantyCoverage().status());

        ZoneId dateLineZone = ZoneId.of("Pacific/Kiritimati");
        LocalDate localToday = LocalDate.ofInstant(NOW, dateLineZone);
        int dateLineSequence = nextAssetSequence + 1;
        long dateLineTicketId = createTicketAsOf(localToday, dateLineZone);
        ServiceTicket dateLineTicket = tickets.ticket(ADMIN, entityId, dateLineTicketId);
        assertEquals(localToday, dateLineTicket.openedOn());
        assertEquals(NOW, dateLineTicket.openedAt());
        ServiceTicketOpenRequest exactOpenRequest = ticketOpenRequest(stableKey("ticket-as-of-" + dateLineSequence),
                dateLineTicket.assetId(), dateLineZone);
        long auditCountBeforeOpenRetry = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        assertEquals(dateLineTicket,
                ticketLoader.openTicketAsOf(ADMIN, entityId, exactOpenRequest, localToday));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.openTicketAsOf(ADMIN, entityId,
                exactOpenRequest, localToday.minusDays(1)));
        assertEquals(auditCountBeforeOpenRetry,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));

        long ticketCount = countForEntity("service_ticket");
        long eventCount = countForEntity("service_ticket_event");
        long auditCount = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        assertThrows(IllegalArgumentException.class, () -> createTicketAsOf(localToday.plusDays(1), dateLineZone));
        assertEquals(ticketCount, countForEntity("service_ticket"));
        assertEquals(eventCount, countForEntity("service_ticket_event"));
        assertEquals(auditCount, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
    }

    /** SRV-LOADER-02: historical transitions and notes enforce ordering and include the date in exact retries. */
    @Test
    void validatesEventBusinessDateOrderAndRetryContent() {
        LocalDate openedOn = DATE.minusDays(2);
        long asOfTicketId = createTicketAsOf(openedOn, ZoneId.of("UTC"));
        LocalDate startOn = openedOn.plusDays(1);
        ServiceTicketTransitionRequest start = transition("loader-start", ServiceTicketCommand.START_WORK,
                "Begin historical diagnosis");

        ServiceTicket started = ticketLoader.transitionAsOf(ADMIN, entityId, asOfTicketId, start, startOn);
        assertEquals(ServiceTicketState.IN_PROGRESS, started.state());
        assertEquals(startOn, started.history().getLast().businessDate().orElseThrow());
        assertEquals(NOW, started.history().getLast().occurredAt());
        long eventCountAfterStart = countForEntity("service_ticket_event");
        long auditCountAfterStart = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        assertEquals(started, ticketLoader.transitionAsOf(ADMIN, entityId, asOfTicketId, start, startOn));
        assertThrows(IllegalArgumentException.class,
                () -> ticketLoader.transitionAsOf(ADMIN, entityId, asOfTicketId, start, startOn.plusDays(1)));
        assertEquals(eventCountAfterStart, countForEntity("service_ticket_event"));
        assertEquals(auditCountAfterStart, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));

        ServiceTicketWorkNoteRequest note = new ServiceTicketWorkNoteRequest(
                stableKey("loader-note"), "Recorded during the historical visit");
        LocalDate noteOn = startOn.plusDays(1);
        ServiceTicket noted = ticketLoader.addWorkNoteAsOf(ADMIN, entityId, asOfTicketId, note, noteOn);
        assertEquals(noteOn, noted.history().getLast().businessDate().orElseThrow());
        assertEquals(NOW, noted.history().getLast().occurredAt());
        long eventCountAfterNote = countForEntity("service_ticket_event");
        long auditCountAfterNote = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        assertEquals(noted, ticketLoader.addWorkNoteAsOf(ADMIN, entityId, asOfTicketId, note, noteOn));
        assertThrows(IllegalArgumentException.class,
                () -> ticketLoader.addWorkNoteAsOf(ADMIN, entityId, asOfTicketId, note, noteOn.plusDays(1)));
        assertEquals(eventCountAfterNote, countForEntity("service_ticket_event"));
        assertEquals(auditCountAfterNote, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));

        long eventCount = countForEntity("service_ticket_event");
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.transitionAsOf(ADMIN, entityId,
                asOfTicketId, transition("loader-before-open", ServiceTicketCommand.WAIT_FOR_PARTS,
                        "Invalid date before opening"), openedOn.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.transitionAsOf(ADMIN, entityId,
                asOfTicketId, transition("loader-reversed", ServiceTicketCommand.WAIT_FOR_PARTS,
                        "Invalid reversed date"), startOn));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.transitionAsOf(ADMIN, entityId,
                asOfTicketId, transition("loader-future", ServiceTicketCommand.WAIT_FOR_PARTS,
                        "Invalid future date"), DATE.plusDays(1)));
        assertEquals(eventCount, countForEntity("service_ticket_event"));
    }

    /** SRV-LOADER-03: dated part issue and work completion retain business dates and actual recording times. */
    @Test
    void recordsPastPartsAndCompletedWorkWithoutBackdatingAuditTimes() {
        LocalDate openedOn = DATE.minusDays(4);
        long asOfTicketId = createTicketAsOf(openedOn, ZoneId.of("UTC"));
        LocalDate stockReceivedOn = DATE.minusDays(3);
        LocalDate consumedOn = DATE.minusDays(2);
        LocalDate performedOn = DATE.minusDays(1);
        receiveAtDate(bulkSkuId, "3", "4", null, null, List.of(), stockReceivedOn);
        ServicePartConsumptionRequest consumptionRequest = new ServicePartConsumptionRequest(
                stableKey("loader-parts"), binId, consumedOn, "Historical service parts",
                List.of(part(bulkSkuId, "2", null, List.of())));

        auditFailure.failServicePartsAudit = true;
        assertThrows(IllegalStateException.class,
                () -> ticketLoader.consumePartsAsOf(ADMIN, entityId, asOfTicketId, consumptionRequest));
        assertEquals(ServiceTicketState.OPEN, tickets.ticket(ADMIN, entityId, asOfTicketId).state());
        assertEquals(0, countForEntity("service_part_consumption"));
        assertEquals(0, issueMovementCount());
        assertEquals(new BigDecimal("3.000000"), onHand(bulkSkuId));

        auditFailure.failServicePartsAudit = false;
        Instant partsRecordedWindowStart = databaseNow().minusSeconds(5);
        ServicePartConsumption consumption = ticketLoader.consumePartsAsOf(ADMIN, entityId, asOfTicketId,
                consumptionRequest);
        Instant partsRecordedWindowEnd = databaseNow().plusSeconds(5);
        assertEquals(consumedOn, consumption.consumedOn());
        assertEquals(consumedOn, consumption.inventoryMovement().movementDate());
        assertEquals(NOW, consumption.recordedAt());
        Instant inventoryRecordedAt = jdbc.queryForObject("SELECT created_at FROM inventory_movement"
                        + " WHERE entity_id = ? AND id = ?", Timestamp.class,
                entityId, consumption.inventoryMovement().id()).toInstant();
        assertTrue(!inventoryRecordedAt.isBefore(partsRecordedWindowStart)
                && !inventoryRecordedAt.isAfter(partsRecordedWindowEnd));
        long auditCountAfterConsumption = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        assertEquals(consumption,
                ticketLoader.consumePartsAsOf(ADMIN, entityId, asOfTicketId, consumptionRequest));
        ServicePartConsumptionRequest changedConsumptionDate = new ServicePartConsumptionRequest(
                consumptionRequest.requestKey(), consumptionRequest.binId(), consumedOn.minusDays(1),
                consumptionRequest.description(), consumptionRequest.lines());
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.consumePartsAsOf(ADMIN, entityId,
                asOfTicketId, changedConsumptionDate));
        assertEquals(auditCountAfterConsumption,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
        ServiceTicket inProgress = tickets.ticket(ADMIN, entityId, asOfTicketId);
        ServiceTicketHistoryEntry startEvent = inProgress.history().getLast();
        assertEquals("START_WORK", startEvent.eventType());
        assertEquals(consumedOn, startEvent.businessDate().orElseThrow());
        assertEquals(NOW, startEvent.occurredAt());

        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, asOfTicketId,
                authorizationRequest("loader-approval", "WORK_AUTHORIZATION", 1,
                        List.of(partRate(1, bulkSkuId, "12.50"))));
        ServiceBillableWorkRequest completionRequest = workRequest("loader-completion", approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("2"), consumption.id(), 1)));
        Instant completionRecordedWindowStart = databaseNow().minusSeconds(5);
        ServiceBillableWork work = ticketLoader.recordCompletionAsOf(ADMIN, entityId, asOfTicketId,
                completionRequest, performedOn);
        Instant completionRecordedWindowEnd = databaseNow().plusSeconds(5);

        assertEquals(DATE, work.invoiceDate());
        assertEquals(performedOn, work.performedOn().orElseThrow());
        assertEquals(NOW, work.completedAt());
        assertEquals(NOW, approval.approvedAt());
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS, work.ticket().state());
        ServiceTicketHistoryEntry completionEvent = work.ticket().history().getLast();
        assertEquals("COMPLETE_WITH_PARTS", completionEvent.eventType());
        assertEquals(performedOn, completionEvent.businessDate().orElseThrow());
        assertEquals(NOW, completionEvent.occurredAt());
        String completionAuditDescription = "Recorded Service billable work " + work.id()
                + " for ticket " + work.ticket().reference();
        Instant auditedAt = jdbc.queryForObject("SELECT occurred_at FROM organization_audit WHERE description = ?"
                        + " ORDER BY id DESC LIMIT 1", Timestamp.class, completionAuditDescription).toInstant();
        assertTrue(!auditedAt.isBefore(completionRecordedWindowStart)
                && !auditedAt.isAfter(completionRecordedWindowEnd));
        long auditCountAfterCompletion = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        long eventCountAfterCompletion = countForEntity("service_ticket_event");
        assertEquals(work, ticketLoader.recordCompletionAsOf(ADMIN, entityId, asOfTicketId,
                completionRequest, performedOn));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.recordCompletionAsOf(ADMIN, entityId,
                asOfTicketId, completionRequest, performedOn.minusDays(1)));
        assertEquals(1, countForEntity("service_billable_work"));
        assertEquals(1, countForEntity("service_part_consumption"));
        assertEquals(1, issueMovementCount());
        assertEquals(auditCountAfterCompletion,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
        assertEquals(eventCountAfterCompletion, countForEntity("service_ticket_event"));
    }

    /** SRV-LOADER-05: migrated or nullable legacy business dates remain unknown through public read records. */
    @Test
    void exposesLegacyMissingBusinessDatesAsUnknown() {
        jdbc.update("UPDATE service_ticket_event SET business_date = NULL"
                        + " WHERE entity_id = ? AND ticket_id = ? AND event_number = 1", entityId, ticketId);
        assertTrue(tickets.ticket(ADMIN, entityId, ticketId).history().getFirst().businessDate().isEmpty());
        tickets.transition(ADMIN, entityId, ticketId,
                transition("legacy-null-date-start", ServiceTicketCommand.START_WORK, "Start work"));

        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("legacy-work-date", "WORK_AUTHORIZATION", 1, List.of(laborLine(1, "80.00"))));
        ServiceBillableWorkRequest request = workRequest("legacy-work-date", approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("1.25"), null, null)));
        ServiceBillableWork work = billableWork.recordCompletion(ADMIN, entityId, ticketId, request);
        assertEquals(DATE, work.performedOn().orElseThrow());
        jdbc.update("UPDATE service_billable_work SET performed_on = NULL WHERE entity_id = ? AND id = ?",
                entityId, work.id());
        assertTrue(billableWork.billableWork(ADMIN, entityId, work.id()).performedOn().isEmpty());
    }

    /** SRV-LOADER-04: every loader write checks ADMIN and entity access before business side effects. */
    @Test
    void deniesViewerAndForeignEntityLoaderWritesWithoutSideEffects() {
        ServiceTicket ticket = tickets.ticket(ADMIN, entityId, ticketId);
        ServiceTicketOpenRequest openRequest = ticketOpenRequest(stableKey("loader-denied-open"), ticket.assetId(),
                ZoneId.of("UTC"));
        ServiceTicketTransitionRequest transitionRequest = transition("loader-denied-transition",
                ServiceTicketCommand.START_WORK, "Denied transition");
        ServiceTicketWorkNoteRequest noteRequest = new ServiceTicketWorkNoteRequest(
                stableKey("loader-denied-note"), "Denied note");
        ServicePartConsumptionRequest consumptionRequest = request("loader-denied-parts",
                List.of(part(bulkSkuId, "1", null, List.of())));
        ServiceBillableWorkRequest workRequest = workRequest("loader-denied-work", Long.MAX_VALUE,
                List.of(new ServiceBillableWorkRequest.Line(1, 1, BigDecimal.ONE, null, null)));

        long ticketCount = countForEntity("service_ticket");
        long eventCount = countForEntity("service_ticket_event");
        long partCount = countForEntity("service_part_consumption");
        long workCount = countForEntity("service_billable_work");
        long auditCount = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
        long movementCount = issueMovementCount();

        assertThrows(SecurityException.class,
                () -> ticketLoader.openTicketAsOf(VIEWER, entityId, openRequest, DATE));
        assertThrows(SecurityException.class, () -> ticketLoader.transitionAsOf(VIEWER, entityId, ticketId,
                transitionRequest, DATE));
        assertThrows(SecurityException.class, () -> ticketLoader.addWorkNoteAsOf(VIEWER, entityId, ticketId,
                noteRequest, DATE));
        assertThrows(SecurityException.class,
                () -> ticketLoader.consumePartsAsOf(VIEWER, entityId, ticketId, consumptionRequest));
        assertThrows(SecurityException.class, () -> ticketLoader.recordCompletionAsOf(VIEWER, entityId, ticketId,
                workRequest, DATE));

        long foreignEntityId = entityId + 999;
        assertThrows(IllegalArgumentException.class,
                () -> ticketLoader.openTicketAsOf(ADMIN, foreignEntityId, openRequest, DATE));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.transitionAsOf(ADMIN, foreignEntityId,
                ticketId, transitionRequest, DATE));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.addWorkNoteAsOf(ADMIN, foreignEntityId,
                ticketId, noteRequest, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> ticketLoader.consumePartsAsOf(ADMIN, foreignEntityId, ticketId, consumptionRequest));
        assertThrows(IllegalArgumentException.class, () -> ticketLoader.recordCompletionAsOf(ADMIN,
                foreignEntityId, ticketId, workRequest, DATE));

        assertEquals(ticketCount, countForEntity("service_ticket"));
        assertEquals(eventCount, countForEntity("service_ticket_event"));
        assertEquals(partCount, countForEntity("service_part_consumption"));
        assertEquals(workCount, countForEntity("service_billable_work"));
        assertEquals(auditCount, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
        assertEquals(movementCount, issueMovementCount());
    }

    /** SVP-08: a file-backed Service link and Inventory movement remain readable after database shutdown. */
    @Test
    void reloadsServiceLinkAndInventoryMovementAfterFileDatabaseRestart() {
        receive(bulkSkuId, "4", "3.25", null, null, List.of());
        ServicePartConsumptionRequest request = request("restart", List.of(part(bulkSkuId, "2", null, List.of())));
        ServicePartConsumption created = consumptions.consumeParts(ADMIN, entityId, ticketId, request);

        jdbc.execute("SHUTDOWN");

        ServicePartConsumption reloaded = consumptions.consumption(ADMIN, entityId, ticketId, created.id());
        assertEquals(created, reloaded);
        assertEquals(1, countForEntity("service_part_consumption"));
        assertEquals(1, movements(created.inventoryReference()).size());
        assertEquals(new BigDecimal("2.000000"), onHand(bulkSkuId));
    }

    /** SRV-BILL-01: actual labor and issued parts use approved rates and preserve customer/ticket snapshots. */
    @Test
    void recordsImmutableChargeableWorkAndRetriesWithoutDuplicatingCompletion() {
        receive(bulkSkuId, "3", "4", null, null, List.of());
        ServicePartConsumption consumption = consumptions.consumeParts(ADMIN, entityId, ticketId,
                request("billable-parts", List.of(part(bulkSkuId, "2", null, List.of()))));
        ServiceChargeAuthorizationRequest approvalRequest = authorizationRequest("billable-approval",
                "WORK_AUTHORIZATION", 1, List.of(laborLine(1, "80.00"), partRate(2, bulkSkuId, "12.50")));

        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId, approvalRequest);
        ServiceBillableWorkRequest completion = workRequest("billable-completion", approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("1.25"), null, null),
                new ServiceBillableWorkRequest.Line(2, 2, new BigDecimal("2"), consumption.id(), 1)));
        ServiceBillableWork source = billableWork.recordCompletion(ADMIN, entityId, ticketId, completion);

        assertEquals("USD", approval.currency());
        assertEquals(customerAccountId, approval.customerAccountId());
        assertEquals(billingAddressId, approval.billTo().addressId());
        assertEquals("Rotterdam", approval.billTo().city());
        assertEquals("NL", approval.billTo().countryCode());
        assertEquals("admin", approval.approvedBy());
        assertEquals(NOW, approval.approvedAt());
        assertEquals(0, source.lines().getFirst().extendedAmount().compareTo(new BigDecimal("100")));
        assertEquals(0, source.lines().get(1).extendedAmount().compareTo(new BigDecimal("25")));
        assertEquals(bulkSkuId, source.lines().get(1).catalogSkuId());
        assertEquals(consumption.inventoryMovementId(), source.lines().get(1).inventoryMovementId());
        assertEquals(1, source.lines().get(1).inventoryMovementLineNumber());
        assertEquals(ServiceBillableWork.Outcome.CHARGEABLE, source.outcome());
        assertEquals("SERVICE:" + source.id(), source.sourceKey());
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS,
                tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(1, tickets.ticket(ADMIN, entityId, ticketId).history().stream()
                .filter(event -> event.eventType().equals("COMPLETE_WITH_PARTS")).count());
        assertThrows(IllegalArgumentException.class,
                () -> authorizations.authorization(ADMIN, entityId + 999, approval.id()));
        assertThrows(IllegalArgumentException.class,
                () -> billableWork.billableWork(ADMIN, entityId + 999, source.id()));

        when(crm.addresses(ADMIN, entityId, customerAccountId)).thenReturn(List.of(new CrmAddress(billingAddressId,
                entityId, customerAccountId, AddressType.BILLING, "Updated Road", "", "Rotterdam", "", "3011AA",
                "NL", 2)));
        assertEquals(approval, authorizations.authorize(ADMIN, entityId, ticketId, approvalRequest));
        assertEquals(source, billableWork.recordCompletion(ADMIN, entityId, ticketId, completion));
        ServiceBillableWorkRequest changed = workRequestWithKey(completion.requestKey(), approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("1.25"), null, null),
                new ServiceBillableWorkRequest.Line(2, 2, new BigDecimal("1.99"), consumption.id(), 1)));
        assertThrows(IllegalArgumentException.class,
                () -> billableWork.recordCompletion(ADMIN, entityId, ticketId, changed));
        ServiceChargeAuthorizationRequest changedApproval = authorizationRequest("billable-approval",
                "WORK_AUTHORIZATION", 1, List.of(laborLine(1, "81.00"), partRate(2, bulkSkuId, "12.50")));
        assertThrows(IllegalArgumentException.class,
                () -> authorizations.authorize(ADMIN, entityId, ticketId, changedApproval));
        assertThrows(IllegalArgumentException.class, () -> tickets.transition(ADMIN, entityId, ticketId,
                transition("unlinked-parts-complete", ServiceTicketCommand.COMPLETE_WITH_PARTS, "Not allowed")));
        assertEquals(1, countForEntity("service_charge_authorization"));
        assertEquals(1, countForEntity("service_billable_work"));
        assertEquals(2, countForEntity("service_billable_work_line"));
        assertEquals(1, issueMovementCount());

        List<ServiceBillableInvoiceLink.Line> invoiceLines = List.of(
                new ServiceBillableInvoiceLink.Line(1, 1, 31),
                new ServiceBillableInvoiceLink.Line(2, 2, 32));
        ServiceBillableInvoiceLink link = billableWork.linkInvoice(ADMIN, entityId, source.id(),
                40_000L + RUN.get(), source.sourceKey(), invoiceLines);
        assertEquals(ServiceBillableInvoiceLink.Outcome.INVOICED, link.outcome());
        assertEquals(invoiceLines, link.lines());
        assertEquals(link, billableWork.linkInvoice(ADMIN, entityId, source.id(),
                40_000L + RUN.get(), source.sourceKey(), invoiceLines.reversed()));
        assertEquals(link, billableWork.invoiceLink(ADMIN, entityId, source.id()).orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> billableWork.linkInvoice(ADMIN, entityId, source.id(),
                50_000L + RUN.get(), source.sourceKey(), invoiceLines));
        assertThrows(SecurityException.class, () -> billableWork.recordNoCharge(VIEWER, entityId,
                source.id(), source.sourceKey()));

        jdbc.execute("SHUTDOWN");
        assertEquals(approval, authorizations.authorization(ADMIN, entityId, approval.id()));
        assertEquals(source, billableWork.billableWork(ADMIN, entityId, source.id()));
    }

    /** SRV-BILL-02: coverage authorization produces a zero-charge source without inventing invoice effects. */
    @Test
    void recordsCoveredWorkAsNoChargeWithoutInventoryEffects() {
        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("covered-approval", "COVERAGE_DECISION", 1,
                        List.of(coveredLaborLine(1))));
        tickets.transition(ADMIN, entityId, ticketId,
                transition("covered-start", ServiceTicketCommand.START_WORK, "Begin covered repair"));

        ServiceBillableWork source = billableWork.recordCompletion(ADMIN, entityId, ticketId,
                workRequest("covered-completion", approval.id(), List.of(
                        new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("1.5"), null, null))));

        assertEquals(ServiceBillableWork.Outcome.NO_CHARGE, source.outcome());
        assertEquals(BigDecimal.ZERO, source.lines().getFirst().extendedAmount().stripTrailingZeros());
        assertEquals(ServiceTicketState.COMPLETED_NO_PARTS, source.ticket().state());
        assertEquals(0, issueMovementCount());
        assertEquals(1, countForEntity("service_billable_work_line"));
        ServiceBillableInvoiceLink link = billableWork.recordNoCharge(ADMIN, entityId, source.id(),
                source.sourceKey());
        assertEquals(ServiceBillableInvoiceLink.Outcome.NO_CHARGE, link.outcome());
        assertEquals(null, link.invoiceId());
        assertTrue(link.lines().isEmpty());
        assertEquals(link, billableWork.recordNoCharge(ADMIN, entityId, source.id(), source.sourceKey()));
        assertEquals(link, billableWork.invoiceLink(ADMIN, entityId, source.id()).orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> billableWork.linkInvoice(ADMIN, entityId,
                source.id(), 50_000L + RUN.get(), source.sourceKey(),
                List.of(new ServiceBillableInvoiceLink.Line(1, 1, 1))));
    }

    /** SRV-BILL-02: mixed work derives its outcome from only the completed lines. */
    @Test
    void derivesMixedOutcomeFromCompletedChargeableAndCoveredLines() {
        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("mixed-approval", "WORK_AUTHORIZATION", 1,
                        List.of(laborLine(1, "80"), coveredLaborLine(2))));
        tickets.transition(ADMIN, entityId, ticketId,
                transition("mixed-start", ServiceTicketCommand.START_WORK, "Begin repair"));

        ServiceBillableWork source = billableWork.recordCompletion(ADMIN, entityId, ticketId,
                workRequest("mixed-completion", approval.id(), List.of(
                        new ServiceBillableWorkRequest.Line(1, 1, BigDecimal.ONE, null, null),
                        new ServiceBillableWorkRequest.Line(2, 2, BigDecimal.ONE, null, null))));

        assertEquals(ServiceBillableWork.Outcome.MIXED, source.outcome());
        assertEquals(0, source.lines().getFirst().extendedAmount().compareTo(new BigDecimal("80")));
        assertEquals(0, source.lines().get(1).extendedAmount().signum());
    }

    /** SRV-BILL-03: authorization rejects unauthorized actors, stale/foreign addresses and non-functional currency. */
    @Test
    void rejectsAuthorizationWithoutCurrentSameCustomerBillingEvidence() {
        ServiceChargeAuthorizationRequest valid = authorizationRequest("evidence-boundaries", "WORK_AUTHORIZATION",
                1, List.of(laborLine(1, "80")));
        assertThrows(SecurityException.class, () -> authorizations.authorize(VIEWER, entityId, ticketId, valid));
        assertThrows(IllegalArgumentException.class, () -> authorizations.authorize(ADMIN, entityId + 999,
                ticketId, valid));
        assertThrows(IllegalArgumentException.class, () -> authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("wrong-currency", "WORK_AUTHORIZATION", 1, "EUR",
                        List.of(laborLine(1, "80")))));
        assertThrows(IllegalArgumentException.class, () -> authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("stale-address", "WORK_AUTHORIZATION", 2,
                        List.of(laborLine(1, "80")))));

        when(crm.addresses(ADMIN, entityId, customerAccountId)).thenReturn(List.of(new CrmAddress(billingAddressId,
                entityId, customerAccountId + 1, AddressType.BILLING, "10 Service Road", "", "Rotterdam", "",
                "3011AA", "NL", 1)));
        assertThrows(IllegalArgumentException.class,
                () -> authorizations.authorize(ADMIN, entityId, ticketId, valid));
        assertEquals(0, countForEntity("service_charge_authorization"));
    }

    /** SRV-BILL-04: authorization/work audit failures roll back every new row and the completion transition. */
    @Test
    void rollsBackAuthorizationAndCompletionWhenAuditFailsThenRecovers() {
        ServiceChargeAuthorizationRequest approvalRequest = authorizationRequest("audit-authorization",
                "WORK_AUTHORIZATION", 1, List.of(laborLine(1, "80")));
        auditFailure.failServiceAuthorizationAudit = true;
        assertThrows(IllegalStateException.class,
                () -> authorizations.authorize(ADMIN, entityId, ticketId, approvalRequest));
        assertEquals(0, countForEntity("service_charge_authorization"));
        auditFailure.failServiceAuthorizationAudit = false;
        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId, approvalRequest);
        tickets.transition(ADMIN, entityId, ticketId,
                transition("audit-start", ServiceTicketCommand.START_WORK, "Begin repair"));
        ServiceBillableWorkRequest completion = workRequest("audit-completion", approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("1.25"), null, null)));

        auditFailure.failServiceWorkAudit = true;
        assertThrows(IllegalStateException.class,
                () -> billableWork.recordCompletion(ADMIN, entityId, ticketId, completion));
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(0, countForEntity("service_billable_work"));
        assertEquals(0, countForEntity("service_billable_work_line"));

        auditFailure.failServiceWorkAudit = false;
        ServiceBillableWork recovered = billableWork.recordCompletion(ADMIN, entityId, ticketId, completion);
        assertEquals(ServiceTicketState.COMPLETED_NO_PARTS, recovered.ticket().state());
        assertEquals(1, countForEntity("service_billable_work"));
        assertEquals(1, countForEntity("service_billable_work_line"));
    }

    /** SRV-BILL-05: completed part quantities cannot exceed their exact posted ticket-linked issue line. */
    @Test
    void rejectsUnmatchedIssuedPartQuantityWithoutCompletingTicket() {
        receive(bulkSkuId, "3", "4", null, null, List.of());
        ServicePartConsumption consumption = consumptions.consumeParts(ADMIN, entityId, ticketId,
                request("part-match", List.of(part(bulkSkuId, "2", null, List.of()))));
        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("part-match-approval", "WORK_AUTHORIZATION", 1,
                        List.of(partRate(1, bulkSkuId, "12.50"))));
        assertThrows(IllegalArgumentException.class,
                () -> tickets.completeWithParts(ADMIN, entityId, ticketId, Long.MAX_VALUE));
        ServiceBillableWorkRequest invalid = workRequest("part-match-completion", approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("2.01"), consumption.id(), 1)));

        assertThrows(IllegalArgumentException.class,
                () -> billableWork.recordCompletion(ADMIN, entityId, ticketId, invalid));
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, entityId, ticketId).state());
        assertEquals(0, countForEntity("service_billable_work"));
    }

    /** SRV-BILL-06: concurrent exact completion retries create one immutable work source and ticket event. */
    @Test
    void serializesConcurrentExactBillableWorkCompletionRetries() throws Exception {
        ServiceChargeAuthorization approval = authorizations.authorize(ADMIN, entityId, ticketId,
                authorizationRequest("concurrent-approval", "WORK_AUTHORIZATION", 1,
                        List.of(laborLine(1, "80"))));
        tickets.transition(ADMIN, entityId, ticketId,
                transition("concurrent-start", ServiceTicketCommand.START_WORK, "Begin repair"));
        ServiceBillableWorkRequest request = workRequest("concurrent-completion", approval.id(), List.of(
                new ServiceBillableWorkRequest.Line(1, 1, new BigDecimal("1.25"), null, null)));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ServiceBillableWork> first = executor.submit(() -> completeWhenReleased(ready, start, request));
            Future<ServiceBillableWork> second = executor.submit(() -> completeWhenReleased(ready, start, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS).id(), second.get(15, TimeUnit.SECONDS).id());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(1, countForEntity("service_billable_work"));
        assertEquals(1, tickets.ticket(ADMIN, entityId, ticketId).history().stream()
                .filter(event -> event.eventType().equals("COMPLETE_NO_PARTS")).count());
    }

    private long createSku(String code, String family, String category, TrackingPolicy policy) {
        long skuId = catalog.createProduct(ADMIN, entityId, code + "-" + suffix, code + " part", family, category,
                "EA", policy, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private long createTicket() {
        long assetId = 70_000L + RUN.get();
        insertInstalledAsset(assetId, "asset-parts-" + suffix, "EQUIPMENT-" + suffix);
        return tickets.openTicket(ADMIN, entityId,
                ticketOpenRequest("ticket-" + suffix, assetId, ZoneId.of("UTC"))).id();
    }

    private long createTicketAsOf(LocalDate openedOn, ZoneId zone) {
        int sequence = ++nextAssetSequence;
        long assetId = 70_000L + RUN.get() * 100L + sequence;
        insertInstalledAsset(assetId, "asset-parts-as-of-" + suffix + "-" + sequence,
                "EQUIPMENT-AS-OF-" + suffix + "-" + sequence);
        return ticketLoader.openTicketAsOf(ADMIN, entityId,
                ticketOpenRequest(stableKey("ticket-as-of-" + sequence), assetId, zone), openedOn).id();
    }

    private void insertInstalledAsset(long assetId, String requestKey, String serial) {
        LocalDate coverageStarts = LocalDate.of(2029, 1, 1);
        LocalDate coverageEnds = LocalDate.of(2031, 1, 1);
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, assetId, requestKey, customerAccountId, "CUST-" + suffix, "Service customer",
                equipmentSkuId, "SERVICE-EQUIPMENT-" + suffix, "Service equipment", serial,
                1000L + RUN.get(), "SO-PARTS-" + suffix, 2000L + RUN.get(), "SHIP-PARTS-" + suffix,
                Date.valueOf(coverageStarts), Date.valueOf(coverageEnds), "WARRANTY-PARTS-" + suffix,
                ADMIN.id(), NOW.toString());
        jdbc.update("INSERT INTO service_installed_asset_event "
                        + "(entity_id, asset_id, event_number, event_type, detail, actor_id, occurred_at) "
                        + "VALUES (?, ?, 1, 'REGISTERED', 'Service test fixture', ?, ?)",
                entityId, assetId, ADMIN.id(), NOW.toString());
    }

    private ServiceTicketOpenRequest ticketOpenRequest(String requestKey, long assetId, ZoneId zone) {
        Set<DayOfWeek> weekdays = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
        return new ServiceTicketOpenRequest(requestKey, assetId,
                "MECHANICAL_FAILURE", "Service ticket for parts tests", new ServiceSlaPolicy(Duration.ofHours(8)),
                new BusinessHoursCalendar(zone, weekdays, LocalTime.of(9, 0),
                        LocalTime.of(17, 0), Set.of()), "SLA-PARTS-" + suffix);
    }

    private ServicePartConsumptionRequest request(String key, List<ServicePartLineRequest> lines) {
        return new ServicePartConsumptionRequest(stableKey(key), binId, DATE, "Service ticket parts " + key, lines);
    }

    private ServiceChargeAuthorizationRequest authorizationRequest(String key, String sourceType,
                                                                     int addressRevision,
                                                                     List<ServiceChargeAuthorizationRequest.Line> lines) {
        return authorizationRequest(key, sourceType, addressRevision, "USD", lines);
    }

    private ServiceChargeAuthorizationRequest authorizationRequest(String key, String sourceType,
                                                                     int addressRevision, String currency,
                                                                     List<ServiceChargeAuthorizationRequest.Line> lines) {
        return new ServiceChargeAuthorizationRequest(stableKey("authorization-" + key), sourceType,
                sourceType + "-" + suffix, "REV-1", DATE, "APPROVAL-EVIDENCE-" + suffix,
                billingAddressId, addressRevision, currency, lines);
    }

    private ServiceChargeAuthorizationRequest.Line laborLine(int lineNumber, String rate) {
        return new ServiceChargeAuthorizationRequest.Line(lineNumber,
                ServiceChargeAuthorizationRequest.LineType.LABOR, "Repair labor", null, "HOUR",
                new BigDecimal(rate), ServiceChargeAuthorizationRequest.PriceBasis.NET, "WORK_AUTHORIZATION",
                "LABOR-RATE-" + suffix, "REV-1", DATE, "STANDARD",
                ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE, null);
    }

    private ServiceChargeAuthorizationRequest.Line partRate(int lineNumber, long skuId, String rate) {
        return new ServiceChargeAuthorizationRequest.Line(lineNumber,
                ServiceChargeAuthorizationRequest.LineType.PART, "Replacement part", skuId,
                catalog.sku(ADMIN, entityId, skuId).unitCode(), new BigDecimal(rate),
                ServiceChargeAuthorizationRequest.PriceBasis.NET, "PRICING_CONTRACT",
                "PRICE-" + skuId, "REV-1", DATE, "STANDARD",
                ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE, null);
    }

    private ServiceChargeAuthorizationRequest.Line coveredLaborLine(int lineNumber) {
        return new ServiceChargeAuthorizationRequest.Line(lineNumber,
                ServiceChargeAuthorizationRequest.LineType.LABOR, "Covered repair labor", null, "HOUR",
                BigDecimal.ZERO, null, null, null, null, null, null,
                ServiceChargeAuthorizationRequest.Disposition.COVERED, "COVERAGE-EVIDENCE-" + suffix);
    }

    private ServiceBillableWorkRequest workRequest(String key, long authorizationId,
                                                    List<ServiceBillableWorkRequest.Line> lines) {
        return workRequestWithKey(stableKey("work-" + key), authorizationId, lines);
    }

    private ServiceBillableWorkRequest workRequestWithKey(String requestKey, long authorizationId,
                                                           List<ServiceBillableWorkRequest.Line> lines) {
        return new ServiceBillableWorkRequest(requestKey, authorizationId, "COMPLETION-EVIDENCE-" + suffix,
                DATE, lines);
    }

    private String stableKey(String value) {
        return UUID.nameUUIDFromBytes((suffix + "-" + value).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private ServicePartLineRequest part(long skuId, String quantity, String lotCode, List<String> serials) {
        var sku = catalog.sku(ADMIN, entityId, skuId);
        return new ServicePartLineRequest(skuId, new BigDecimal(quantity), sku.unitCode(), lotCode, serials,
                "Service repair part");
    }

    private void receive(long skuId, String quantity, String unitCost, String lotCode, LocalDate expiresOn,
                         List<String> serials) {
        receiveAtDate(skuId, quantity, unitCost, lotCode, expiresOn, serials, DATE);
    }

    private void receiveAtDate(long skuId, String quantity, String unitCost, String lotCode, LocalDate expiresOn,
                               List<String> serials, LocalDate receivedOn) {
        String reference = "RCV-" + suffix + "-" + ++nextReceiptNumber;
        long receiptId = inventory.createReceipt(ADMIN, entityId, reference, binId, receivedOn,
                "Service parts fixture", List.of(new StockItemRequest(skuId, new BigDecimal(quantity), "EA",
                        new BigDecimal(unitCost), lotCode, expiresOn, serials, "Opening parts stock")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
    }


    private BigDecimal onHand(long skuId) {
        return inventory.searchStock(ADMIN, entityId, "", warehouseId, binId, 0, 100).entries().stream()
                .filter(row -> row.skuId() == skuId).map(row -> row.onHand())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<InventoryMovement> movements(String reference) {
        return inventory.searchMovements(ADMIN, entityId, reference, 0, 10).entries().stream()
                .filter(movement -> movement.reference().equals(reference)).toList();
    }

    private long issueMovementCount() {
        return inventory.searchMovements(ADMIN, entityId, "", 0, 100).entries().stream()
                .filter(movement -> "ISSUE".equals(movement.sourceType())).count();
    }

    private long countForEntity(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Long.class, entityId);
    }

    private Instant databaseNow() {
        return jdbc.queryForObject("SELECT CURRENT_TIMESTAMP", Timestamp.class).toInstant();
    }


    private ServiceTicketTransitionRequest transition(String key, ServiceTicketCommand command, String detail) {
        return new ServiceTicketTransitionRequest(stableKey("transition-" + key), command, detail);
    }

    private ServicePartConsumption consumeWhenReleased(CountDownLatch ready, CountDownLatch start,
                                                       ServicePartConsumptionRequest request)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent parts issue was not released.");
        }
        return consumptions.consumeParts(ADMIN, entityId, ticketId, request);
    }

    private ServiceBillableWork completeWhenReleased(CountDownLatch ready, CountDownLatch start,
                                                     ServiceBillableWorkRequest request) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Service completion was not released.");
        }
        return billableWork.recordCompletion(ADMIN, entityId, ticketId, request);
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, InventoryConfiguration.class,
            ServiceConfiguration.class, TestPorts.class})
    static class TestApplication {}

    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        @Bean AuditFailureSwitch auditFailureSwitch() { return new AuditFailureSwitch(); }
        @Bean CrmService testCrmService() { return org.mockito.Mockito.mock(CrmService.class); }
        @Bean SalesService testSalesService() { return org.mockito.Mockito.mock(SalesService.class); }
        @Bean FulfillmentService testFulfillmentService() { return org.mockito.Mockito.mock(FulfillmentService.class); }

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
                        if ("recordAuditEvent".equals(method.getName()) && args != null && args.length == 2
                                && args[1] instanceof String message) {
                            if (auditFailureSwitch.failServicePartsAudit
                                    && message.startsWith("Issued Inventory parts for Service ticket ")) {
                                throw new IllegalStateException("Service parts audit unavailable");
                            }
                            if (auditFailureSwitch.failServiceAuthorizationAudit
                                    && message.startsWith("Authorized Service charge evidence for ticket ")) {
                                throw new IllegalStateException("Service authorization audit unavailable");
                            }
                            if (auditFailureSwitch.failServiceWorkAudit
                                    && message.startsWith("Recorded Service billable work ")) {
                                throw new IllegalStateException("Service work audit unavailable");
                            }
                        }
                        return result;
                    });
        }

        @Bean
        @Primary
        @Qualifier("serviceClock")
        Clock fixedServiceClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + tempDir.resolve("service-part-consumption").toAbsolutePath());
    }

    static class AuditFailureSwitch {
        volatile boolean failServicePartsAudit;
        volatile boolean failServiceAuthorizationAudit;
        volatile boolean failServiceWorkAudit;
    }
}