// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies Sales commitment and evidence migrations preserve existing order and event history. */
class SalesCustomerCommitmentMigrationTest {
    private static final String[] MIGRATION_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/crm/db/migration",
            "classpath:META-INF/kitchensink/catalog/db/migration",
            "classpath:META-INF/kitchensink/pricing/db/migration",
            "classpath:META-INF/kitchensink/inventory/db/migration",
            "classpath:META-INF/kitchensink/procurement/db/migration",
            "classpath:META-INF/kitchensink/quotations/db/migration",
            "classpath:META-INF/kitchensink/sales/db/migration"
    };

    @TempDir Path directory;

    @Test
    void v09003ThroughV09005PreserveLegacyOrdersWithoutCreatingCommitmentEvidence() {
        String databasePath = directory.resolve("sales-commitment-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("09002")).load();
        beforeUpgrade.migrate();
        beforeUpgrade.validate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String reference = "SA-LEGACY-09002";
        jdbc.update("INSERT INTO sales_order (entity_id, reference, payload_hash, account_id, account_reference, "
                        + "account_name, status, currency, order_date, price_book_id, source_type, quotation_id, "
                        + "quotation_revision, quotation_conversion_id, credit_status, hold_reason, sales_rep_id, "
                        + "commission_rate, commission_estimate, created_by) "
                        + "VALUES (1, ?, ?, 1, 'LEGACY-CUSTOMER', 'Legacy customer', 'OPEN', 'EUR', ?, 1, 'DIRECT', "
                        + "NULL, NULL, NULL, 'APPROVED', NULL, 'admin', ?, ?, 'admin')",
                reference, "0".repeat(64), LocalDate.of(2030, 6, 15), new BigDecimal("5.000"), BigDecimal.ZERO);
        LegacyOrder original = legacyOrder(jdbc, reference);
        int appliedBeforeUpgrade = beforeUpgrade.info().applied().length;

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("09005")).load();
        assertEquals(3, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(appliedBeforeUpgrade + 3, upgrade.info().applied().length);
        assertEquals(original, legacyOrder(jdbc, reference));
        assertEquals(0, jdbc.queryForObject("SELECT promise_evidence_watermark FROM sales_order "
                + "WHERE entity_id = 1 AND reference = ?", Long.class, reference));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_event",
                Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_line", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_customer_cancellation_line",
                Integer.class));
    }

    /** Existing V09003 promise lines remain explicitly unconverted after V09004; no Catalog data is inferred. */
    @Test
    void v09004AndV09005LeaveLegacyCommitmentSnapshotsUnconvertedAndWatermarked() {
        String databasePath = directory.resolve("sales-commitment-base-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("09003")).load();
        beforeUpgrade.migrate();
        beforeUpgrade.validate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String reference = "SA-COMMITMENT-V09003";
        jdbc.update("INSERT INTO sales_order (entity_id, reference, payload_hash, account_id, account_reference, "
                        + "account_name, status, currency, order_date, price_book_id, source_type, quotation_id, "
                        + "quotation_revision, quotation_conversion_id, credit_status, hold_reason, sales_rep_id, "
                        + "commission_rate, commission_estimate, created_by) "
                        + "VALUES (1, ?, ?, 1, 'LEGACY-CUSTOMER', 'Legacy customer', 'OPEN', 'EUR', ?, 1, 'DIRECT', "
                        + "NULL, NULL, NULL, 'APPROVED', NULL, 'admin', ?, ?, 'admin')",
                reference, "0".repeat(64), LocalDate.of(2030, 6, 15), new BigDecimal("5.000"), BigDecimal.ZERO);
        long orderId = jdbc.queryForObject("SELECT id FROM sales_order WHERE entity_id = 1 AND reference = ?",
                Long.class, reference);
        jdbc.update("INSERT INTO sales_order_line (entity_id, order_id, line_number, sku_id, sku_code, description, "
                        + "unit_code, original_quantity, ordered_quantity, unit_price, subtotal, discount, net_amount, "
                        + "tax_amount, gross_amount, tax_category, tax_rate, tax_inclusive, price_source) "
                        + "VALUES (1, ?, 1, 777, 'MIG-BASE-SKU', 'Legacy base line', 'CASE', 2, 2, 10, 20, 0, "
                        + "20, 0, 20, 'STANDARD', 0, FALSE, 'PRICING')", orderId);
        Instant acceptedAt = Instant.parse("2031-02-01T10:00:00Z");
        jdbc.update("INSERT INTO sales_order_commitment_event (entity_id, order_id, event_type, revision_number, "
                        + "request_key, request_hash, customer_accepted_at, recorded_at, promised_date, "
                        + "entity_time_zone, effective, recorded_by) "
                        + "VALUES (1, ?, 'PROMISE', 1, 'MIGRATION-PROMISE-V09003', ?, ?, ?, ?, 'UTC', TRUE, 'admin')",
                orderId, "0".repeat(64), acceptedAt.atOffset(ZoneOffset.UTC),
                acceptedAt.plusSeconds(1).atOffset(ZoneOffset.UTC), LocalDate.of(2031, 2, 5));
        long eventId = jdbc.queryForObject("SELECT id FROM sales_order_commitment_event WHERE entity_id = 1 "
                + "AND request_key = 'MIGRATION-PROMISE-V09003'", Long.class);
        jdbc.update("INSERT INTO sales_order_commitment_line (entity_id, order_id, event_id, line_number, sku_id, "
                        + "sku_code, description, promised_quantity, unit_code) "
                        + "VALUES (1, ?, ?, 1, 777, 'MIG-BASE-SKU', 'Legacy base line', 2, 'CASE')",
                orderId, eventId);
        int appliedBeforeUpgrade = beforeUpgrade.info().applied().length;

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("09005")).load();
        assertEquals(2, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(appliedBeforeUpgrade + 2, upgrade.info().applied().length);
        assertEquals(new BigDecimal("2.000000"), jdbc.queryForObject(
                "SELECT promised_quantity FROM sales_order_commitment_line WHERE entity_id = 1 AND event_id = ?",
                BigDecimal.class, eventId));
        assertEquals("CASE", jdbc.queryForObject(
                "SELECT unit_code FROM sales_order_commitment_line WHERE entity_id = 1 AND event_id = ?",
                String.class, eventId));
        assertNull(jdbc.queryForObject(
                "SELECT base_quantity FROM sales_order_commitment_line WHERE entity_id = 1 AND event_id = ?",
                BigDecimal.class, eventId));
        assertNull(jdbc.queryForObject(
                "SELECT base_unit_code FROM sales_order_commitment_line WHERE entity_id = 1 AND event_id = ?",
                String.class, eventId));
        assertEquals(0, jdbc.queryForObject("SELECT promise_evidence_watermark FROM sales_order "
                + "WHERE entity_id = 1 AND id = ?", Long.class, orderId));
        assertEquals(0, jdbc.queryForObject("SELECT promise_evidence_watermark "
                + "FROM sales_order_commitment_event WHERE entity_id = 1 AND id = ?", Long.class, eventId));
    }

    private static LegacyOrder legacyOrder(JdbcTemplate jdbc, String reference) {
        return jdbc.queryForObject("SELECT id, reference, status FROM sales_order WHERE entity_id = 1 "
                        + "AND reference = ?",
                (rs, row) -> new LegacyOrder(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("status")), reference);
    }

    private record LegacyOrder(long id, String reference, String status) {}
}