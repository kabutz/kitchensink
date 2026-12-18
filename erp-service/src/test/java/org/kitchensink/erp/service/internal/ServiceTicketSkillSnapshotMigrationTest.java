// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillSnapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies V16010 backfills pre-existing Service tickets as unresolved snapshots. */
class ServiceTicketSkillSnapshotMigrationTest {
    private static final long ENTITY_ID = 17;
    private static final long ASSET_ID = 2701;
    private static final long TICKET_ID = 3701;
    private static final LocalDate OPENED_ON = LocalDate.of(2026, 3, 15);

    @TempDir
    Path temporary;

    /** Upgrades a populated V16009 file database and checks the legacy ticket's durable snapshot. */
    @Test
    void backfillsExistingTicketsAsUnresolved() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:file:" + temporary.resolve("service-ticket-skill-upgrade").toAbsolutePath(), "sa", "");
        Flyway.configure().dataSource(dataSource).locations("classpath:META-INF/kitchensink/db/migration",
                        "classpath:META-INF/kitchensink/service/db/migration")
                .target(MigrationVersion.fromVersion("16009")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        seedLegacyAsset(jdbc);
        seedLegacyTicket(jdbc);

        Flyway.configure().dataSource(dataSource).locations("classpath:META-INF/kitchensink/db/migration",
                "classpath:META-INF/kitchensink/service/db/migration").load().migrate();

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket_skill_snapshot"
                + " WHERE entity_id = ? AND ticket_id = ?", Long.class, ENTITY_ID, TICKET_ID));
        assertEquals("UNRESOLVED", jdbc.queryForObject("SELECT mapping_status FROM service_ticket_skill_snapshot"
                + " WHERE entity_id = ? AND ticket_id = ?", String.class, ENTITY_ID, TICKET_ID));
        assertNull(jdbc.queryForObject("SELECT mapping_revision FROM service_ticket_skill_snapshot"
                + " WHERE entity_id = ? AND ticket_id = ?", Long.class, ENTITY_ID, TICKET_ID));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket_skill_snapshot_requirement"
                + " WHERE entity_id = ? AND ticket_id = ?", Long.class, ENTITY_ID, TICKET_ID));

        Actor viewer = new Actor("legacy-viewer", Actor.Role.VIEWER);
        PlatformService platform = mock(PlatformService.class);
        when(platform.legalEntity(eq(viewer), eq(ENTITY_ID)))
                .thenReturn(new LegalEntity(ENTITY_ID, "ENTITY-17", "Legacy entity", "EUR"));
        ServiceEntityWriteLock entityWriteLock = new ServiceEntityWriteLock(jdbc);
        ServiceSkillMappingService mappings = new JdbcServiceSkillMappingService(jdbc, platform, entityWriteLock);
        ServiceTicketService tickets = new JdbcServiceTicketService(jdbc, platform, mock(InstalledAssetService.class),
                mappings, entityWriteLock, Clock.fixed(Instant.parse("2026-03-15T10:00:00Z"), ZoneOffset.UTC));
        ServiceTicket ticket = tickets.ticket(viewer, ENTITY_ID, TICKET_ID);
        ServiceTicket searched = tickets.searchTickets(viewer, ENTITY_ID, "", "", 0, 10).entries().getFirst();
        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, ticket.skillSnapshot().mappingStatus());
        assertEquals(ticket, searched);
    }

    /** Inserts the required entity-scoped asset parent for a pre-migration ticket. */
    private void seedLegacyAsset(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive, "
                        + "warranty_evidence_reference, registered_by, registered_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, ASSET_ID, "legacy-asset", 3301, "CUST-3301", "Legacy customer", 9901,
                "SKU-9901", "Legacy equipment", "SERIAL-LEGACY", 4701, "SO-4701", 5701, "SHIP-5701",
                Date.valueOf(OPENED_ON.minusDays(365)), Date.valueOf(OPENED_ON), "WARRANTY-LEGACY",
                "legacy-agent", "2026-03-15T10:00:00Z");
    }

    /** Inserts a valid V16009 ticket and its required history/calendar rows before the upgrade. */
    private void seedLegacyTicket(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO service_ticket (entity_id, id, request_key, asset_id, customer_account_id, "
                        + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, "
                        + "source_sales_order_id, source_sales_order_reference, source_shipment_id, "
                        + "source_shipment_reference, issue_code, description, opened_at, opened_on, state, "
                        + "warranty_status, warranty_evidence_reference, warranty_coverage_starts_on, "
                        + "warranty_coverage_ends_on_inclusive, sla_target_seconds, sla_target_nanos, "
                        + "sla_zone_id, sla_opens_at, sla_closes_at, sla_evidence_reference) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, TICKET_ID, "legacy-ticket", ASSET_ID, 3301, "CUST-3301", "Legacy customer", 9901,
                "SKU-9901", "Legacy equipment", "SERIAL-LEGACY", 4701, "SO-4701", 5701, "SHIP-5701",
                "MECHANICAL_FAILURE", "Legacy issue", "2026-03-15T10:00:00Z", Date.valueOf(OPENED_ON), "OPEN",
                "COVERED", "WARRANTY-LEGACY", Date.valueOf(OPENED_ON.minusDays(365)), Date.valueOf(OPENED_ON),
                28800L, 0, "UTC", LocalTime.of(9, 0), LocalTime.of(17, 0), "SLA-LEGACY");
        jdbc.update("INSERT INTO service_ticket_working_day (entity_id, ticket_id, day_of_week) VALUES (?, ?, ?)",
                ENTITY_ID, TICKET_ID, "MONDAY");
        jdbc.update("INSERT INTO service_ticket_event (entity_id, ticket_id, event_number, request_key, event_type, "
                        + "from_state, to_state, detail, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, TICKET_ID, 1, "legacy-open", "OPENED", null, "OPEN", "Legacy ticket opened",
                "legacy-agent", "2026-03-15T10:00:00Z");
    }
}