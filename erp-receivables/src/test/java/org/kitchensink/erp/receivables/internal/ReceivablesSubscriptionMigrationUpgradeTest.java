// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies legacy invoice sources survive the additive V11008 migration. */
class ReceivablesSubscriptionMigrationUpgradeTest {
    private static final String[] MIGRATION_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/crm/db/migration",
            "classpath:META-INF/kitchensink/catalog/db/migration",
            "classpath:META-INF/kitchensink/pricing/db/migration",
            "classpath:META-INF/kitchensink/accounting/db/migration",
            "classpath:META-INF/kitchensink/inventory/db/migration",
            "classpath:META-INF/kitchensink/procurement/db/migration",
            "classpath:META-INF/kitchensink/quotations/db/migration",
            "classpath:META-INF/kitchensink/sales/db/migration",
            "classpath:META-INF/kitchensink/fulfillment/db/migration",
            "classpath:META-INF/kitchensink/receivables/db/migration"
    };

    @TempDir
    Path directory;

    @Test
    void v11008PreservesLegacyInvoiceSourcesAndAllowsSubscriptionInvoices() {
        String databasePath = directory.resolve("receivables-source-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway source = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("11007")).load();
        source.migrate();
        source.validate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> constraintNames = jdbc.queryForList("SELECT tc.constraint_name "
                        + "FROM information_schema.table_constraints tc "
                        + "JOIN information_schema.check_constraints cc "
                        + "ON tc.constraint_catalog = cc.constraint_catalog "
                        + "AND tc.constraint_schema = cc.constraint_schema "
                        + "AND tc.constraint_name = cc.constraint_name "
                        + "WHERE tc.table_name = 'RECEIVABLES_INVOICE' AND tc.constraint_type = 'CHECK' "
                        + "AND LOWER(cc.check_clause) LIKE '%source_type%' "
                        + "AND LOWER(cc.check_clause) NOT LIKE '%sales_order_id%'",
                String.class);

        assertEquals(1, constraintNames.size());
        assertEquals("CONSTRAINT_19E17", constraintNames.getFirst());
        Long entityId = jdbc.queryForObject("SELECT MIN(id) FROM legal_entity", Long.class);
        assertTrue(entityId != null);
        insertInvoice(jdbc, entityId, "AR-UPGRADE-MANUAL", "AR-UPGRADE-MANUAL-KEY", "MANUAL", null);
        insertInvoice(jdbc, entityId, "AR-UPGRADE-SALES", "AR-UPGRADE-SALES-KEY", "SALES", 47L);
        List<LegacyInvoice> legacyInvoices = legacyInvoices(jdbc, entityId);
        int sourceMigrationCount = source.info().applied().length;

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS).load();
        List<String> pendingVersions = Arrays.stream(upgrade.info().pending())
                .map(info -> info.getVersion().toString()).toList();
        assertEquals(List.of("11008", "11009", "11010", "11011", "11012"), pendingVersions);
        assertEquals(pendingVersions.size(), upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(0, upgrade.info().pending().length);
        assertEquals(sourceMigrationCount + pendingVersions.size(), upgrade.info().applied().length);
        assertEquals(legacyInvoices, legacyInvoices(jdbc, entityId));

        long subscriptionInvoiceId = insertInvoice(jdbc, entityId, "AR-UPGRADE-SUBSCRIPTION",
                "AR-UPGRADE-SUBSCRIPTION-KEY", "SUBSCRIPTION", null);
        assertEquals("SUBSCRIPTION", jdbc.queryForObject(
                "SELECT source_type FROM receivables_invoice WHERE entity_id = ? AND id = ?",
                String.class, entityId, subscriptionInvoiceId));
        assertThrows(DataIntegrityViolationException.class, () -> insertInvoice(jdbc, entityId,
                "AR-UPGRADE-INVALID-SUBSCRIPTION", "AR-UPGRADE-INVALID-SUBSCRIPTION-KEY",
                "SUBSCRIPTION", 48L));
        assertThrows(DataIntegrityViolationException.class, () -> insertInvoice(jdbc, entityId,
                "AR-UPGRADE-INVALID-SOURCE", "AR-UPGRADE-INVALID-SOURCE-KEY", "UNKNOWN", null));
        assertEquals(3, jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_invoice WHERE entity_id = ?", Integer.class, entityId));
    }

    private long insertInvoice(JdbcTemplate jdbc, long entityId, String reference, String sourceKey,
                               String sourceType, Long salesOrderId) {
        jdbc.update("INSERT INTO receivables_invoice (entity_id, reference, source_key, payload_hash, "
                        + "account_id, account_reference, account_name, status, source_type, sales_order_id, "
                        + "currency, invoice_date, country_code, net_amount, tax_amount, gross_amount, "
                        + "open_balance, pro_forma, created_by) "
                        + "VALUES (?, ?, ?, ?, 1, 'MIGRATION', 'Migration customer', 'DRAFT', ?, ?, "
                        + "'EUR', DATE '2030-06-15', 'DE', 100.00, 20.00, 120.00, 0, FALSE, 'migration-test')",
                entityId, reference, sourceKey, "a".repeat(64), sourceType, salesOrderId);
        return jdbc.queryForObject("SELECT id FROM receivables_invoice WHERE entity_id = ? AND source_key = ?",
                Long.class, entityId, sourceKey);
    }

    private List<LegacyInvoice> legacyInvoices(JdbcTemplate jdbc, long entityId) {
        return jdbc.query("SELECT id, reference, source_type, sales_order_id FROM receivables_invoice "
                        + "WHERE entity_id = ? ORDER BY source_key",
                (rs, row) -> new LegacyInvoice(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("source_type"), (Long) rs.getObject("sales_order_id")), entityId);
    }

    private record LegacyInvoice(long id, String reference, String sourceType, Long salesOrderId) {}
}