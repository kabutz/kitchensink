// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalPostingRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.PostingBatch;
import org.kitchensink.erp.accounting.api.PostingBatchRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies durable atomic posting batches and their entity-scoped retry contract.
 */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingPostingBatchTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired
    AccountingService accounting;
    @Autowired
    PlatformService platform;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void createOpenFiscalPeriod() {
        if (platform.fiscalPeriods(ADMIN, 1)
                .stream()
                .noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
    }

    /**
     * A committed batch retries as one immutable unit and exposes its ordered posted journals.
     */
    @Test
    void batchPostingIsDurableIdempotentAndSearchable() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        PostingBatchRequest request = request(token, lines(cash, equity));

        var first = accounting.postBalancedBatch(ADMIN, 1, request);
        var afterFirstPost = persistenceCounts();
        var retried = accounting.postBalancedBatch(ADMIN, 1, request);
        var scaleAdjustedRetry = accounting.postBalancedBatch(ADMIN, 1,
                requestWithLines(request, linesWithAmounts(cash, equity, "10.0", "10.000")));

        assertEquals(first.id(), retried.id());
        assertEquals(first.id(), scaleAdjustedRetry.id());
        assertEquals(first.journalIds(), retried.journalIds());
        assertEquals(2, first.journalIds().size());
        assertEquals(afterFirstPost, persistenceCounts(), "Retries must not add journals, links, or audit entries.");
        first.journalIds().forEach(id ->
                assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, id)
                        .status()));
        assertEquals(first, accounting.postingBatch(VIEWER, 1, first.id()));
        assertEquals(1, accounting.searchPostingBatches(VIEWER, 1, first.reference(), 0, 10)
                .entries().size());

        accounting.postBalancedBatch(ADMIN, 1, request(token + "2", lines(cash, equity)));
        var firstPage = accounting.searchPostingBatches(VIEWER, 1, token, 0, 1);
        var secondPage = accounting.searchPostingBatches(VIEWER, 1, token, 1, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.entries().size());
        assertFalse(secondPage.hasNext());

        var changed = new PostingBatchRequest(request.reference(), request.sourceType(), request.sourceReference(),
                request.journalDate(), request.description() + " changed", request.journals());
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalancedBatch(ADMIN, 1, changed));
        var firstChild = request.journals().getFirst();
        var changedChild = new JournalPostingRequest(firstChild.reference(), firstChild.sourceType(),
                firstChild.sourceReference(), firstChild.description(),
                linesWithAmounts(cash, equity, "11.00", "11.00"));
        var changedChildPayload = requestWithJournals(request,
                List.of(changedChild, request.journals().get(1)));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, changedChildPayload));
        var reorderedChildren = requestWithJournals(request,
                List.of(request.journals().get(1), request.journals()
                        .getFirst()));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, reorderedChildren));
        var reusedJournal = new PostingBatchRequest("B-RETRY-" + token, "BATCH-TEST", "SOURCE-RETRY-" + token,
                DATE, "Attempt to regroup posted journals", request.journals());
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalancedBatch(ADMIN, 1, reusedJournal));
        var reusedBatchReference = new PostingBatchRequest(request.reference(), request.sourceType(),
                "SOURCE-OTHER-" + token, request.journalDate(), request.description(),
                List.of(new JournalPostingRequest("NEW-J-" + token, "BATCH-ITEM", "NEW-ITEM-" + token,
                        "New journal", request.journals().getFirst().lines())));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, reusedBatchReference));
        var beforeViewerWrite = persistenceCounts();
        assertThrows(SecurityException.class, () -> accounting.postBalancedBatch(VIEWER, 1, request));
        assertEquals(beforeViewerWrite, persistenceCounts(), "Denied writes must not create persistent effects.");
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchPostingBatches(VIEWER, 1, "", 0, 0));
    }

    /**
     * A failure in a later journal rolls back the batch, earlier journals and audit-owned records.
     */
    @Test
    void invalidChildRollsBackEntireBatch() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        var valid = new JournalPostingRequest("J1-" + token, "BATCH-ITEM", "ITEM1-" + token,
                "First journal", lines(cash, equity));
        var invalid = new JournalPostingRequest("J2-" + token, "BATCH-ITEM", "ITEM2-" + token,
                "Invalid journal", List.of(
                new JournalLineRequest(Long.MAX_VALUE, new BigDecimal("10.00"),
                        BigDecimal.ZERO, null, "Missing account"),
                new JournalLineRequest(equity, BigDecimal.ZERO,
                        new BigDecimal("10.00"), null, "Equity")));
        var request = new PostingBatchRequest("B-" + token, "BATCH-TEST", "SOURCE-" + token,
                DATE, "Atomic rollback", List.of(valid, invalid));
        var beforeFailure = persistenceCounts();

        assertThrows(IllegalArgumentException.class, () -> accounting.postBalancedBatch(ADMIN, 1, request));

        assertEquals(beforeFailure, persistenceCounts(),
                "Rollback must include batch, links, child journals, lines, status history, and audit.");

        var corrected = new JournalPostingRequest(invalid.reference(), invalid.sourceType(),
                invalid.sourceReference(), invalid.description(), lines(cash, equity));
        var recoveredRequest = new PostingBatchRequest(request.reference(), request.sourceType(),
                request.sourceReference(), request.journalDate(), request.description(),
                List.of(valid, corrected));
        var recovered = accounting.postBalancedBatch(ADMIN, 1, recoveredRequest);
        assertEquals(2, recovered.journalIds().size());
        assertEquals(recovered, accounting.postingBatch(VIEWER, 1, recovered.id()));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_posting_batch_journal "
                + "WHERE entity_id = 1 AND batch_id = ?", Integer.class, recovered.id()));
    }

    /**
     * A date outside the open period rolls back the batch and leaves its source reusable.
     */
    @Test
    void dateOutsideOpenPeriodRollsBackBatchAndAllowsCorrection() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        PostingBatchRequest openDateRequest = request(token, lines(cash, equity));
        PostingBatchRequest closedDateRequest = new PostingBatchRequest(openDateRequest.reference(),
                openDateRequest.sourceType(), openDateRequest.sourceReference(),
                LocalDate.of(2029, 12, 31), openDateRequest.description(), openDateRequest.journals());
        var beforeFailure = persistenceCounts();

        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, closedDateRequest));

        assertEquals(beforeFailure, persistenceCounts(),
                "A failed period check must roll back the batch and all child side effects.");
        var recovered = accounting.postBalancedBatch(ADMIN, 1, openDateRequest);
        assertEquals(2, recovered.journalIds().size());
        assertEquals(recovered, accounting.postingBatch(VIEWER, 1, recovered.id()));
    }

    /**
     * Requests reject repeated child sources before any batch record is persisted.
     */
    @Test
    void duplicateChildSourceIsRejected() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        var child = new JournalPostingRequest("J-" + token, "BATCH-ITEM", "ITEM-" + token,
                "One journal", lines(cash, equity));
        var request = new PostingBatchRequest("B-" + token, "BATCH-TEST", "SOURCE-" + token,
                DATE, "Duplicate child", List.of(child, child));

        assertThrows(IllegalArgumentException.class, () -> accounting.postBalancedBatch(ADMIN, 1, request));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_posting_batch "
                + "WHERE entity_id = 1 AND source_reference = ?", Long.class, "SOURCE-" + token));
        assertTrue(accounting.searchPostingBatches(VIEWER, 1, token, 0, 10)
                .entries()
                .isEmpty());
    }

    /**
     * The documented 1–100 journal boundary is enforced without poisoning rejected source keys.
     */
    @Test
    void batchJournalCountBoundariesAreEnforced() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        var lines = lines(cash, equity);
        var beforeRejectedRequests = persistenceCounts();

        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, batchRequest(token, List.of())));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, batchRequest(token, journals(token, 101, lines))));
        assertEquals(beforeRejectedRequests, persistenceCounts());

        var one = accounting.postBalancedBatch(ADMIN, 1, batchRequest(token + "ONE", journals(token + "ONE", 1, lines)));
        var oneHundred = accounting.postBalancedBatch(ADMIN, 1,
                batchRequest(token + "MAX", journals(token + "MAX", 100, lines)));
        assertEquals(1, one.journalIds().size());
        assertEquals(100, oneHundred.journalIds().size());
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_posting_batch_journal "
                + "WHERE entity_id = 1 AND batch_id = ?", Integer.class, oneHundred.id()));
    }

    /**
     * A batch source and every read remain scoped to the requested legal entity.
     */
    @Test
    void batchSourceAndReadsAreEntityScoped() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        PostingBatchRequest request = request(token, lines(cash, equity));
        var first = accounting.postBalancedBatch(ADMIN, 1, request);

        String entityCode = "BATCH-" + token;
        platform.createLegalEntity(ADMIN, entityCode, "Batch isolation " + token, "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(entityCode))
                .findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, otherEntity, "FY30",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long otherCash = account(otherEntity, "A" + token);
        long otherEquity = account(otherEntity, "E" + token);
        var sameSourceInOtherEntity = new PostingBatchRequest(request.reference(), request.sourceType(),
                request.sourceReference(), request.journalDate(), "Other entity batch",
                journals(token + "OTHER", 2, lines(otherCash, otherEquity)));

        var second = accounting.postBalancedBatch(ADMIN, otherEntity, sameSourceInOtherEntity);
        assertNotEquals(first.id(), second.id());
        assertEquals(first, accounting.postingBatch(VIEWER, 1, first.id()));
        assertEquals(second, accounting.postingBatch(VIEWER, otherEntity, second.id()));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postingBatch(ADMIN, otherEntity, first.id()));
        assertTrue(accounting.searchPostingBatches(ADMIN, otherEntity, request.description(), 0, 10)
                .entries().isEmpty());

        var foreignAccountChild = new JournalPostingRequest("J-FOREIGN-" + token, "BATCH-ITEM",
                "ITEM-FOREIGN-" + token, "Foreign account", lines(otherCash, equity));
        var foreignAccountBatch = batchRequest(token + "FOREIGN", List.of(foreignAccountChild));
        var beforeForeignWrite = persistenceCounts();
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, foreignAccountBatch));
        assertEquals(beforeForeignWrite, persistenceCounts());
    }

    /**
     * Concurrent identical requests serialize on the entity and persist one immutable result.
     */
    @Test
    void concurrentExactRetriesCreateOneBatch() throws Exception {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        PostingBatchRequest request = request(token, lines(cash, equity));
        var start = new CountDownLatch(1);
        var ready = new CountDownLatch(2);
        Callable<PostingBatch> task = () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent batch test was not released.");
            }
            return accounting.postBalancedBatch(ADMIN, 1, request);
        };
        PostingBatch first;
        PostingBatch second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(task);
            var secondResult = executor.submit(task);
            boolean bothReady = ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            assertTrue(bothReady, "Both retry requests must be ready before either starts.");
            first = firstResult.get(10, TimeUnit.SECONDS);
            second = secondResult.get(10, TimeUnit.SECONDS);
        }

        assertEquals(first.id(), second.id());
        assertEquals(first.journalIds(), second.journalIds());
        assertEquals(2, first.journalIds().size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_posting_batch "
                        + "WHERE entity_id = 1 AND source_type = ? AND source_reference = ?",
                Integer.class, request.sourceType(), request.sourceReference()));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_posting_batch_journal "
                + "WHERE entity_id = 1 AND batch_id = ?", Integer.class, first.id()));
        assertEquals(first, accounting.postingBatch(VIEWER, 1, first.id()));
    }

    /**
     * Invalid monetary precision and negative values fail before any batch-side effects.
     */
    @Test
    void invalidAmountsDoNotCreateBatchOrJournals() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        var before = persistenceCounts();

        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1,
                        batchRequest(token, journals(token, 1,
                                linesWithAmounts(cash, equity, "10.001", "10.001")))));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1,
                        batchRequest(token + "NEG", journals(token + "NEG", 1,
                                linesWithAmounts(cash, equity, "-0.01", "-0.01")))));
        assertEquals(before, persistenceCounts());
    }

    /**
     * Creates the standard two-journal balanced fixture for a unique source token.
     */
    private PostingBatchRequest request(String token, List<JournalLineRequest> lines) {
        return batchRequest(token, List.of(
                new JournalPostingRequest("J1-" + token, "BATCH-ITEM", "ITEM1-" + token,
                        "First journal", lines),
                new JournalPostingRequest("J2-" + token, "BATCH-ITEM", "ITEM2-" + token,
                        "Second journal", lines)));
    }

    /**
     * Creates stable child references for a bounded batch-size test.
     */
    private List<JournalPostingRequest> journals(String token, int count, List<JournalLineRequest> lines) {
        var journals = new ArrayList<JournalPostingRequest>();
        for (int index = 1; index <= count; index++) {
            journals.add(new JournalPostingRequest("J-" + token + "-" + index, "BATCH-ITEM",
                    "ITEM-" + token + "-" + index, "Journal " + index, lines));
        }
        return List.copyOf(journals);
    }

    /**
     * Creates the batch envelope used by tests that build their child list separately.
     */
    private PostingBatchRequest batchRequest(String token, List<JournalPostingRequest> journals) {
        return new PostingBatchRequest("B-" + token, "BATCH-TEST", "SOURCE-" + token,
                DATE, "Teaching batch", journals);
    }

    /**
     * Reuses an existing batch key while replacing its child payload for replay assertions.
     */
    private PostingBatchRequest requestWithJournals(PostingBatchRequest original,
                                                    List<JournalPostingRequest> journals) {
        return new PostingBatchRequest(original.reference(), original.sourceType(), original.sourceReference(),
                original.journalDate(), original.description(), journals);
    }

    /**
     * Reuses a batch envelope while changing only the child journal line amounts.
     */
    private PostingBatchRequest requestWithLines(PostingBatchRequest original,
                                                 List<JournalLineRequest> lines) {
        var children = original.journals().stream()
                .map(journal -> new JournalPostingRequest(journal.reference(), journal.sourceType(),
                        journal.sourceReference(), journal.description(), lines))
                .toList();
        return requestWithJournals(original, children);
    }

    /**
     * Creates exact line fixtures with caller-selected decimal scale and amount.
     */
    private List<JournalLineRequest> linesWithAmounts(long cash, long equity, String debit, String credit) {
        return List.of(
                new JournalLineRequest(cash, new BigDecimal(debit), BigDecimal.ZERO, null, "Cash"),
                new JournalLineRequest(equity, BigDecimal.ZERO, new BigDecimal(credit), null, "Equity"));
    }

    /**
     * Reads persisted row counts that must remain unchanged after a rejected batch operation.
     */
    private PersistenceCounts persistenceCounts() {
        return new PersistenceCounts(
                count("SELECT COUNT(*) FROM accounting_posting_batch WHERE entity_id = 1"),
                count("SELECT COUNT(*) FROM accounting_posting_batch_journal WHERE entity_id = 1"),
                count("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1"),
                count("SELECT COUNT(*) FROM accounting_journal_line WHERE entity_id = 1"),
                count("SELECT COUNT(*) FROM accounting_journal_status_history WHERE entity_id = 1"),
                count("SELECT COUNT(*) FROM organization_audit"));
    }

    /**
     * Counts rows using the test database and a prepared query.
     */
    private long count(String sql, Object... parameters) {
        return jdbc.queryForObject(sql, Long.class, parameters);
    }

    /**
     * Creates two exact-cent lines whose debit and credit totals balance.
     */
    private List<JournalLineRequest> lines(long cash, long equity) {
        return List.of(
                new JournalLineRequest(cash, new BigDecimal("10.00"), BigDecimal.ZERO, null, "Cash"),
                new JournalLineRequest(equity, BigDecimal.ZERO, new BigDecimal("10.00"), null, "Equity"));
    }

    private long account(String code) {
        return account(1, code);
    }

    /**
     * Creates an account in the requested entity for source-batch isolation tests.
     */
    private long account(long entityId, String code) {
        return accounting.createAccount(ADMIN, entityId, code, "Batch test " + code,
                code.startsWith("A") ? AccountType.ASSET : AccountType.EQUITY, null);
    }

    /**
     * Captures the batch-owned and dependent persistence rows used in rollback assertions.
     */
    private record PersistenceCounts(long batches, long batchJournals,
                                     long journals,
                                     long journalLines, long statusEvents,
                                     long auditEvents) {
    }

    /**
     * Returns a compact unique suffix for entity-scoped test references.
     */
    private static String token() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 8)
                .toUpperCase();
    }
}
