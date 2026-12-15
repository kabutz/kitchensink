// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Independently checks half-cent conversion rounding in a non-posting consolidation snapshot. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_consolidation_rounding;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaConsolidationRoundingTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;

    /** A half-cent conversion rounds up independently on both sides of a balanced source journal. */
    @Test
    @Transactional
    void foreignCurrencyHalfCentBalancesRoundUpAndRemainBalanced() {
        platform.createLegalEntity(ADMIN, "QA-GBP", "QA GBP Entity", "GBP");
        long subsidiaryId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-GBP")).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, subsidiaryId, "QA-FY30-GBP",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long cashId = accounting.createAccount(ADMIN, subsidiaryId, "QA-CASH", "QA Cash",
                AccountType.ASSET, null);
        long equityId = accounting.createAccount(ADMIN, subsidiaryId, "QA-EQUITY", "QA Equity",
                AccountType.EQUITY, null);
        accounting.postBalanced(ADMIN, subsidiaryId, "QA-FX-OPEN", "OPENING", "QA-FX-OPEN",
                DATE, "Half-cent source balance",
                List.of(new JournalLineRequest(cashId, new BigDecimal("0.01"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(equityId, BigDecimal.ZERO, new BigDecimal("0.01"),
                                null, "Equity credit")));

        long worksheetId = accounting.createConsolidationWorksheet(ADMIN, 1,
                List.of(1L, subsidiaryId), "EUR", DATE,
                Map.of(subsidiaryId, new BigDecimal("0.50000000")));
        var worksheet = accounting.consolidationWorksheet(VIEWER, 1, worksheetId);
        var cash = worksheet.rows().stream()
                .filter(row -> row.sourceEntityId() == subsidiaryId && row.accountCode().equals("QA-CASH"))
                .findFirst().orElse(null);
        var equity = worksheet.rows().stream()
                .filter(row -> row.sourceEntityId() == subsidiaryId && row.accountCode().equals("QA-EQUITY"))
                .findFirst().orElse(null);

        assertNotNull(cash);
        assertNotNull(equity);
        assertEquals(new BigDecimal("0.01"), cash.debit());
        assertEquals(new BigDecimal("0.01"), equity.credit());
        assertEquals(new BigDecimal("0.01"), worksheet.totalDebits());
        assertEquals(new BigDecimal("0.01"), worksheet.totalCredits());
    }
}