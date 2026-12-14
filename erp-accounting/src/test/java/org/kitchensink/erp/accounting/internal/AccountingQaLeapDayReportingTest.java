// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independently checks leap-day inclusion in historical accounting reports. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_leap_day_reporting;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaLeapDayReportingTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate FEBRUARY_28 = LocalDate.of(2032, 2, 28);
    private static final LocalDate LEAP_DAY = LocalDate.of(2032, 2, 29);
    private static final LocalDate MARCH_1 = LocalDate.of(2032, 3, 1);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** Reports include the requested date, including February 29, but exclude later postings. */
    @Test
    @Transactional
    void trialBalanceAndProfitAndLossUseInclusiveLeapDayBounds() {
        platform.createFiscalPeriod(ADMIN, 1, "QA-FY32", LocalDate.of(2032, 1, 1),
                LocalDate.of(2032, 12, 31));
        long cash = account("1000");
        long revenue = account("4000");
        long expense = account("6000");

        post("QA-FEB-28", FEBRUARY_28, cash, "50.00", revenue, "50.00");
        post("QA-LEAP-DAY", LEAP_DAY, expense, "20.00", cash, "20.00");
        post("QA-MAR-1", MARCH_1, cash, "30.00", revenue, "30.00");

        assertCashBalance(FEBRUARY_28, "50.00", "0.00");
        assertCashBalance(LEAP_DAY, "50.00", "20.00");
        assertCashBalance(MARCH_1, "80.00", "20.00");

        var leapDayStatement = accounting.profitAndLoss(VIEWER, 1, LEAP_DAY, LEAP_DAY);
        assertEquals(new BigDecimal("-20.00"), leapDayStatement.total());
        assertEquals(new BigDecimal("-20.00"), leapDayStatement.rows().stream()
                .filter(row -> row.accountCode().equals("6000")).findFirst().orElseThrow().amount());
    }

    private void post(String reference, LocalDate date, long debitAccount, String debit,
                      long creditAccount, String credit) {
        accounting.postBalanced(ADMIN, 1, reference, "QA-LEAP-REPORT", reference, date,
                "Leap-year report boundary", List.of(
                        new JournalLineRequest(debitAccount, new BigDecimal(debit), BigDecimal.ZERO,
                                null, "Debit"),
                        new JournalLineRequest(creditAccount, BigDecimal.ZERO, new BigDecimal(credit),
                                null, "Credit")));
    }

    private void assertCashBalance(LocalDate asOf, String debit, String credit) {
        var cashBalance = accounting.trialBalance(VIEWER, 1, asOf).stream()
                .filter(row -> row.accountId() == account("1000")).findFirst().orElseThrow();
        assertEquals(new BigDecimal(debit), cashBalance.debitTotal());
        assertEquals(new BigDecimal(credit), cashBalance.creditTotal());
    }

    private long account(String code) {
        return jdbc.queryForObject("SELECT id FROM accounting_account WHERE entity_id = 1 AND code = ?",
                Long.class, code);
    }
}