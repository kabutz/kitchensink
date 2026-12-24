// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.CogsPeriodAvailability;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Verifies historical COGS attribution, coverage limits and direct journal evidence. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_cogs_period_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
@Transactional
class AccountingCogsPeriodTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 2, 1);
    private static final LocalDateTime BASELINE_AT = LocalDateTime.of(2020, 1, 1, 0, 0);

    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** Provides the fixed posting period and a controlled mapping-history baseline. */
    @BeforeEach
    void preparePeriodAndHistoryBaseline() {
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
        long baselineId = latestHistoryId(1);
        setHistoryTime(baselineId, BASELINE_AT);
    }

    /** Remapping, source returns and linked reversals retain exact COGS account attribution. */
    @Test
    void periodUsesMappingAtPostingAndKeepsSourceAndReversalLinks() {
        long cogsA = accounting.requireMappedAccount(ADMIN, 1, AccountRole.COGS).id();
        long inventory = account("1200");
        long cogsB = accounting.createAccount(ADMIN, 1, "COGS-HIST-B", "Historical COGS B",
                AccountType.EXPENSE, null);
        LocalDate firstSaleDate = DATE.plusDays(4);
        LocalDate remapDate = DATE.plusDays(10);
        long firstSale = postCogs("COGS-HIST-SALE-A", "HISTORY-SALE-A", firstSaleDate,
                cogsA, inventory, new BigDecimal("100.00"), BigDecimal.ZERO);
        setPostedAt(firstSale, firstSaleDate.atTime(10, 0));

        accounting.mapAccount(ADMIN, 1, AccountRole.COGS, cogsB);
        long remapEvent = latestHistoryId(1);
        setHistoryTime(remapEvent, remapDate.atTime(12, 0));

        LocalDate secondSaleDate = remapDate.plusDays(1);
        long secondSale = postCogs("COGS-HIST-SALE-B", "HISTORY-SALE-B", secondSaleDate,
                cogsB, inventory, new BigDecimal("60.00"), BigDecimal.ZERO);
        setPostedAt(secondSale, secondSaleDate.atTime(10, 0));
        LocalDate returnDate = remapDate.plusDays(2);
        long customerReturn = postCogs("COGS-HIST-RETURN", "HISTORY-RETURN", returnDate,
                cogsB, inventory, BigDecimal.ZERO, new BigDecimal("20.00"), "CUSTOMER_RETURN");
        setPostedAt(customerReturn, returnDate.atTime(10, 0));

        var remappedPeriod = accounting.postedCogsByPeriod(ADMIN, 1, firstSaleDate, returnDate);

        assertEquals(CogsPeriodAvailability.AVAILABLE, remappedPeriod.availability());
        assertEquals(LocalDate.of(2020, 1, 2), remappedPeriod.coverageStartsOn());
        assertEquals("EUR", remappedPeriod.currency());
        assertEquals(new BigDecimal("140.00"), remappedPeriod.netAmount());
        assertEquals(List.of(firstSale, secondSale, customerReturn),
                remappedPeriod.journalSources().stream().map(source -> source.journalId()).toList());
        assertEquals(List.of(cogsA, cogsB), remappedPeriod.mappingHistory().stream()
                .map(event -> event.accountId()).toList());
        var returnSource = remappedPeriod.journalSources().getLast();
        assertEquals("CUSTOMER_RETURN", returnSource.sourceType());
        assertEquals("HISTORY-RETURN", returnSource.sourceReference());
        assertEquals(new BigDecimal("-20.00"), returnSource.netAmount());
        var returnDatePeriod = accounting.postedCogsByPeriod(ADMIN, 1, returnDate, returnDate);
        assertEquals(new BigDecimal("-20.00"), returnDatePeriod.netAmount());
        assertEquals(customerReturn, returnDatePeriod.journalSources().getFirst().journalId());

        LocalDate reversalDate = DATE.plusDays(32);
        long reversal = accounting.reverseJournal(ADMIN, 1, firstSale, "COGS-HIST-REVERSAL",
                reversalDate, "Reverse historical COGS sale");
        setPostedAt(reversal, reversalDate.atTime(10, 0));
        var reversalPeriod = accounting.postedCogsByPeriod(ADMIN, 1, reversalDate, reversalDate);

        assertEquals(CogsPeriodAvailability.AVAILABLE, reversalPeriod.availability());
        assertEquals(new BigDecimal("-100.00"), reversalPeriod.netAmount());
        assertEquals(firstSale, reversalPeriod.journalSources().getFirst().reversalOfJournalId());
        assertEquals(cogsA, reversalPeriod.journalSources().getFirst().accountId());
        assertEquals(remappedPeriod.coverageStartsOn(), reversalPeriod.coverageStartsOn());
    }

    /** Old periods, old postings, and intervals with an unmapped role never report partial totals as complete. */
    @Test
    void unavailableCoverageAndMappingGapsAreExplicitAndRecoverAfterRemapping() {
        var beforeCoverage = accounting.postedCogsByPeriod(ADMIN, 1,
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 1));
        assertEquals(CogsPeriodAvailability.UNAVAILABLE, beforeCoverage.availability());
        assertNull(beforeCoverage.netAmount());
        assertTrue(beforeCoverage.limitationNote().contains("before the first full date"));

        long cogs = accounting.requireMappedAccount(ADMIN, 1, AccountRole.COGS).id();
        long inventory = account("1200");
        LocalDate futureDatedJournal = DATE.plusDays(4);
        long oldPosting = postCogs("COGS-HIST-OLD-POST", "HISTORY-OLD-POST", futureDatedJournal,
                cogs, inventory, new BigDecimal("9.00"), BigDecimal.ZERO);
        setPostedAt(oldPosting, LocalDateTime.of(2019, 12, 31, 12, 0));
        var oldPostingPeriod = accounting.postedCogsByPeriod(ADMIN, 1,
                futureDatedJournal, futureDatedJournal);
        assertEquals(CogsPeriodAvailability.UNAVAILABLE, oldPostingPeriod.availability());
        assertNull(oldPostingPeriod.netAmount());
        assertTrue(oldPostingPeriod.journalSources().isEmpty());

        accounting.clearAccountMapping(ADMIN, 1, AccountRole.COGS);
        long clearEvent = latestHistoryId(1);
        setHistoryTime(clearEvent, DATE.plusDays(10).atTime(12, 0));
        var unmappedPeriod = accounting.postedCogsByPeriod(ADMIN, 1, DATE.plusDays(10), DATE.plusDays(20));
        assertEquals(CogsPeriodAvailability.UNAVAILABLE, unmappedPeriod.availability());
        assertNull(unmappedPeriod.netAmount());
        assertTrue(unmappedPeriod.limitationNote().contains("not mapped"));

        accounting.mapAccount(ADMIN, 1, AccountRole.COGS, cogs);
        long remapEvent = latestHistoryId(1);
        setHistoryTime(remapEvent, DATE.plusDays(21).atTime(12, 0));
        var recoveredPeriod = accounting.postedCogsByPeriod(ADMIN, 1, DATE.plusDays(22), DATE.plusDays(22));
        assertEquals(CogsPeriodAvailability.AVAILABLE, recoveredPeriod.availability());
        assertEquals(new BigDecimal("0.00"), recoveredPeriod.netAmount());
        assertTrue(recoveredPeriod.journalSources().isEmpty());
    }

    /** A single SQL source read returns all rows, preserves credit-only periods, and isolates functional currencies. */
    @Test
    void directReadReturnsMoreThanOnePageAndIsEntityScoped() {
        long cogs = accounting.requireMappedAccount(ADMIN, 1, AccountRole.COGS).id();
        long inventory = account("1200");
        LocalDate reportDate = LocalDate.of(2030, 6, 15);
        for (int index = 0; index < 101; index++) {
            String suffix = String.format("%03d", index);
            long journalId = postCogs("COGS-MANY-" + suffix, "MANY-SOURCE-" + suffix, reportDate,
                    cogs, inventory, BigDecimal.ONE, BigDecimal.ZERO);
            setPostedAt(journalId, reportDate.atTime(12, 0));
        }
        var allSources = accounting.postedCogsByPeriod(ADMIN, 1, reportDate, reportDate);
        assertEquals(CogsPeriodAvailability.AVAILABLE, allSources.availability());
        assertEquals(new BigDecimal("101.00"), allSources.netAmount());
        assertEquals(101, allSources.journalSources().size());

        LocalDate creditDate = reportDate.plusDays(1);
        long creditOnly = postCogs("COGS-CREDIT-ONLY", "CREDIT-ONLY-SOURCE", creditDate,
                cogs, inventory, BigDecimal.ZERO, new BigDecimal("25.00"));
        setPostedAt(creditOnly, creditDate.atTime(12, 0));
        var creditPeriod = accounting.postedCogsByPeriod(ADMIN, 1, creditDate, creditDate);
        assertEquals(new BigDecimal("-25.00"), creditPeriod.netAmount());

        platform.createLegalEntity(ADMIN, "COGS-OTHER", "Other COGS Entity", "USD");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("COGS-OTHER")).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, otherEntity, "COGS-OTHER-FY30",
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long otherCogs = accounting.createAccount(ADMIN, otherEntity, "COGS", "Other COGS",
                AccountType.EXPENSE, null);
        long otherInventory = accounting.createAccount(ADMIN, otherEntity, "INVENTORY", "Other inventory",
                AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, otherEntity, AccountRole.COGS, otherCogs);
        long otherMappingEvent = latestHistoryId(otherEntity);
        setHistoryTime(otherMappingEvent, BASELINE_AT);
        long otherJournal = postCogs(otherEntity, "COGS-OTHER-SALE", "OTHER-SALE-SOURCE", reportDate,
                otherCogs, otherInventory, new BigDecimal("40.00"), BigDecimal.ZERO);
        setPostedAt(otherEntity, otherJournal, reportDate.atTime(12, 0));

        var otherPeriod = accounting.postedCogsByPeriod(ADMIN, otherEntity, reportDate, reportDate);
        var originalEntityPeriod = accounting.postedCogsByPeriod(ADMIN, 1, reportDate, reportDate);
        assertEquals(CogsPeriodAvailability.AVAILABLE, otherPeriod.availability());
        assertEquals("USD", otherPeriod.currency());
        assertEquals(new BigDecimal("40.00"), otherPeriod.netAmount());
        assertEquals(new BigDecimal("101.00"), originalEntityPeriod.netAmount());
        assertEquals("EUR", originalEntityPeriod.currency());
    }

    /** Rejects invalid inclusive bounds and enforces the selected entity's existing access policy. */
    @Test
    void requiresValidDateBoundsAndEntityAccess() {
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postedCogsByPeriod(ADMIN, 1, null, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.postedCogsByPeriod(ADMIN, 1, DATE, DATE.minusDays(1)));

        platform.createLegalEntity(ADMIN, "COGS-DENIED", "Denied COGS Entity", "USD");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("COGS-DENIED")).findFirst().orElseThrow().id();
        var noMapping = accounting.postedCogsByPeriod(ADMIN, entityId, DATE, DATE);
        assertEquals(CogsPeriodAvailability.UNAVAILABLE, noMapping.availability());
        assertNull(noMapping.coverageStartsOn());
        assertNull(noMapping.netAmount());
        platform.setViewerEntityAccess(ADMIN, entityId, false);
        assertThrows(SecurityException.class,
                () -> accounting.postedCogsByPeriod(VIEWER, entityId, DATE, DATE));
    }

    private long account(String code) {
        return accounting.accounts(ADMIN, 1, false).stream()
                .filter(account -> account.code().equals(code)).findFirst().orElseThrow().id();
    }

    private long postCogs(String reference, String sourceReference, LocalDate date, long cogs, long contra,
                          BigDecimal debit, BigDecimal credit) {
        return postCogs(1, reference, sourceReference, date, cogs, contra, debit, credit, "COGS_TEST");
    }

    private long postCogs(String reference, String sourceReference, LocalDate date, long cogs, long contra,
                          BigDecimal debit, BigDecimal credit, String sourceType) {
        return postCogs(1, reference, sourceReference, date, cogs, contra, debit, credit, sourceType);
    }

    private long postCogs(long entityId, String reference, String sourceReference, LocalDate date,
                          long cogs, long contra, BigDecimal debit, BigDecimal credit) {
        return postCogs(entityId, reference, sourceReference, date, cogs, contra, debit, credit, "COGS_TEST");
    }

    private long postCogs(long entityId, String reference, String sourceReference, LocalDate date,
                          long cogs, long contra, BigDecimal debit, BigDecimal credit, String sourceType) {
        List<JournalLineRequest> lines = debit.signum() > 0
                ? List.of(new JournalLineRequest(cogs, debit, BigDecimal.ZERO, null, "COGS debit"),
                        new JournalLineRequest(contra, BigDecimal.ZERO, debit, null, "Inventory credit"))
                : List.of(new JournalLineRequest(contra, credit, BigDecimal.ZERO, null, "Inventory debit"),
                        new JournalLineRequest(cogs, BigDecimal.ZERO, credit, null, "COGS credit"));
        return accounting.postBalanced(ADMIN, entityId, reference, sourceType, sourceReference,
                date, "COGS period fixture", lines);
    }

    private long latestHistoryId(long entityId) {
        return jdbc.queryForObject("SELECT MAX(history_id) FROM accounting_account_mapping_history "
                + "WHERE entity_id = ? AND role = 'COGS'", Long.class, entityId);
    }

    private void setHistoryTime(long historyId, LocalDateTime changedAt) {
        jdbc.update("UPDATE accounting_account_mapping_history SET effective_on = ?, changed_at = ? "
                        + "WHERE history_id = ?",
                changedAt.toLocalDate(), Timestamp.valueOf(changedAt), historyId);
    }

    private void setPostedAt(long journalId, LocalDateTime postedAt) {
        setPostedAt(1, journalId, postedAt);
    }

    private void setPostedAt(long entityId, long journalId, LocalDateTime postedAt) {
        jdbc.update("UPDATE accounting_journal SET posted_at = ? WHERE entity_id = ? AND id = ?",
                Timestamp.valueOf(postedAt), entityId, journalId);
    }
}