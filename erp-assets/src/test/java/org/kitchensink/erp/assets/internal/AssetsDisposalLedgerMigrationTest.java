// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies the additive disposal evidence migration on fresh and out-of-order upgrade paths. */
class AssetsDisposalLedgerMigrationTest {
    private static final String[] COMMON_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/catalog/db/migration",
            "classpath:META-INF/kitchensink/accounting/db/migration"
    };
    private static final String[] MODULE_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/catalog/db/migration",
            "classpath:META-INF/kitchensink/accounting/db/migration",
            "classpath:META-INF/kitchensink/assets/db/migration"
    };
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal COST = new BigDecimal("1200.00");
    private static final OffsetDateTime RECORDED_AT = OffsetDateTime.parse("2029-01-31T12:00:00Z");

    @TempDir
    Path directory;

    @Test
    void freshAndV19003UpgradeMatchDisposalChecksAndVectorRules() throws IOException {
        JdbcTemplate fresh = migrateFresh(directory.resolve("fresh-assets-ledger"));
        seedAssets(fresh, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        insertLegacyCapitalization(fresh);
        verifyDisposalVectorsAndConstraints(fresh);
        List<CheckClause> freshChecks = disposalChecks(fresh);

        Path baselineAssets = directory.resolve("assets-v19003");
        copyPreviousAssetMigrations(baselineAssets);
        Path higherMigrations = directory.resolve("higher-version-migration");
        Files.createDirectories(higherMigrations);
        Files.writeString(higherMigrations.resolve("V20001__test_higher_version_marker.sql"),
                "-- SPDX-License-Identifier: AGPL-3.0-or-later\n"
                        + "-- AI-generated educational test fixture.\n"
                        + "CREATE TABLE assets_test_higher_version_marker (id INTEGER PRIMARY KEY);\n",
                StandardCharsets.UTF_8);
        DriverManagerDataSource upgradedDataSource = dataSource(directory.resolve("v19003-upgrade"));
        Flyway previous = Flyway.configure().dataSource(upgradedDataSource)
                .locations(COMMON_LOCATIONS[0], COMMON_LOCATIONS[1], COMMON_LOCATIONS[2],
                        "filesystem:" + baselineAssets.toAbsolutePath(),
                        "filesystem:" + higherMigrations.toAbsolutePath())
                .target(MigrationVersion.fromVersion("20001")).outOfOrder(true).load();
        previous.migrate();
        previous.validate();
        JdbcTemplate upgraded = new JdbcTemplate(upgradedDataSource);
        seedAssets(upgraded, 1);
        insertLegacyCapitalization(upgraded);

        Flyway upgrade = Flyway.configure().dataSource(upgradedDataSource)
                .locations(MODULE_LOCATIONS[0], MODULE_LOCATIONS[1], MODULE_LOCATIONS[2], MODULE_LOCATIONS[3],
                        "filesystem:" + higherMigrations.toAbsolutePath())
                .outOfOrder(true).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();
        MigrationInfo disposalMigration = Arrays.stream(upgrade.info().applied())
                .filter(info -> info.getVersion() != null
                        && info.getVersion().compareTo(MigrationVersion.fromVersion("19004")) == 0)
                .findFirst().orElseThrow();
        assertEquals("OUT_OF_ORDER", disposalMigration.getState().name());
        assertLegacyEvidencePreserved(upgraded);
        seedAssets(upgraded, 2, 3, 4, 5, 6, 7, 8, 9);
        verifyDisposalVectorsAndConstraints(upgraded);

        assertEquals(freshChecks, disposalChecks(upgraded));
    }

    private JdbcTemplate migrateFresh(Path databasePath) {
        DriverManagerDataSource dataSource = dataSource(databasePath);
        Flyway flyway = Flyway.configure().dataSource(dataSource).locations(MODULE_LOCATIONS).load();
        flyway.migrate();
        flyway.validate();
        assertTrue(Arrays.stream(flyway.info().applied()).anyMatch(info -> info.getVersion() != null
                && info.getVersion().compareTo(MigrationVersion.fromVersion("19004")) == 0));
        return new JdbcTemplate(dataSource);
    }

    private DriverManagerDataSource dataSource(Path path) {
        return new DriverManagerDataSource("jdbc:h2:file:" + path.toAbsolutePath(), "sa", "");
    }

    private void copyPreviousAssetMigrations(Path target) throws IOException {
        Files.createDirectories(target);
        for (String file : List.of("V19001__assets_register_and_previews.sql",
                "V19002__asset_ledger_posting_evidence.sql",
                "V19003__assets_depreciation_impairment_evidence.sql")) {
            try (var source = getClass().getClassLoader().getResourceAsStream(
                    "META-INF/kitchensink/assets/db/migration/" + file)) {
                if (source == null) {
                    throw new IOException("Missing previous Assets migration " + file);
                }
                Files.copy(source, target.resolve(file));
            }
        }
    }

    private void seedAssets(JdbcTemplate jdbc, long... ids) {
        for (long id : ids) {
            jdbc.update("""
                    INSERT INTO assets_asset (id, entity_id, asset_reference, catalog_sku_id,
                        sku_reference_snapshot, sku_name_snapshot, tracking_policy, serial_reference,
                        acquisition_reference, idempotency_key, acquired_on, in_service_on, cost_amount,
                        residual_value, useful_life_months, method, declining_annual_rate, currency,
                        cost_center_id, status, disposed_on, created_by, created_at)
                    VALUES (?, 1, ?, 1, 'MIGRATION-SKU', 'Migration asset', 'BULK', NULL, 'AP-MIGRATION', ?,
                        DATE '2028-01-01', DATE '2028-01-01', 1200.00, 0.00, 12, 'STRAIGHT_LINE', NULL,
                        'EUR', NULL, 'IN_SERVICE', NULL, 'migration-test', ?)
                    """, id, "MIGRATION-ASSET-" + id, "MIGRATION-KEY-" + id, RECORDED_AT);
        }
    }

    private void insertLegacyCapitalization(JdbcTemplate jdbc) {
        jdbc.update("""
                INSERT INTO assets_ledger_posting_evidence (id, entity_id, asset_id, event_type,
                    event_source_type, event_source_reference, workflow_posting_id, journal_id,
                    accounting_source_type, accounting_source_reference, event_amount, currency,
                    effective_on, reverses_evidence_id, reversed_journal_id, reversal_reference,
                    reversal_reason, recorded_by, recorded_at)
                VALUES (1, 1, 1, 'CAPITALIZATION', 'FA-CAPITALIZATION', 'AP:1:LINE:1:ASSET:1',
                    101, 201, 'FA-CAPITALIZATION', 'AP:1:LINE:1:ASSET:1', 1200.00, 'EUR',
                    DATE '2028-01-31', NULL, NULL, NULL, NULL, 'migration-test', ?)
                """, RECORDED_AT);
    }

    private void assertLegacyEvidencePreserved(JdbcTemplate jdbc) {
        var legacy = jdbc.queryForMap("SELECT event_type, event_amount, cost_amount, accumulated_depreciation, "
                + "accumulated_impairment, proceeds, gain, loss, proceeds_receivable_id "
                + "FROM assets_ledger_posting_evidence WHERE id = 1");
        assertEquals("CAPITALIZATION", legacy.get("event_type"));
        assertEquals(COST, legacy.get("event_amount"));
        assertNull(legacy.get("cost_amount"));
        assertNull(legacy.get("accumulated_depreciation"));
        assertNull(legacy.get("accumulated_impairment"));
        assertNull(legacy.get("proceeds"));
        assertNull(legacy.get("gain"));
        assertNull(legacy.get("loss"));
        assertNull(legacy.get("proceeds_receivable_id"));
    }

    private void verifyDisposalVectorsAndConstraints(JdbcTemplate jdbc) {
        insertEvidence(jdbc, 10, 2, "DISPOSAL", new BigDecimal("300.00"), null, null, null, null,
                COST, new BigDecimal("900.00"), ZERO, new BigDecimal("350.00"), new BigDecimal("50.00"), ZERO, 12012L);
        insertEvidence(jdbc, 11, 3, "DISPOSAL", new BigDecimal("300.00"), null, null, null, null,
                COST, new BigDecimal("900.00"), ZERO, new BigDecimal("350.00"), new BigDecimal("50.00"), ZERO, 12013L);
        insertEvidence(jdbc, 12, 4, "DISPOSAL", new BigDecimal("300.00"), null, null, null, null,
                COST, new BigDecimal("900.00"), ZERO, new BigDecimal("250.00"), ZERO, new BigDecimal("50.00"), 12014L);
        insertEvidence(jdbc, 13, 5, "DISPOSAL", new BigDecimal("300.00"), null, null, null, null,
                COST, new BigDecimal("900.00"), ZERO, ZERO, ZERO, new BigDecimal("300.00"), null);
        insertEvidence(jdbc, 14, 6, "DISPOSAL", ZERO, null, null, null, null,
                COST, COST, ZERO, ZERO, ZERO, ZERO, null);
        insertEvidence(jdbc, 15, 7, "DISPOSAL", ZERO, null, null, null, null,
                COST, COST, ZERO, new BigDecimal("350.00"), new BigDecimal("350.00"), ZERO, 12015L);
        assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM assets_ledger_posting_evidence "
                + "WHERE event_type = 'DISPOSAL'", Integer.class));

        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 100, 8, "DISPOSAL",
                new BigDecimal("-0.01"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                ZERO, ZERO, new BigDecimal("300.00"), null));
        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 101, 8, "DISPOSAL",
                new BigDecimal("301.00"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                ZERO, ZERO, new BigDecimal("300.00"), null));
        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 102, 8, "DISPOSAL",
                new BigDecimal("300.00"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                new BigDecimal("350.00"), new BigDecimal("50.00"), new BigDecimal("50.00"), 12016L));
        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 103, 8, "DISPOSAL",
                new BigDecimal("300.00"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                new BigDecimal("350.00"), new BigDecimal("50.00"), ZERO, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 104, 8, "DISPOSAL",
                new BigDecimal("300.00"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                ZERO, ZERO, new BigDecimal("300.00"), 12016L));
        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 105, 8, "DISPOSAL",
                new BigDecimal("300.00"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                new BigDecimal("350.00"), new BigDecimal("50.00"), ZERO, 0L));
        assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, 106, 8, "DISPOSAL",
                new BigDecimal("300.00"), null, null, null, null, COST, new BigDecimal("900.00"), ZERO,
                new BigDecimal("350.00"), new BigDecimal("50.00"), ZERO, 12012L));

        int disposalReversalFieldIndex = 0;
        for (String field : List.of("reverses-evidence", "reversed-journal", "reversal-reference", "reversal-reason")) {
            Long reversesEvidenceId = field.equals("reverses-evidence") ? 1L : null;
            Long reversedJournalId = field.equals("reversed-journal") ? 801L : null;
            String reversalReference = field.equals("reversal-reference") ? "DISPOSAL-REV" : null;
            String reversalReason = field.equals("reversal-reason") ? "Not permitted" : null;
            long evidenceId = 200L + disposalReversalFieldIndex++;
            assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, evidenceId,
                    1, "DISPOSAL", new BigDecimal("300.00"), reversesEvidenceId, reversedJournalId,
                    reversalReference, reversalReason, COST, new BigDecimal("900.00"), ZERO, ZERO, ZERO,
                    new BigDecimal("300.00"), null));
        }
        int capitalizationReversalFieldIndex = 0;
        for (String field : List.of("reverses-evidence", "reversed-journal", "reversal-reference", "reversal-reason")) {
            Long reversesEvidenceId = field.equals("reverses-evidence") ? null : 1L;
            Long reversedJournalId = field.equals("reversed-journal") ? null : 801L;
            String reversalReference = field.equals("reversal-reference") ? null : "REV-" + field;
            String reversalReason = field.equals("reversal-reason") ? null : "Test reversal";
            long evidenceId = 300L + capitalizationReversalFieldIndex++;
            assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, evidenceId, 1,
                    "CAPITALIZATION_REVERSAL", COST, reversesEvidenceId, reversedJournalId,
                    reversalReference, reversalReason, null, null, null, null, null, null, null));
        }

        int amountCaseIndex = 0;
        for (String eventType : List.of("CAPITALIZATION", "DEPRECIATION", "IMPAIRMENT", "CAPITALIZATION_REVERSAL")) {
            for (BigDecimal amount : List.of(ZERO, new BigDecimal("-0.01"))) {
                long evidenceId = 400L + amountCaseIndex++;
                Long reversesEvidenceId = eventType.equals("CAPITALIZATION_REVERSAL") ? 1L : null;
                Long reversedJournalId = eventType.equals("CAPITALIZATION_REVERSAL") ? 801L : null;
                String reversalReference = eventType.equals("CAPITALIZATION_REVERSAL") ? "REV-AMOUNT" : null;
                String reversalReason = eventType.equals("CAPITALIZATION_REVERSAL") ? "Amount constraint" : null;
                assertThrows(DataIntegrityViolationException.class, () -> insertEvidence(jdbc, evidenceId, 1,
                        eventType, amount, reversesEvidenceId, reversedJournalId, reversalReference, reversalReason,
                        null, null, null, null, null, null, null));
            }
        }

        insertEvidence(jdbc, 20, 8, "DEPRECIATION", BigDecimal.ONE, null, null, null, null,
                null, null, null, null, null, null, null);
        insertEvidence(jdbc, 21, 9, "IMPAIRMENT", BigDecimal.ONE, null, null, null, null,
                null, null, null, null, null, null, null);
        insertEvidence(jdbc, 22, 1, "CAPITALIZATION_REVERSAL", COST, 1L, 801L, "VALID-REV", "Valid reversal",
                null, null, null, null, null, null, null);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM assets_ledger_posting_evidence "
                + "WHERE event_type = 'CAPITALIZATION_REVERSAL'", Integer.class));
    }

    private void insertEvidence(JdbcTemplate jdbc, long evidenceId, long assetId, String eventType,
                                BigDecimal eventAmount, Long reversesEvidenceId, Long reversedJournalId,
                                String reversalReference, String reversalReason, BigDecimal cost,
                                BigDecimal accumulatedDepreciation, BigDecimal accumulatedImpairment,
                                BigDecimal proceeds, BigDecimal gain, BigDecimal loss, Long receivableId) {
        jdbc.update("""
                INSERT INTO assets_ledger_posting_evidence (id, entity_id, asset_id, event_type,
                    event_source_type, event_source_reference, workflow_posting_id, journal_id,
                    accounting_source_type, accounting_source_reference, event_amount, currency, effective_on,
                    reverses_evidence_id, reversed_journal_id, reversal_reference, reversal_reason,
                    recorded_by, recorded_at, cost_amount, accumulated_depreciation, accumulated_impairment,
                    proceeds, gain, loss, proceeds_receivable_id)
                VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'EUR', DATE '2028-10-31', ?, ?, ?, ?,
                    'migration-test', ?, ?, ?, ?, ?, ?, ?, ?)
                """, evidenceId, assetId, eventType, "TEST-" + eventType, "EVENT-" + evidenceId,
                10000 + evidenceId, 20000 + evidenceId, "TEST-ACCOUNTING-" + eventType,
                "ACCOUNTING-EVENT-" + evidenceId, eventAmount, reversesEvidenceId, reversedJournalId,
                reversalReference, reversalReason, RECORDED_AT, cost, accumulatedDepreciation,
                accumulatedImpairment, proceeds, gain, loss, receivableId);
    }

    private List<CheckClause> disposalChecks(JdbcTemplate jdbc) {
        return jdbc.query("""
                SELECT constraint_name, check_clause FROM information_schema.check_constraints
                WHERE constraint_name IN ('CK_ASSETS_LEDGER_EVENT_TYPE', 'CK_ASSETS_LEDGER_REVERSAL_FIELDS',
                    'CK_ASSETS_LEDGER_EVENT_AMOUNT', 'CK_ASSETS_LEDGER_DISPOSAL_FACTS',
                    'CK_ASSETS_LEDGER_RECEIVABLE_ID')
                ORDER BY constraint_name
                """, (rs, row) -> new CheckClause(rs.getString("constraint_name"), rs.getString("check_clause")));
    }

    private record CheckClause(String name, String expression) {}
}