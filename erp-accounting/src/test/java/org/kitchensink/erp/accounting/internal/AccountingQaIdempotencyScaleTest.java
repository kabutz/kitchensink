// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independently checks stable-source retries with equivalent valid monetary scales. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_idempotency_scale;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaIdempotencyScaleTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** A replay with equivalent amount scales returns the posted journal without duplicating entries. */
    @Test
    @Transactional
    void equivalentAmountScalesRemainIdempotentAfterPosting() {
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("QA-FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "QA-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        long cashId = account("1000");
        long equityId = account("3000");
        long journalId = accounting.postBalanced(ADMIN, 1, "QA-SCALE-RETRY", "QA-RETRY",
                "QA-SCALE-RETRY", DATE, "Scale-equivalent retry",
                List.of(new JournalLineRequest(cashId, new BigDecimal("10.00"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(equityId, BigDecimal.ZERO, new BigDecimal("10.00"),
                                null, "Equity credit")));

        long replayedId = accounting.postBalanced(ADMIN, 1, "QA-SCALE-RETRY", "QA-RETRY",
                "QA-SCALE-RETRY", DATE, "Scale-equivalent retry",
                List.of(new JournalLineRequest(cashId, new BigDecimal("10.0"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(equityId, BigDecimal.ZERO, new BigDecimal("10"),
                                null, "Equity credit")));

        assertEquals(journalId, replayedId);
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, journalId).status());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                        + "WHERE entity_id = 1 AND source_type = 'QA-RETRY' AND source_reference = ?",
                Integer.class, "QA-SCALE-RETRY"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal_line "
                        + "WHERE entity_id = 1 AND journal_id = ?", Integer.class, journalId));
        assertEquals(new BigDecimal("10.00"), accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountId() == cashId).findFirst().orElseThrow().debitTotal());
        assertEquals(new BigDecimal("10.00"), accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountId() == equityId).findFirst().orElseThrow().creditTotal());
    }

    private long account(String code) {
        return jdbc.queryForObject("SELECT id FROM accounting_account WHERE entity_id = 1 AND code = ?",
                Long.class, code);
    }
}