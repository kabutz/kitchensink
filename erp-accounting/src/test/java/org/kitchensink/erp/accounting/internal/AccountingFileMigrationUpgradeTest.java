// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalPostingRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.JournalStatusEvent;
import org.kitchensink.erp.accounting.api.PostingBatch;
import org.kitchensink.erp.accounting.api.PostingBatchRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves the licensed Accounting chart and journals survive the V05002-to-V05003 file-H2 upgrade and restart. */
class AccountingFileMigrationUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 1);
    private static final String V05001 = "V05001__accounting_general_ledger.sql";
    private static final String V05002 = "V05002__accounting_account_mappings.sql";
    private static final String V05003 = "V05003__accounting_posting_batches.sql";
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration";

    /** Upgrades persisted V05002 data, validates V05003 posting batches, and verifies a second application restart. */
    @Test
    void fileDatabaseUpgradesFromV05002AndPreservesChartJournalsAndPostingBatches(@TempDir Path temporaryDirectory) {
        Path database = temporaryDirectory.resolve("accounting-v05002");
        SourceState source;

        try (ConfigurableApplicationContext sourceContext = start(database, true)) {
            AccountingService accounting = sourceContext.getBean(AccountingService.class);
            PlatformService platform = sourceContext.getBean(PlatformService.class);
            JdbcTemplate jdbc = sourceContext.getBean(JdbcTemplate.class);
            Flyway flyway = sourceContext.getBean(Flyway.class);

            flyway.validate();
            createOpenFiscalPeriod(platform);
            long cashId = accounting.requireMappedAccount(ADMIN, 1, AccountRole.CASH).id();
            long activeExpenseId = accounting.createAccount(ADMIN, 1, "UPG-ACT", "Upgrade active expense",
                    AccountType.EXPENSE, null);
            long inactiveAccountId = accounting.createAccount(ADMIN, 1, "UPG-OLD", "Upgrade historical account",
                    AccountType.EXPENSE, null);
            assertEquals(1, jdbc.update("UPDATE accounting_account_mapping SET account_id = ?, changed_by = ? "
                            + "WHERE entity_id = ? AND role = ?",
                    activeExpenseId, "migration-test", 1, AccountRole.EXPENSE.name()));

            long draftJournalId = accounting.createDraft(ADMIN, 1, "UPG-DRAFT", "MIGRATION-VERIFY",
                    "UPG-DRAFT-SOURCE", DATE, "V05002 draft journal", lines(activeExpenseId, cashId, "123.45"));
            long postedJournalId = accounting.postBalanced(ADMIN, 1, "UPG-POSTED", "MIGRATION-VERIFY",
                    "UPG-POSTED-SOURCE", DATE, "V05002 posted journal", lines(inactiveAccountId, cashId, "234.56"));
            accounting.setAccountActive(ADMIN, 1, inactiveAccountId, false);

            List<MigrationHistory> sourceHistory = migrationHistory(jdbc);
            assertTrue(hasScript(sourceHistory, V05001));
            assertTrue(hasScript(sourceHistory, V05002));
            assertFalse(hasScript(sourceHistory, V05003));
            assertEquals(V05002, sourceHistory.getLast().script());
            assertTrue(sourceHistory.stream().allMatch(MigrationHistory::success));
            assertTrue(hasScript(flyway.info().applied(), V05001));
            assertTrue(hasScript(flyway.info().applied(), V05002));

            AccountingSnapshot snapshot = snapshot(accounting, draftJournalId, postedJournalId);
            assertCustomRowsAndJournals(snapshot, activeExpenseId, inactiveAccountId, draftJournalId, postedJournalId);
            source = new SourceState(activeExpenseId, inactiveAccountId, cashId, draftJournalId, postedJournalId,
                    snapshot, sourceHistory);
        }

        List<MigrationHistory> upgradedHistory;
        PersistenceCounts countsAfterBatch;
        PostingBatch expectedBatch;
        PostingBatchRequest batchRequest = batchRequest(source.activeExpenseId(), source.cashId());

        try (ConfigurableApplicationContext upgradedContext = start(database, false)) {
            AccountingService accounting = upgradedContext.getBean(AccountingService.class);
            JdbcTemplate jdbc = upgradedContext.getBean(JdbcTemplate.class);
            Flyway flyway = upgradedContext.getBean(Flyway.class);

            flyway.validate();
            assertTrue(hasScript(migrationHistory(jdbc), V05003));
            assertTrue(hasScript(flyway.info().applied(), V05003));
            assertEquals(0, flyway.info().pending().length);
            List<MigrationHistory> currentHistory = migrationHistory(jdbc);
            assertEquals(source.migrationHistory().size() + 1, currentHistory.size());
            assertEquals(V05003, currentHistory.getLast().script());
            assertEquals(source.migrationHistory(), currentHistory.subList(0, source.migrationHistory().size()));
            assertTrue(currentHistory.stream().allMatch(MigrationHistory::success));
            assertEquals(source.snapshot(), snapshot(accounting, source.draftJournalId(), source.postedJournalId()));

            var beforeOldSourceRetry = persistenceCounts(jdbc);
            assertEquals(source.postedJournalId(), accounting.postBalanced(ADMIN, 1, "UPG-POSTED",
                    "MIGRATION-VERIFY", "UPG-POSTED-SOURCE", DATE, "V05002 posted journal",
                    lines(source.inactiveAccountId(), source.cashId(), "234.56")));
            assertEquals(beforeOldSourceRetry, persistenceCounts(jdbc));
            assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1, "UPG-POSTED",
                    "MIGRATION-VERIFY", "UPG-POSTED-SOURCE", DATE, "Changed after upgrade",
                    lines(source.inactiveAccountId(), source.cashId(), "234.56")));
            assertEquals(beforeOldSourceRetry, persistenceCounts(jdbc));

            expectedBatch = accounting.postBalancedBatch(ADMIN, 1, batchRequest);
            assertEquals(2, expectedBatch.journalIds().size());
            expectedBatch.journalIds().forEach(id ->
                    assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, id).status()));
            countsAfterBatch = persistenceCounts(jdbc);
            assertEquals(expectedBatch, accounting.postBalancedBatch(ADMIN, 1, batchRequest));
            assertEquals(countsAfterBatch, persistenceCounts(jdbc),
                    "An exact batch retry must not add batch, journal, history, link, or audit rows.");

            PostingBatchRequest changedBatch = changedBatchDescription(batchRequest);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.postBalancedBatch(ADMIN, 1, changedBatch));
            assertThrows(SecurityException.class,
                    () -> accounting.postBalancedBatch(VIEWER, 1, batchRequest));
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.postingBatch(ADMIN, 99999, expectedBatch.id()));
            assertEquals(countsAfterBatch, persistenceCounts(jdbc));
            upgradedHistory = currentHistory;
        }

        try (ConfigurableApplicationContext restartedContext = start(database, false)) {
            AccountingService accounting = restartedContext.getBean(AccountingService.class);
            JdbcTemplate jdbc = restartedContext.getBean(JdbcTemplate.class);
            Flyway flyway = restartedContext.getBean(Flyway.class);

            flyway.validate();
            assertEquals(0, flyway.info().pending().length);
            assertEquals(upgradedHistory, migrationHistory(jdbc));
            assertEquals(source.snapshot(), snapshot(accounting, source.draftJournalId(), source.postedJournalId()));
            assertEquals(expectedBatch, accounting.postingBatch(VIEWER, 1, expectedBatch.id()));
            assertEquals(countsAfterBatch, persistenceCounts(jdbc));
            assertEquals(source.postedJournalId(), accounting.postBalanced(ADMIN, 1, "UPG-POSTED",
                    "MIGRATION-VERIFY", "UPG-POSTED-SOURCE", DATE, "V05002 posted journal",
                    lines(source.inactiveAccountId(), source.cashId(), "234.56")));
            assertEquals(countsAfterBatch, persistenceCounts(jdbc));
        }
    }

    private static ConfigurableApplicationContext start(Path database, boolean atV05002) {
        List<String> properties = new ArrayList<>(List.of(
                "spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                        + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false",
                "spring.main.banner-mode=off"));
        if (atV05002) {
            properties.add("spring.flyway.target=05002");
        } else {
            properties.add("spring.flyway.target=05003");
        }
        return new SpringApplicationBuilder(AccountingTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties.toArray(String[]::new))
                .run();
    }

    private static void createOpenFiscalPeriod(PlatformService platform) {
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
    }

    private static AccountingSnapshot snapshot(AccountingService accounting, long draftJournalId,
                                               long postedJournalId) {
        List<JournalEntry> journals = List.of(accounting.journal(VIEWER, 1, draftJournalId),
                accounting.journal(VIEWER, 1, postedJournalId));
        List<JournalHistory> histories = journals.stream()
                .map(journal -> new JournalHistory(journal.id(), accounting.journalHistory(VIEWER, 1, journal.id())))
                .toList();
        return new AccountingSnapshot(accounting.accounts(VIEWER, 1, false), accounting.accountMappings(VIEWER, 1),
                journals, histories);
    }

    private static void assertCustomRowsAndJournals(AccountingSnapshot snapshot, long activeExpenseId,
                                                    long inactiveAccountId, long draftJournalId,
                                                    long postedJournalId) {
        AccountingAccount active = snapshot.accounts().stream().filter(account -> account.id() == activeExpenseId)
                .findFirst().orElseThrow();
        AccountingAccount inactive = snapshot.accounts().stream().filter(account -> account.id() == inactiveAccountId)
                .findFirst().orElseThrow();
        assertTrue(active.active());
        assertFalse(inactive.active());
        assertEquals(activeExpenseId, snapshot.mappings().stream()
                .filter(mapping -> mapping.role() == AccountRole.EXPENSE).findFirst().orElseThrow().accountId());

        JournalEntry draft = snapshot.journals().stream().filter(journal -> journal.id() == draftJournalId)
                .findFirst().orElseThrow();
        JournalEntry posted = snapshot.journals().stream().filter(journal -> journal.id() == postedJournalId)
                .findFirst().orElseThrow();
        assertEquals(JournalStatus.DRAFT, draft.status());
        assertEquals("UPG-DRAFT-SOURCE", draft.sourceReference());
        assertEquals(new BigDecimal("123.45"), draft.lines().getFirst().debit());
        assertEquals(JournalStatus.POSTED, posted.status());
        assertEquals("UPG-POSTED-SOURCE", posted.sourceReference());
        assertEquals(new BigDecimal("234.56"), posted.lines().getFirst().debit());
        assertEquals("UPG-OLD", posted.lines().getFirst().accountCode());
        assertEquals(List.of(JournalStatus.DRAFT), snapshot.histories().getFirst().events().stream()
                .map(event -> event.toStatus()).toList());
        assertEquals(List.of(JournalStatus.DRAFT, JournalStatus.POSTED), snapshot.histories().getLast().events().stream()
                .map(event -> event.toStatus()).toList());
    }

    private static PostingBatchRequest batchRequest(long debitAccountId, long creditAccountId) {
        return new PostingBatchRequest("UPG-BATCH", "UPGRADE-BATCH", "UPG-BATCH-SOURCE", DATE,
                "V05003 posting-batch verification", List.of(
                new JournalPostingRequest("UPG-BATCH-J1", "UPGRADE-CHILD", "UPG-BATCH-CHILD-1",
                        "First upgraded batch journal", lines(debitAccountId, creditAccountId, "56.78")),
                new JournalPostingRequest("UPG-BATCH-J2", "UPGRADE-CHILD", "UPG-BATCH-CHILD-2",
                        "Second upgraded batch journal", lines(debitAccountId, creditAccountId, "12.34"))));
    }

    private static PostingBatchRequest changedBatchDescription(PostingBatchRequest request) {
        List<JournalPostingRequest> journals = new ArrayList<>(request.journals());
        JournalPostingRequest first = journals.getFirst();
        journals.set(0, new JournalPostingRequest(first.reference(), first.sourceType(), first.sourceReference(),
                first.description() + " changed", first.lines()));
        return new PostingBatchRequest(request.reference(), request.sourceType(), request.sourceReference(),
                request.journalDate(), request.description(), journals);
    }

    private static List<JournalLineRequest> lines(long debitAccountId, long creditAccountId, String amount) {
        BigDecimal value = new BigDecimal(amount);
        return List.of(new JournalLineRequest(debitAccountId, value, BigDecimal.ZERO, null, "Migration debit"),
                new JournalLineRequest(creditAccountId, BigDecimal.ZERO, value, null, "Migration credit"));
    }

    private static List<MigrationHistory> migrationHistory(JdbcTemplate jdbc) {
        return List.copyOf(jdbc.query("SELECT \"installed_rank\", \"version\", \"description\", \"type\", "
                        + "\"script\", \"checksum\", \"success\" FROM \"flyway_schema_history\" "
                        + "ORDER BY \"installed_rank\"",
                (rs, row) -> new MigrationHistory(rs.getInt("installed_rank"), rs.getString("version"),
                        rs.getString("description"), rs.getString("type"), rs.getString("script"),
                        rs.getObject("checksum", Integer.class), rs.getBoolean("success"))));
    }

    private static boolean hasScript(List<MigrationHistory> history, String script) {
        return history.stream().anyMatch(migration -> script.equals(migration.script()));
    }

    private static boolean hasScript(MigrationInfo[] migrations, String script) {
        return List.of(migrations).stream().anyMatch(migration -> script.equals(migration.getScript()));
    }

    private static PersistenceCounts persistenceCounts(JdbcTemplate jdbc) {
        return new PersistenceCounts(count(jdbc, "SELECT COUNT(*) FROM accounting_posting_batch"),
                count(jdbc, "SELECT COUNT(*) FROM accounting_posting_batch_journal"),
                count(jdbc, "SELECT COUNT(*) FROM accounting_journal"),
                count(jdbc, "SELECT COUNT(*) FROM accounting_journal_line"),
                count(jdbc, "SELECT COUNT(*) FROM accounting_journal_status_history"),
                count(jdbc, "SELECT COUNT(*) FROM organization_audit"));
    }

    private static long count(JdbcTemplate jdbc, String query) {
        return jdbc.queryForObject(query, Long.class);
    }

    private record SourceState(long activeExpenseId, long inactiveAccountId, long cashId,
                               long draftJournalId, long postedJournalId, AccountingSnapshot snapshot,
                               List<MigrationHistory> migrationHistory) {}

    private record AccountingSnapshot(List<AccountingAccount> accounts,
                                      List<AccountMapping> mappings,
                                      List<JournalEntry> journals, List<JournalHistory> histories) {}

    private record JournalHistory(long journalId,
                                  List<JournalStatusEvent> events) {}

    private record MigrationHistory(int installedRank, String version, String description,
                                    String type, String script, Integer checksum, boolean success) {}

    private record PersistenceCounts(long batches, long batchJournals, long journals,
                                     long journalLines, long statusEvents, long auditEvents) {}
}