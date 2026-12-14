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
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks entity ownership at the public accounting boundary. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_qa_entity_isolation;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingQaEntityIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired AccountingService accounting;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** A balanced entry mixing entity accounts is rejected without persisting any journal rows. */
    @Test
    void journalCannotUseAnotherEntityAccount() {
        platform.createLegalEntity(ADMIN, "QA-ACCT-OTHER", "Accounting QA other books", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QA-ACCT-OTHER"))
                .findFirst().orElseThrow().id();
        long foreignAccount = accounting.createAccount(ADMIN, otherEntity, "QA-CASH", "Other entity cash",
                AccountType.ASSET, null);
        long localAccount = accounting.accounts(ADMIN, 1, true).stream()
                .filter(account -> account.code().equals("1000"))
                .findFirst().orElseThrow().id();

        int journalCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class);
        int lineCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_line WHERE entity_id = 1", Integer.class);

        IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                () -> accounting.createDraft(ADMIN, 1, "QA-MIXED-ENTITY", "MANUAL", "QA-MIXED-ENTITY",
                        DATE, "Mixed entity journal", List.of(
                                new JournalLineRequest(localAccount, new BigDecimal("12.00"), BigDecimal.ZERO,
                                        null, "Local cash"),
                                new JournalLineRequest(foreignAccount, BigDecimal.ZERO, new BigDecimal("12.00"),
                                        null, "Foreign cash"))));

        assertTrue(rejected.getMessage().contains("not found in this entity"));
        assertEquals(journalCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));
        assertEquals(lineCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_line WHERE entity_id = 1", Integer.class));
        assertTrue(accounting.accounts(ADMIN, otherEntity, true).stream()
                .anyMatch(account -> account.id() == foreignAccount));
        assertFalse(accounting.accounts(ADMIN, 1, true).stream()
                .anyMatch(account -> account.id() == foreignAccount));
    }
}