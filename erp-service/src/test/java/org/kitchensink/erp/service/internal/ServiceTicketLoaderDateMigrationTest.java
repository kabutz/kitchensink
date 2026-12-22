// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalTime;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies V16011 upgrades a V16010 file database without inventing legacy business dates. */
class ServiceTicketLoaderDateMigrationTest {
    private static final long ENTITY_ID = 17;
    private static final long ASSET_ID = 2701;
    private static final long TICKET_ID = 3701;
    private static final long AUTHORIZATION_ID = 4701;
    private static final long WORK_ID = 5701;
    private static final LocalDate OPENED_ON = LocalDate.of(2026, 3, 10);

    @TempDir
    Path temporary;

    /** Upgrades persisted V16010 ticket and work rows while preserving both new fields as unknown. */
    @Test
    void upgradesV16010WithNullableUnknownBusinessDates() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:file:" + temporary.resolve("service-loader-date-upgrade").toAbsolutePath(), "sa", "");
        Flyway.configure().dataSource(dataSource).locations("classpath:META-INF/kitchensink/db/migration",
                        "classpath:META-INF/kitchensink/service/db/migration")
                .target(MigrationVersion.fromVersion("16010")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        seedLegacyRows(jdbc);

        Flyway.configure().dataSource(dataSource).locations("classpath:META-INF/kitchensink/db/migration",
                "classpath:META-INF/kitchensink/service/db/migration").load().migrate();

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket_event"
                + " WHERE entity_id = ? AND ticket_id = ?", Long.class, ENTITY_ID, TICKET_ID));
        assertNull(jdbc.queryForObject("SELECT business_date FROM service_ticket_event"
                + " WHERE entity_id = ? AND ticket_id = ? AND event_number = 1", Date.class, ENTITY_ID, TICKET_ID));
        assertNull(jdbc.queryForObject("SELECT performed_on FROM service_billable_work"
                + " WHERE entity_id = ? AND id = ?", Date.class, ENTITY_ID, WORK_ID));
        assertNullableColumn(jdbc, "SERVICE_TICKET_EVENT", "BUSINESS_DATE");
        assertNullableColumn(jdbc, "SERVICE_BILLABLE_WORK", "PERFORMED_ON");
    }

    private void seedLegacyRows(JdbcTemplate jdbc) {
        seedLegacyAsset(jdbc);
        seedLegacyTicket(jdbc);
        jdbc.update("INSERT INTO service_charge_authorization (entity_id, id, ticket_id, customer_account_id, "
                        + "request_key, payload_fingerprint, approval_source_type, approval_source_reference, "
                        + "approval_source_revision, effective_on, approval_evidence_reference, billing_address_id, "
                        + "billing_address_revision, bill_to_line1, bill_to_line2, bill_to_city, bill_to_region, "
                        + "bill_to_postal_code, bill_to_country_code, currency, approved_by, approved_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, AUTHORIZATION_ID, TICKET_ID, 3301, "legacy-authorization",
                "0".repeat(64), "WORK_AUTHORIZATION", "LEGACY-WORK", "REV-1", Date.valueOf(OPENED_ON),
                "LEGACY-APPROVAL", 6701, 1, "Legacy Road", "", "Rotterdam", "", "3011AA", "NL", "EUR",
                "legacy-agent", "2026-03-15T10:00:00Z");
        jdbc.update("INSERT INTO service_billable_work (entity_id, id, ticket_id, authorization_id, request_key, "
                        + "payload_fingerprint, completion_evidence_reference, invoice_date, recorded_by, completed_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, WORK_ID, TICKET_ID, AUTHORIZATION_ID, "legacy-billable-work", "1".repeat(64),
                "LEGACY-COMPLETION", Date.valueOf(OPENED_ON), "legacy-agent", "2026-03-15T10:00:00Z");
    }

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

    private void assertNullableColumn(JdbcTemplate jdbc, String tableName, String columnName) {
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS"
                        + " WHERE TABLE_NAME = ? AND COLUMN_NAME = ? AND IS_NULLABLE = 'YES'",
                Integer.class, tableName, columnName));
    }
}