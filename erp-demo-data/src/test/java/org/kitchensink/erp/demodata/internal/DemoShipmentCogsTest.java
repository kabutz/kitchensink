// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002-R7/R12/R13: demo shipments post their physical cost through Workflow and recover atomically. */
class DemoShipmentCogsTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);
    private static final String LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,classpath:META-INF/kitchensink/risk/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration,"
            + "classpath:META-INF/kitchensink/quality/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";

    /** A failed COGS journal rolls back its demo part, and retry posts each shipment cost once. */
    @Test
    void shipmentCostsPostToProfitAndSeedCanResumeAfterPostingFailure() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:demo-shipment-cogs;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false",
                        "kitchensink.demo.allow-tiny=true").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            jdbc.execute("ALTER TABLE accounting_journal ADD CONSTRAINT ck_test_shipment_cogs_failure "
                    + "CHECK (description <> 'Shipment cost of goods sold')");

            assertThrows(DataIntegrityViolationException.class, () -> demo.seed(ADMIN, DemoProfile.TINY, END));
            assertTrue(demo.current(ADMIN).isEmpty());
            assertEquals("FAILED", demo.progress(ADMIN).state());
            assertEquals(6, demo.progress(ADMIN).partsCompleted());
            assertEquals("FAILED", jdbc.queryForObject("SELECT status FROM demo_load_part "
                    + "WHERE part_key = 'B2B-HISTORY-DEMO-MFG'", String.class));
            assertEquals(0, countShipmentCogsJournals(jdbc));

            jdbc.execute("ALTER TABLE accounting_journal DROP CONSTRAINT ck_test_shipment_cogs_failure");
            DemoRun run = demo.seed(ADMIN, DemoProfile.TINY, END);
            assertEquals("loader-engine-v31", run.version());
            assertEquals(3, run.fixedAssets());
            assertEquals(3, run.subscriptions());
            assertEquals(0, run.subscriptionInvoices());
            assertEquals(0, run.subscriptionPayments());
            assertTrue(assertShipmentCostsPost(ADMIN, run, context.getBean(PlatformService.class),
                    context.getBean(FulfillmentService.class),
                    context.getBean(CustomerReturnPostingWorkflowService.class),
                    context.getBean(AccountingService.class))
                    .signum() > 0);

            int journalCount = countShipmentCogsJournals(jdbc);
            assertEquals(run, demo.seed(ADMIN, DemoProfile.TINY, END));
            assertEquals(journalCount, countShipmentCogsJournals(jdbc));
        }
    }

    private static BigDecimal assertShipmentCostsPost(Actor actor, DemoRun run, PlatformService platform,
                                                      FulfillmentService fulfillment,
                                                      CustomerReturnPostingWorkflowService returnPosting,
                                                      AccountingService accounting) {
        BigDecimal totalCost = BigDecimal.ZERO;
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-")).toList()) {
            var cogsAccount = accounting.requireMappedAccount(actor, entity.id(), AccountRole.COGS);
            var inventoryAccount = accounting.requireMappedAccount(actor, entity.id(), AccountRole.INVENTORY);
            assertEquals("5000", cogsAccount.code(), entity.code());
            BigDecimal entityCost = BigDecimal.ZERO;
            int expectedJournalCount = 0;
            String orderPrefix = entity.code().equals("DEMO-RETAIL") ? "RETAIL-WEB-" : "B2B-";
            for (Shipment shipment : shipments(actor, fulfillment, entity.id())) {
                boolean recurringStockoutSale = entity.code().equals("DEMO-RETAIL")
                        && shipment.salesOrderReference().startsWith("DEMO-OUT-RTL-ORDER-");
                boolean serialHistorySale = shipment.salesOrderReference().startsWith("DEMO-SS-ORDER-");
                if (!shipment.salesOrderReference().startsWith(orderPrefix)
                        && !recurringStockoutSale && !serialHistorySale) continue;
                assertEquals(serialHistorySale ? "DELIVERED" : "IN_TRANSIT", shipment.status(), shipment.reference());
                for (var effect : fulfillment.shipmentStockEffects(actor, entity.id(), shipment.id())) {
                    BigDecimal cogsAmount = effect.stockValueChange().negate();
                    var source = accounting.sourceJournals(actor, entity.id(), "SHIPMENT_COGS",
                            effect.inventoryMovementId() + ":" + effect.inventoryMovementLineNumber(), 0, 10);
                    if (cogsAmount.signum() == 0) {
                        assertEquals(0, source.totalJournalCount());
                        continue;
                    }
                    assertTrue(cogsAmount.signum() > 0, effect.toString());
                    assertEquals(1, source.totalJournalCount(), effect.toString());
                    assertEquals(1, source.journals().entries().size(), effect.toString());
                    JournalEntry journal = source.journals().entries().getFirst();
                    assertEquals(JournalStatus.POSTED, journal.status());
                    assertEquals(effect.movementDate(), journal.journalDate());
                    assertEquals(entity.currency(), journal.currency());
                    assertJournalLine(journal, cogsAccount.id(), cogsAmount, BigDecimal.ZERO);
                    assertJournalLine(journal, inventoryAccount.id(), BigDecimal.ZERO, cogsAmount);
                    entityCost = entityCost.add(cogsAmount);
                    expectedJournalCount++;
                }
            }

            BigDecimal reportedCogs = accounting.profitAndLoss(actor, entity.id(), run.historyStartsOn(), run.endDate())
                    .rows().stream().filter(row -> row.accountId() == cogsAccount.id())
                    .map(row -> row.amount().negate()).findFirst().orElse(BigDecimal.ZERO);
            BigDecimal returnCogs = postedReturnCogs(actor, entity.id(), fulfillment, returnPosting);
            assertEquals(0, entityCost.subtract(returnCogs).compareTo(reportedCogs),
                    entity.code() + " shipment COGS less return reversals in profit");
            assertEquals(expectedJournalCount, shipmentJournals(actor, accounting, entity.id()).size(),
                    entity.code() + " has one journal per nonzero shipment movement line");

            var trialBalance = accounting.trialBalance(actor, entity.id(), run.endDate());
            BigDecimal debits = trialBalance.stream().map(row -> row.debitTotal())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal credits = trialBalance.stream().map(row -> row.creditTotal())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " trial balance");
            totalCost = totalCost.add(entityCost);
        }
        return totalCost;
    }

    private static BigDecimal postedReturnCogs(Actor actor, long entityId, FulfillmentService fulfillment,
                                               CustomerReturnPostingWorkflowService returnPosting) {
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        for (int pageNumber = 0; ; pageNumber++) {
            var receipts = fulfillment.searchReturns(actor, entityId, "DEMO-RET-FUL-", "POSTED", pageNumber, 100);
            for (var receipt : receipts.entries()) {
                CustomerReturnPostingResult result = returnPosting.customerReturnPostingResult(
                        actor, entityId, receipt.id());
                if (result.returnCogsJournalId() != null) value = value.add(result.inventoryValueRestored());
            }
            if (!receipts.hasNext()) return value;
        }
    }

    private static List<Shipment> shipments(Actor actor, FulfillmentService fulfillment, long entityId) {
        List<Shipment> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = fulfillment.searchShipments(actor, entityId, null, null, pageNumber, 100);
            result.addAll(page.entries());
            if (!page.hasNext()) return List.copyOf(result);
        }
    }

    private static void assertJournalLine(JournalEntry journal, long accountId,
                                          BigDecimal debit, BigDecimal credit) {
        var lines = journal.lines().stream().filter(line -> line.accountId() == accountId).toList();
        assertEquals(1, lines.size(), journal.reference());
        assertEquals(0, debit.compareTo(lines.getFirst().debit()), journal.reference());
        assertEquals(0, credit.compareTo(lines.getFirst().credit()), journal.reference());
    }

    private static List<JournalEntry> shipmentJournals(Actor actor, AccountingService accounting, long entityId) {
        List<JournalEntry> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = accounting.searchJournals(actor, entityId, "Shipment cost of goods sold",
                    JournalStatus.POSTED, pageNumber, 100);
            result.addAll(page.entries().stream().filter(journal -> journal.sourceType().equals("SHIPMENT_COGS"))
                    .toList());
            if (!page.hasNext()) return List.copyOf(result);
        }
    }

    private static int countShipmentCogsJournals(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE source_type = 'SHIPMENT_COGS'",
                Integer.class);
    }
}