// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies V09003 upgrades existing Sales orders without synthesizing customer acceptance evidence. */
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
    void v09003PreservesLegacyOrdersWithoutCreatingCommitmentEvidence() {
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

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(appliedBeforeUpgrade + 1, upgrade.info().applied().length);
        assertEquals(original, legacyOrder(jdbc, reference));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_event",
                Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_commitment_line", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_customer_cancellation_line",
                Integer.class));
    }

    private static LegacyOrder legacyOrder(JdbcTemplate jdbc, String reference) {
        return jdbc.queryForObject("SELECT id, reference, status FROM sales_order WHERE entity_id = 1 "
                        + "AND reference = ?",
                (rs, row) -> new LegacyOrder(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("status")), reference);
    }

    private record LegacyOrder(long id, String reference, String status) {}
}