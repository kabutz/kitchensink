// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves a source-journal guard must serialize with reversal in persistent H2. */
class AccountingPostedSourceJournalGuardTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration";

    /** A current source journal must be locked in the caller's transaction before reversal can proceed. */
    @Test
    void sourceJournalGuardRejectsInvalidStatesAndSerializesReversalOnPersistentH2(@TempDir Path temporaryDirectory)
            throws Exception {
        try (ConfigurableApplicationContext context = start(temporaryDirectory.resolve("accounting-source-guard"))) {
            AccountingService accounting = context.getBean(AccountingService.class);
            PlatformService platform = context.getBean(PlatformService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            PlatformTransactionManager transactionManager = context.getBean(PlatformTransactionManager.class);
            platform.createFiscalPeriod(ADMIN, 1, "SOURCE-GUARD-FY30",
                    LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
            long cash = accounting.requireMappedAccount(ADMIN, 1, AccountRole.CASH).id();
            long revenue = accounting.requireMappedAccount(ADMIN, 1, AccountRole.REVENUE).id();
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            long validJournalId = postJournal(accounting, 1, "GUARD-VALID", cash, revenue);
            assertThrows(IllegalTransactionStateException.class,
                    () -> accounting.lockPostedSourceJournal(ADMIN, 1, validJournalId));
            JournalEntry valid = transaction.execute(status ->
                    accounting.lockPostedSourceJournal(ADMIN, 1, validJournalId));
            assertEquals(JournalStatus.POSTED, valid.status());
            assertNull(valid.reversalOfId());
            assertNull(valid.reversedById());

            long draftId = accounting.createDraft(ADMIN, 1, "GUARD-DRAFT", "GUARD", "GUARD-DRAFT-SOURCE",
                    DATE, "Draft source journal", lines(cash, revenue));
            long cancelledId = accounting.createDraft(ADMIN, 1, "GUARD-CANCEL", "GUARD", "GUARD-CANCEL-SOURCE",
                    DATE, "Cancelled source journal", lines(cash, revenue));
            accounting.cancelDraft(ADMIN, 1, cancelledId, "Cancelled for source guard test");
            long reversedJournalId = postJournal(accounting, 1, "GUARD-REVERSED", cash, revenue);
            long linkedReversalId = accounting.reverseJournal(ADMIN, 1, reversedJournalId, "GUARD-REVERSAL",
                    DATE.plusDays(1), "Source guard test reversal");
            ForeignEntity foreign = createForeignEntity(platform, accounting);
            long foreignJournalId = postJournal(accounting, foreign.entityId(), "GUARD-FOREIGN",
                    foreign.cashId(), foreign.revenueId());

            assertGuardRejected(transaction, accounting, 1, Long.MAX_VALUE);
            assertGuardRejected(transaction, accounting, 1, foreignJournalId);
            assertGuardRejected(transaction, accounting, 1, draftId);
            assertGuardRejected(transaction, accounting, 1, cancelledId);
            assertGuardRejected(transaction, accounting, 1, reversedJournalId);
            assertGuardRejected(transaction, accounting, 1, linkedReversalId);

            long concurrentJournalId = postJournal(accounting, 1, "GUARD-CONCURRENT", cash, revenue);
            AtomicLong guardSessionId = new AtomicLong();
            AtomicLong reversalSessionId = new AtomicLong();
            CountDownLatch guardAcquired = new CountDownLatch(1);
            CountDownLatch releaseTransaction = new CountDownLatch(1);
            CountDownLatch reversalStarted = new CountDownLatch(1);
            try (var executor = Executors.newFixedThreadPool(2)) {
                var heldGuard = executor.submit(() -> transaction.execute(status -> {
                    guardSessionId.set(jdbc.queryForObject("SELECT SESSION_ID()", Long.class));
                    JournalEntry journal = accounting.lockPostedSourceJournal(ADMIN, 1, concurrentJournalId);
                    guardAcquired.countDown();
                    await(releaseTransaction);
                    return journal;
                }));
                assertTrue(guardAcquired.await(5, TimeUnit.SECONDS));
                var reversal = executor.submit(() -> transaction.execute(status -> {
                    reversalSessionId.set(jdbc.queryForObject("SELECT SESSION_ID()", Long.class));
                    reversalStarted.countDown();
                    return accounting.reverseJournal(ADMIN, 1, concurrentJournalId, "GUARD-CONCURRENT-REV",
                            DATE.plusDays(1), "Concurrent source reversal");
                }));
                try {
                    assertTrue(reversalStarted.await(5, TimeUnit.SECONDS));
                    assertTrue(awaitBlockedBy(jdbc, reversalSessionId.get(), guardSessionId.get()),
                            "the reversal database session must wait on the source guard transaction");
                    assertFalse(reversal.isDone());
                } finally {
                    releaseTransaction.countDown();
                }

                JournalEntry observed = heldGuard.get(10, TimeUnit.SECONDS);
                long reversalId = reversal.get(10, TimeUnit.SECONDS);
                assertEquals(JournalStatus.POSTED, observed.status());
                assertEquals(JournalStatus.REVERSED, accounting.journal(ADMIN, 1, concurrentJournalId).status());
                assertEquals(concurrentJournalId, accounting.journal(ADMIN, 1, reversalId).reversalOfId());
            }
        }
    }

    /** Creates a second entity and ledger accounts for the entity-isolation check. */
    private static ForeignEntity createForeignEntity(PlatformService platform, AccountingService accounting) {
        platform.createLegalEntity(ADMIN, "GUARD-OTHER", "Source guard other entity", "EUR");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("GUARD-OTHER")).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, entityId, "SOURCE-GUARD-OTHER-FY30",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long cash = accounting.createAccount(ADMIN, entityId, "1000", "Other cash", AccountType.ASSET, null);
        long revenue = accounting.createAccount(ADMIN, entityId, "4000", "Other revenue", AccountType.REVENUE, null);
        return new ForeignEntity(entityId, cash, revenue);
    }

    /** Posts a balanced journal through the Accounting public contract. */
    private static long postJournal(AccountingService accounting, long entityId, String reference,
                                    long cash, long revenue) {
        return accounting.postBalanced(ADMIN, entityId, reference, "GUARD", reference + "-SOURCE",
                DATE, "Source journal guard", lines(cash, revenue));
    }

    /** Verifies the guard rejects one journal within a caller-owned transaction. */
    private static void assertGuardRejected(TransactionTemplate transaction, AccountingService accounting,
                                            long entityId, long journalId) {
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(status ->
                accounting.lockPostedSourceJournal(ADMIN, entityId, journalId)));
    }

    /** Entity and ledger identifiers used by the foreign-journal case. */
    private record ForeignEntity(long entityId, long cashId, long revenueId) {}

    /** Starts the Accounting application against a fresh file-backed H2 database. */
    private static ConfigurableApplicationContext start(Path database) {
        return new SpringApplicationBuilder(AccountingTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false",
                        "spring.main.banner-mode=off")
                .run();
    }

    /** Returns balanced cash and revenue lines for a source-journal fixture. */
    private static List<JournalLineRequest> lines(long cash, long revenue) {
        return List.of(new JournalLineRequest(cash, new BigDecimal("10.00"), BigDecimal.ZERO,
                        null, "Cash debit"),
                new JournalLineRequest(revenue, BigDecimal.ZERO, new BigDecimal("10.00"),
                        null, "Revenue credit"));
    }

    /** Holds one transaction until the concurrent reversal attempt has been observed. */
    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for the test transaction release.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the test transaction release.", exception);
        }
    }

    /** Waits until H2 reports the reversal session blocked by the guard transaction. */
    private static boolean awaitBlockedBy(JdbcTemplate jdbc, long waitingSessionId, long blockingSessionId)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Long blockerId = jdbc.query("SELECT BLOCKER_ID FROM INFORMATION_SCHEMA.SESSIONS WHERE SESSION_ID = ?",
                    resultSet -> {
                        if (!resultSet.next()) {
                            return null;
                        }
                        Object value = resultSet.getObject(1);
                        return value instanceof Number number ? number.longValue() : null;
                    }, waitingSessionId);
            if (blockerId != null && blockerId == blockingSessionId) {
                return true;
            }
            TimeUnit.MILLISECONDS.sleep(10);
        }
        return false;
    }
}