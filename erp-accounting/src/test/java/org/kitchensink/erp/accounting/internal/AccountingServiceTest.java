// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.Granularity;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalReversalLink;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.PeriodAmount;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises journal, report, close and recurring workflows against Flyway and H2. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AccountingServiceTest {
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

    /** Seeded role mappings resolve without hard-coded IDs and reject type mismatches. */
    @Test
    @Transactional
    void accountMappingsResolveRolesWithoutHardCodedIds() {
        assertEquals("1100", accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_RECEIVABLE).code());
        assertEquals("4000", accounting.requireMappedAccount(VIEWER, 1, AccountRole.REVENUE).code());
        assertEquals(10, accounting.accountMappings(VIEWER, 1).size());
        long revenue = account("4000");
        assertThrows(IllegalArgumentException.class,
                () -> accounting.mapAccount(ADMIN, 1, AccountRole.CASH, revenue));
        assertThrows(SecurityException.class,
                () -> accounting.mapAccount(VIEWER, 1, AccountRole.CASH, account("1000")));
        accounting.mapAccount(ADMIN, 1, AccountRole.CASH, account("1000"));
        assertEquals("1000", accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).code());
        accounting.mapAccount(ADMIN, 1, AccountRole.ACCOUNTS_PAYABLE, account("2000"));
        assertEquals("2000", accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_PAYABLE).code());
        accounting.mapAccount(ADMIN, 1, AccountRole.REVENUE, revenue);
        assertEquals("4000", accounting.requireMappedAccount(VIEWER, 1, AccountRole.REVENUE).code());
        accounting.clearAccountMapping(ADMIN, 1, AccountRole.EXPENSE);
        assertThrows(IllegalArgumentException.class,
                () -> accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.clearAccountMapping(ADMIN, 1, AccountRole.EXPENSE));
        long expense = accounting.createAccount(ADMIN, 1, "MAP-EXP", "Mapped expense",
                AccountType.EXPENSE, null);
        accounting.mapAccount(ADMIN, 1, AccountRole.EXPENSE, expense);
        assertEquals("MAP-EXP", accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE).code());
        accounting.setAccountActive(ADMIN, 1, expense, false);
        assertThrows(IllegalArgumentException.class,
                () -> accounting.requireMappedAccount(VIEWER, 1, AccountRole.EXPENSE));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.mapAccount(ADMIN, 1, AccountRole.EXPENSE, expense));
    }

    /** Keeps new payroll and reimbursement roles unmapped until explicit typed configuration. */
    @Test
    @Transactional
    void payrollAndReimbursementRolesRequireExplicitTypedMappings() {
        List<AccountRole> roles = List.of(AccountRole.PAYROLL_EXPENSE,
                AccountRole.ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE,
                AccountRole.NET_PAYROLL_PAYABLE, AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE,
                AccountRole.EMPLOYEE_REIMBURSEMENT_PAYABLE);
        List<AccountType> types = List.of(AccountType.EXPENSE, AccountType.LIABILITY,
                AccountType.LIABILITY, AccountType.EXPENSE, AccountType.LIABILITY);
        List<String> accountCodes = List.of("6100", "2300", "2310", "6110", "2320");
        assertEquals(10, accounting.accountMappings(VIEWER, 1).size());

        for (int i = 0; i < roles.size(); i++) {
            AccountRole role = roles.get(i);
            AccountType expectedType = types.get(i);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.requireMappedAccount(VIEWER, 1, role));
            long wrongTypeAccount = accounting.createAccount(ADMIN, 1, "ROLE-WRONG-" + i,
                    "Wrong type for " + role, expectedType == AccountType.EXPENSE
                            ? AccountType.LIABILITY : AccountType.EXPENSE, null);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.mapAccount(ADMIN, 1, role, wrongTypeAccount));

            long accountId = account(accountCodes.get(i));
            accounting.mapAccount(ADMIN, 1, role, accountId);
            var mapped = accounting.requireMappedAccount(VIEWER, 1, role);
            assertEquals(accountId, mapped.id());
            assertEquals(expectedType, mapped.type());
        }
        assertEquals(15, accounting.accountMappings(VIEWER, 1).size());

        accounting.clearAccountMapping(ADMIN, 1, AccountRole.NET_PAYROLL_PAYABLE);
        assertThrows(IllegalArgumentException.class,
                () -> accounting.requireMappedAccount(VIEWER, 1, AccountRole.NET_PAYROLL_PAYABLE));
        long payrollExpense = account("6100");
        accounting.setAccountActive(ADMIN, 1, payrollExpense, false);
        assertThrows(IllegalArgumentException.class,
                () -> accounting.requireMappedAccount(VIEWER, 1, AccountRole.PAYROLL_EXPENSE));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.mapAccount(ADMIN, 1, AccountRole.PAYROLL_EXPENSE, payrollExpense));

        platform.createLegalEntity(ADMIN, "ROLE-MAP-OTHER", "Role mapping other entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("ROLE-MAP-OTHER")).findFirst().orElseThrow().id();
        long foreignExpense = accounting.createAccount(ADMIN, otherEntity, "ROLE-FOREIGN",
                "Foreign payroll expense", AccountType.EXPENSE, null);
        assertThrows(IllegalArgumentException.class,
                () -> accounting.mapAccount(ADMIN, 1, AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE,
                        foreignExpense));
        assertEquals(account("6110"), accounting.requireMappedAccount(VIEWER, 1,
                AccountRole.EMPLOYEE_REIMBURSEMENT_EXPENSE).id());
    }

    /** Keeps production roles unmapped until explicitly configured to the required account types. */
    @Test
    @Transactional
    void productionRolesRequireExplicitTypedMappings() {
        List<AccountRole> roles = List.of(AccountRole.WORK_IN_PROGRESS, AccountRole.PRODUCTION_SCRAP_EXPENSE);
        List<AccountType> expectedTypes = List.of(AccountType.ASSET, AccountType.EXPENSE);
        assertEquals(10, accounting.accountMappings(VIEWER, 1).size());

        for (int i = 0; i < roles.size(); i++) {
            AccountRole role = roles.get(i);
            AccountType expectedType = expectedTypes.get(i);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.requireMappedAccount(VIEWER, 1, role));

            long wrongTypeAccount = accounting.createAccount(ADMIN, 1, "PROD-ROLE-WRONG-" + i,
                    "Wrong type for " + role, expectedType == AccountType.ASSET
                            ? AccountType.EXPENSE : AccountType.ASSET, null);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.mapAccount(ADMIN, 1, role, wrongTypeAccount));
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.requireMappedAccount(VIEWER, 1, role));

            long accountId = accounting.createAccount(ADMIN, 1, "PROD-ROLE-" + i,
                    "Configured account for " + role, expectedType, null);
            accounting.mapAccount(ADMIN, 1, role, accountId);
            var mapped = accounting.requireMappedAccount(VIEWER, 1, role);
            assertEquals(accountId, mapped.id());
            assertEquals(expectedType, mapped.type());
        }
        assertEquals(12, accounting.accountMappings(VIEWER, 1).size());
    }

    /** Resolves each fixed-asset role from the selected entity chart and rejects invalid mappings. */
    @Test
    @Transactional
    void fixedAssetRolesRequireEntityScopedTypedMappings() {
        List<String> roleNames = List.of("FIXED_ASSET_COST", "ACCUMULATED_DEPRECIATION",
                "DEPRECIATION_EXPENSE", "ACCUMULATED_IMPAIRMENT", "IMPAIRMENT_LOSS",
                "ASSET_DISPOSAL_CLEARING", "ASSET_DISPOSAL_GAIN", "ASSET_DISPOSAL_LOSS");
        List<AccountType> expectedTypes = List.of(AccountType.ASSET, AccountType.ASSET,
                AccountType.EXPENSE, AccountType.ASSET, AccountType.EXPENSE, AccountType.ASSET,
                AccountType.REVENUE, AccountType.EXPENSE);

        platform.createLegalEntity(ADMIN, "ASSET-ROLE-OTHER", "Asset role mapping entity", "USD");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("ASSET-ROLE-OTHER")).findFirst().orElseThrow().id();
        assertEquals(0, accounting.accountMappings(VIEWER, otherEntityId).size());

        for (int i = 0; i < roleNames.size(); i++) {
            AccountRole role = AccountRole.valueOf(roleNames.get(i));
            AccountType expectedType = expectedTypes.get(i);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.requireMappedAccount(VIEWER, 1, role));
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.requireMappedAccount(VIEWER, otherEntityId, role));

            long firstEntityAccount = accounting.createAccount(ADMIN, 1, "ASSET-1-" + i,
                    "Entity one " + role, expectedType, null);
            long secondEntityAccount = accounting.createAccount(ADMIN, otherEntityId, "ASSET-2-" + i,
                    "Entity two " + role, expectedType, null);
            AccountType wrongType = expectedType == AccountType.ASSET ? AccountType.LIABILITY : AccountType.ASSET;
            long wrongTypeAccount = accounting.createAccount(ADMIN, 1, "ASSET-W-" + i,
                    "Wrong type " + role, wrongType, null);

            assertThrows(IllegalArgumentException.class,
                    () -> accounting.mapAccount(ADMIN, 1, role, wrongTypeAccount));
            assertThrows(SecurityException.class,
                    () -> accounting.mapAccount(VIEWER, 1, role, firstEntityAccount));
            accounting.mapAccount(ADMIN, 1, role, firstEntityAccount);
            accounting.mapAccount(ADMIN, otherEntityId, role, secondEntityAccount);

            assertEquals(firstEntityAccount, accounting.requireMappedAccount(VIEWER, 1, role).id());
            assertEquals(secondEntityAccount, accounting.requireMappedAccount(VIEWER, otherEntityId, role).id());
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.mapAccount(ADMIN, 1, role, secondEntityAccount));
            assertEquals(firstEntityAccount, accounting.requireMappedAccount(VIEWER, 1, role).id());

            accounting.setAccountActive(ADMIN, 1, firstEntityAccount, false);
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.requireMappedAccount(VIEWER, 1, role));
            assertThrows(IllegalArgumentException.class,
                    () -> accounting.mapAccount(ADMIN, 1, role, firstEntityAccount));
        }

        assertEquals(18, accounting.accountMappings(VIEWER, 1).size());
        assertEquals(8, accounting.accountMappings(VIEWER, otherEntityId).size());
    }

    /** Inactive accounts remain usable historically but cannot become new parent accounts. */
    @Test
    @Transactional
    void inactiveAccountCannotBecomeParent() {
        assertThrows(IllegalArgumentException.class, () -> accounting.createAccount(ADMIN, 1,
                "NO-ACCOUNT-TYPE", "Missing type", null, null));
        assertThrows(IllegalArgumentException.class, () -> accounting.createAccount(ADMIN, 1,
                null, "Missing code", AccountType.ASSET, null));
        assertThrows(IllegalArgumentException.class, () -> accounting.createAccount(ADMIN, 1,
                "NULL-NAME", null, AccountType.ASSET, null));
        assertThrows(IllegalArgumentException.class, () -> accounting.createAccount(ADMIN, 1,
                "EMPTY-NAME", "   ", AccountType.ASSET, null));
        assertThrows(IllegalArgumentException.class, () -> accounting.createAccount(ADMIN, 1,
                "LONG-NAME", "x".repeat(121), AccountType.ASSET, null));
        long activeParent = accounting.createAccount(ADMIN, 1, "ACTIVE-PARENT", "Active parent",
                AccountType.ASSET, null);
        long child = accounting.createAccount(ADMIN, 1, "ACTIVE-CHILD", "Valid child",
                AccountType.ASSET, activeParent);
        accounting.setAccountActive(ADMIN, 1, activeParent, true);
        assertEquals(activeParent, jdbc.queryForObject("SELECT parent_id FROM accounting_account "
                + "WHERE entity_id = 1 AND id = ?", Long.class, child));
        long parent = accounting.createAccount(ADMIN, 1, "INACTIVE-PARENT", "Inactive parent",
                AccountType.ASSET, null);
        accounting.setAccountActive(ADMIN, 1, parent, false);
        accounting.setAccountActive(ADMIN, 1, parent, false);

        assertThrows(IllegalArgumentException.class, () -> accounting.createAccount(ADMIN, 1,
                "INACTIVE-CHILD", "Invalid child", AccountType.ASSET, parent));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account "
                + "WHERE entity_id = 1 AND code = 'INACTIVE-CHILD'", Integer.class));
    }

    /** Checks balanced validation, idempotent posting, immutable lifecycle and exact reversal. */
    @Test
    @Transactional
    void journalPostingIdempotencyReversalAndHistory() {
        long cash = account("1000");
        long revenue = account("4000");
        var lines = List.of(line(cash, "125.00", "0", "Receipt"),
                line(revenue, "0", "125.00", "Sale"));
        long id = accounting.postBalanced(ADMIN, 1, "SALE-1", "SALES", "ORDER-1",
                DATE, "Sale receipt", lines);
        assertEquals(id, accounting.postBalanced(ADMIN, 1, "SALE-1", "SALES", "ORDER-1",
                DATE, "Sale receipt", lines));
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, id).status());
        assertEquals(2, accounting.journalHistory(VIEWER, 1, id).size());
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "OTHER", "SALES", "ORDER-1", DATE, "Different", lines));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE.plusDays(1), "Sale receipt", lines));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Different description", lines));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt", null));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt", List.of(lines.getFirst())));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt",
                java.util.Arrays.asList(null, lines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt",
                List.of(line(revenue, "125.00", "0", "Receipt"), lines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt",
                List.of(line(cash, "124.00", "0", "Receipt"), line(revenue, "0", "124.00", "Sale"))));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt",
                List.of(line(cash, "125.00", "0", "Changed memo"), lines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt",
                List.of(lines.getFirst(), line(revenue, "0", "124.00", "Sale"))));
        long firstCenter = accounting.createCostCenter(ADMIN, 1, "RETRY-CC-1", "Retry dimension one");
        long secondCenter = accounting.createCostCenter(ADMIN, 1, "RETRY-CC-2", "Retry dimension two");
        long dimensionalExpense = account("6000");
        long dimensionalEquity = account("3000");
        var withDimension = List.of(new JournalLineRequest(dimensionalExpense, new BigDecimal("125.00"),
                BigDecimal.ZERO, firstCenter, "Expense"),
                new JournalLineRequest(dimensionalEquity, BigDecimal.ZERO, new BigDecimal("125.00"), null,
                        "Equity"));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt", withDimension));
        accounting.postBalanced(ADMIN, 1, "SALE-2", "SALES", "ORDER-2", DATE,
                "Dimensioned receipt", withDimension);
        var differentCenter = List.of(new JournalLineRequest(dimensionalExpense, new BigDecimal("125.00"),
                BigDecimal.ZERO, secondCenter, "Expense"),
                new JournalLineRequest(dimensionalEquity, BigDecimal.ZERO, new BigDecimal("125.00"), null,
                        "Equity"));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-2", "SALES", "ORDER-2", DATE, "Dimensioned receipt", differentCenter));
        var missingAmount = List.of(new JournalLineRequest(cash, null, BigDecimal.ZERO, null, "Receipt"),
                lines.get(1));
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "SALE-1", "SALES", "ORDER-1", DATE, "Sale receipt", missingAmount));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "UNBALANCED", "MANUAL", "UNBALANCED", DATE, "Bad",
                List.of(line(cash, "10.00", "0", ""), line(revenue, "0", "9.00", ""))));
        long journalCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1",
                Long.class);
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "OVERPRECISION", "MANUAL", "OVERPRECISION", DATE, "Bad scale",
                List.of(line(cash, "1.001", "0", ""), line(revenue, "0", "1.001", ""))));
        assertEquals(journalCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Long.class));
        assertThrows(IllegalArgumentException.class, () -> accounting.cancelDraft(ADMIN, 1, id, "No"));
        assertThrows(IllegalArgumentException.class, () -> accounting.postDraft(ADMIN, 1, id));

        long reversalId = accounting.reverseJournal(ADMIN, 1, id, "REV-1", DATE.plusDays(1), "Correction");
        assertEquals(reversalId, accounting.reverseJournal(ADMIN, 1, id, "REV-1", DATE.plusDays(1), "Correction"));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reverseJournal(ADMIN, 1, id, "OTHER-REV", DATE.plusDays(1), "Correction"));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reverseJournal(ADMIN, 1, id, "REV-1", DATE.plusDays(2), "Correction"));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reverseJournal(ADMIN, 1, id, "REV-1", DATE.plusDays(1), "Different reason"));
        assertEquals(id, accounting.postBalanced(ADMIN, 1, "SALE-1", "SALES", "ORDER-1",
                DATE, "Sale receipt", lines));
        assertEquals(JournalStatus.REVERSED, accounting.journal(VIEWER, 1, id).status());
        assertEquals(id, accounting.journal(VIEWER, 1, reversalId).reversalOfId());
        assertEquals(new BigDecimal("125.00"), accounting.journal(VIEWER, 1, reversalId).lines().getFirst().credit());
        assertEquals(new BigDecimal("0.00"), row("1000", DATE.plusDays(1)).debitBalance());
        assertEquals(new BigDecimal("0.00"), row("4000", DATE.plusDays(1)).creditBalance());
        assertEquals(3, accounting.journalHistory(VIEWER, 1, id).size());
    }

    /** Reads multiple source journals and their reversals through one bounded entity-scoped contract. */
    @Test
    @Transactional
    void journalsWithReversalsReadsBatchAndRejectsInvalidIdentifiers() {
        long cash = account("1000");
        long revenue = account("4000");
        List<JournalLineRequest> lines = List.of(
                new JournalLineRequest(cash, new BigDecimal("25.00"), BigDecimal.ZERO, null, "Cash debit"),
                new JournalLineRequest(revenue, BigDecimal.ZERO, new BigDecimal("25.00"), null, "Revenue credit"));
        long reversedSourceId = accounting.postBalanced(ADMIN, 1, "BULK-SOURCE-1", "CUSTOMER-INVOICE",
                "BULK-INVOICE-1", DATE, "Bulk source invoice", lines);
        long postedSourceId = accounting.postBalanced(ADMIN, 1, "BULK-SOURCE-2", "CUSTOMER-INVOICE",
                "BULK-INVOICE-2", DATE, "Bulk source invoice", lines);
        long reversalId = accounting.reverseJournal(ADMIN, 1, reversedSourceId, "BULK-REVERSAL",
                DATE.plusDays(2), "Bulk source reversal");

        List<JournalEntry> journals = accounting.journalsWithReversals(VIEWER, 1,
                List.of(reversedSourceId, postedSourceId));
        assertEquals(List.of(reversedSourceId, postedSourceId, reversalId),
                journals.stream().map(JournalEntry::id).toList());
        JournalEntry reversedSource = journals.getFirst();
        JournalEntry reversal = journals.getLast();
        assertEquals(JournalStatus.REVERSED, reversedSource.status());
        assertEquals(reversalId, reversedSource.reversedById());
        assertEquals(reversedSourceId, reversal.reversalOfId());
        assertEquals(DATE.plusDays(2), reversal.journalDate());
        assertEquals(2, reversal.lines().size());

        assertTrue(accounting.journalsWithReversals(VIEWER, 1, List.of()).isEmpty());
        assertTrue(accounting.journalsWithReversals(VIEWER, 1, List.of(Long.MAX_VALUE)).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.journalsWithReversals(VIEWER, 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.journalsWithReversals(VIEWER, 1, List.of(reversedSourceId, reversedSourceId)));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.journalsWithReversals(VIEWER, 1, List.of(0L)));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.journalsWithReversals(VIEWER, 1, java.util.Collections.nCopies(101, 1L)));

        long laterSourceId = accounting.postBalanced(ADMIN, 1, "BULK-SOURCE-3", "CUSTOMER-INVOICE",
                "BULK-INVOICE-3", DATE, "Later bulk source invoice", lines);
        long laterReversalId = accounting.reverseJournal(ADMIN, 1, laterSourceId, "BULK-REVERSAL-LATER",
                DATE.plusDays(3), "Later bulk source reversal");
        var firstLinkPage = accounting.searchReversalLinks(VIEWER, 1, DATE.plusDays(2), DATE.plusDays(3),
                List.of("CUSTOMER-INVOICE"), 0, 1);
        assertEquals(laterReversalId, firstLinkPage.entries().getFirst().reversalJournalId());
        assertEquals(laterSourceId, firstLinkPage.entries().getFirst().reversalOfJournalId());
        assertEquals(laterSourceId, firstLinkPage.entries().getFirst().reversedBySourceJournalId());
        assertTrue(firstLinkPage.hasNext());
        var secondLinkPage = accounting.searchReversalLinks(VIEWER, 1, DATE.plusDays(2), DATE.plusDays(3),
                List.of("CUSTOMER-INVOICE"), 1, 1);
        assertEquals(reversalId, secondLinkPage.entries().getFirst().reversalJournalId());
        assertFalse(secondLinkPage.hasNext());

        String otherEntityCode = "ACCT-REV-LINK-ISO";
        platform.createLegalEntity(ADMIN, otherEntityCode, "Reversal link isolation", "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, otherEntityCode);
        platform.createFiscalPeriod(ADMIN, otherEntityId, "FY30-REV-LINK",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long otherCash = accounting.createAccount(ADMIN, otherEntityId, "1000", "Cash", AccountType.ASSET, null);
        long otherRevenue = accounting.createAccount(ADMIN, otherEntityId, "4000", "Revenue",
                AccountType.REVENUE, null);
        long otherSourceId = accounting.postBalanced(ADMIN, otherEntityId, "ISO-SOURCE", "CUSTOMER-INVOICE",
                "ISO-INVOICE", DATE, "Isolated source invoice", List.of(
                        new JournalLineRequest(otherCash, new BigDecimal("25.00"), BigDecimal.ZERO,
                                null, "Cash debit"),
                        new JournalLineRequest(otherRevenue, BigDecimal.ZERO, new BigDecimal("25.00"),
                                null, "Revenue credit")));
        long otherReversalId = accounting.reverseJournal(ADMIN, otherEntityId, otherSourceId, "ISO-REVERSAL",
                DATE.plusDays(1), "Isolated source reversal");
        var otherEntityLinks = accounting.searchReversalLinks(VIEWER, otherEntityId,
                DATE.plusDays(1), DATE.plusDays(1), List.of("CUSTOMER-INVOICE"), 0, 10);
        assertEquals(List.of(otherReversalId), otherEntityLinks.entries().stream()
                .map(JournalReversalLink::reversalJournalId).toList());
        assertTrue(accounting.searchReversalLinks(VIEWER, 1, DATE.plusDays(1), DATE.plusDays(1),
                List.of("CUSTOMER-INVOICE"), 0, 10).entries().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> accounting.searchReversalLinks(VIEWER, 1,
                DATE.plusDays(3), DATE.plusDays(2), List.of("CUSTOMER-INVOICE"), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> accounting.searchReversalLinks(VIEWER, 1,
                DATE, DATE, List.of("CUSTOMER-INVOICE", "CUSTOMER-INVOICE"), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> accounting.searchReversalLinks(VIEWER, 1,
                DATE, DATE, List.of("CUSTOMER-INVOICE"), -1, 10));
        assertThrows(IllegalArgumentException.class, () -> accounting.searchReversalLinks(VIEWER, 1,
                DATE, DATE, List.of("CUSTOMER-INVOICE"), 0, 101));
    }

    /** Accepts the largest DECIMAL(19,2) journal amount and rejects the first overflow atomically. */
    @Test
    @Transactional
    void journalAmountsRespectMaximumDecimalPrecision() {
        long cash = account("1000");
        long equity = account("3000");
        BigDecimal maximum = new BigDecimal("99999999999999999.99");
        long journalId = accounting.createDraft(ADMIN, 1, "MAX-AMOUNT", "MANUAL", "MAX-AMOUNT",
                DATE, "Maximum supported amount", List.of(
                        new JournalLineRequest(cash, maximum, BigDecimal.ZERO, null, "Cash"),
                        new JournalLineRequest(equity, BigDecimal.ZERO, maximum, null, "Equity")));

        var storedLines = accounting.journal(VIEWER, 1, journalId).lines();
        assertEquals(maximum, storedLines.getFirst().debit());
        assertEquals(maximum, storedLines.getLast().credit());

        long journalCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Long.class);
        BigDecimal overflow = new BigDecimal("100000000000000000.00");
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "AMOUNT-OVERFLOW", "MANUAL", "AMOUNT-OVERFLOW", DATE, "Out-of-range amount", List.of(
                        new JournalLineRequest(cash, overflow, BigDecimal.ZERO, null, "Cash"),
                        new JournalLineRequest(equity, BigDecimal.ZERO, overflow, null, "Equity"))));
        assertEquals(journalCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Long.class));
    }

    /** Rejects malformed draft headers and line values before any journal can be persisted. */
    @Test
    @Transactional
    void draftJournalRejectsInvalidHeadersAndLineStates() {
        long cash = account("1000");
        long equity = account("3000");
        var validLines = List.of(line(cash, "1.00", "0", "Cash"), line(equity, "0", "1.00", "Equity"));
        long journalCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1",
                Long.class);

        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "BAD REFERENCE", "MANUAL", "BAD-REFERENCE", DATE, "Invalid reference", validLines));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "NULL-DATE", "MANUAL", "NULL-DATE", null, "Missing date", validLines));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "NULL-LINES", "MANUAL", "NULL-LINES", DATE, "Missing lines", null));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "ONE-LINE", "MANUAL", "ONE-LINE", DATE, "One line", List.of(validLines.getFirst())));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "NULL-LINE", "MANUAL", "NULL-LINE", DATE, "Null line",
                java.util.Arrays.asList(validLines.getFirst(), null)));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "NULL-AMOUNT", "MANUAL", "NULL-AMOUNT", DATE, "Null amount",
                List.of(new JournalLineRequest(cash, null, BigDecimal.ZERO, null, "Cash"), validLines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "NEGATIVE-AMOUNT", "MANUAL", "NEGATIVE-AMOUNT", DATE, "Negative amount",
                List.of(new JournalLineRequest(cash, new BigDecimal("-1.00"), BigDecimal.ZERO, null, "Cash"),
                        validLines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "ZERO-SIDES", "MANUAL", "ZERO-SIDES", DATE, "Zero sides",
                List.of(new JournalLineRequest(cash, BigDecimal.ZERO, BigDecimal.ZERO, null, "Cash"),
                        validLines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "TWO-SIDES", "MANUAL", "TWO-SIDES", DATE, "Two positive sides",
                List.of(new JournalLineRequest(cash, BigDecimal.ONE, BigDecimal.ONE, null, "Cash"),
                        validLines.getLast())));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "LONG-MEMO", "MANUAL", "LONG-MEMO", DATE, "Long memo",
                List.of(new JournalLineRequest(cash, BigDecimal.ONE, BigDecimal.ZERO, null, "x".repeat(241)),
                        new JournalLineRequest(equity, BigDecimal.ZERO, BigDecimal.ONE, null, "Equity"))));
        long inactive = accounting.createAccount(ADMIN, 1, "INACTIVE-JOURNAL", "Inactive journal account",
                AccountType.EXPENSE, null);
        accounting.setAccountActive(ADMIN, 1, inactive, false);
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "INACTIVE-ACCOUNT", "MANUAL", "INACTIVE-ACCOUNT", DATE, "Inactive account",
                List.of(line(inactive, "1.00", "0", "Expense"), line(equity, "0", "1.00", "Equity"))));
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "MISSING-CENTER", "MANUAL", "MISSING-CENTER", DATE, "Missing dimension",
                List.of(new JournalLineRequest(cash, BigDecimal.ONE, BigDecimal.ZERO, Long.MAX_VALUE, "Cash"),
                        new JournalLineRequest(equity, BigDecimal.ZERO, BigDecimal.ONE, null, "Equity"))));
        assertEquals(journalCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Long.class));
    }

    /** A balanced posting retry completes an identical draft source rather than duplicating it. */
    @Test
    @Transactional
    void balancedPostingCompletesMatchingDraft() {
        long cash = account("1000");
        long equity = account("3000");
        var lines = List.of(new JournalLineRequest(cash, BigDecimal.ONE, BigDecimal.ZERO, null, null),
                new JournalLineRequest(equity, BigDecimal.ZERO, BigDecimal.ONE, null, null));
        long draft = accounting.createDraft(ADMIN, 1, "DRAFT-REPLAY", "MANUAL", "DRAFT-REPLAY",
                DATE, "Matching draft", lines);

        assertEquals(draft, accounting.postBalanced(ADMIN, 1, "DRAFT-REPLAY", "MANUAL", "DRAFT-REPLAY",
                DATE, "Matching draft", lines));
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, draft).status());
        assertEquals(2, accounting.journalHistory(VIEWER, 1, draft).size());
    }

    /** Opening sources are idempotent, and a failed post leaves a recoverable draft. */
    @Test
    @Transactional
    void openingBalancesAndPostingFailureRecovery() {
        long cash = account("1000");
        long equity = account("3000");
        var openingLines = List.of(line(cash, "500.00", "0", "Opening cash"),
                line(equity, "0", "500.00", "Opening equity"));
        long opening = accounting.postOpeningBalances(ADMIN, 1, "OPEN-1", "BALANCE-1", DATE,
                "Opening balances", openingLines);
        assertEquals(opening, accounting.postOpeningBalances(ADMIN, 1, "OPEN-1", "BALANCE-1", DATE,
                "Opening balances", openingLines));
        assertEquals("OPENING", accounting.journal(VIEWER, 1, opening).sourceType());

        LocalDate missingPeriodDate = LocalDate.of(2040, 2, 1);
        long retryable = accounting.createDraft(ADMIN, 1, "RECOVER-1", "MANUAL", "RECOVER-1",
                missingPeriodDate, "Recover after period setup",
                List.of(line(cash, "20.00", "0", "Cash"), line(equity, "0", "20.00", "Equity")));
        assertThrows(IllegalArgumentException.class, () -> accounting.postDraft(ADMIN, 1, retryable));
        assertEquals(JournalStatus.DRAFT, accounting.journal(VIEWER, 1, retryable).status());
        platform.createFiscalPeriod(ADMIN, 1, "FY40", LocalDate.of(2040, 1, 1), LocalDate.of(2040, 12, 31));
        accounting.postDraft(ADMIN, 1, retryable);
        assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, retryable).status());

        long cancelled = accounting.createDraft(ADMIN, 1, "CANCEL-SOURCE", "MANUAL", "CANCEL-SOURCE",
                DATE, "Cancelled source",
                List.of(line(cash, "1.00", "0", "Cash"), line(equity, "0", "1.00", "Equity")));
        accounting.cancelDraft(ADMIN, 1, cancelled, "Abandoned");
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "CANCEL-SOURCE", "MANUAL", "CANCEL-SOURCE", DATE, "Cancelled source",
                List.of(line(cash, "1.00", "0", "Cash"), line(equity, "0", "1.00", "Equity"))));
    }

    /** Draft, cancelled and out-of-range journal lines must never leak into posted reports. */
    @Test
    @Transactional
    void reportsOnlyIncludePostedLinesWithinRequestedDates() {
        long cash = account("1000");
        long revenue = account("4000");
        long expense = account("6000");
        long draft = accounting.createDraft(ADMIN, 1, "DRAFT-RPT", "MANUAL", "DRAFT-RPT", DATE,
                "Draft ignored", List.of(line(cash, "1000.00", "0", ""),
                        line(revenue, "0", "1000.00", "")));
        long cancelled = accounting.createDraft(ADMIN, 1, "CANCEL-RPT", "MANUAL", "CANCEL-RPT", DATE,
                "Cancelled ignored", List.of(line(cash, "2000.00", "0", ""),
                        line(revenue, "0", "2000.00", "")));
        accounting.cancelDraft(ADMIN, 1, cancelled, "Not applicable");
        accounting.postBalanced(ADMIN, 1, "POST-RPT", "MANUAL", "POST-RPT", DATE,
                "Posted sale", List.of(line(cash, "300.00", "0", ""),
                        line(revenue, "0", "300.00", "")));
        accounting.postBalanced(ADMIN, 1, "EXP-RPT", "MANUAL", "EXP-RPT", DATE,
                "Posted expense", List.of(line(expense, "50.00", "0", ""),
                        line(cash, "0", "50.00", "")));
        accounting.postBalanced(ADMIN, 1, "LATER-RPT", "MANUAL", "LATER-RPT", DATE.plusDays(1),
                "Later sale", List.of(line(cash, "700.00", "0", ""),
                        line(revenue, "0", "700.00", "")));

        assertEquals(JournalStatus.DRAFT, accounting.journal(VIEWER, 1, draft).status());
        assertEquals(new BigDecimal("300.00"), row("1000").debitTotal());
        assertEquals(new BigDecimal("250.00"), row("1000").debitBalance());
        var income = accounting.profitAndLoss(VIEWER, 1, DATE, DATE);
        assertEquals(new BigDecimal("250.00"), income.total());
        assertEquals(new BigDecimal("300.00"), income.rows().stream()
                .filter(row -> row.accountCode().equals("4000")).findFirst().orElseThrow().amount());
        assertEquals(new BigDecimal("-50.00"), income.rows().stream()
                .filter(row -> row.accountCode().equals("6000")).findFirst().orElseThrow().amount());
        assertEquals(0, accounting.profitAndLoss(VIEWER, 1, DATE.plusDays(2), DATE.plusDays(3)).total()
                .compareTo(BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.profitAndLoss(VIEWER, 1, DATE.plusDays(1), DATE));
    }

    /** Revenue buckets include reversals, exclude drafts, and reconcile to revenue statement rows. */
    @Test
    @Transactional
    void revenueByPeriodReturnsCalendarBucketsAndReconcilesToProfitAndLoss() {
        long cash = account("1000");
        long revenue = account("4000");
        long expense = account("6000");
        long otherRevenue = accounting.createAccount(ADMIN, 1, "REV-SECOND", "Secondary revenue",
                AccountType.REVENUE, null);
        LocalDate from = LocalDate.of(2030, 1, 30);
        LocalDate to = LocalDate.of(2030, 4, 2);

        accounting.postBalanced(ADMIN, 1, "REV-PERIOD-JAN-30", "MANUAL", "REV-PERIOD-JAN-30",
                from, "January revenue", List.of(line(cash, "100.00", "0", ""),
                        line(revenue, "0", "100.00", "")));
        long reversedJournal = accounting.postBalanced(ADMIN, 1, "REV-PERIOD-JAN-31", "MANUAL",
                "REV-PERIOD-JAN-31", from.plusDays(1), "Revenue to reverse",
                List.of(line(cash, "50.00", "0", ""), line(revenue, "0", "50.00", "")));
        accounting.postBalanced(ADMIN, 1, "REV-PERIOD-FEB-01", "MANUAL", "REV-PERIOD-FEB-01",
                LocalDate.of(2030, 2, 1), "February revenue", List.of(line(cash, "200.00", "0", ""),
                        line(revenue, "0", "200.00", "")));
        accounting.postBalanced(ADMIN, 1, "REV-PERIOD-FEB-2", "MANUAL", "REV-PERIOD-FEB-2",
                LocalDate.of(2030, 2, 1), "Secondary revenue", List.of(line(cash, "40.00", "0", ""),
                        line(otherRevenue, "0", "40.00", "")));
        accounting.reverseJournal(ADMIN, 1, reversedJournal, "REV-PERIOD-REVERSAL",
                LocalDate.of(2030, 3, 2), "Correct January revenue");
        accounting.createDraft(ADMIN, 1, "REV-PERIOD-DRAFT", "MANUAL", "REV-PERIOD-DRAFT",
                LocalDate.of(2030, 2, 28), "Unposted revenue", List.of(line(cash, "999.00", "0", ""),
                        line(revenue, "0", "999.00", "")));
        accounting.postBalanced(ADMIN, 1, "REV-PERIOD-EXPENSE", "MANUAL", "REV-PERIOD-EXPENSE",
                LocalDate.of(2030, 3, 10), "Expense is not revenue", List.of(line(expense, "25.00", "0", ""),
                        line(cash, "0", "25.00", "")));

        List<PeriodAmount> months = accounting.revenueByPeriod(VIEWER, 1, from, to, Granularity.MONTH);
        assertEquals(List.of(
                new PeriodAmount(from, LocalDate.of(2030, 1, 31), new BigDecimal("150.00")),
                new PeriodAmount(LocalDate.of(2030, 2, 1), LocalDate.of(2030, 2, 28), new BigDecimal("240.00")),
                new PeriodAmount(LocalDate.of(2030, 3, 1), LocalDate.of(2030, 3, 31), new BigDecimal("-50.00")),
                new PeriodAmount(LocalDate.of(2030, 4, 1), to, new BigDecimal("0.00"))), months);

        List<PeriodAmount> days = accounting.revenueByPeriod(VIEWER, 1, from, to, Granularity.DAY);
        assertEquals(63, days.size());
        assertEquals(new PeriodAmount(from, from, new BigDecimal("100.00")), days.get(0));
        assertEquals(new PeriodAmount(from.plusDays(1), from.plusDays(1), new BigDecimal("50.00")), days.get(1));
        assertEquals(new PeriodAmount(LocalDate.of(2030, 2, 1), LocalDate.of(2030, 2, 1),
                new BigDecimal("240.00")), days.get(2));
        assertEquals(new PeriodAmount(LocalDate.of(2030, 3, 2), LocalDate.of(2030, 3, 2),
                new BigDecimal("-50.00")), days.get(31));
        assertEquals(new PeriodAmount(to, to, new BigDecimal("0.00")), days.get(62));

        var profitAndLoss = accounting.profitAndLoss(VIEWER, 1, from, to);
        BigDecimal statementRevenue = profitAndLoss.rows().stream()
                .filter(row -> row.accountId() == revenue || row.accountId() == otherRevenue)
                .map(row -> row.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal bucketRevenue = months.stream().map(PeriodAmount::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(new BigDecimal("340.00"), statementRevenue);
        assertEquals(statementRevenue, bucketRevenue);
        assertEquals(new BigDecimal("315.00"), profitAndLoss.total());
    }

    /** Revenue reads remain isolated to the requested ledger and require an accessible entity. */
    @Test
    @Transactional
    void revenueByPeriodIsEntityScoped() {
        long cash = account("1000");
        long revenue = account("4000");
        accounting.postBalanced(ADMIN, 1, "REV-ENTITY-LOCAL", "MANUAL", "REV-ENTITY-LOCAL", DATE,
                "Local revenue", List.of(line(cash, "100.00", "0", ""),
                        line(revenue, "0", "100.00", "")));

        platform.createLegalEntity(ADMIN, "REV-PERIOD-OTHER", "Revenue period other entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("REV-PERIOD-OTHER")).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, otherEntity, "FY30-REV-PERIOD",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long otherCash = accounting.createAccount(ADMIN, otherEntity, "REV-CASH", "Other cash",
                AccountType.ASSET, null);
        long otherRevenue = accounting.createAccount(ADMIN, otherEntity, "REV-INCOME", "Other revenue",
                AccountType.REVENUE, null);
        accounting.postBalanced(ADMIN, otherEntity, "REV-ENTITY-OTHER", "MANUAL", "REV-ENTITY-OTHER", DATE,
                "Other revenue", List.of(line(otherCash, "900.00", "0", ""),
                        line(otherRevenue, "0", "900.00", "")));

        assertEquals(new BigDecimal("100.00"),
                accounting.revenueByPeriod(ADMIN, 1, DATE, DATE, Granularity.DAY).get(0).amount());
        assertEquals(new BigDecimal("900.00"),
                accounting.revenueByPeriod(ADMIN, otherEntity, DATE, DATE, Granularity.DAY).get(0).amount());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 999_999, DATE, DATE, Granularity.DAY));
    }

    /** Invalid date ranges, missing granularity and unbounded bucket requests fail closed. */
    @Test
    @Transactional
    void revenueByPeriodRejectsInvalidAndOversizedRanges() {
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 1, null, DATE, Granularity.DAY));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 1, DATE, null, Granularity.DAY));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 1, DATE, DATE, null));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 1, DATE, DATE.minusDays(1), Granularity.DAY));
        assertEquals(366, accounting.revenueByPeriod(VIEWER, 1, LocalDate.of(2030, 1, 1),
                LocalDate.of(2031, 1, 1), Granularity.DAY).size());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 1, LocalDate.of(2029, 1, 1),
                        LocalDate.of(2030, 1, 2), Granularity.DAY));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.revenueByPeriod(VIEWER, 1, LocalDate.of(2000, 1, 1),
                        LocalDate.of(2030, 7, 1), Granularity.MONTH));
    }

    /** Replays the architecture receipt-to-cash scenario and reconciles every ledger report. */
    @Test
    @Transactional
    void referenceScenarioReconcilesSubledgerControlAccounts() {
        long inventory = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INVENTORY).id();
        long accrual = accounting.requireMappedAccount(ADMIN, 1, AccountRole.RECEIPT_ACCRUAL).id();
        long inputTax = accounting.requireMappedAccount(ADMIN, 1, AccountRole.INPUT_VAT).id();
        long payable = accounting.requireMappedAccount(ADMIN, 1, AccountRole.ACCOUNTS_PAYABLE).id();
        long cash = accounting.requireMappedAccount(ADMIN, 1, AccountRole.CASH).id();
        long cogs = accounting.requireMappedAccount(ADMIN, 1, AccountRole.COGS).id();
        long receivable = accounting.requireMappedAccount(ADMIN, 1, AccountRole.ACCOUNTS_RECEIVABLE).id();
        long revenue = accounting.requireMappedAccount(ADMIN, 1, AccountRole.REVENUE).id();
        long outputTax = accounting.requireMappedAccount(ADMIN, 1, AccountRole.OUTPUT_VAT).id();

        accounting.postBalanced(ADMIN, 1, "RCV-1", "RECEIPT", "RECEIPT-1", DATE, "Receive ten units",
                List.of(line(inventory, "400.00", "0", "10 at EUR 40"),
                        line(accrual, "0", "400.00", "Receipt accrual")));
        accounting.postBalanced(ADMIN, 1, "BILL-1", "SUPPLIER-INVOICE", "BILL-1", DATE, "Supplier invoice",
                List.of(line(accrual, "400.00", "0", "Clear receipt accrual"),
                        line(inputTax, "80.00", "0", "Input tax"),
                        line(payable, "0", "480.00", "Supplier payable")));
        accounting.postBalanced(ADMIN, 1, "PAY-1", "SUPPLIER-PAYMENT", "PAY-1", DATE, "Pay supplier",
                List.of(line(payable, "480.00", "0", "Clear supplier payable"),
                        line(cash, "0", "480.00", "Cash payment")));
        accounting.postBalanced(ADMIN, 1, "SHIP-1", "SHIPMENT", "SHIP-1", DATE, "Ship three units",
                List.of(line(cogs, "120.00", "0", "FIFO cost"),
                        line(inventory, "0", "120.00", "Inventory relieved")));
        accounting.postBalanced(ADMIN, 1, "INV-1", "CUSTOMER-INVOICE", "INV-1", DATE, "Invoice three units",
                List.of(line(receivable, "252.00", "0", "Customer receivable"),
                        line(revenue, "0", "210.00", "Sales"),
                        line(outputTax, "0", "42.00", "Output tax")));
        accounting.postBalanced(ADMIN, 1, "RCPT-1", "CUSTOMER-PAYMENT", "RCPT-1", DATE, "First receipt",
                List.of(line(cash, "100.00", "0", "Part payment"),
                        line(receivable, "0", "100.00", "Receivable cleared")));
        accounting.postBalanced(ADMIN, 1, "RCPT-2", "CUSTOMER-PAYMENT", "RCPT-2", DATE, "Final receipt",
                List.of(line(cash, "152.00", "0", "Final payment"),
                        line(receivable, "0", "152.00", "Receivable cleared")));

        assertEquals(new BigDecimal("280.00"), row("1200").debitBalance());
        assertEquals(new BigDecimal("120.00"), row("5000").debitBalance());
        assertEquals(new BigDecimal("0.00"), row("1100").debitBalance());
        assertEquals(new BigDecimal("0.00"), row("2000").creditBalance());
        assertEquals(new BigDecimal("0.00"), row("2100").creditBalance());
        assertEquals(new BigDecimal("228.00"), row("1000").creditBalance());
        assertEquals(new BigDecimal("90.00"), accounting.profitAndLoss(VIEWER, 1, DATE, DATE).total());
        var balanceSheet = accounting.balanceSheet(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("0.00"), balanceSheet.total());
        assertEquals(new BigDecimal("90.00"), balanceSheet.rows().stream()
                .filter(row -> row.accountCode().equals("CURRENT-RESULT")).findFirst().orElseThrow().amount());
        var trialBalance = accounting.trialBalance(VIEWER, 1, DATE);
        assertEquals(trialBalance.stream().map(row -> row.debitTotal()).reduce(BigDecimal.ZERO, BigDecimal::add),
                trialBalance.stream().map(row -> row.creditTotal()).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Closes and reopens the accounting overlay and rejects posting while closed. */
    @Test
    @Transactional
    void accountingPeriodCloseAndReopenGatePosting() {
        long periodId = platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals("FY30")).findFirst().orElseThrow().id();
        long draft = accounting.createDraft(ADMIN, 1, "CLOSE-BLOCKER", "MANUAL", "CLOSE-BLOCKER",
                DATE, "Draft blocks close", List.of(line(account("1000"), "1.00", "0", "Cash"),
                        line(account("4000"), "0", "1.00", "Revenue")));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.closePeriod(ADMIN, 1, periodId, "Draft still open"));
        accounting.cancelDraft(ADMIN, 1, draft, "Remove close blocker");
        var closed = accounting.closePeriod(ADMIN, 1, periodId, "Checklist passed");
        assertTrue(closed.closed());
        assertEquals("Checklist passed", accounting.closePeriod(ADMIN, 1, periodId, "Ignored repeat").reason());
        platform.createFiscalPeriod(ADMIN, 1, "FY31-OPEN", LocalDate.of(2031, 1, 1), LocalDate.of(2031, 12, 31));
        long openPeriodId = platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals("FY31-OPEN")).findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reopenPeriod(ADMIN, 1, openPeriodId, "Never closed"));
        var reopened = accounting.reopenPeriod(ADMIN, 1, periodId, "Correction required");
        assertFalse(reopened.closed());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.reopenPeriod(ADMIN, 1, periodId, "Already open"));
        assertTrue(accounting.closePeriod(ADMIN, 1, periodId, "Reclosed after correction").closed());
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, 1,
                "CLOSED", "MANUAL", "CLOSED", DATE, "Closed-period journal",
                List.of(line(account("1000"), "10.00", "0", ""),
                        line(account("4000"), "0", "10.00", ""))));
        assertThrows(SecurityException.class, () -> accounting.closePeriod(VIEWER, 1, periodId, "Denied"));
        assertEquals(1, accounting.periodCloses(VIEWER, 1).size());
    }

    /** Checks account/dimension scoping, schedule progression, search, pagination and authorization. */
    @Test
    @Transactional
    void chartAccrualSearchAndEntityBoundaries() {
        long expense = accounting.createAccount(ADMIN, 1, "TEST-EXP", "Test expense",
                AccountType.EXPENSE, null);
        long center = accounting.createCostCenter(ADMIN, 1, "TEST-CC", "Testing");
        accounting.setCostCenterActive(ADMIN, 1, center, true);
        long accrual = accounting.createRecurringAccrual(ADMIN, 1, "RENT", "Monthly rent",
                expense, account("1000"), new BigDecimal("80.00"), 1, DATE);
        assertEquals(1, accounting.recurringAccruals(VIEWER, 1).stream()
                .filter(row -> row.id() == accrual).count());
        long draft = accounting.generateRecurringAccrual(ADMIN, 1, accrual);
        assertEquals(JournalStatus.DRAFT, accounting.journal(VIEWER, 1, draft).status());
        assertEquals(DATE.plusMonths(1), accounting.recurringAccruals(VIEWER, 1).stream()
                .filter(row -> row.id() == accrual).findFirst().orElseThrow().nextDate());
        assertTrue(accounting.searchJournals(VIEWER, 1, "Monthly", JournalStatus.DRAFT, 0, 1)
                .entries().size() == 1);
        long quarterly = accounting.createRecurringAccrual(ADMIN, 1, "QUARTER", "Quarterly rent",
                expense, account("1000"), new BigDecimal("25.00"), 3, DATE);
        var quarterlyLines = List.of(line(expense, "25.00", "0", "Quarterly rent"),
                line(account("1000"), "0", "25.00", "Quarterly rent"));
        long existingQuarterlyDraft = accounting.createDraft(ADMIN, 1,
                "ACCR-" + quarterly + "-" + DATE, "ACCRUAL", quarterly + ":" + DATE,
                DATE, "Quarterly rent", quarterlyLines);
        assertEquals(existingQuarterlyDraft, accounting.generateRecurringAccrual(ADMIN, 1, quarterly));
        assertEquals(DATE, accounting.recurringAccruals(VIEWER, 1).stream()
                .filter(row -> row.id() == quarterly).findFirst().orElseThrow().nextDate());
        assertTrue(accounting.searchJournals(VIEWER, 1, "", null, 0, 1).hasNext());
        assertFalse(accounting.searchJournals(VIEWER, 1, "Monthly", null, 0, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchJournals(VIEWER, 1, null, null, 0, 10));
        long dimensionalDraft = accounting.createDraft(ADMIN, 1, "DIMENSION", "MANUAL", "DIMENSION",
                DATE, "Active cost center",
                List.of(new JournalLineRequest(account("1000"), new BigDecimal("1.00"), BigDecimal.ZERO,
                                center, "Cash"),
                        line(account("4000"), "0", "1.00", "Revenue")));
        assertEquals(center, accounting.journal(VIEWER, 1, dimensionalDraft).lines().getFirst().costCenterId());
        accounting.setAccountActive(ADMIN, 1, expense, false);
        assertFalse(accounting.accounts(VIEWER, 1, true).stream().anyMatch(row -> row.id() == expense));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.generateRecurringAccrual(ADMIN, 1, accrual));
        assertEquals(DATE.plusMonths(1), accounting.recurringAccruals(VIEWER, 1).stream()
                .filter(row -> row.id() == accrual).findFirst().orElseThrow().nextDate());
        accounting.setAccountActive(ADMIN, 1, expense, true);
        accounting.setCostCenterActive(ADMIN, 1, center, false);
        assertFalse(accounting.costCenters(VIEWER, 1).stream().filter(row -> row.id() == center)
                .findFirst().orElseThrow().active());
        assertThrows(IllegalArgumentException.class, () -> accounting.createDraft(ADMIN, 1,
                "INACTIVE-DIM", "MANUAL", "INACTIVE-DIM", DATE, "Inactive dimension",
                List.of(new JournalLineRequest(account("1000"), new BigDecimal("1.00"), BigDecimal.ZERO,
                                center, "Cash"),
                        line(account("4000"), "0", "1.00", "Revenue"))));
        assertTrue(accounting.searchAccounts(VIEWER, 1, "TEST", AccountType.EXPENSE,
                true, 0, 1).entries().stream().anyMatch(row -> row.id() == expense));
        assertTrue(accounting.searchAccounts(VIEWER, 1, "", null, false, 0, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchAccounts(VIEWER, 1, "", null, false, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchAccounts(VIEWER, 1, "", null, false, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchAccounts(VIEWER, 1, "A".repeat(101), null, false, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchAccounts(VIEWER, 1, "", null, false, 1001, 10));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.searchAccounts(VIEWER, 1, "", null, false, 0, 0));
        assertFalse(accounting.searchAccounts(VIEWER, 1, "", null, false, 1000, 1).hasNext());
        platform.createLegalEntity(ADMIN, "ACCT-OTHER", "Other books", "EUR");
        long other = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals("ACCT-OTHER"))
                .findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, other, false);
        assertThrows(SecurityException.class, () -> accounting.journal(VIEWER, other, draft));
        assertThrows(SecurityException.class, () -> accounting.accounts(VIEWER, other, false));
        assertThrows(SecurityException.class,
                () -> accounting.createAccount(VIEWER, 1, "DENIED", "Denied", AccountType.ASSET, null));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.createAccount(ADMIN, 1, "TEST-EXP", "Duplicate", AccountType.EXPENSE, null));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.createRecurringAccrual(ADMIN, 1, "BAD", "Bad schedule",
                        expense, expense, BigDecimal.TEN, 2, DATE));
    }

    /** Entity locking serializes a journal post with close so close cannot strand a draft. */
    @Test
    void postingAndCloseAreSerializedOnTheEntity() throws Exception {
        platform.createFiscalPeriod(ADMIN, 1, "FY31", LocalDate.of(2031, 1, 1), LocalDate.of(2031, 12, 31));
        long periodId = platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals("FY31")).findFirst().orElseThrow().id();
        long draft = accounting.createDraft(ADMIN, 1, "RACE-1", "MANUAL", "RACE-1",
                LocalDate.of(2031, 2, 1), "Concurrent post and close",
                List.of(line(account("1000"), "20.00", "0", "Cash"),
                        line(account("4000"), "0", "20.00", "Revenue")));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var post = executor.submit(() -> {
                ready.countDown();
                start.await();
                accounting.postDraft(ADMIN, 1, draft);
                return true;
            });
            var close = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    accounting.closePeriod(ADMIN, 1, periodId, "Concurrent close");
                    return true;
                } catch (IllegalArgumentException ex) {
                    return false;
                }
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(post.get(10, TimeUnit.SECONDS));
            boolean closed = close.get(10, TimeUnit.SECONDS);
            assertEquals(JournalStatus.POSTED, accounting.journal(VIEWER, 1, draft).status());
            if (closed) {
                assertTrue(accounting.periodCloses(VIEWER, 1).stream()
                        .anyMatch(record -> record.fiscalPeriodId() == periodId && record.closed()));
            }
        }
    }

    /** Consolidation translates a multi-entity snapshot and keeps eliminations outside the ledgers. */
    @Test
    @Transactional
    void consolidationSnapshotAndEliminationAreNonPosting() {
        platform.createLegalEntity(ADMIN, "ACCT-GBP", "Accounting Britain", "GBP");
        long subsidiary = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("ACCT-GBP")).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, subsidiary, "FY30-GBP",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long subCash = accounting.createAccount(ADMIN, subsidiary, "1000", "Cash", AccountType.ASSET, null);
        long subEquity = accounting.createAccount(ADMIN, subsidiary, "3000", "Equity", AccountType.EQUITY, null);
        accounting.postBalanced(ADMIN, subsidiary, "SUB-OPEN", "OPENING", "SUB-OPEN", DATE,
                "Subsidiary opening", List.of(line(subCash, "100.00", "0", "Cash"),
                        line(subEquity, "0", "100.00", "Equity")));
        int worksheetCount = jdbc.queryForObject("SELECT COUNT(*) FROM accounting_consolidation_worksheet",
                Integer.class);
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, subsidiary), null, DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, subsidiary), "CHF", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, null, "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(), "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, java.util.Collections.nCopies(26, 1L), "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, java.util.Arrays.asList(1L, null), "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(subsidiary), "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, 1L), "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, subsidiary), "EUR", DATE, java.util.Map.of()));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, subsidiary), "EUR", DATE, null));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, subsidiary), "EUR", DATE,
                java.util.Map.of(subsidiary, BigDecimal.ZERO)));
        assertThrows(IllegalArgumentException.class, () -> accounting.createConsolidationWorksheet(
                ADMIN, 1, List.of(1L, subsidiary), "EUR", DATE,
                java.util.Map.of(subsidiary, new BigDecimal("1.123456789"))));
        assertEquals(worksheetCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_consolidation_worksheet", Integer.class));
        long worksheetId = accounting.createConsolidationWorksheet(ADMIN, 1, List.of(1L, subsidiary),
                "EUR", DATE, java.util.Map.of(subsidiary, new BigDecimal("1.10000000")));
        var worksheet = accounting.consolidationWorksheet(VIEWER, 1, worksheetId);
        assertTrue(worksheet.rows().stream().anyMatch(row -> row.sourceEntityId() == subsidiary
                && row.accountCode().equals("1000") && row.debit().equals(new BigDecimal("110.00"))));
        BigDecimal before = accounting.trialBalance(VIEWER, subsidiary, DATE).stream()
                .filter(row -> row.accountCode().equals("1000")).findFirst().orElseThrow().debitTotal();
        assertThrows(IllegalArgumentException.class, () -> accounting.addEliminationPair(ADMIN, 1, worksheetId,
                "1000", "1000", new BigDecimal("10.00"), "Duplicate account"));
        assertThrows(IllegalArgumentException.class, () -> accounting.addEliminationPair(ADMIN, 1, worksheetId,
                "1000", "3000", BigDecimal.ZERO, "Zero elimination"));
        assertThrows(SecurityException.class, () -> accounting.addEliminationPair(VIEWER, 1, worksheetId,
                "1000", "3000", new BigDecimal("10.00"), "Denied"));
        accounting.addEliminationPair(ADMIN, 1, worksheetId, "1000", "3000",
                new BigDecimal("10.00"), "Example elimination");
        worksheet = accounting.consolidationWorksheet(VIEWER, 1, worksheetId);
        assertTrue(worksheet.rows().stream().filter(row -> row.elimination()).count() == 2);
        assertEquals(worksheet.totalDebits(), worksheet.totalCredits());
        assertEquals(before, accounting.trialBalance(VIEWER, subsidiary, DATE).stream()
                .filter(row -> row.accountCode().equals("1000")).findFirst().orElseThrow().debitTotal());
    }

    private long account(String code) {
        return jdbc.queryForObject("SELECT id FROM accounting_account WHERE entity_id = 1 AND code = ?",
                Long.class, code);
    }

    private org.kitchensink.erp.accounting.api.TrialBalanceRow row(String code) {
        return row(code, DATE);
    }

    private org.kitchensink.erp.accounting.api.TrialBalanceRow row(String code, LocalDate asOf) {
        return accounting.trialBalance(VIEWER, 1, asOf).stream()
                .filter(item -> item.accountCode().equals(code)).findFirst().orElseThrow();
    }

    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null,
                memo.isEmpty() ? "Line" : memo);
    }
}
