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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks that a closed-period reversal leaves the posted ledger unchanged. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_closed_period_reversal;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaReversalClosedPeriodTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** A reversal dated in a closed period must not create a partial journal or link. */
    @Test
    void rejectedClosedPeriodReversalLeavesOriginalPostedAndUnchanged() {
        platform.createFiscalPeriod(ADMIN, 1, "QA-FY30", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        long periodId = platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals("QA-FY30")).findFirst().orElseThrow().id();
        long cashId = account("1000");
        long revenueId = account("4000");
        long originalId = accounting.postBalanced(ADMIN, 1, "QA-ORIGINAL", "MANUAL",
                "QA-ORIGINAL-SOURCE", DATE, "Original posting",
                List.of(new JournalLineRequest(cashId, new BigDecimal("25.00"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(revenueId, BigDecimal.ZERO, new BigDecimal("25.00"),
                                null, "Revenue credit")));

        assertTrue(accounting.closePeriod(ADMIN, 1, periodId, "QA close").closed());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reverseJournal(ADMIN, 1, originalId, "QA-REVERSAL",
                        DATE.plusDays(1), "Closed period correction"));

        var original = accounting.journal(VIEWER, 1, originalId);
        assertEquals(JournalStatus.POSTED, original.status());
        assertNull(original.reversedById());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal "
                        + "WHERE entity_id = 1 AND source_type = 'REVERSAL' AND source_reference = ?",
                Integer.class, "JOURNAL-" + originalId));
        var cash = accounting.trialBalance(VIEWER, 1, DATE.plusDays(1)).stream()
                .filter(row -> row.accountId() == cashId).findFirst().orElseThrow();
        assertEquals(new BigDecimal("25.00"), cash.debitTotal());
        assertEquals(new BigDecimal("0.00"), cash.creditTotal());
    }

    private long account(String code) {
        return jdbc.queryForObject("SELECT id FROM accounting_account WHERE entity_id = 1 AND code = ?",
                Long.class, code);
    }
}