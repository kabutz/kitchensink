// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies production migrations preserve work-order lineage and do not backfill frozen operations. */
class WorkOrderProductionMigrationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final long ENTITY_ID = 1;
    private static final long BOM_REVISION_ID = 5010;
    private static final long DRAFT_ID = 5001;
    private static final long CANCELLED_ID = 5002;
    private static final long RELEASED_ID = 5003;
    private static final Instant CREATED_AT = Instant.parse("2026-03-15T10:00:00Z");
    private static final LocalDate REQUIRED_ON = LocalDate.of(2026, 4, 5);

    @TempDir
    Path temporary;

    /** Upgrades a populated V14004 database and proves a pre-V14007 release is not backfilled. */
    @Test
    void preservesLegacyWorkOrdersWithoutBackfillingReleasedOperations() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:file:" + temporary.resolve("work-order-production-upgrade").toAbsolutePath(), "sa", "");
        String[] locations = {"classpath:META-INF/kitchensink/db/migration",
                "classpath:META-INF/kitchensink/platform/db/migration",
                "classpath:META-INF/kitchensink/catalog/db/migration",
                "classpath:META-INF/kitchensink/manufacturing/db/migration"};
        Flyway.configure().dataSource(dataSource).locations(locations)
                .target(MigrationVersion.fromVersion("14004")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        seedBom(jdbc);
        seedWorkOrder(jdbc, DRAFT_ID, "LEGACY-DRAFT", "WO-LEGACY-DRAFT", "DRAFT");
        seedWorkOrder(jdbc, CANCELLED_ID, "LEGACY-CANCELLED", "WO-LEGACY-CANCELLED", "CANCELLED");

        Flyway.configure().dataSource(dataSource).locations(locations)
                .target(MigrationVersion.fromVersion("14006")).load().migrate();
        seedWorkOrder(jdbc, RELEASED_ID, "LEGACY-RELEASED", "WO-LEGACY-RELEASED", "RELEASED");
        Flyway.configure().dataSource(dataSource).locations(locations).load().migrate();

        PlatformService platform = mock(PlatformService.class);
        when(platform.legalEntity(eq(ADMIN), eq(ENTITY_ID)))
                .thenReturn(new LegalEntity(ENTITY_ID, "ENTITY-1", "Legacy entity", "EUR"));
        WorkOrderService workOrders = new JdbcWorkOrderService(jdbc, platform, mock(CatalogService.class),
                mock(BomRevisionService.class), Clock.fixed(CREATED_AT, ZoneOffset.UTC));
        WorkOrder draft = workOrders.workOrder(ADMIN, ENTITY_ID, DRAFT_ID);
        WorkOrder cancelled = workOrders.workOrder(ADMIN, ENTITY_ID, CANCELLED_ID);
        WorkOrder released = workOrders.workOrder(ADMIN, ENTITY_ID, RELEASED_ID);

        assertEquals(WorkOrderState.DRAFT, draft.state());
        assertEquals(1, draft.history().size());
        assertEquals(1, draft.materials().size());
        assertEquals(WorkOrderState.CANCELLED, cancelled.state());
        assertEquals(2, cancelled.history().size());
        assertEquals("Demand withdrawn", cancelled.history().getLast().reason());
        assertEquals(WorkOrderState.RELEASED, released.state());
        assertNull(released.history().getLast().releaseBusinessDate());
        assertTrue(released.operations().isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order_operation", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_confirmation", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_cost_allocation", Integer.class));
        assertTrue(jdbc.queryForList("SELECT active_marker, request_fingerprint"
                + " FROM manufacturing_operation_confirmation").isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_production_run", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_production_run_line", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.INDEXES"
                + " WHERE TABLE_NAME = 'MANUFACTURING_OUTPUT_REPORT'"
                + " AND INDEX_NAME = 'IX_MFG_OUTPUT_REPORT_ENTITY_DATE'", Integer.class));
    }

    /** Adds the release-date migration to a populated V14012 database without inferring legacy dates. */
    @Test
    void upgradesV14012AndLeavesLegacyReleaseBusinessDateNull() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:file:" + temporary.resolve("work-order-release-date-upgrade").toAbsolutePath(), "sa", "");
        String[] locations = {"classpath:META-INF/kitchensink/db/migration",
                "classpath:META-INF/kitchensink/platform/db/migration",
                "classpath:META-INF/kitchensink/catalog/db/migration",
                "classpath:META-INF/kitchensink/manufacturing/db/migration"};
        Flyway.configure().dataSource(dataSource).locations(locations)
                .target(MigrationVersion.fromVersion("14012")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        seedBom(jdbc);
        seedWorkOrder(jdbc, RELEASED_ID, "V14012-RELEASED", "WO-V14012-RELEASED", "RELEASED");

        Flyway.configure().dataSource(dataSource).locations(locations).load().migrate();

        PlatformService platform = mock(PlatformService.class);
        when(platform.legalEntity(eq(ADMIN), eq(ENTITY_ID)))
                .thenReturn(new LegalEntity(ENTITY_ID, "ENTITY-1", "Legacy entity", "EUR"));
        WorkOrderService workOrders = new JdbcWorkOrderService(jdbc, platform, mock(CatalogService.class),
                mock(BomRevisionService.class), Clock.fixed(CREATED_AT, ZoneOffset.UTC));
        WorkOrder released = workOrders.workOrder(ADMIN, ENTITY_ID, RELEASED_ID);

        assertEquals(WorkOrderState.RELEASED, released.state());
        assertNull(released.history().getLast().releaseBusinessDate());
        assertNull(jdbc.queryForObject("SELECT release_business_date FROM manufacturing_work_order_event"
                + " WHERE entity_id = ? AND work_order_id = ? AND to_state = 'RELEASED'", java.sql.Date.class,
                ENTITY_ID, RELEASED_ID));
    }

    /** Seeds the BOM revision referenced by a legacy work-order material path. */
    private void seedBom(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO manufacturing_bom_revision"
                        + " (id, entity_id, parent_sku_id, request_key, revision_code, output_unit_code, effective_from)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                BOM_REVISION_ID, ENTITY_ID, 1001, "LEGACY-BOM", "A", "EA", java.sql.Date.valueOf(REQUIRED_ON));
    }

    /** Seeds one valid legacy work order with a material, lineage path and state-history rows. */
    private void seedWorkOrder(JdbcTemplate jdbc, long id, String requestKey, String reference, String state) {
        jdbc.update("INSERT INTO manufacturing_work_order"
                        + " (id, entity_id, request_key, reference, sku_id, sku_code, sku_name, quantity, unit_code,"
                        + " required_on, state, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, ENTITY_ID, requestKey, reference, 1001, "FG-1001", "Legacy finished good", "2", "EA",
                java.sql.Date.valueOf(REQUIRED_ON), state, CREATED_AT.toString());
        jdbc.update("INSERT INTO manufacturing_work_order_material"
                        + " (entity_id, work_order_id, line_number, sku_id, unit_code, required_quantity, level)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, id, 1, 1002, "EA", "4", 1);
        jdbc.update("INSERT INTO manufacturing_work_order_material_path"
                        + " (entity_id, work_order_id, material_line_number, path_depth, sku_id,"
                        + " bom_revision_id, component_line_number) VALUES (?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, id, 1, 0, 1001, BOM_REVISION_ID, 1);
        jdbc.update("INSERT INTO manufacturing_work_order_material_path"
                        + " (entity_id, work_order_id, material_line_number, path_depth, sku_id,"
                        + " bom_revision_id, component_line_number) VALUES (?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, id, 1, 1, 1002, null, null);
        jdbc.update("INSERT INTO manufacturing_work_order_event"
                        + " (entity_id, work_order_id, event_number, from_state, to_state, reason, actor_id, occurred_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, id, 1, null, "DRAFT", null, "admin", CREATED_AT.toString());
        if (!state.equals("DRAFT")) {
            String reason = state.equals("CANCELLED") ? "Demand withdrawn" : "Ready before operation freeze";
            jdbc.update("INSERT INTO manufacturing_work_order_event"
                            + " (entity_id, work_order_id, event_number, from_state, to_state, reason, actor_id, occurred_at)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    ENTITY_ID, id, 2, "DRAFT", state, reason, "admin", CREATED_AT.toString());
        }
    }
}
