// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Verifies same-currency transfer conservation and source-key retry behavior. */
@SpringBootTest(classes = TreasuryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:treasury_qa_same_currency;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration"
})
@Transactional
@Rollback
class TreasuryQaSameCurrencyTransferTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate TRANSFER_DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private TreasuryService treasury;
    @Autowired private AccountingService accounting;
    @Autowired private JdbcTemplate jdbc;

    private long fromBankAccountId;
    private long toBankAccountId;
    private String suffix;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        fromBankAccountId = treasury.createBankAccount(ADMIN, 1, "QA-EUR-FROM-" + suffix,
                "QA EUR source " + suffix, "EUR", "SIM-QA-EUR-FROM-" + suffix);
        toBankAccountId = treasury.createBankAccount(ADMIN, 1, "QA-EUR-TO-" + suffix,
                "QA EUR destination " + suffix, "EUR", "SIM-QA-EUR-TO-" + suffix);
        jdbc.update("UPDATE treasury_bank_account SET book_balance = ? WHERE entity_id = 1 AND id = ?",
                new BigDecimal("125.40"), fromBankAccountId);
        jdbc.update("UPDATE treasury_bank_account SET book_balance = ? WHERE entity_id = 1 AND id = ?",
                new BigDecimal("40.10"), toBankAccountId);
    }

    @Test
    void sameCurrencyTransferConservesBalancesAcrossIdenticalAndConflictingRetries() {
        var ledgerBefore = accounting.trialBalance(VIEWER, 1, TRANSFER_DATE);
        String reference = "QA-SAME-CURRENCY-" + suffix;
        String sourceKey = "QA-SAME-CURRENCY-KEY-" + suffix;
        long transferId = treasury.createTransfer(ADMIN, 1, reference, sourceKey,
                fromBankAccountId, toBankAccountId, new BigDecimal("25.25"), new BigDecimal("25.25"),
                new BigDecimal("25.25"), new BigDecimal("25.25"), TRANSFER_DATE);

        assertEquals(transferId, treasury.createTransfer(ADMIN, 1, reference, sourceKey,
                fromBankAccountId, toBankAccountId, new BigDecimal("25.25"), new BigDecimal("25.25"),
                new BigDecimal("25.25"), new BigDecimal("25.25"), TRANSFER_DATE));
        assertThrows(IllegalArgumentException.class, () -> treasury.createTransfer(ADMIN, 1,
                reference, sourceKey, fromBankAccountId, toBankAccountId,
                new BigDecimal("25.26"), new BigDecimal("25.26"),
                new BigDecimal("25.26"), new BigDecimal("25.26"), TRANSFER_DATE));

        var from = treasury.bankAccount(VIEWER, 1, fromBankAccountId);
        var to = treasury.bankAccount(VIEWER, 1, toBankAccountId);
        assertEquals(new BigDecimal("100.15"), from.bookBalance());
        assertEquals(new BigDecimal("65.35"), to.bookBalance());
        assertEquals(new BigDecimal("165.50"), from.bookBalance().add(to.bookBalance()));
        assertEquals(ledgerBefore, accounting.trialBalance(VIEWER, 1, TRANSFER_DATE));
        assertNull(treasury.transfer(VIEWER, 1, transferId).fxJournalId());
    }
}
