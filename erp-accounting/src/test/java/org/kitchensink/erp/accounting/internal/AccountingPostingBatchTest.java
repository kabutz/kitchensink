// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalPostingRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.PostingBatchRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies durable atomic posting batches and their entity-scoped retry contract. */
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

    @Autowired AccountingService accounting;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void createOpenFiscalPeriod() {
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
    }

    /** A committed batch retries as one immutable unit and exposes its ordered posted journals. */
    @Test
    void batchPostingIsDurableIdempotentAndSearchable() {
        String token = token();
        long cash = account("A" + token);
        long equity = account("E" + token);
        PostingBatchRequest request = request(token, lines(cash, equity));

        var first = accounting.postBalancedBatch(ADMIN, 1, request);
        var retried = accounting.postBalancedBatch(ADMIN, 1, request);

        assertEquals(first.id(), retried.id());
        assertEquals(first.journalIds(), retried.journalIds());
        assertEquals(2, first.journalIds().size());
        first.journalIds().forEach(id ->
                assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, id).status()));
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
        var reusedJournal = new PostingBatchRequest("B-RETRY-" + token, "BATCH-TEST", "SOURCE-RETRY-" + token,
                DATE, "Attempt to regroup posted journals", request.journals());
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalancedBatch(ADMIN, 1, reusedJournal));
        var reusedBatchReference = new PostingBatchRequest(request.reference(), request.sourceType(),
                "SOURCE-OTHER-" + token, request.journalDate(), request.description(),
                List.of(new JournalPostingRequest("NEW-J-" + token, "BATCH-ITEM", "NEW-ITEM-" + token,
                        "New journal", request.journals().getFirst().lines())));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postBalancedBatch(ADMIN, 1, reusedBatchReference));
        assertThrows(SecurityException.class, () -> accounting.postBalancedBatch(VIEWER, 1, request));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchPostingBatches(VIEWER, 1, "", 0, 0));
    }

    /** A failure in a later journal rolls back the batch, earlier journals and audit-owned records. */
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
        long journalsBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Long.class);

        assertThrows(IllegalArgumentException.class, () -> accounting.postBalancedBatch(ADMIN, 1, request));

        assertEquals(journalsBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Long.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_posting_batch "
                + "WHERE entity_id = 1 AND source_reference = ?", Long.class, "SOURCE-" + token));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                + "WHERE entity_id = 1 AND source_reference IN (?, ?)", Long.class,
                "ITEM1-" + token, "ITEM2-" + token));
    }

    /** Requests reject repeated child sources before any batch record is persisted. */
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
        assertTrue(accounting.searchPostingBatches(VIEWER, 1, token, 0, 10).entries().isEmpty());
    }

    private PostingBatchRequest request(String token, List<JournalLineRequest> lines) {
        var journals = List.of(
                new JournalPostingRequest("J1-" + token, "BATCH-ITEM", "ITEM1-" + token,
                        "First journal", lines),
                new JournalPostingRequest("J2-" + token, "BATCH-ITEM", "ITEM2-" + token,
                        "Second journal", lines));
        return new PostingBatchRequest("B-" + token, "BATCH-TEST", "SOURCE-" + token,
                DATE, "Teaching batch", journals);
    }

    private List<JournalLineRequest> lines(long cash, long equity) {
        return List.of(
                new JournalLineRequest(cash, new BigDecimal("10.00"), BigDecimal.ZERO, null, "Cash"),
                new JournalLineRequest(equity, BigDecimal.ZERO, new BigDecimal("10.00"), null, "Equity"));
    }

    private long account(String code) {
        return accounting.createAccount(ADMIN, 1, code, "Batch test " + code,
                code.startsWith("A") ? AccountType.ASSET : AccountType.EQUITY, null);
    }

    private static String token() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }
}
