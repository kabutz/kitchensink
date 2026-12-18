// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.ShipmentConfirmation;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.MovementCostPostingStatus;
import org.kitchensink.erp.workflow.api.MovementLineCostPosting;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Verifies shipment COGS orchestration through real module APIs and file-backed H2 transactions. */
@SpringBootTest(classes = ShipmentPostingWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ShipmentPostingWorkflowServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 1);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private ShipmentPostingWorkflowService workflow;
    @Autowired private PlatformService platform;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @MockitoSpyBean private AccountingService accounting;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private FulfillmentService fulfillment;

    private String suffix;

    /** Registers an isolated file-H2 database and the exact module migration locations. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", ShipmentPostingWorkflowServiceTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
        registry.add("spring.thymeleaf.prefix", () -> "classpath:/META-INF/kitchensink/templates/");
    }

    /** Creates the open Platform period required by the Accounting post. */
    @BeforeEach
    void createOpenFiscalPeriod() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("WF-FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "WF-FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
    }

    /** Posts the physical extended cost once and returns the stored result for exact retries. */
    @Test
    void shipmentPostingIsDatedBalancedAndIdempotent() {
        int journalCountBefore = shipmentJournalCount(1);
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        LocalDate shippedOn = DATE.plusDays(2);
        assertEquals(new BigDecimal("20.00"), inventory.valuation(VIEWER, scenario.entityId(),
                scenario.warehouseId()).totalValue());

        ShipmentCostPostingRun run = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), shippedOn);

        assertEquals(1, run.postings().size());
        var posting = run.postings().getFirst();
        assertEquals(MovementCostPostingStatus.POSTED, posting.status());
        assertEquals(new BigDecimal("20.00"), posting.cogsAmount());
        assertEquals(shippedOn, posting.movementDate());
        assertEquals("EUR", posting.currency());
        assertEquals(shippedOn, inventory.movement(VIEWER, scenario.entityId(),
                posting.inventoryMovementId()).movementDate());
        assertEquals(BigDecimal.ZERO.setScale(2), inventory.valuation(VIEWER, scenario.entityId(),
                scenario.warehouseId()).totalValue());
        var journal = accounting.journal(VIEWER, scenario.entityId(), posting.journalId());
        assertEquals("SHIPMENT_COGS", journal.sourceType());
        assertEquals(posting.inventoryMovementId() + ":" + posting.movementLineNumber(), journal.sourceReference());
        assertEquals(shippedOn, journal.journalDate());
        assertEquals(new BigDecimal("20.00"), journal.lines().getFirst().debit());
        assertEquals(new BigDecimal("20.00"), journal.lines().getLast().credit());
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, scenario.entityId(), scenario.orderId())
                .lines().getFirst().shippedQuantity());
        assertEquals("CONFIRMED", fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());

        assertEquals(run, workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), shippedOn));
        assertEquals(run, workflow.shipmentCostPostingRun(VIEWER, scenario.entityId(), run.runId()));
        assertEquals(journalCountBefore + 1, shipmentJournalCount(scenario.entityId()));
        assertThrows(IllegalArgumentException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), shippedOn.plusDays(1)));
        List<JournalLineRequest> originalLines = journal.lines().stream()
                .map(line -> new JournalLineRequest(line.accountId(), line.debit(), line.credit(),
                        line.costCenterId(), line.memo())).toList();
        assertThrows(IllegalArgumentException.class, () -> accounting.postBalanced(ADMIN, scenario.entityId(),
                "CONFLICTING-SHIPMENT-SOURCE", journal.sourceType(), journal.sourceReference(), shippedOn,
                "Conflicting shipment payload", originalLines));
    }

    /** A zero-value physical issue is recorded without creating an invalid zero journal. */
    @Test
    void zeroValueIssueCreatesExplicitNoValueOutcome() {
        int journalCountBefore = shipmentJournalCount(1);
        Scenario scenario = createScenario(BigDecimal.ZERO.setScale(2));
        ShipmentCostPostingRun run = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(1));

        assertEquals(1, run.postings().size());
        assertEquals(MovementCostPostingStatus.NO_VALUE, run.postings().getFirst().status());
        assertNull(run.postings().getFirst().journalId());
        assertEquals(BigDecimal.ZERO.setScale(2), run.postings().getFirst().cogsAmount());
        assertEquals(run, workflow.shipmentCostPostingRun(VIEWER, scenario.entityId(), run.runId()));
        assertEquals(journalCountBefore, shipmentJournalCount(scenario.entityId()));
    }

    /** Invalid command identifiers, dates, actors, and entity-scoped run IDs are rejected. */
    @Test
    void commandRejectsInvalidIdentifiersAndMissingRuns() {
        assertThrows(IllegalArgumentException.class,
                () -> workflow.confirmShipmentAndPostCogs(ADMIN, 0, 1, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.confirmShipmentAndPostCogs(ADMIN, 1, 0, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.confirmShipmentAndPostCogs(ADMIN, 1, 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.confirmShipmentAndPostCogs(null, 1, 1, DATE));
        assertThrows(IllegalArgumentException.class, () -> workflow.shipmentCostPostingRun(VIEWER, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> workflow.shipmentCostPostingRun(VIEWER, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.shipmentCostPostingRun(VIEWER, 1, Long.MAX_VALUE));
    }

    /** Missing COGS mapping after physical confirmation rolls every module's write back and permits retry. */
    @Test
    void accountingFailureRollsBackShipmentSalesInventoryAndWorkflowEvidence() {
        int journalCountBefore = shipmentJournalCount(1);
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        long cogsAccountId = accounting.requireMappedAccount(ADMIN, scenario.entityId(), AccountRole.COGS).id();
        accounting.clearAccountMapping(ADMIN, scenario.entityId(), AccountRole.COGS);

        try {
            assertThrows(IllegalArgumentException.class, () -> workflow.confirmShipmentAndPostCogs(
                    ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        } finally {
            accounting.mapAccount(ADMIN, scenario.entityId(), AccountRole.COGS, cogsAccountId);
        }

        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
        assertEquals(BigDecimal.ZERO.setScale(6), sales.order(VIEWER, scenario.entityId(), scenario.orderId())
                .lines().getFirst().shippedQuantity());
        assertEquals("ACTIVE", sales.reservations(VIEWER, scenario.entityId(), scenario.orderId())
                .getFirst().status());
        assertNull(sales.reservations(VIEWER, scenario.entityId(), scenario.orderId())
                .getFirst().inventoryMovementId());
        assertEquals(1, inventory.searchMovements(VIEWER, scenario.entityId(), scenario.skuCode(), 0, 20)
                .entries().size());
        assertEquals(journalCountBefore, shipmentJournalCount(scenario.entityId()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_shipment_cost_posting_run "
                + "WHERE entity_id = ? AND shipment_id = ?", Integer.class,
                scenario.entityId(), scenario.shipmentId()));
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, scenario.entityId(), scenario.shipmentId()).isEmpty());

        ShipmentCostPostingRun retry = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        assertEquals(MovementCostPostingStatus.POSTED, retry.postings().getFirst().status());
        assertEquals(journalCountBefore + 1, shipmentJournalCount(scenario.entityId()));
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, scenario.entityId(), scenario.orderId())
                .lines().getFirst().shippedQuantity());
    }

    /** Cross-entity requests and non-administrator writes fail before any shipment effect. */
    @Test
    void rejectsDeniedAndForeignEntityRequests() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        String otherCode = "WF-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other Workflow books", "GBP");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherCode)).findFirst().orElseThrow().id();

        assertThrows(SecurityException.class, () -> workflow.confirmShipmentAndPostCogs(
                VIEWER, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, otherEntityId, scenario.shipmentId(), DATE.plusDays(1)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
        assertTrue(fulfillment.shipmentStockEffects(VIEWER, scenario.entityId(), scenario.shipmentId()).isEmpty());
    }

    /** A missing conditional confirmation outcome fails before reading or posting physical effects. */
    @Test
    void rejectsMissingConfirmationOutcome() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doReturn(null).when(fulfillment).confirmShipment(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()), eq(DATE.plusDays(2)));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** Empty, nonpositive, and duplicate movement IDs from a confirmation are rejected. */
    @Test
    void rejectsInvalidMovementIdentifiersFromConfirmation() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doReturn(new ShipmentConfirmation(true, List.of())).when(fulfillment).confirmShipment(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()), eq(DATE.plusDays(2)));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doReturn(new ShipmentConfirmation(true, List.of(0L))).when(fulfillment).confirmShipment(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()), eq(DATE.plusDays(2)));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doReturn(new ShipmentConfirmation(true, List.of(1L, 1L))).when(fulfillment).confirmShipment(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()), eq(DATE.plusDays(2)));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** Null or empty effects after a physical confirmation cause a full transaction rollback. */
    @Test
    void rejectsNullOrEmptyStockEffects() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doReturn(Collections.singletonList(null)).when(fulfillment).shipmentStockEffects(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doReturn(List.of()).when(fulfillment).shipmentStockEffects(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** A stock effect with a foreign entity is rejected and physical confirmation rolls back. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsStockEffectForAnotherEntity() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withEntity(effect, scenario.entityId() + 1)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** Mismatched source currency is rejected and the actual lower-module confirmation rolls back. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsEffectCurrencyThatDiffersFromEntityFunctionalCurrency() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withCurrency(effect, "GBP")).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
        assertEquals(BigDecimal.ZERO.setScale(6), sales.order(VIEWER, scenario.entityId(), scenario.orderId())
                .lines().getFirst().shippedQuantity());
    }

    /** Mismatched physical date is rejected before a journal or completed run is retained. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsEffectDateThatDiffersFromRequestedShipmentDate() {
        int journalCountBefore = shipmentJournalCount(1);
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        LocalDate shippedOn = DATE.plusDays(2);
        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withMovementDate(effect, shippedOn.plusDays(1))).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), shippedOn));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
        assertEquals(journalCountBefore, shipmentJournalCount(scenario.entityId()));
    }

    /** A positive signed stock-value effect is rejected and all lower-module writes roll back. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsPositiveSignedStockValueChange() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withStockValueChange(effect, BigDecimal.ONE)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** Null dates, currencies, costs, returns, and non-issue effect types fail closed. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsMalformedStockEffectEvidence() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withMovementDate(effect, null)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withCurrency(effect, null)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withStockValueChange(effect, null)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withReturnId(effect, 1L)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));

        doAnswer(invocation -> ((List<FulfillmentStockEffect>) invocation.callRealMethod()).stream()
                .map(effect -> withType(effect, StockEffectType.RETURN_RESTOCK)).toList())
                .when(fulfillment).shipmentStockEffects(eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()));
        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** The returned effect movement set must exactly match the producer confirmation IDs. */
    @Test
    @SuppressWarnings("unchecked")
    void rejectsMismatchedConfirmedMovementSet() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doAnswer(invocation -> {
            ShipmentConfirmation confirmation = (ShipmentConfirmation) invocation.callRealMethod();
            List<Long> movementIds = new ArrayList<>(confirmation.inventoryMovementIds());
            movementIds.add(movementIds.getFirst() + 1);
            return new ShipmentConfirmation(true, movementIds);
        }).when(fulfillment).confirmShipment(
                eq(ADMIN), eq(scenario.entityId()), eq(scenario.shipmentId()), eq(DATE.plusDays(2)));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** A mapped COGS account with the wrong role type cannot post after physical confirmation. */
    @Test
    void rejectsWrongMappedAccountType() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        doReturn(new AccountingAccount(1, scenario.entityId(), "WRONG", "Wrong role type",
                AccountType.ASSET, null, true)).when(accounting).requireMappedAccount(
                eq(ADMIN), eq(scenario.entityId()), eq(AccountRole.COGS));

        assertThrows(IllegalStateException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2)));
        assertEquals("PACKED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
    }

    /** A legacy physical confirmation cannot be silently backfilled by the atomic command. */
    @Test
    void rejectsPreviouslyConfirmedShipmentWithoutWorkflowRun() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        fulfillment.confirmShipment(ADMIN, scenario.entityId(), scenario.shipmentId());

        assertThrows(IllegalArgumentException.class, () -> workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE));
        assertEquals("CONFIRMED",
                fulfillment.shipment(VIEWER, scenario.entityId(), scenario.shipmentId()).status());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_shipment_cost_posting_run "
                + "WHERE entity_id = ? AND shipment_id = ?", Integer.class,
                scenario.entityId(), scenario.shipmentId()));
    }

    /** Concurrent identical requests converge on one movement, one journal, and one Workflow result. */
    @Test
    void concurrentIdenticalRequestsReturnOneCompletedRun() throws Exception {
        int journalCountBefore = shipmentJournalCount(1);
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        LocalDate shippedOn = DATE.plusDays(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<ShipmentCostPostingRun> first = CompletableFuture.supplyAsync(
                    () -> confirmAtGate(ready, start, scenario, shippedOn), executor);
            CompletableFuture<ShipmentCostPostingRun> second = CompletableFuture.supplyAsync(
                    () -> confirmAtGate(ready, start, scenario, shippedOn), executor);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            ShipmentCostPostingRun firstRun = first.get(20, TimeUnit.SECONDS);
            ShipmentCostPostingRun secondRun = second.get(20, TimeUnit.SECONDS);
            assertEquals(firstRun, secondRun);
            assertEquals(1, firstRun.postings().size());
            assertEquals(journalCountBefore + 1, shipmentJournalCount(scenario.entityId()));
            assertEquals(1, fulfillment.shipmentStockEffects(VIEWER, scenario.entityId(),
                    scenario.shipmentId()).size());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_shipment_cost_posting_run "
                    + "WHERE entity_id = ? AND shipment_id = ?", Integer.class,
                    scenario.entityId(), scenario.shipmentId()));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** The run and its journal linkage remain readable after a second context reopens file-H2. */
    @Test
    void postingRunSurvivesFileDatabaseReload() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        ShipmentCostPostingRun run = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ShipmentPostingWorkflowTestApplication.class).web(WebApplicationType.NONE)
                .properties(contextProperties(databaseUrl())).run()) {
            ShipmentPostingWorkflowService reloadedWorkflow = reloaded.getBean(ShipmentPostingWorkflowService.class);
            AccountingService reloadedAccounting = reloaded.getBean(AccountingService.class);
            assertEquals(run, reloadedWorkflow.shipmentCostPostingRun(ADMIN, scenario.entityId(), run.runId()));
            assertEquals(run.postings().getFirst().journalId(), reloadedAccounting.journal(VIEWER,
                    scenario.entityId(), run.postings().getFirst().journalId()).id());
        }
    }

    /** The base-36 journal reference remains bounded and injective at the identifier limits. */
    @Test
    void journalReferenceHandlesMaximumMovementAndLineIdentifiers() {
        String reference = JdbcShipmentPostingWorkflowService.journalReference(Long.MAX_VALUE, Integer.MAX_VALUE);
        assertEquals(20, reference.length());
        assertTrue(reference.startsWith("S"));
        assertFalse(reference.equals(JdbcShipmentPostingWorkflowService.journalReference(
                Long.MAX_VALUE - 1, Integer.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class,
                () -> JdbcShipmentPostingWorkflowService.journalReference(0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> JdbcShipmentPostingWorkflowService.journalReference(1, 0));
    }

    /** Public immutable posting values reject inconsistent identities, dates, statuses, and amounts. */
    @Test
    void postingValueObjectsRejectInvalidInvariants() {
        assertThrows(IllegalArgumentException.class, () -> new MovementLineCostPosting(0, 1,
                MovementCostPostingStatus.POSTED, 1L, DATE, "EUR", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new MovementLineCostPosting(1, 0,
                MovementCostPostingStatus.POSTED, 1L, DATE, "EUR", BigDecimal.ONE));
        assertThrows(NullPointerException.class, () -> new MovementLineCostPosting(1, 1,
                null, 1L, DATE, "EUR", BigDecimal.ONE));
        assertThrows(NullPointerException.class, () -> new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.POSTED, 1L, null, "EUR", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.POSTED, 1L, DATE, "EU", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.POSTED, 1L, DATE, "EUR", BigDecimal.ONE.negate()));
        assertThrows(IllegalArgumentException.class, () -> new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.POSTED, null, DATE, "EUR", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.NO_VALUE, 1L, DATE, "EUR", BigDecimal.ZERO));
        MovementLineCostPosting noValue = new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.NO_VALUE, null, DATE, "EUR", BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> new ShipmentCostPostingRun(0, 1, 1,
                DATE, List.of(noValue)));
        assertThrows(NullPointerException.class, () -> new ShipmentCostPostingRun(1, 1, 1,
                null, List.of(noValue)));
        assertThrows(IllegalArgumentException.class, () -> new ShipmentCostPostingRun(1, 1, 1,
                DATE, List.of()));
        MovementLineCostPosting wrongDate = new MovementLineCostPosting(1, 1,
                MovementCostPostingStatus.NO_VALUE, null, DATE.plusDays(1), "EUR", BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> new ShipmentCostPostingRun(1, 1, 1,
                DATE, List.of(wrongDate)));
    }

    /** Creates public-module customers, stock, a Sales reservation, and one packed shipment. */
    private Scenario createScenario(BigDecimal unitCost) {
        String customerReference = "WF-CUST-" + suffix;
        jdbc.update("INSERT INTO crm_account (entity_id, reference, name, account_type, customer_identifier, "
                        + "credit_status) VALUES (1, ?, ?, 'ORGANIZATION', ?, 'APPROVED')",
                customerReference, "Workflow customer " + suffix, "WF-CUSTOMER-" + suffix);
        long accountId = jdbc.queryForObject("SELECT id FROM crm_account WHERE entity_id = 1 AND reference = ?",
                Long.class, customerReference);
        String family = "WF-FAM-" + suffix;
        String category = "WF-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Workflow family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Workflow category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String skuCode = "WF-SKU-" + suffix;
        long skuId = catalog.createProduct(ADMIN, 1, skuCode, "Workflow pump " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long taxCategoryId = jdbc.queryForObject("SELECT id FROM pricing_tax_category "
                + "WHERE entity_id = 1 AND code = 'STANDARD'", Long.class);
        String bookCode = "WF-BOOK-" + suffix;
        jdbc.update("INSERT INTO pricing_price_book (entity_id, code, name, channel, currency, markup_percent, "
                        + "status, created_by) VALUES (1, ?, ?, 'B2C', 'EUR', 0, 'ACTIVE', 'admin')",
                bookCode, "Workflow book " + suffix);
        long priceBookId = jdbc.queryForObject("SELECT id FROM pricing_price_book WHERE entity_id = 1 AND code = ?",
                Long.class, bookCode);
        jdbc.update("INSERT INTO pricing_price_book_item (entity_id, price_book_id, sku_id, unit_price, "
                        + "tax_category_id) VALUES (1, ?, ?, 100.00, ?)", priceBookId, skuId, taxCategoryId);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "WF-WH-" + suffix,
                "Workflow warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "WF-BIN-" + suffix, "Workflow pick bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "WF-REC-" + suffix, binId, DATE,
                "Workflow shipment stock", List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA",
                        unitCost, null, null, List.of(), "Workflow test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long orderId = sales.createOrder(ADMIN, 1, "WF-ORDER-" + suffix, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "WF-RES-" + suffix,
                BigDecimal.ONE, DATE, null, null);
        long waveId = fulfillment.createPickWave(ADMIN, 1, "WF-WAVE-" + suffix, orderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, BigDecimal.ONE);
        long shipmentId = fulfillment.createShipment(ADMIN, 1, "WF-SHIP-" + suffix, waveId,
                "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, 1, shipmentId, "WF-PARCEL-" + suffix,
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 1, BigDecimal.ONE);
        List<org.kitchensink.erp.fulfillment.api.ShippingRate> rates = fulfillment.simulateRates(
                ADMIN, 1, shipmentId, "WF-RATE-" + suffix);
        fulfillment.selectRate(ADMIN, 1, shipmentId, rates.getLast().id());
        fulfillment.markPacked(ADMIN, 1, shipmentId);
        return new Scenario(1, orderId, shipmentId, skuId, skuCode, warehouseId);
    }

    /** Starts a Workflow command at the same synchronization barrier as its concurrent peer. */
    private ShipmentCostPostingRun confirmAtGate(CountDownLatch ready, CountDownLatch start,
                                                  Scenario scenario, LocalDate shippedOn) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to start concurrent Workflow requests.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to start Workflow request.", ex);
        }
        return workflow.confirmShipmentAndPostCogs(ADMIN, scenario.entityId(), scenario.shipmentId(), shippedOn);
    }

    /** Counts existing shipment posting journals for an entity within the bounded test-result page. */
    private int shipmentJournalCount(long entityId) {
        return accounting.searchJournals(VIEWER, entityId, "Shipment cost of goods sold",
                JournalStatus.POSTED, 0, 100).entries().size();
    }

    /** Copies an effect while changing only its entity for a defensive-boundary test. */
    private FulfillmentStockEffect withEntity(FulfillmentStockEffect effect, long entityId) {
        return new FulfillmentStockEffect(entityId, effect.shipmentId(), effect.returnId(), effect.salesLineNumber(),
                effect.inventoryMovementId(), effect.inventoryMovementLineNumber(), effect.sourceIssueMovementId(),
                effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(), effect.unitCode(),
                effect.batchCode(), effect.serialCode(), effect.quantity(), effect.stockQuantityChange(),
                effect.stockValueChange(), effect.currency(), effect.movementDate(), effect.binId(), effect.type());
    }

    /** Copies an effect while changing only its functional currency for a defensive-boundary test. */
    private FulfillmentStockEffect withCurrency(FulfillmentStockEffect effect, String currency) {
        return new FulfillmentStockEffect(effect.entityId(), effect.shipmentId(), effect.returnId(),
                effect.salesLineNumber(), effect.inventoryMovementId(), effect.inventoryMovementLineNumber(),
                effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(),
                effect.unitCode(), effect.batchCode(), effect.serialCode(), effect.quantity(),
                effect.stockQuantityChange(), effect.stockValueChange(), currency, effect.movementDate(),
                effect.binId(), effect.type());
    }

    /** Copies an effect while changing only its return identity for a defensive-boundary test. */
    private FulfillmentStockEffect withReturnId(FulfillmentStockEffect effect, Long returnId) {
        return new FulfillmentStockEffect(effect.entityId(), effect.shipmentId(), returnId, effect.salesLineNumber(),
                effect.inventoryMovementId(), effect.inventoryMovementLineNumber(), effect.sourceIssueMovementId(),
                effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(), effect.unitCode(),
                effect.batchCode(), effect.serialCode(), effect.quantity(), effect.stockQuantityChange(),
                effect.stockValueChange(), effect.currency(), effect.movementDate(), effect.binId(), effect.type());
    }

    /** Copies an effect while changing only its category for a defensive-boundary test. */
    private FulfillmentStockEffect withType(FulfillmentStockEffect effect, StockEffectType type) {
        return new FulfillmentStockEffect(effect.entityId(), effect.shipmentId(), effect.returnId(),
                effect.salesLineNumber(), effect.inventoryMovementId(), effect.inventoryMovementLineNumber(),
                effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(),
                effect.unitCode(), effect.batchCode(), effect.serialCode(), effect.quantity(),
                effect.stockQuantityChange(), effect.stockValueChange(), effect.currency(), effect.movementDate(),
                effect.binId(), type);
    }

    /** Copies an effect while changing only its physical date for a defensive-boundary test. */
    private FulfillmentStockEffect withMovementDate(FulfillmentStockEffect effect, LocalDate movementDate) {
        return new FulfillmentStockEffect(effect.entityId(), effect.shipmentId(), effect.returnId(),
                effect.salesLineNumber(), effect.inventoryMovementId(), effect.inventoryMovementLineNumber(),
                effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(),
                effect.unitCode(), effect.batchCode(), effect.serialCode(), effect.quantity(),
                effect.stockQuantityChange(), effect.stockValueChange(), effect.currency(), movementDate,
                effect.binId(), effect.type());
    }

    /** Copies an effect while changing only its signed stock-value change for a defensive-boundary test. */
    private FulfillmentStockEffect withStockValueChange(FulfillmentStockEffect effect, BigDecimal valueChange) {
        return new FulfillmentStockEffect(effect.entityId(), effect.shipmentId(), effect.returnId(),
                effect.salesLineNumber(), effect.inventoryMovementId(), effect.inventoryMovementLineNumber(),
                effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(),
                effect.unitCode(), effect.batchCode(), effect.serialCode(), effect.quantity(),
                effect.stockQuantityChange(), valueChange, effect.currency(), effect.movementDate(),
                effect.binId(), effect.type());
    }

    /** Returns the isolated H2 file URL shared with a fresh application context. */
    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("workflow-posting").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    /** Properties for reopening the exact file database in a second application context. */
    private static String[] contextProperties(String url) {
        return new String[]{"spring.datasource.url=" + url, "spring.datasource.username=sa",
                "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off",
                "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/"};
    }

    /** Immutable identities needed by the integration assertions. */
    private record Scenario(long entityId, long orderId, long shipmentId,
                            long skuId, String skuCode, long warehouseId) {}
}