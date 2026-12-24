// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies accounting role migrations preserve configuration and require explicit new mappings. */
class AccountingRoleMigrationUpgradeTest {
    private static final String[] MIGRATION_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/accounting/db/migration"
    };
    private static final List<RoleAccount> ROLE_ACCOUNTS = List.of(
            new RoleAccount("PAYROLL_EXPENSE", "6100"),
            new RoleAccount("ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE", "2300"),
            new RoleAccount("NET_PAYROLL_PAYABLE", "2310"),
            new RoleAccount("EMPLOYEE_REIMBURSEMENT_EXPENSE", "6110"),
            new RoleAccount("EMPLOYEE_REIMBURSEMENT_PAYABLE", "2320"));
    private static final List<RoleAccount> ASSET_ROLE_ACCOUNTS = List.of(
            new RoleAccount("FIXED_ASSET_COST", "1200"),
            new RoleAccount("ACCUMULATED_DEPRECIATION", "1200"),
            new RoleAccount("DEPRECIATION_EXPENSE", "6000"),
            new RoleAccount("ACCUMULATED_IMPAIRMENT", "1200"),
            new RoleAccount("IMPAIRMENT_LOSS", "6000"),
            new RoleAccount("ASSET_DISPOSAL_CLEARING", "1200"),
            new RoleAccount("ASSET_DISPOSAL_GAIN", "4000"),
            new RoleAccount("ASSET_DISPOSAL_LOSS", "6000"));

    @Test
    void v05004WidensAndExtendsMappingsWithoutChangingExistingConfiguration() {
        String databasePath = directory.resolve("accounting-role-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05003")).load();
        beforeUpgrade.migrate();
        beforeUpgrade.validate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<MappingSnapshot> originalMappings = mappingSnapshots(jdbc);
        List<JournalSnapshot> originalJournal = createAndReadJournal(jdbc);
        int originalHistoryCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal_status_history",
                Integer.class);
        int originalMigrationCount = beforeUpgrade.info().applied().length;
        assertEquals(10, originalMappings.size());
        assertEquals(11, accountCount(jdbc));
        assertEquals(32, roleColumnLength(jdbc));

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05004")).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(0, upgrade.info().pending().length);
        assertEquals(originalMigrationCount + 1, upgrade.info().applied().length);
        assertEquals(originalMappings, mappingSnapshots(jdbc));
        assertEquals(originalJournal, journalSnapshots(jdbc));
        assertEquals(originalHistoryCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_status_history", Integer.class));
        assertEquals(16, accountCount(jdbc));
        assertEquals(64, roleColumnLength(jdbc));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping "
                + "WHERE role IN ('PAYROLL_EXPENSE', 'ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE', "
                + "'NET_PAYROLL_PAYABLE', 'EMPLOYEE_REIMBURSEMENT_EXPENSE', "
                + "'EMPLOYEE_REIMBURSEMENT_PAYABLE')", Integer.class));

        List<DemoAccount> seededAccounts = jdbc.query("SELECT code, account_type FROM accounting_account "
                        + "WHERE entity_id = 1 AND code IN ('2300', '2310', '2320', '6100', '6110') ORDER BY code",
                (rs, row) -> new DemoAccount(rs.getString("code"), rs.getString("account_type")));
        assertEquals(List.of(new DemoAccount("2300", "LIABILITY"), new DemoAccount("2310", "LIABILITY"),
                new DemoAccount("2320", "LIABILITY"), new DemoAccount("6100", "EXPENSE"),
                new DemoAccount("6110", "EXPENSE")), seededAccounts);

        for (RoleAccount roleAccount : ROLE_ACCOUNTS) {
            long accountId = jdbc.queryForObject("SELECT id FROM accounting_account "
                    + "WHERE entity_id = 1 AND code = ?", Long.class, roleAccount.accountCode());
            assertEquals(1, jdbc.update("INSERT INTO accounting_account_mapping "
                            + "(entity_id, role, account_id, changed_by) VALUES (1, ?, ?, 'migration-test')",
                    roleAccount.role(), accountId));
        }
        assertEquals(15, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping", Integer.class));
        long accountId = jdbc.queryForObject("SELECT id FROM accounting_account "
                + "WHERE entity_id = 1 AND code = '2300'", Long.class);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO accounting_account_mapping (entity_id, role, account_id, changed_by) "
                        + "VALUES (1, 'UNKNOWN_ROLE', ?, 'migration-test')", accountId));
    }

    /** Proves V05005 preserves existing data and allows explicit asset-role mappings only. */
    @Test
    void v05005AddsAssetRolesWithoutChangingExistingConfiguration() {
        String databasePath = directory.resolve("accounting-asset-role-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05004")).load();
        beforeUpgrade.migrate();
        beforeUpgrade.validate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<MappingSnapshot> originalMappings = mappingSnapshots(jdbc);
        List<JournalSnapshot> originalJournal = createAndReadJournal(jdbc);
        int originalMigrationCount = beforeUpgrade.info().applied().length;
        int originalJournalHistoryCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_status_history", Integer.class);
        assertEquals(10, originalMappings.size());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping "
                + "WHERE role IN ('FIXED_ASSET_COST', 'ACCUMULATED_DEPRECIATION', 'DEPRECIATION_EXPENSE', "
                + "'ACCUMULATED_IMPAIRMENT', 'IMPAIRMENT_LOSS', 'ASSET_DISPOSAL_CLEARING', "
                + "'ASSET_DISPOSAL_GAIN', 'ASSET_DISPOSAL_LOSS')", Integer.class));

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05005")).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(0, upgrade.info().pending().length);
        assertEquals(originalMigrationCount + 1, upgrade.info().applied().length);
        assertEquals(originalMappings, mappingSnapshots(jdbc));
        assertEquals(originalJournal, journalSnapshots(jdbc));
        assertEquals(originalJournalHistoryCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_status_history", Integer.class));
        assertEquals(64, roleColumnLength(jdbc));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping "
                + "WHERE role IN ('FIXED_ASSET_COST', 'ACCUMULATED_DEPRECIATION', 'DEPRECIATION_EXPENSE', "
                + "'ACCUMULATED_IMPAIRMENT', 'IMPAIRMENT_LOSS', 'ASSET_DISPOSAL_CLEARING', "
                + "'ASSET_DISPOSAL_GAIN', 'ASSET_DISPOSAL_LOSS')", Integer.class));

        for (RoleAccount roleAccount : ASSET_ROLE_ACCOUNTS) {
            long accountId = jdbc.queryForObject("SELECT id FROM accounting_account "
                    + "WHERE entity_id = 1 AND code = ?", Long.class, roleAccount.accountCode());
            assertEquals(1, jdbc.update("INSERT INTO accounting_account_mapping "
                            + "(entity_id, role, account_id, changed_by) VALUES (1, ?, ?, 'migration-test')",
                    roleAccount.role(), accountId));
        }
        assertEquals(18, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping", Integer.class));
        long accountId = jdbc.queryForObject("SELECT id FROM accounting_account "
                + "WHERE entity_id = 1 AND code = '1200'", Long.class);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO accounting_account_mapping (entity_id, role, account_id, changed_by) "
                        + "VALUES (1, 'UNKNOWN_ROLE', ?, 'migration-test')", accountId));
    }

    /** Proves V05006 preserves the V05005 file database and adds no production-role mappings. */
    @Test
    void v05006AddsProductionRolesWithoutChangingExistingConfiguration() {
        String databasePath = directory.resolve("accounting-production-role-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05005")).load();
        beforeUpgrade.migrate();
        beforeUpgrade.validate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<MappingSnapshot> originalMappings = mappingSnapshots(jdbc);
        List<AccountSnapshot> originalAccounts = accountSnapshots(jdbc);
        List<JournalSnapshot> originalJournal = createAndReadJournal(jdbc);
        int originalMigrationCount = beforeUpgrade.info().applied().length;
        int originalJournalHistoryCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_status_history", Integer.class);
        assertEquals(10, originalMappings.size());
        assertEquals(16, originalAccounts.size());
        assertEquals(64, roleColumnLength(jdbc));
        assertEquals(0, productionRoleMappingCount(jdbc));

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05006")).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(0, upgrade.info().pending().length);
        assertEquals(originalMigrationCount + 1, upgrade.info().applied().length);
        assertEquals(originalMappings, mappingSnapshots(jdbc));
        assertEquals(originalAccounts, accountSnapshots(jdbc));
        assertEquals(originalJournal, journalSnapshots(jdbc));
        assertEquals(originalJournalHistoryCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_status_history", Integer.class));
        assertEquals(0, productionRoleMappingCount(jdbc));
        assertEquals(64, roleColumnLength(jdbc));
        assertNewRolesAcceptedByMappingConstraint(jdbc);
        assertEquals(originalMappings, mappingSnapshots(jdbc));
        assertEquals(originalAccounts, accountSnapshots(jdbc));
    }

    /** Ensures fresh databases accept the same production-role values without implicit mappings. */
    @Test
    void freshInstallAcceptsProductionRolesWithoutPreconfiguredMappings() {
        String databasePath = directory.resolve("accounting-production-role-fresh").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway flyway = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS).load();
        flyway.migrate();
        flyway.validate();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertEquals(0, flyway.info().pending().length);
        assertEquals(0, productionRoleMappingCount(jdbc));
        assertEquals(16, accountCount(jdbc));
        assertNewRolesAcceptedByMappingConstraint(jdbc);
        assertEquals(16, accountCount(jdbc));
        assertEquals(10, mappingSnapshots(jdbc).size());
    }

    /** V05007 snapshots only the live role mapping and does not infer a pre-migration change history. */
    @Test
    void v05007CreatesCurrentCogsSnapshotWithoutBackfillingHistoricalChanges() {
        String databasePath = directory.resolve("accounting-cogs-history-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("05006")).load();
        beforeUpgrade.migrate();
        beforeUpgrade.validate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Timestamp legacyMappingChange = Timestamp.valueOf("2010-01-01 00:00:00");
        jdbc.update("UPDATE accounting_account_mapping SET changed_at = ? "
                        + "WHERE entity_id = 1 AND role = 'COGS'",
                legacyMappingChange);
        Long currentCogsAccount = jdbc.queryForObject("SELECT account_id FROM accounting_account_mapping "
                + "WHERE entity_id = 1 AND role = 'COGS'", Long.class);

        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(0, upgrade.info().pending().length);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping_history "
                + "WHERE entity_id = 1 AND role = 'COGS'", Integer.class));
        assertEquals(currentCogsAccount, jdbc.queryForObject("SELECT account_id "
                + "FROM accounting_account_mapping_history WHERE entity_id = 1 AND role = 'COGS'", Long.class));
        Timestamp snapshotAt = jdbc.queryForObject("SELECT changed_at FROM accounting_account_mapping_history "
                + "WHERE entity_id = 1 AND role = 'COGS'", Timestamp.class);
        assertTrue(snapshotAt.after(legacyMappingChange));
        assertEquals(jdbc.queryForObject("SELECT CURRENT_DATE", LocalDate.class), jdbc.queryForObject(
                "SELECT effective_on FROM accounting_account_mapping_history "
                        + "WHERE entity_id = 1 AND role = 'COGS'", LocalDate.class));
    }

    @TempDir
    Path directory;

    private static List<MappingSnapshot> mappingSnapshots(JdbcTemplate jdbc) {
        return jdbc.query("SELECT entity_id, role, account_id, changed_by, changed_at "
                        + "FROM accounting_account_mapping ORDER BY role",
                (rs, row) -> new MappingSnapshot(rs.getLong("entity_id"), rs.getString("role"),
                        rs.getLong("account_id"), rs.getString("changed_by"), rs.getTimestamp("changed_at")));
    }

    private static List<AccountSnapshot> accountSnapshots(JdbcTemplate jdbc) {
        return jdbc.query("SELECT id, entity_id, code, name, account_type, parent_id, active, created_by, created_at "
                        + "FROM accounting_account WHERE entity_id = 1 ORDER BY id",
                (rs, row) -> new AccountSnapshot(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("code"), rs.getString("name"), rs.getString("account_type"),
                        rs.getObject("parent_id", Long.class), rs.getBoolean("active"),
                        rs.getString("created_by"), rs.getTimestamp("created_at")));
    }

    private static int productionRoleMappingCount(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping "
                + "WHERE role IN ('WORK_IN_PROGRESS', 'PRODUCTION_SCRAP_EXPENSE')", Integer.class);
    }

    private static void assertNewRolesAcceptedByMappingConstraint(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO accounting_account (entity_id, code, name, account_type, created_by) "
                        + "VALUES (1, 'ROLE-CHECK-WIP', 'WIP role check', 'ASSET', 'migration-test')");
        jdbc.update("INSERT INTO accounting_account (entity_id, code, name, account_type, created_by) "
                        + "VALUES (1, 'ROLE-CHECK-SCRAP', 'Scrap role check', 'EXPENSE', 'migration-test')");
        long assetId = jdbc.queryForObject("SELECT id FROM accounting_account "
                + "WHERE entity_id = 1 AND code = 'ROLE-CHECK-WIP'", Long.class);
        long expenseId = jdbc.queryForObject("SELECT id FROM accounting_account "
                + "WHERE entity_id = 1 AND code = 'ROLE-CHECK-SCRAP'", Long.class);
        assertEquals(1, jdbc.update("INSERT INTO accounting_account_mapping "
                        + "(entity_id, role, account_id, changed_by) VALUES (1, ?, ?, 'migration-test')",
                "WORK_IN_PROGRESS", assetId));
        assertEquals(1, jdbc.update("INSERT INTO accounting_account_mapping "
                        + "(entity_id, role, account_id, changed_by) VALUES (1, ?, ?, 'migration-test')",
                "PRODUCTION_SCRAP_EXPENSE", expenseId));
        assertEquals(2, productionRoleMappingCount(jdbc));
        jdbc.update("DELETE FROM accounting_account_mapping WHERE entity_id = 1 "
                + "AND role IN ('WORK_IN_PROGRESS', 'PRODUCTION_SCRAP_EXPENSE')");
        assertEquals(0, productionRoleMappingCount(jdbc));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO accounting_account_mapping (entity_id, role, account_id, changed_by) "
                        + "VALUES (1, 'UNKNOWN_ROLE', ?, 'migration-test')", assetId));
        jdbc.update("DELETE FROM accounting_account WHERE entity_id = 1 "
                + "AND code IN ('ROLE-CHECK-WIP', 'ROLE-CHECK-SCRAP')");
    }

    private static int accountCount(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account WHERE entity_id = 1", Integer.class);
    }

    private static int roleColumnLength(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT character_maximum_length FROM information_schema.columns "
                + "WHERE table_schema = 'PUBLIC' AND table_name = 'ACCOUNTING_ACCOUNT_MAPPING' "
                + "AND column_name = 'ROLE'", Integer.class);
    }

    private static List<JournalSnapshot> createAndReadJournal(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO accounting_journal (entity_id, reference, source_type, source_reference, "
                        + "journal_date, description, currency, status, created_by, posted_by, posted_at) "
                        + "VALUES (1, 'ROLE-MIGRATION-JOURNAL', 'MIGRATION', 'ROLE-MIGRATION-SOURCE', "
                        + "DATE '2030-06-15', 'Existing posted journal', 'EUR', 'POSTED', "
                        + "'migration-test', 'migration-test', TIMESTAMP '2030-06-15 12:00:00')");
        long journalId = jdbc.queryForObject("SELECT id FROM accounting_journal "
                + "WHERE entity_id = 1 AND reference = 'ROLE-MIGRATION-JOURNAL'", Long.class);
        long cashId = jdbc.queryForObject("SELECT id FROM accounting_account "
                + "WHERE entity_id = 1 AND code = '1000'", Long.class);
        long revenueId = jdbc.queryForObject("SELECT id FROM accounting_account "
                + "WHERE entity_id = 1 AND code = '4000'", Long.class);
        jdbc.update("INSERT INTO accounting_journal_line (entity_id, journal_id, line_number, account_id, "
                        + "account_code, account_name, debit, credit, memo) "
                        + "VALUES (1, ?, 1, ?, '1000', 'Cash', 25.00, 0, 'Migration cash')",
                journalId, cashId);
        jdbc.update("INSERT INTO accounting_journal_line (entity_id, journal_id, line_number, account_id, "
                        + "account_code, account_name, debit, credit, memo) "
                        + "VALUES (1, ?, 2, ?, '4000', 'Sales revenue', 0, 25.00, 'Migration revenue')",
                journalId, revenueId);
        jdbc.update("INSERT INTO accounting_journal_status_history (entity_id, journal_id, revision, "
                        + "from_status, to_status, changed_by, reason) "
                        + "VALUES (1, ?, 1, 'DRAFT', 'POSTED', 'migration-test', 'Existing journal')", journalId);
        return journalSnapshots(jdbc);
    }

    private static List<JournalSnapshot> journalSnapshots(JdbcTemplate jdbc) {
        return jdbc.query("SELECT j.id, j.reference, j.source_type, j.source_reference, j.journal_date, "
                        + "j.description, j.currency, j.status, j.posted_by, j.posted_at, l.line_number, "
                        + "l.account_id, l.account_code, l.account_name, l.debit, l.credit, l.memo "
                        + "FROM accounting_journal j JOIN accounting_journal_line l "
                        + "ON l.entity_id = j.entity_id AND l.journal_id = j.id "
                        + "WHERE j.entity_id = 1 AND j.reference = 'ROLE-MIGRATION-JOURNAL' "
                        + "ORDER BY l.line_number",
                (rs, row) -> new JournalSnapshot(rs.getLong("id"), rs.getString("reference"),
                        rs.getString("source_type"), rs.getString("source_reference"),
                        rs.getObject("journal_date", LocalDate.class), rs.getString("description"),
                        rs.getString("currency"), rs.getString("status"), rs.getString("posted_by"),
                        rs.getTimestamp("posted_at"), rs.getInt("line_number"), rs.getLong("account_id"),
                        rs.getString("account_code"), rs.getString("account_name"),
                        rs.getBigDecimal("debit"), rs.getBigDecimal("credit"), rs.getString("memo")));
    }

    private record RoleAccount(String role, String accountCode) {}

    private record AccountSnapshot(long id, long entityId, String code, String name, String accountType,
                                   Long parentId, boolean active, String createdBy, Timestamp createdAt) {}

    private record MappingSnapshot(long entityId, String role, long accountId,
                                   String changedBy, Timestamp changedAt) {}

    private record JournalSnapshot(long id, String reference, String sourceType, String sourceReference,
                                   LocalDate journalDate, String description, String currency, String status,
                                   String postedBy, Timestamp postedAt, int lineNumber, long accountId,
                                   String accountCode, String accountName, BigDecimal debit,
                                   BigDecimal credit, String memo) {}

    private record DemoAccount(String code, String type) {}
}