// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies legacy proposal rows and constraints survive additive V12005 and V12006 upgrades. */
class PayablesMigrationUpgradeTest {
    private static final String[] MIGRATION_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/crm/db/migration",
            "classpath:META-INF/kitchensink/catalog/db/migration",
            "classpath:META-INF/kitchensink/pricing/db/migration",
            "classpath:META-INF/kitchensink/accounting/db/migration",
            "classpath:META-INF/kitchensink/inventory/db/migration",
            "classpath:META-INF/kitchensink/procurement/db/migration",
            "classpath:META-INF/kitchensink/payables/db/migration"
    };

    @TempDir
    Path directory;

    @Test
    void v12005AndV12006PreserveLegacyProposalDataAndStatusConstraints() {
        String databasePath = directory.resolve("payables-upgrade").toAbsolutePath().toString();
        String databaseUrl = "jdbc:h2:file:" + databasePath;
        DriverManagerDataSource dataSource = new DriverManagerDataSource(databaseUrl, "sa", "");
        Flyway source = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("12004")).load();
        source.migrate();
        source.validate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Long entityId = jdbc.queryForObject("SELECT MIN(id) FROM legal_entity", Long.class);
        assertNotNull(entityId, "Platform migrations should seed the default legal entity");
        insertLegacyProposal(jdbc, entityId, "AP-UPGRADE-DRAFT", "AP-UPGRADE-DRAFT-KEY", "DRAFT");
        insertLegacyProposal(jdbc, entityId, "AP-UPGRADE-CANCELLED", "AP-UPGRADE-CANCELLED-KEY", "CANCELLED");
        List<LegacyProposal> legacyRows = legacyProposals(jdbc, entityId);
        int sourceMigrationCount = source.info().applied().length;

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS).load();
        var pending = upgrade.info().pending();
        assertEquals(2, pending.length);
        assertEquals("12005", pending[0].getVersion().getVersion());
        assertEquals("12006", pending[1].getVersion().getVersion());
        upgrade.migrate();
        upgrade.validate();

        assertEquals(0, upgrade.info().pending().length);
        assertEquals(sourceMigrationCount + pending.length, upgrade.info().applied().length);
        assertTrue(upgrade.info().applied().length > sourceMigrationCount);
        assertEquals(legacyRows, legacyProposals(jdbc, entityId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_name = 'PAYABLES_PAYMENT_PROPOSAL_RESERVATION'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_name = 'PAYABLES_PAYMENT_PROPOSAL_REVERSAL'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_name = 'PAYABLES_INVOICE_RECEIPT_ALLOCATION'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_name = 'PAYABLES_CREDIT_LINE' AND column_name = 'SUPPLIER_RETURN_ID'",
                Integer.class));

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE payables_payment_proposal SET status = 'REVERSED' "
                        + "WHERE entity_id = ? AND id = ?", entityId, legacyRows.getFirst().id()));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE payables_payment_proposal SET status = 'EXECUTED' "
                        + "WHERE entity_id = ? AND id = ?", entityId, legacyRows.getFirst().id()));
        assertEquals(legacyRows, legacyProposals(jdbc, entityId));
    }

    private void insertLegacyProposal(JdbcTemplate jdbc, long entityId, String reference,
                                      String sourceKey, String status) {
        jdbc.update("INSERT INTO payables_payment_proposal (entity_id, reference, source_key, supplier_id, "
                        + "status, currency, as_of, total_amount, payment_id, created_by) "
                        + "VALUES (?, ?, ?, NULL, ?, 'EUR', ?, ?, NULL, 'migration-test')",
                entityId, reference, sourceKey, status, LocalDate.of(2030, 6, 15), new BigDecimal("48.00"));
    }

    private List<LegacyProposal> legacyProposals(JdbcTemplate jdbc, long entityId) {
        return jdbc.query("SELECT id, reference, source_key, status, currency, as_of, total_amount, payment_id "
                        + "FROM payables_payment_proposal WHERE entity_id = ? ORDER BY id",
                (rs, row) -> new LegacyProposal(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("source_key"), rs.getString("status"), rs.getString("currency"),
                        rs.getDate("as_of").toLocalDate(), rs.getBigDecimal("total_amount"),
                        (Long) rs.getObject("payment_id")), entityId);
    }

    private record LegacyProposal(long id, String reference, String sourceKey, String status,
                                  String currency, LocalDate asOf, BigDecimal totalAmount, Long paymentId) {}
}