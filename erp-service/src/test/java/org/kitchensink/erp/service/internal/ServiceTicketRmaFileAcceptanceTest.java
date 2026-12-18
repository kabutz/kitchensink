// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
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
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.ServiceEstimatePartRequest;
import org.kitchensink.erp.service.api.ServiceEstimateRequest;
import org.kitchensink.erp.service.api.ServiceRma;
import org.kitchensink.erp.service.api.ServiceRmaCommand;
import org.kitchensink.erp.service.api.ServiceRmaHistoryEntry;
import org.kitchensink.erp.service.api.ServiceRmaRequest;
import org.kitchensink.erp.service.api.ServiceRmaService;
import org.kitchensink.erp.service.api.ServiceRmaStatus;
import org.kitchensink.erp.service.api.ServiceRmaTransitionRequest;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceSkillMappingEntry;
import org.kitchensink.erp.service.api.ServiceSkillMappingRevision;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.kitchensink.erp.service.api.ServiceTicketSkillSnapshot;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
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

/** Verifies standalone ticket and RMA public APIs on a controlled-clock file database. */
class ServiceTicketRmaFileAcceptanceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 17;
    private static final long OTHER_ENTITY_ID = 18;
    private static final long ASSET_ID = 2701;
    private static final long CUSTOMER_ID = 3301;
    private static final long SKU_ID = 9901;
    private static final long ORDER_ID = 4701;
    private static final long SHIPMENT_ID = 5701;
    private static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");
    private static final LocalDate COVERAGE_START = LocalDate.of(2025, 3, 15);
    private static final LocalDate COVERAGE_END = LocalDate.of(2026, 3, 14);
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final String SERIAL = "SERIAL-365-1";
    private static final String TICKET_REOPEN_KEY = "ticket-reopen";
    private static final String TICKET_REOPEN_DETAIL = "Additional diagnosis requested";
    private static final String RMA_CLOSE_KEY = "rma-close";
    private static final String RMA_CLOSE_DETAIL = "RMA review closed";

    @TempDir
    Path temporary;

    private AnnotationConfigApplicationContext context;
    private JdbcTemplate jdbc;
    private PlatformService platform;
    private CatalogService catalog;
    private ServiceTicketService tickets;
    private ServiceSkillMappingService skillMappings;
    private ServiceRmaService rmas;
    private Path databaseFile;
    private CatalogSku sku;

    /** Opens the isolated file-backed schema and seeds one registered-asset source record. */
    @BeforeEach
    void setUp() {
        databaseFile = temporary.resolve("service-ticket-rma");
        sku = new CatalogSku(SKU_ID, ENTITY_ID, SKU_ID, "SKU-9901", "STANDARD", "Replacement filter",
                "PARTS", "SPARES", "EA", TrackingPolicy.BULK, CatalogLifecycle.ACTIVE,
                null, null, null, null);
        openContext();
        seedInstalledAsset();
    }

    /** Closes the current module context after each scenario. */
    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    /** SRV-QA-365-01: proves expired ticket, reopen, RMA, access, retry, rollback and file-restart boundaries. */
    @Test
    void persistsExpiredTicketReopenAndRmaTransitionsThroughPublicApis() {
        ServiceTicketOpenRequest ticketRequest = ticketRequest("ticket-open");
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class, () -> tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest));
        assertEquals(0, count("service_ticket"));
        assertEquals(0, count("service_ticket_event"));
        assertEquals(0, count("service_ticket_working_day"));
        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(SecurityException.class, () -> tickets.openTicket(VIEWER, ENTITY_ID, ticketRequest));
        ServiceTicket opened = tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest);
        assertEquals(opened, tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest));
        assertEquals(WarrantyCoverageStatus.EXPIRED, opened.warrantyCoverage().status());
        assertEquals(LocalDate.of(2026, 3, 15), opened.openedOn());
        assertEquals("WARRANTY-EVIDENCE-365", opened.warrantyEvidenceReference());
        assertEquals(opened.id(), tickets.ticket(VIEWER, ENTITY_ID, opened.id()).id());
        assertThrows(IllegalArgumentException.class, () -> tickets.ticket(ADMIN, OTHER_ENTITY_ID, opened.id()));
        when(platform.legalEntity(eq(VIEWER), eq(OTHER_ENTITY_ID)))
                .thenThrow(new SecurityException("No entity membership"));
        assertThrows(SecurityException.class, () -> tickets.ticket(VIEWER, OTHER_ENTITY_ID, opened.id()));

        ServiceTicketTransitionRequest start = ticketCommand("ticket-start", ServiceTicketCommand.START_WORK,
                "Diagnosis started");
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class, () -> tickets.transition(ADMIN, ENTITY_ID, opened.id(), start));
        assertEquals(ServiceTicketState.OPEN, tickets.ticket(ADMIN, ENTITY_ID, opened.id()).state());
        assertEquals(1, tickets.ticket(ADMIN, ENTITY_ID, opened.id()).history().size());
        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());
        ServiceTicket started = tickets.transition(ADMIN, ENTITY_ID, opened.id(), start);
        assertEquals(started, tickets.transition(ADMIN, ENTITY_ID, opened.id(), start));
        assertThrows(IllegalArgumentException.class, () -> tickets.transition(ADMIN, ENTITY_ID, opened.id(),
                ticketCommand(start.requestKey(), ServiceTicketCommand.START_WORK, "Changed retry")));
        assertThrows(SecurityException.class, () -> tickets.transition(VIEWER, ENTITY_ID, opened.id(),
                ticketCommand("viewer-ticket-transition", ServiceTicketCommand.COMPLETE_NO_PARTS, "Denied")));

        ServiceTicket completed = tickets.transition(ADMIN, ENTITY_ID, opened.id(), ticketCommand(
                "ticket-complete", ServiceTicketCommand.COMPLETE_NO_PARTS, "Diagnostic complete without parts"));
        assertEquals(ServiceTicketState.COMPLETED_NO_PARTS, completed.state());
        ServiceTicketTransitionRequest reopen = ticketCommand(TICKET_REOPEN_KEY, ServiceTicketCommand.REOPEN,
                TICKET_REOPEN_DETAIL);
        ServiceTicket reopened = tickets.transition(ADMIN, ENTITY_ID, opened.id(), reopen);
        assertEquals(ServiceTicketState.OPEN, reopened.state());
        assertEquals(reopened, tickets.transition(ADMIN, ENTITY_ID, opened.id(), reopen));
        assertEquals(List.of(ServiceTicketState.OPEN, ServiceTicketState.IN_PROGRESS,
                        ServiceTicketState.COMPLETED_NO_PARTS, ServiceTicketState.OPEN),
                reopened.history().stream().map(event -> event.toState()).toList());

        ServiceRmaRequest rmaRequest = rmaRequest(reopened);
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class, () -> rmas.openRma(ADMIN, ENTITY_ID, rmaRequest));
        assertEquals(0, count("service_rma"));
        assertEquals(0, count("service_rma_event"));
        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(SecurityException.class, () -> rmas.openRma(VIEWER, ENTITY_ID, rmaRequest));
        ServiceRma requested = rmas.openRma(ADMIN, ENTITY_ID, rmaRequest);
        assertEquals(requested, rmas.openRma(ADMIN, ENTITY_ID, rmaRequest));
        assertEquals(ServiceRmaStatus.REQUESTED, requested.status());
        assertAmount(new BigDecimal("70.50"), requested.coveredChargePreview().estimateTotal().amount());
        assertAmount(new BigDecimal("70.50"), requested.coveredChargePreview()
                .customerChargeCandidateAmount().amount());
        assertEquals(requested.id(), rmas.rma(VIEWER, ENTITY_ID, requested.id()).id());
        assertThrows(IllegalArgumentException.class, () -> rmas.rma(ADMIN, OTHER_ENTITY_ID, requested.id()));
        assertThrows(SecurityException.class, () -> rmas.rma(VIEWER, OTHER_ENTITY_ID, requested.id()));
        assertThrows(SecurityException.class, () -> rmas.transition(VIEWER, ENTITY_ID, requested.id(),
                rmaCommand("viewer-rma-transition", ServiceRmaCommand.AUTHORIZE, "Denied")));
        assertThrows(IllegalArgumentException.class, () -> rmas.transition(ADMIN, ENTITY_ID, requested.id(),
                rmaCommand("receive-early", ServiceRmaCommand.RECORD_RECEIPT, "Arrived early")));

        ServiceRmaTransitionRequest authorize = rmaCommand("rma-authorize", ServiceRmaCommand.AUTHORIZE,
                "Return approved");
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class, () -> rmas.transition(ADMIN, ENTITY_ID, requested.id(), authorize));
        assertEquals(ServiceRmaStatus.REQUESTED, rmas.rma(ADMIN, ENTITY_ID, requested.id()).status());
        assertEquals(1, count("service_rma_event"));
        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());
        ServiceRma authorized = rmas.transition(ADMIN, ENTITY_ID, requested.id(), authorize);
        assertEquals(authorized, rmas.transition(ADMIN, ENTITY_ID, requested.id(), authorize));
        assertThrows(IllegalArgumentException.class, () -> rmas.transition(ADMIN, ENTITY_ID, requested.id(),
                rmaCommand(authorize.requestKey(), ServiceRmaCommand.AUTHORIZE, "Changed detail")));
        rmas.transition(ADMIN, ENTITY_ID, requested.id(),
                rmaCommand("rma-receive", ServiceRmaCommand.RECORD_RECEIPT, "Received into Service custody"));
        ServiceRmaTransitionRequest close = rmaCommand(RMA_CLOSE_KEY, ServiceRmaCommand.CLOSE, RMA_CLOSE_DETAIL);
        ServiceRma closed = rmas.transition(ADMIN, ENTITY_ID, requested.id(), close);
        assertEquals(ServiceRmaStatus.CLOSED, closed.status());
        assertEquals(List.of(ServiceRmaStatus.REQUESTED, ServiceRmaStatus.AUTHORIZED,
                        ServiceRmaStatus.RECEIVED, ServiceRmaStatus.CLOSED),
                closed.history().stream().map(ServiceRmaHistoryEntry::toStatus).toList());
        assertEquals(1, count("service_ticket"));
        assertEquals(4, count("service_ticket_event"));
        assertEquals(1, count("service_rma"));
        assertEquals(4, count("service_rma_event"));

        context.close();
        openContext();

        ServiceTicket persistedTicket = tickets.ticket(VIEWER, ENTITY_ID, opened.id());
        ServiceRma persistedRma = rmas.rma(VIEWER, ENTITY_ID, requested.id());
        assertEquals(ServiceTicketState.OPEN, persistedTicket.state());
        assertEquals(WarrantyCoverageStatus.EXPIRED, persistedTicket.warrantyCoverage().status());
        assertEquals(reopened, tickets.transition(ADMIN, ENTITY_ID, opened.id(), reopen));
        assertEquals(ServiceRmaStatus.CLOSED, persistedRma.status());
        assertEquals(closed, rmas.transition(ADMIN, ENTITY_ID, requested.id(), close));
    }

    /** Verifies complete replacement revisions, exact replay, retained aliases and entity isolation. */
    @Test
    void publishesOrderedEntityScopedSkillRevisionsWithStableIdempotency() {
        List<ServiceSkillMappingEntry> entries = List.of(
                mapping("mechanical_failure", requirement("WELD-TIG", "ADVANCED")), mapping("LEAK"));
        ServiceSkillMappingRevision first = skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-first", entries);

        assertEquals("1", first.revision());
        assertEquals(List.of("LEAK", "MECHANICAL_FAILURE"),
                first.entries().stream().map(ServiceSkillMappingEntry::issueCode).toList());
        assertThrows(SecurityException.class,
                () -> skillMappings.publishRevision(VIEWER, ENTITY_ID, "viewer-map", entries));
        assertEquals(first, skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-first", entries));
        assertThrows(IllegalArgumentException.class, () -> skillMappings.publishRevision(ADMIN, ENTITY_ID,
                "mapping-first", List.of(mapping("MECHANICAL_FAILURE", requirement("MOTOR", "BASIC")))));
        assertEquals(first, skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-alias", entries));
        assertThrows(IllegalArgumentException.class, () -> skillMappings.publishRevision(ADMIN, ENTITY_ID,
                "mapping-alias", List.of(mapping("MECHANICAL_FAILURE", requirement("MOTOR", "BASIC")))));

        ServiceSkillMappingRevision second = skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-second",
                List.of(mapping("MECHANICAL_FAILURE", requirement("MOTOR", "BASIC"))));
        assertEquals("2", second.revision());
        assertEquals(second, skillMappings.activeRevision(ADMIN, ENTITY_ID).orElseThrow());
        assertEquals(first, skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-first", entries));
        assertTrue(skillMappings.activeRevision(ADMIN, OTHER_ENTITY_ID).isEmpty());
        assertEquals("1", skillMappings.publishRevision(ADMIN, OTHER_ENTITY_ID, "mapping-first",
                List.of(mapping("LEAK"))).revision());
        assertEquals(second, skillMappings.activeRevision(ADMIN, ENTITY_ID).orElseThrow());
        assertThrows(SecurityException.class, () -> skillMappings.activeRevision(VIEWER, OTHER_ENTITY_ID));
        verify(platform, times(4)).recordAuditEvent(eq(ADMIN), anyString());
        verify(platform, times(2)).recordAuditEvent(eq(ADMIN), contains("entity 17 revision 1 entries 2"));
    }

    /** Verifies resolved, explicit no-skill and unresolved snapshots survive publication and ticket lifecycle. */
    @Test
    void capturesMappingSnapshotsAtOpenAndReturnsThemUnchangedFromSearchAndTransitions() {
        ServiceTicket unresolvedBeforePublish = tickets.openTicket(ADMIN, ENTITY_ID,
                ticketRequest("skill-ticket-before-map"));
        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED,
                unresolvedBeforePublish.skillSnapshot().mappingStatus());

        ServiceSkillMappingRevision first = skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-snapshot-1",
                List.of(mapping("MECHANICAL_FAILURE", requirement("WELD-TIG", "INTERMEDIATE"),
                                requirement("ELEC_HV", "BASIC")), mapping("NO_SKILL")));
        ServiceTicket mapped = tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest("skill-ticket-mapped"));
        ServiceTicket noSkill = tickets.openTicket(ADMIN, ENTITY_ID,
                ticketRequest("skill-ticket-empty", "NO_SKILL"));
        ServiceTicket unmatched = tickets.openTicket(ADMIN, ENTITY_ID,
                ticketRequest("skill-ticket-unmatched", "UNMAPPED_ISSUE"));

        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.RESOLVED, mapped.skillSnapshot().mappingStatus());
        assertEquals(first.revision(), mapped.skillSnapshot().mappingRevision());
        assertEquals(List.of("ELEC_HV", "WELD-TIG"), mapped.skillSnapshot().requirements().stream()
                .map(ServiceTicketSkillRequirement::skillReference).toList());
        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.RESOLVED, noSkill.skillSnapshot().mappingStatus());
        assertEquals(first.revision(), noSkill.skillSnapshot().mappingRevision());
        assertTrue(noSkill.skillSnapshot().requirements().isEmpty());
        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, unmatched.skillSnapshot().mappingStatus());

        skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-snapshot-2",
                List.of(mapping("MECHANICAL_FAILURE", requirement("MOTOR", "ADVANCED")), mapping("NO_SKILL")));
        ServiceTicket changed = tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest("skill-ticket-after-map"));
        assertEquals(mapped.skillSnapshot(), tickets.ticket(VIEWER, ENTITY_ID, mapped.id()).skillSnapshot());
        assertEquals("2", changed.skillSnapshot().mappingRevision());
        assertEquals(List.of("MOTOR"), changed.skillSnapshot().requirements().stream()
                .map(ServiceTicketSkillRequirement::skillReference).toList());
        ServiceTicket transitioned = tickets.transition(ADMIN, ENTITY_ID, mapped.id(),
                ticketCommand("skill-ticket-start", ServiceTicketCommand.START_WORK, "Diagnosis started"));
        assertEquals(mapped.skillSnapshot(), transitioned.skillSnapshot());

        List<ServiceTicket> searchResults = tickets.searchTickets(VIEWER, ENTITY_ID, "", "", 0, 10).entries();
        for (ServiceTicket result : searchResults) {
            assertEquals(tickets.ticket(VIEWER, ENTITY_ID, result.id()), result);
        }
        assertTrue(searchResults.stream().anyMatch(ticket -> ticket.id() == unresolvedBeforePublish.id()));
        assertTrue(searchResults.stream().anyMatch(ticket -> ticket.id() == noSkill.id()));

        context.close();
        openContext();
        assertEquals(transitioned, tickets.ticket(VIEWER, ENTITY_ID, mapped.id()));
        assertEquals(noSkill, tickets.ticket(VIEWER, ENTITY_ID, noSkill.id()));
        assertEquals(unresolvedBeforePublish, tickets.ticket(VIEWER, ENTITY_ID, unresolvedBeforePublish.id()));
        assertEquals("2", skillMappings.activeRevision(VIEWER, ENTITY_ID).orElseThrow().revision());
    }

    /** Verifies failed Platform audit writes roll back both revisions and newly captured ticket snapshots. */
    @Test
    void rollsBackSkillRevisionAndTicketSnapshotWhenAuditFails() {
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class, () -> skillMappings.publishRevision(ADMIN, ENTITY_ID,
                "mapping-audit-failure", List.of(mapping("MECHANICAL_FAILURE", requirement("MOTOR", "BASIC")))));
        assertEquals(0, count("service_skill_mapping_revision"));
        assertEquals(0, count("service_skill_mapping_request"));
        assertEquals(0, count("service_skill_mapping_entry"));

        doNothing().when(platform).recordAuditEvent(eq(ADMIN), anyString());
        skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-ticket-audit", List.of(
                mapping("MECHANICAL_FAILURE", requirement("MOTOR", "BASIC"))));
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(eq(ADMIN), anyString());
        assertThrows(IllegalStateException.class,
                () -> tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest("ticket-snapshot-audit-failure")));
        assertEquals(0, count("service_ticket"));
        assertEquals(0, count("service_ticket_skill_snapshot"));
        assertEquals(0, count("service_ticket_skill_snapshot_requirement"));
    }

    /** Verifies concurrent publications allocate distinct, consecutive revisions under the entity lock. */
    @Test
    void serializesConcurrentMappingPublicationsIntoMonotonicRevisions() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<ServiceSkillMappingRevision> first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent mapping test did not start");
                }
                return skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-concurrent-a",
                        List.of(mapping("MECHANICAL_FAILURE", requirement("SKILL-A", "BASIC"))));
            });
            Future<ServiceSkillMappingRevision> second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent mapping test did not start");
                }
                return skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-concurrent-b",
                        List.of(mapping("MECHANICAL_FAILURE", requirement("SKILL-B", "ADVANCED"))));
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            Set<String> revisions = Set.of(first.get(30, TimeUnit.SECONDS).revision(),
                    second.get(30, TimeUnit.SECONDS).revision());
            assertEquals(Set.of("1", "2"), revisions);
            assertEquals("2", skillMappings.activeRevision(ADMIN, ENTITY_ID).orElseThrow().revision());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    /** Verifies ticket opening and mapping publication serialize into one complete old-or-new snapshot. */
    @Test
    void serializesTicketOpeningWithConcurrentMappingPublication() throws Exception {
        skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-before-race",
                List.of(mapping("MECHANICAL_FAILURE", requirement("SKILL-OLD", "BASIC"))));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<ServiceTicket> opening = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent ticket test did not start");
                }
                return tickets.openTicket(ADMIN, ENTITY_ID, ticketRequest("ticket-mapping-race"));
            });
            Future<ServiceSkillMappingRevision> publishing = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent mapping test did not start");
                }
                return skillMappings.publishRevision(ADMIN, ENTITY_ID, "mapping-during-race",
                        List.of(mapping("MECHANICAL_FAILURE", requirement("SKILL-NEW", "ADVANCED"))));
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            ServiceTicket ticket = opening.get(30, TimeUnit.SECONDS);
            assertEquals("2", publishing.get(30, TimeUnit.SECONDS).revision());
            String snapshotRevision = ticket.skillSnapshot().mappingRevision();
            if ("1".equals(snapshotRevision)) {
                assertEquals(List.of("SKILL-OLD"), ticket.skillSnapshot().requirements().stream()
                        .map(ServiceTicketSkillRequirement::skillReference).toList());
            } else {
                assertEquals("2", snapshotRevision);
                assertEquals(List.of("SKILL-NEW"), ticket.skillSnapshot().requirements().stream()
                        .map(ServiceTicketSkillRequirement::skillReference).toList());
            }
            assertEquals(ticket, tickets.ticket(VIEWER, ENTITY_ID, ticket.id()));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    /** Starts Service configuration and its Flyway migrations against the same disposable file database. */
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
        when(platform.legalEntity(eq(VIEWER), eq(OTHER_ENTITY_ID)))
                .thenThrow(new SecurityException("No entity membership"));
        catalog = mock(CatalogService.class);
        when(catalog.sku(any(Actor.class), anyLong(), eq(SKU_ID))).thenReturn(sku);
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
        tickets = context.getBean(ServiceTicketService.class);
        skillMappings = context.getBean(ServiceSkillMappingService.class);
        rmas = context.getBean(ServiceRmaService.class);
    }

    /** Seeds only the registered-asset prerequisite; ticket creation itself uses the public Service API. */
    private void seedInstalledAsset() {
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, ASSET_ID, "asset-365", CUSTOMER_ID, "CUST-365", "Acceptance customer", SKU_ID,
                sku.sku(), sku.name(), SERIAL, ORDER_ID, "SO-365", SHIPMENT_ID, "SHIP-365",
                Date.valueOf(COVERAGE_START), Date.valueOf(COVERAGE_END), "WARRANTY-EVIDENCE-365",
                ADMIN.id(), NOW.toString());
        jdbc.update("INSERT INTO service_installed_asset_event (entity_id, asset_id, event_number, event_type, "
                        + "detail, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, ASSET_ID, 1, "REGISTERED", "Acceptance fixture", ADMIN.id(), NOW.toString());
    }

    /** Builds an evidenced ticket command with deterministic UTC business time. */
    private static ServiceTicketOpenRequest ticketRequest(String requestKey) {
        return ticketRequest(requestKey, "MECHANICAL_FAILURE");
    }

    /** Builds an evidenced ticket command with a selected issue code and deterministic UTC business time. */
    private static ServiceTicketOpenRequest ticketRequest(String requestKey, String issueCode) {
        return new ServiceTicketOpenRequest(requestKey, ASSET_ID, issueCode,
                "Customer reports recurring motor failure", new ServiceSlaPolicy(Duration.ofHours(4)),
                new BusinessHoursCalendar(ZoneId.of("UTC"), EnumSet.allOf(DayOfWeek.class),
                        LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of()), "SLA-EVIDENCE-365");
    }

    /** Creates one immutable Service mapping entry for the acceptance tests. */
    private static ServiceSkillMappingEntry mapping(String issueCode, ServiceTicketSkillRequirement... requirements) {
        return new ServiceSkillMappingEntry(issueCode, List.of(requirements));
    }

    /** Creates one validated skill requirement for the acceptance tests. */
    private static ServiceTicketSkillRequirement requirement(String reference, String minimumLevel) {
        return new ServiceTicketSkillRequirement(reference, minimumLevel);
    }

    /** Builds an idempotent ticket transition with its required explanation. */
    private static ServiceTicketTransitionRequest ticketCommand(String key, ServiceTicketCommand command,
                                                                 String detail) {
        return new ServiceTicketTransitionRequest(key, command, detail);
    }

    /** Builds an exact return estimate from the opened ticket's immutable warranty snapshot. */
    private ServiceRmaRequest rmaRequest(ServiceTicket ticket) {
        ServiceEstimatePartRequest part = new ServiceEstimatePartRequest(1, SKU_ID, sku.sku(), sku.name(),
                new Quantity(new BigDecimal("2"), sku.unitCode()), new Money(new BigDecimal("5.25"), EUR));
        ServiceEstimateRequest estimate = new ServiceEstimateRequest("PRICE-EVIDENCE-365",
                ticket.warrantyCoverage(), new BigDecimal("1.5"), new Money(new BigDecimal("40.00"), EUR),
                List.of(part));
        return new ServiceRmaRequest("rma-open", "RMA-365-1", ticket.id(),
                "Recurring failure confirmed by the customer", estimate);
    }

    /** Builds an idempotent RMA transition with an operator explanation. */
    private static ServiceRmaTransitionRequest rmaCommand(String key, ServiceRmaCommand command, String detail) {
        return new ServiceRmaTransitionRequest(key, command, detail);
    }

    /** Compares exact monetary values without assuming a particular decimal scale. */
    private static void assertAmount(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    /** Counts rows in the test-owned Service tables used to prove rollback. */
    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    /** Enables the transaction proxy used by the real Service JDBC implementations. */
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TransactionConfiguration {}
}