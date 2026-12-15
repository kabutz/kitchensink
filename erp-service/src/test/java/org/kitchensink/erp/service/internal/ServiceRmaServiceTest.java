// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Date;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceCoveredChargePreview;
import org.kitchensink.erp.service.api.ServiceEstimatePartRequest;
import org.kitchensink.erp.service.api.ServiceEstimatePreview;
import org.kitchensink.erp.service.api.ServiceEstimateRequest;
import org.kitchensink.erp.service.api.ServiceEstimateReviewStatus;
import org.kitchensink.erp.service.api.ServiceRma;
import org.kitchensink.erp.service.api.ServiceRmaCommand;
import org.kitchensink.erp.service.api.ServiceRmaHistoryEntry;
import org.kitchensink.erp.service.api.ServiceRmaRequest;
import org.kitchensink.erp.service.api.ServiceRmaService;
import org.kitchensink.erp.service.api.ServiceRmaStatus;
import org.kitchensink.erp.service.api.ServiceRmaTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.WarrantyCoverageResult;
import org.kitchensink.erp.service.api.WarrantyCoverageStatus;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.support.AutowireCandidateQualifier;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** Verifies persisted RMA lifecycle, exact estimate allocation, authorization, retries and file restart. */
class ServiceRmaServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 17;
    private static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");
    private static final Currency EUR = Currency.getInstance("EUR");

    @TempDir
    Path tempDir;

    private AnnotationConfigApplicationContext context;
    private JdbcTemplate jdbc;
    private PlatformService platform;
    private CatalogService catalog;
    private ServiceTicketService sourceTickets;
    private ServiceRmaService rmas;
    private Map<Long, CatalogSku> catalogFixtures;
    private Path databaseFile;

    /** Opens a fresh module-migrated file database before each test. */
    @BeforeEach
    void setUp() {
        databaseFile = tempDir.resolve("service-rma");
        catalogFixtures = new HashMap<>();
        openContext();
    }

    /** Closes the current Spring context after each test. */
    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    /** SRV-RMA-01: snapshots a real ticket, exact estimate and covered-charge candidates with retry safety. */
    @Test
    void opensCoveredRmaAndReturnsExactCreateRetry() {
        ServiceTicket ticket = createTicket(701, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        CatalogSku sku = sku(901, ENTITY_ID, CatalogLifecycle.ACTIVE);
        catalogFixtures.put(sku.id(), sku);
        ServiceRmaRequest request = request("rma-open-1", "rma-701", ticket, List.of(part(sku, "2", "5.25")));

        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID, request);
        ServiceRma retry = rmas.openRma(ADMIN, ENTITY_ID, request);

        assertEquals(created, retry);
        assertEquals("RMA-701", created.reference());
        assertEquals(ticket.id(), created.sourceTicket().id());
        assertEquals("SERIAL-RMA-701", created.sourceTicket().serialCode());
        assertEquals(ticket.openedOn(), ticket.warrantyCoverage().coverageEndsOnInclusive());
        assertEquals(ServiceRmaStatus.REQUESTED, created.status());
        assertEquals(ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED,
                created.coveredChargePreview().reviewStatus());
        assertEquals(new BigDecimal("70.50"), created.coveredChargePreview().estimateTotal().amount());
        assertEquals(new BigDecimal("70.50"), created.coveredChargePreview().warrantyCoveredCandidateAmount().amount());
        assertEquals(BigDecimal.ZERO, created.coveredChargePreview().customerChargeCandidateAmount().amount());
        assertEquals(1, created.history().size());
        assertEquals(1, count("service_rma"));
        assertEquals(1, count("service_rma_part"));
        assertEquals(1, count("service_rma_event"));
        verify(catalog, times(1)).sku(ADMIN, ENTITY_ID, sku.id());
        verify(platform, times(1)).recordAuditEvent(ADMIN,
                "Opened Service RMA RMA-701 for ticket " + ticket.reference());
    }

    /** SRV-RMA-02: expired coverage allocates the exact pre-tax estimate to customer-charge review only. */
    @Test
    void allocatesExpiredWarrantyEstimateToCustomerChargeReview() {
        ServiceTicket ticket = createTicket(702, WarrantyCoverageStatus.EXPIRED, ServiceTicketState.IN_PROGRESS);
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID, request("rma-expired", "RMA-702", ticket, List.of()));

        assertEquals(ServiceEstimateReviewStatus.CUSTOMER_CHARGE_REVIEW_REQUIRED,
                created.coveredChargePreview().reviewStatus());
        assertEquals(BigDecimal.ZERO, created.coveredChargePreview().warrantyCoveredCandidateAmount().amount());
        assertEquals(new BigDecimal("60.0"), created.coveredChargePreview().customerChargeCandidateAmount().amount());
        assertEquals(created.estimatePreview().totalAmount(), created.coveredChargePreview().estimateTotal());

        ServiceTicket futureCoverage = createTicket(715, WarrantyCoverageStatus.NOT_YET_ACTIVE, ServiceTicketState.OPEN);
        ServiceRma futureCoverageRma = rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-future", "RMA-715", futureCoverage, List.of()));
        assertEquals(BigDecimal.ZERO,
                futureCoverageRma.coveredChargePreview().warrantyCoveredCandidateAmount().amount());
        assertEquals(new BigDecimal("60.0"),
                futureCoverageRma.coveredChargePreview().customerChargeCandidateAmount().amount());
    }

    /** SRV-RMA-03: enforces request/authorize/receive/close order and exact command-key retries. */
    @Test
    void recordsRmaLifecycleAndRejectsOutOfOrderCommands() {
        ServiceTicket ticket = createTicket(703, WarrantyCoverageStatus.COVERED, ServiceTicketState.WAITING_FOR_PARTS);
        CatalogSku sku = sku(903, ENTITY_ID, CatalogLifecycle.ACTIVE);
        catalogFixtures.put(sku.id(), sku);
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-life", "RMA-703", ticket, List.of(part(sku, "1", "12.50"))));

        assertThrows(IllegalArgumentException.class, () -> rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("receive-early", ServiceRmaCommand.RECORD_RECEIPT, "Arrived early")));
        ServiceRma authorized = rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("authorize-1", ServiceRmaCommand.AUTHORIZE, "Return approved"));
        assertEquals(authorized, rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("authorize-1", ServiceRmaCommand.AUTHORIZE, "Return approved")));
        assertThrows(IllegalArgumentException.class, () -> rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("authorize-1", ServiceRmaCommand.AUTHORIZE, "Changed reason")));
        ServiceRma received = rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("receive-1", ServiceRmaCommand.RECORD_RECEIPT, "Package arrived at Service"));
        ServiceRma closed = rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("close-1", ServiceRmaCommand.CLOSE, "RMA review closed"));
        assertEquals(closed, rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("close-1", ServiceRmaCommand.CLOSE, "RMA review closed")));
        assertEquals(ServiceRmaStatus.RECEIVED, received.status());
        assertEquals(ServiceRmaStatus.CLOSED, closed.status());
        assertEquals(List.of(ServiceRmaStatus.REQUESTED, ServiceRmaStatus.AUTHORIZED,
                        ServiceRmaStatus.RECEIVED, ServiceRmaStatus.CLOSED),
                closed.history().stream().map(ServiceRmaHistoryEntry::toStatus).toList());
        assertThrows(IllegalArgumentException.class, () -> rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("decline-after-close", ServiceRmaCommand.DECLINE, "Too late")));

        ServiceTicket declinedTicket = createTicket(714, WarrantyCoverageStatus.EXPIRED, ServiceTicketState.OPEN);
        ServiceRma declineRequest = rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-decline", "RMA-714", declinedTicket, List.of()));
        ServiceRma declined = rmas.transition(ADMIN, ENTITY_ID, declineRequest.id(),
                command("decline-1", ServiceRmaCommand.DECLINE, "Outside return policy"));
        assertEquals(ServiceRmaStatus.DECLINED, declined.status());
        assertThrows(IllegalArgumentException.class, () -> rmas.transition(ADMIN, ENTITY_ID, declineRequest.id(),
                command("authorize-declined", ServiceRmaCommand.AUTHORIZE, "Cannot reopen")));
        assertEquals(6, count("service_rma_event"));
    }

    /** SRV-RMA-04: rejects changed retries, duplicate references, forged coverage and inactive parts. */
    @Test
    void rejectsChangedRmaRetryDuplicateReferenceAndInvalidSourceData() {
        ServiceTicket ticket = createTicket(704, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        ServiceRmaRequest request = request("rma-conflict", "RMA-704", ticket, List.of());
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID, request);

        assertThrows(IllegalArgumentException.class, () -> rmas.openRma(ADMIN, ENTITY_ID,
                new ServiceRmaRequest("rma-conflict", "RMA-704", ticket.id(), "Changed reason", request.estimate())));
        assertThrows(IllegalArgumentException.class, () -> rmas.openRma(ADMIN, ENTITY_ID,
                new ServiceRmaRequest("rma-other-key", "RMA-704", ticket.id(), request.reason(), request.estimate())));
        ServiceEstimateRequest forgedCoverage = new ServiceEstimateRequest("PRICE-RMA", coverage(
                WarrantyCoverageStatus.EXPIRED, ticket.warrantyCoverage().serialCode(),
                ticket.warrantyCoverage().ticketOpenedOn()), new BigDecimal("1.5"),
                new Money(new BigDecimal("40"), EUR), List.of());
        assertThrows(IllegalArgumentException.class, () -> rmas.openRma(ADMIN, ENTITY_ID,
                new ServiceRmaRequest("rma-forged", "RMA-FORGED", ticket.id(), "Forged coverage", forgedCoverage)));

        CatalogSku inactive = sku(902, ENTITY_ID, CatalogLifecycle.DISCONTINUED);
        catalogFixtures.put(inactive.id(), inactive);
        assertThrows(IllegalArgumentException.class, () -> rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-inactive", "RMA-INACTIVE", ticket, List.of(part(inactive, "1", "5")))));
        assertEquals(1, count("service_rma"));
        assertEquals(1, count("service_rma_event"));
        assertEquals(created.id(), rmas.rma(ADMIN, ENTITY_ID, created.id()).id());
    }

    /** SRV-RMA-05: only active tickets with the matching warranty snapshot can open an RMA. */
    @Test
    void rejectsCancelledTicketButAllowsCompletedTicketAndProtectsEntityOwnership() {
        ServiceTicket cancelled = createTicket(705, WarrantyCoverageStatus.COVERED, ServiceTicketState.CANCELLED);
        assertThrows(IllegalArgumentException.class, () -> rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-cancelled", "RMA-CANCELLED", cancelled, List.of())));
        ServiceTicket completed = createTicket(706, WarrantyCoverageStatus.COVERED,
                ServiceTicketState.COMPLETED_NO_PARTS);
        ServiceRma completedTicketRma = rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-completed", "RMA-COMPLETED", completed, List.of()));
        assertEquals(completed.id(), completedTicketRma.sourceTicket().id());
        assertThrows(IllegalArgumentException.class, () -> rmas.openRma(ADMIN, ENTITY_ID + 1,
                request("rma-foreign", "RMA-FOREIGN", completed, List.of())));
        assertEquals(1, count("service_rma"));
    }

    /** SRV-RMA-06: reads remain entity-scoped and Viewer commands cannot mutate RMA history. */
    @Test
    void enforcesEntityAndRoleBoundaries() {
        ServiceTicket ticket = createTicket(707, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID, request("rma-access", "RMA-707", ticket, List.of()));

        assertEquals(created.id(), rmas.rma(VIEWER, ENTITY_ID, created.id()).id());
        assertThrows(SecurityException.class, () -> rmas.openRma(VIEWER, ENTITY_ID,
                request("rma-viewer", "RMA-VIEWER", ticket, List.of())));
        assertThrows(SecurityException.class, () -> rmas.transition(VIEWER, ENTITY_ID, created.id(),
                command("rma-viewer-auth", ServiceRmaCommand.AUTHORIZE, "Denied")));
        assertThrows(IllegalArgumentException.class, () -> rmas.rma(ADMIN, ENTITY_ID + 1, created.id()));
        assertEquals(0, rmas.searchRmas(ADMIN, ENTITY_ID + 1, "", null, 0, 10).total());
        when(platform.legalEntity(VIEWER, ENTITY_ID + 1))
                .thenThrow(new SecurityException("No entity membership"));
        assertThrows(SecurityException.class,
                () -> rmas.searchRmas(VIEWER, ENTITY_ID + 1, "", null, 0, 10));
    }

    /** SRV-RMA-07: shared-audit failures roll back both opening and state transitions for safe recovery. */
    @Test
    void rollsBackRmaAndHistoryWhenAuditFailsThenRecovers() {
        ServiceTicket ticket = createTicket(708, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        ServiceRmaRequest request = request("rma-rollback", "RMA-708", ticket, List.of());
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(IllegalStateException.class, () -> rmas.openRma(ADMIN, ENTITY_ID, request));
        assertEquals(0, count("service_rma"));
        assertEquals(0, count("service_rma_event"));
        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID, request);

        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class, () -> rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("rma-rollback-auth", ServiceRmaCommand.AUTHORIZE, "Approved")));
        assertEquals(ServiceRmaStatus.REQUESTED, rmas.rma(ADMIN, ENTITY_ID, created.id()).status());
        assertEquals(1, count("service_rma_event"));
        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());
        ServiceRma recovered = rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("rma-rollback-auth", ServiceRmaCommand.AUTHORIZE, "Approved"));
        assertEquals(ServiceRmaStatus.AUTHORIZED, recovered.status());
        assertEquals(2, count("service_rma_event"));
    }

    /** SRV-RMA-08: literal entity-scoped search and bounded pages are stable and status-filterable. */
    @Test
    void searchesRmasByTicketEvidenceWithStatusAndPaging() {
        ServiceTicket first = createTicket(709, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        ServiceTicket second = createTicket(710, WarrantyCoverageStatus.EXPIRED, ServiceTicketState.OPEN);
        rmas.openRma(ADMIN, ENTITY_ID, request("rma-page-1", "RMA-PAGE-1", first, List.of()));
        rmas.openRma(ADMIN, ENTITY_ID, request("rma-page-2", "RMA-PAGE-2", second, List.of()));

        var firstPage = rmas.searchRmas(ADMIN, ENTITY_ID, "", ServiceRmaStatus.REQUESTED, 0, 1);
        var secondPage = rmas.searchRmas(ADMIN, ENTITY_ID, "", ServiceRmaStatus.REQUESTED, 1, 1);
        assertEquals(2, firstPage.total());
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.entries().size());
        assertFalse(secondPage.hasNext());
        assertEquals("SERIAL-RMA-710", rmas.searchRmas(ADMIN, ENTITY_ID,
                "serial-rma-710", null, 0, 10).entries().getFirst().sourceTicket().serialCode());
        assertEquals("SRV-710", rmas.searchRmas(ADMIN, ENTITY_ID,
                "srv-710", null, 0, 10).entries().getFirst().sourceTicket().reference());
        assertEquals(0, rmas.searchRmas(ADMIN, ENTITY_ID, "%", null, 0, 10).total());
        assertThrows(IllegalArgumentException.class,
                () -> rmas.searchRmas(ADMIN, ENTITY_ID, "", null, 0, 101));
    }

    /** SRV-RMA-09: exact RMA estimates, part lines and lifecycle survive closing and reopening a file database. */
    @Test
    void reloadsRmaEstimateAndHistoryAfterContextRestart() {
        ServiceTicket ticket = createTicket(711, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        CatalogSku sku = sku(911, ENTITY_ID, CatalogLifecycle.ACTIVE);
        catalogFixtures.put(sku.id(), sku);
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-restart", "RMA-RESTART", ticket, List.of(part(sku, "3", "4.125"))));
        rmas.transition(ADMIN, ENTITY_ID, created.id(),
                command("rma-restart-auth", ServiceRmaCommand.AUTHORIZE, "Approved"));
        context.close();

        openContext();

        ServiceRma reloaded = rmas.rma(ADMIN, ENTITY_ID, created.id());
        assertEquals(ServiceRmaStatus.AUTHORIZED, reloaded.status());
        assertEquals(new BigDecimal("72.375"), reloaded.estimatePreview().totalAmount().amount());
        assertEquals(new BigDecimal("72.375"), reloaded.coveredChargePreview()
                .warrantyCoveredCandidateAmount().amount());
        assertEquals(new BigDecimal("3"), reloaded.estimatePreview().partLines().getFirst()
                .part().quantity().amount());
        assertEquals(List.of(ServiceRmaStatus.REQUESTED, ServiceRmaStatus.AUTHORIZED),
                reloaded.history().stream().map(ServiceRmaHistoryEntry::toStatus).toList());
    }

    /** SRV-RMA-10: the entity serialization row makes concurrent exact opening retries idempotent. */
    @Test
    void serializesConcurrentExactOpenRetries() throws Exception {
        ServiceTicket ticket = createTicket(712, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        ServiceRmaRequest request = request("rma-concurrent", "RMA-CONCURRENT", ticket, List.of());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ServiceRma> first = executor.submit(() -> openWhenReleased(ready, start, request));
            Future<ServiceRma> second = executor.submit(() -> openWhenReleased(ready, start, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(10, TimeUnit.SECONDS).id(), second.get(10, TimeUnit.SECONDS).id());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(1, count("service_rma"));
        assertEquals(1, count("service_rma_event"));
        verify(platform, times(1)).recordAuditEvent(eq(ADMIN), anyString());
    }

    /** SRV-RMA-11: a stored estimate retains its exact allocation and all line extensions. */
    @Test
    void coveredChargeCandidatesConserveLaborAndPartEstimateExactly() {
        ServiceTicket ticket = createTicket(713, WarrantyCoverageStatus.COVERED, ServiceTicketState.OPEN);
        CatalogSku sku = sku(913, ENTITY_ID, CatalogLifecycle.ACTIVE);
        catalogFixtures.put(sku.id(), sku);
        ServiceRma created = rmas.openRma(ADMIN, ENTITY_ID,
                request("rma-conserve", "RMA-CONSERVE", ticket, List.of(part(sku, "0.125", "80.01"))));
        ServiceEstimatePreview preview = created.estimatePreview();
        ServiceCoveredChargePreview allocation = created.coveredChargePreview();

        assertEquals(preview.laborAmount().add(preview.partsAmount()), preview.totalAmount());
        assertEquals(preview.totalAmount().amount(), allocation.warrantyCoveredCandidateAmount()
                .add(allocation.customerChargeCandidateAmount()).amount());
        assertEquals(new BigDecimal("10.00125"), preview.partLines().getFirst().extendedCharge().amount());
    }

    /** Opens the Service module configuration on the migrated file database with controlled public ports. */
    private void openContext() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:file:" + databaseFile.toAbsolutePath(), "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).locations("classpath:META-INF/kitchensink/db/migration",
                "classpath:META-INF/kitchensink/service/db/migration").load().migrate();
        platform = mock(PlatformService.class);
        when(platform.legalEntity(any(Actor.class), anyLong())).thenAnswer(invocation -> {
            long entityId = invocation.getArgument(1);
            return new LegalEntity(entityId, "ENTITY-" + entityId, "Entity " + entityId, "EUR");
        });
        catalog = mock(CatalogService.class);
        when(catalog.sku(any(Actor.class), anyLong(), anyLong())).thenAnswer(invocation -> {
            long skuId = invocation.getArgument(2);
            CatalogSku sku = catalogFixtures.get(skuId);
            if (sku == null) {
                throw new IllegalArgumentException("Catalog SKU not found");
            }
            return sku;
        });
        context = new AnnotationConfigApplicationContext();
        context.registerBean(JdbcTemplate.class, () -> jdbc);
        context.registerBean(PlatformTransactionManager.class, () -> new JdbcTransactionManager(dataSource));
        context.getBeanFactory().registerSingleton("testPlatform", platform);
        context.getBeanFactory().registerSingleton("testCatalog", catalog);
        context.getBeanFactory().registerSingleton("testCrm", mock(CrmService.class));
        context.getBeanFactory().registerSingleton("testSales", mock(SalesService.class));
        context.getBeanFactory().registerSingleton("testFulfillment", mock(FulfillmentService.class));
        context.getBeanFactory().registerSingleton("testInventory", mock(InventoryService.class));
        RootBeanDefinition clock = new RootBeanDefinition(Clock.class);
        clock.setInstanceSupplier(() -> Clock.fixed(NOW, ZoneOffset.UTC));
        clock.setPrimary(true);
        clock.addQualifier(new AutowireCandidateQualifier(Qualifier.class, "serviceClock"));
        context.registerBeanDefinition("testServiceClock", clock);
        context.register(ServiceConfiguration.class, TransactionConfiguration.class);
        context.refresh();
        sourceTickets = context.getBean(ServiceTicketService.class);
        rmas = context.getBean(ServiceRmaService.class);
    }

    /** Inserts a fixture asset/ticket and retrieves it through the public ticket service. */
    private ServiceTicket createTicket(long ticketId, WarrantyCoverageStatus coverageStatus,
                                       ServiceTicketState state) {
        long assetId = 2000 + ticketId;
        long skuId = 9000 + ticketId;
        long orderId = 4000 + ticketId;
        long shipmentId = 5000 + ticketId;
        long customerId = 300 + ticketId;
        String serial = "SERIAL-RMA-" + ticketId;
        String ticketReference = "SRV-" + ticketId;
        LocalDate openedOn = LocalDate.of(2026, 3, 15);
        LocalDate coverageStarts = coverageStatus == WarrantyCoverageStatus.NOT_YET_ACTIVE
                ? openedOn.plusDays(1) : openedOn.minusDays(365);
        LocalDate coverageEnds = switch (coverageStatus) {
            case NOT_YET_ACTIVE, EXCLUDED -> openedOn.plusDays(365);
            case EXPIRED -> openedOn.minusDays(1);
            case COVERED -> openedOn;
        };
        WarrantyCoverageResult warranty = new WarrantyCoverageResult(coverageStatus, orderId, shipmentId,
                serial, "MECHANICAL_FAILURE", openedOn, coverageStarts, coverageEnds);
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, assetId, "asset-rma-" + ticketId, customerId, "CUST-" + customerId, "RMA Customer",
                skuId, "SKU-" + skuId, "RMA Equipment", serial, orderId, "SO-" + orderId, shipmentId,
                "SHIP-" + shipmentId, Date.valueOf(coverageStarts), Date.valueOf(coverageEnds),
                "WARRANTY-" + ticketId, ADMIN.id(), NOW.toString());
        jdbc.update("INSERT INTO service_ticket (entity_id, id, request_key, asset_id, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, issue_code, description, opened_at, opened_on, state, "
                        + "warranty_status, warranty_evidence_reference, warranty_coverage_starts_on, "
                        + "warranty_coverage_ends_on_inclusive, sla_target_seconds, sla_target_nanos, "
                        + "sla_zone_id, sla_opens_at, sla_closes_at, sla_evidence_reference) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, ticketId, "ticket-rma-" + ticketId, assetId, customerId, "CUST-" + customerId,
                "RMA Customer", skuId, "SKU-" + skuId, "RMA Equipment", serial, orderId, "SO-" + orderId,
                shipmentId, "SHIP-" + shipmentId, "MECHANICAL_FAILURE", "Equipment requires service",
                NOW.toString(), Date.valueOf(openedOn), state.name(), coverageStatus.name(), "WARRANTY-" + ticketId,
                Date.valueOf(coverageStarts), Date.valueOf(coverageEnds), 28800L, 0, "UTC",
                java.time.LocalTime.of(9, 0), java.time.LocalTime.of(17, 0), "SLA-" + ticketId);
        for (DayOfWeek day : EnumSet.allOf(DayOfWeek.class)) {
            jdbc.update("INSERT INTO service_ticket_working_day (entity_id, ticket_id, day_of_week) VALUES (?, ?, ?)",
                    ENTITY_ID, ticketId, day.name());
        }
        jdbc.update("INSERT INTO service_ticket_event "
                        + "(entity_id, ticket_id, event_number, request_key, event_type, from_state, to_state, "
                        + "detail, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, ticketId, 1, "ticket-open-" + ticketId, "OPENED", null, state.name(),
                "Ticket fixture opened", ADMIN.id(), NOW.toString());
        return sourceTickets.ticket(ADMIN, ENTITY_ID, ticketId);
    }

    /** Builds a ticket-matched estimate request with the shared fixed labor basis. */
    private ServiceRmaRequest request(String requestKey, String reference, ServiceTicket ticket,
                                      List<ServiceEstimatePartRequest> parts) {
        ServiceEstimateRequest estimate = new ServiceEstimateRequest("PRICE-RMA", ticket.warrantyCoverage(),
                new BigDecimal("1.5"), new Money(new BigDecimal("40"), EUR), parts);
        return new ServiceRmaRequest(requestKey, reference, ticket.id(), "Customer reports recurring failure", estimate);
    }

    /** Builds a bounded RMA transition request. */
    private static ServiceRmaTransitionRequest command(String requestKey, ServiceRmaCommand command, String detail) {
        return new ServiceRmaTransitionRequest(requestKey, command, detail);
    }

    /** Builds an exact base-unit part estimate from its Catalog SKU snapshot. */
    private static ServiceEstimatePartRequest part(CatalogSku sku, String quantity, String unitCharge) {
        return new ServiceEstimatePartRequest(1, sku.id(), sku.sku(), sku.name(),
                new Quantity(new BigDecimal(quantity), sku.unitCode()),
                new Money(new BigDecimal(unitCharge), EUR));
    }

    /** Builds a deterministic same-entity Catalog part fixture. */
    private static CatalogSku sku(long id, long entityId, CatalogLifecycle lifecycle) {
        return new CatalogSku(id, entityId, id, "SKU-" + id, "STANDARD", "Replacement part", "PARTS", "SPARES",
                "EA", TrackingPolicy.BULK, lifecycle, null, null, null, null);
    }


    /** Builds a deliberately mismatching warranty snapshot for negative RMA validation. */
    private static WarrantyCoverageResult coverage(WarrantyCoverageStatus status, String serial, LocalDate openedOn) {
        return new WarrantyCoverageResult(status, 4704, 5704, serial, "MECHANICAL_FAILURE", openedOn,
                openedOn.minusDays(365), openedOn.plusDays(365));
    }

    /** Releases one concurrent RMA create call after both worker threads are ready. */
    private ServiceRma openWhenReleased(CountDownLatch ready, CountDownLatch start, ServiceRmaRequest request)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Service RMA retry was not released.");
        }
        return rmas.openRma(ADMIN, ENTITY_ID, request);
    }

    /** Counts rows in a test-owned Service table. */
    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    /** Enables Spring's transaction proxy for the test Service configuration. */
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TransactionConfiguration {}
}