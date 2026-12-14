// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independently checks that account deactivation does not strand a posted journal without reversal. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_reversal_inactive_account;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaReversalInactiveAccountTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;

    /** A historical posting can still be exactly reversed after its account leaves the active chart. */
    @Test
    @Transactional
    void postedJournalRemainsReversibleAfterItsAccountIsDeactivated() {
        platform.createFiscalPeriod(ADMIN, 1, "QA-FY30", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        long cash = accounting.createAccount(ADMIN, 1, "QA-REV-CASH", "QA reversal cash",
                AccountType.ASSET, null);
        long equity = accounting.createAccount(ADMIN, 1, "QA-REV-EQUITY", "QA reversal equity",
                AccountType.EQUITY, null);
        long original = accounting.postBalanced(ADMIN, 1, "QA-REV-ORIGINAL", "MANUAL",
                "QA-REV-ORIGINAL", DATE, "Original posting", List.of(
                        new JournalLineRequest(cash, new BigDecimal("42.00"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(equity, BigDecimal.ZERO, new BigDecimal("42.00"),
                                null, "Equity credit")));
        accounting.setAccountActive(ADMIN, 1, cash, false);

        long reversal = assertDoesNotThrow(() -> accounting.reverseJournal(ADMIN, 1, original,
                "QA-REV-CORRECTION", DATE.plusDays(1), "Correct historical posting"),
                "A posted journal must remain reversible after account deactivation.");

        var reversed = accounting.journal(VIEWER, 1, reversal);
        assertEquals(JournalStatus.REVERSED, accounting.journal(VIEWER, 1, original).status());
        assertEquals(original, reversed.reversalOfId());
        assertEquals(new BigDecimal("42.00"), reversed.lines().getFirst().credit());
        var cashBalance = accounting.trialBalance(VIEWER, 1, DATE.plusDays(1)).stream()
                .filter(row -> row.accountId() == cash).findFirst().orElseThrow();
        assertEquals(new BigDecimal("0.00"), cashBalance.debitBalance());
        assertEquals(new BigDecimal("0.00"), cashBalance.creditBalance());
    }
}