// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.fulfillment.api.ShipmentConfirmation;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
    @MockitoSpyBean private PlatformService platform;
    @Autowired private CatalogService catalog;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private CustomerReturnPostingWorkflowService customerReturnWorkflow;
    @MockitoSpyBean private AccountingService accounting;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private FulfillmentService fulfillment;
    @Autowired private PlatformTransactionManager transactionManager;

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

    /** A restocked return restores only the verified original shipment value and is exactly retryable. */
    @Test
    void restockReturnPostsOneCogsReversalAndExactRetry() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        ShipmentCostPostingRun sourceRun = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long authorizationId = approveReturn(scenario, "RESTOCK", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "RESTOCK", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        ReturnPeriod returnPeriod = createReturnPeriod();
        LocalDate dispositionDate = returnPeriod.date();

        CustomerReturnPostingResult result = customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate);

        assertEquals(1, result.lines().size());
        var line = result.lines().getFirst();
        assertEquals(sourceRun.postings().getFirst().journalId(), line.sourceCogsJournalId());
        assertEquals(MovementCostPostingStatus.POSTED, line.sourcePostingStatus());
        assertEquals(StockEffectType.RETURN_RESTOCK, line.effectType());
        assertDecimal(new BigDecimal("1.000000"), result.restockedQuantity());
        assertDecimal(BigDecimal.ZERO, result.scrappedQuantity());
        assertDecimal(new BigDecimal("20.00"), result.inventoryValueRestored());
        assertEquals("POSTED", fulfillment.returnDocument(VIEWER, scenario.entityId(), returnId).status());
        assertDecimal(new BigDecimal("20.00"), inventory.valuation(VIEWER, scenario.entityId(),
                scenario.warehouseId()).totalValue());
        assertReturnJournal(result, scenario.entityId(), new BigDecimal("20.00"));
        assertEquals(result, customerReturnWorkflow.customerReturnPostingResult(ADMIN,
                scenario.entityId(), returnId));
        assertThrows(SecurityException.class, () -> customerReturnWorkflow.customerReturnPostingResult(
                VIEWER, scenario.entityId(), returnId));
        assertEquals(result, customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate));
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId() + 1, dispositionDate));
        assertEquals(1, returnJournalCount(scenario.entityId(), returnId));

        accounting.closePeriod(ADMIN, scenario.entityId(), returnPeriod.id(), "Close after posted customer return");
        assertEquals(result, customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate));
    }

    /** Scrap remains outside on-hand stock and does not manufacture an Inventory/COGS journal. */
    @Test
    void scrappedReturnPersistsNoValueWithoutCogsReversal() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        workflow.confirmShipmentAndPostCogs(ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long authorizationId = approveReturn(scenario, "SCRAP", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "SCRAP", authorizationId, BigDecimal.ONE,
                ReturnCondition.DAMAGED);
        long journalCountBefore = returnJournalCount(scenario.entityId(), returnId);

        CustomerReturnPostingResult result = customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3));

        assertEquals(StockEffectType.RETURN_SCRAP, result.lines().getFirst().effectType());
        assertDecimal(BigDecimal.ZERO, result.restockedQuantity());
        assertDecimal(BigDecimal.ONE, result.scrappedQuantity());
        assertDecimal(BigDecimal.ZERO, result.inventoryValueRestored());
        assertNull(result.returnCogsJournalId());
        assertEquals(new BigDecimal("0.00"), fulfillment.returnStockEffects(VIEWER,
                scenario.entityId(), returnId).getFirst().stockValueChange());
        assertDecimal(BigDecimal.ZERO, inventory.valuation(VIEWER, scenario.entityId(),
                scenario.warehouseId()).totalValue());
        assertEquals(journalCountBefore, returnJournalCount(scenario.entityId(), returnId));
        assertEquals(result, customerReturnWorkflow.customerReturnPostingResult(ADMIN, scenario.entityId(), returnId));
    }

    /** Scrap and successive restocks consume the cumulative-cent delta from one original issue line. */
    @Test
    void partialScrapAndRestockConserveCumulativeCents() {
        Scenario scenario = createScenario(new BigDecimal("0.006667"), new BigDecimal("3"));
        ShipmentCostPostingRun sourceRun = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        assertDecimal(new BigDecimal("0.02"), sourceRun.postings().getFirst().cogsAmount());
        long authorizationId = approveReturn(scenario, "PARTIAL", new BigDecimal("3"));
        ReturnCondition[] conditions = {ReturnCondition.DAMAGED, ReturnCondition.RESTOCKABLE,
                ReturnCondition.RESTOCKABLE};
        BigDecimal[] expectedValues = {new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("0.01")};

        for (int index = 0; index < conditions.length; index++) {
            String suffix = "PARTIAL-" + (index + 1);
            long returnId = inspectedReturn(scenario, suffix, authorizationId, BigDecimal.ONE, conditions[index]);
            CustomerReturnPostingResult result = customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                    ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3));
            assertDecimal(expectedValues[index], result.inventoryValueRestored());
            assertEquals(sourceRun.postings().getFirst().journalId(),
                    result.lines().getFirst().sourceCogsJournalId());
            if (expectedValues[index].signum() == 0) {
                assertNull(result.returnCogsJournalId());
            } else {
                assertNotNull(result.returnCogsJournalId());
            }
        }

        assertEquals(1, returnJournalCountForOrder(scenario.entityId(), scenario.orderId()));
        assertDecimal(new BigDecimal("0.01"), inventory.valuation(VIEWER, scenario.entityId(),
                scenario.warehouseId()).totalValue());
    }

    /** A zero-value shipment remains explicit and a restocked zero-value return creates no journal. */
    @Test
    void noValueShipmentReturnKeepsNoJournalOutcome() {
        Scenario scenario = createScenario(BigDecimal.ZERO.setScale(2));
        ShipmentCostPostingRun sourceRun = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        assertEquals(MovementCostPostingStatus.NO_VALUE, sourceRun.postings().getFirst().status());
        long authorizationId = approveReturn(scenario, "NO-VALUE", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "NO-VALUE", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);

        CustomerReturnPostingResult result = customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3));

        assertEquals(MovementCostPostingStatus.NO_VALUE, result.lines().getFirst().sourcePostingStatus());
        assertNull(result.lines().getFirst().sourceCogsJournalId());
        assertDecimal(BigDecimal.ZERO, result.inventoryValueRestored());
        assertNull(result.returnCogsJournalId());
        assertEquals(0, returnJournalCount(scenario.entityId(), returnId));
    }

    /** An already-posted physical-only disposition cannot be adopted as a Workflow COGS posting. */
    @Test
    void legacyPhysicalReturnCannotBeAdoptedByWorkflow() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        workflow.confirmShipmentAndPostCogs(ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long authorizationId = approveReturn(scenario, "LEGACY", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "LEGACY", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        fulfillment.postReturnDisposition(ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3));

        assertEquals("POSTED", fulfillment.returnDocument(VIEWER, scenario.entityId(), returnId).status());
        assertFalse(fulfillment.returnStockEffects(VIEWER, scenario.entityId(), returnId).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3)));
        assertEquals(0, returnJournalCount(scenario.entityId(), returnId));
        assertThrows(IllegalArgumentException.class,
                () -> customerReturnWorkflow.customerReturnPostingResult(ADMIN, scenario.entityId(), returnId));
    }

    /** Accounting reversal waits for the entity/source guard while Workflow commits the physical disposition. */
    @Test
    void sourceJournalReversalSerializesWithReturnDisposition() throws Exception {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        ShipmentCostPostingRun sourceRun = workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long sourceJournalId = sourceRun.postings().getFirst().journalId();
        long authorizationId = approveReturn(scenario, "RACE", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "RACE", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        CountDownLatch reverseStarted = new CountDownLatch(1);
        AtomicReference<CompletableFuture<Void>> reversalTask = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CustomerReturnPostingResult result = new TransactionTemplate(transactionManager).execute(status -> {
                jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class,
                        scenario.entityId());
                CustomerReturnPostingResult posted = customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                        ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3));
                CompletableFuture<Void> reversal = CompletableFuture.runAsync(() -> {
                    reverseStarted.countDown();
                    accounting.reverseJournal(ADMIN, scenario.entityId(), sourceJournalId,
                            "WF-REVERSE-RACE-" + suffix, DATE.plusDays(4),
                            "Reverse after return transaction releases lock");
                }, executor);
                reversalTask.set(reversal);
                try {
                    assertTrue(reverseStarted.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("test was interrupted while starting journal reversal", exception);
                }
                assertFalse(reversal.isDone(), "reversal must wait for Workflow's shared entity/source lock");
                return posted;
            });
            assertNotNull(result);
            reversalTask.get().get(10, TimeUnit.SECONDS);
            assertDecimal(new BigDecimal("20.00"), result.inventoryValueRestored());
            assertEquals(1, returnJournalCount(scenario.entityId(), returnId));
            assertEquals(JournalStatus.REVERSED,
                    accounting.journal(VIEWER, scenario.entityId(), sourceJournalId).status());
            assertEquals(result, customerReturnWorkflow.customerReturnPostingResult(
                    ADMIN, scenario.entityId(), returnId));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** Concurrent identical dispositions share one durable result, one Fulfillment effect set and one return journal. */
    @Test
    void concurrentExactCustomerReturnDispositionsConverge() throws Exception {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        workflow.confirmShipmentAndPostCogs(ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long authorizationId = approveReturn(scenario, "CONCURRENT", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "CONCURRENT", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        LocalDate dispositionDate = DATE.plusDays(3);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<CustomerReturnPostingResult> first = CompletableFuture.supplyAsync(
                    () -> disposeAtGate(ready, start, scenario, returnId, dispositionDate), executor);
            CompletableFuture<CustomerReturnPostingResult> second = CompletableFuture.supplyAsync(
                    () -> disposeAtGate(ready, start, scenario, returnId, dispositionDate), executor);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            CustomerReturnPostingResult result = first.get(20, TimeUnit.SECONDS);
            assertEquals(result, second.get(20, TimeUnit.SECONDS));
            assertDecimal(new BigDecimal("20.00"), result.inventoryValueRestored());
            assertEquals(1, returnJournalCount(scenario.entityId(), returnId));
            assertEquals(1, returnJournalCountForOrder(scenario.entityId(), scenario.orderId()));
            assertEquals(1, fulfillment.returnStockEffects(VIEWER, scenario.entityId(), returnId).size());
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** Missing and reversed shipment source journals fail before any return disposition or COGS posting. */
    @Test
    void missingOrReversedShipmentCogsEvidenceFailsClosed() {
        Scenario missing = createScenario(new BigDecimal("20.00"), BigDecimal.ONE, "MISSING");
        fulfillment.confirmShipment(ADMIN, missing.entityId(), missing.shipmentId());
        long missingAuthorization = approveReturn(missing, "MISSING-COGS", BigDecimal.ONE);
        long missingReturn = inspectedReturn(missing, "MISSING-COGS", missingAuthorization,
                BigDecimal.ONE, ReturnCondition.RESTOCKABLE);
        assertThrows(SecurityException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                VIEWER, missing.entityId(), missingReturn, missing.binId(), DATE.plusDays(3)));
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, missing.entityId() + 1, missingReturn, missing.binId(), DATE.plusDays(3)));
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, missing.entityId(), missingReturn, 0, DATE.plusDays(3)));
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, missing.entityId(), missingReturn, missing.binId(), DATE.plusDays(3)));
        assertEquals("INSPECTED", fulfillment.returnDocument(VIEWER, missing.entityId(), missingReturn).status());
        assertTrue(fulfillment.returnStockEffects(VIEWER, missing.entityId(), missingReturn).isEmpty());
        assertEquals(0, returnJournalCount(missing.entityId(), missingReturn));
        assertThrows(IllegalArgumentException.class,
                () -> customerReturnWorkflow.customerReturnPostingResult(ADMIN, missing.entityId(), missingReturn));

        Scenario reversed = createScenario(new BigDecimal("20.00"), BigDecimal.ONE, "REVERSED");
        ShipmentCostPostingRun run = workflow.confirmShipmentAndPostCogs(
                ADMIN, reversed.entityId(), reversed.shipmentId(), DATE.plusDays(2));
        long reversedAuthorization = approveReturn(reversed, "REVERSED-COGS", BigDecimal.ONE);
        long reversedReturn = inspectedReturn(reversed, "REVERSED-COGS", reversedAuthorization,
                BigDecimal.ONE, ReturnCondition.RESTOCKABLE);
        accounting.reverseJournal(ADMIN, reversed.entityId(), run.postings().getFirst().journalId(),
                "WF-REVERSE-" + suffix, DATE.plusDays(3), "Reverse source COGS before return disposition");

        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, reversed.entityId(), reversedReturn, reversed.binId(), DATE.plusDays(4)));
        assertEquals("INSPECTED", fulfillment.returnDocument(VIEWER, reversed.entityId(), reversedReturn).status());
        assertTrue(fulfillment.returnStockEffects(VIEWER, reversed.entityId(), reversedReturn).isEmpty());
        assertEquals(0, returnJournalCount(reversed.entityId(), reversedReturn));
    }

    /** Closed Accounting periods and audit failures leave the physical receipt and Workflow map untouched. */
    @Test
    void closedPeriodAndAuditFailureRollBackDispositionAndJournal() {
        Scenario closed = createScenario(new BigDecimal("20.00"), BigDecimal.ONE, "CLOSED");
        workflow.confirmShipmentAndPostCogs(ADMIN, closed.entityId(), closed.shipmentId(), DATE.plusDays(2));
        long closedAuthorization = approveReturn(closed, "CLOSED", BigDecimal.ONE);
        long closedReturn = inspectedReturn(closed, "CLOSED", closedAuthorization, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        ReturnPeriod closedPeriod = createReturnPeriod();
        accounting.closePeriod(ADMIN, closed.entityId(), closedPeriod.id(), "Close before customer return");
        assertThrows(IllegalArgumentException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, closed.entityId(), closedReturn, closed.binId(), closedPeriod.date()));
        assertEquals("INSPECTED", fulfillment.returnDocument(VIEWER, closed.entityId(), closedReturn).status());
        assertEquals(0, returnJournalCount(closed.entityId(), closedReturn));

        Scenario scenario = createScenario(new BigDecimal("20.00"), BigDecimal.ONE, "AUDIT");
        workflow.confirmShipmentAndPostCogs(ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long authorizationId = approveReturn(scenario, "AUDIT", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "AUDIT", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        AtomicInteger failures = new AtomicInteger(1);
        doAnswer(invocation -> {
            String description = invocation.getArgument(1);
            if (description.startsWith("Workflow posted customer return") && failures.getAndDecrement() > 0) {
                throw new IllegalStateException("injected return audit failure");
            }
            return invocation.callRealMethod();
        }).when(platform).recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(IllegalStateException.class, () -> customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3)));
        assertEquals("INSPECTED", fulfillment.returnDocument(VIEWER, scenario.entityId(), returnId).status());
        assertTrue(fulfillment.returnStockEffects(VIEWER, scenario.entityId(), returnId).isEmpty());
        assertEquals(0, returnJournalCount(scenario.entityId(), returnId));
        assertThrows(IllegalArgumentException.class,
                () -> customerReturnWorkflow.customerReturnPostingResult(ADMIN, scenario.entityId(), returnId));

        assertEquals(new BigDecimal("20.00"), customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), DATE.plusDays(3)).inventoryValueRestored());
        assertEquals(1, returnJournalCount(scenario.entityId(), returnId));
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

    /** The disposition, source-line outcomes, and return journal mapping survive a file-H2 reload. */
    @Test
    void customerReturnResultSurvivesFileDatabaseReload() {
        Scenario scenario = createScenario(new BigDecimal("20.00"));
        workflow.confirmShipmentAndPostCogs(ADMIN, scenario.entityId(), scenario.shipmentId(), DATE.plusDays(2));
        long authorizationId = approveReturn(scenario, "RELOAD", BigDecimal.ONE);
        long returnId = inspectedReturn(scenario, "RELOAD", authorizationId, BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        LocalDate dispositionDate = DATE.plusDays(3);
        CustomerReturnPostingResult result = customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate);

        try (ConfigurableApplicationContext reloaded = new SpringApplicationBuilder(
                ShipmentPostingWorkflowTestApplication.class).web(WebApplicationType.NONE)
                .properties(contextProperties(databaseUrl())).run()) {
            CustomerReturnPostingWorkflowService reloadedWorkflow =
                    reloaded.getBean(CustomerReturnPostingWorkflowService.class);
            assertEquals(result, reloadedWorkflow.customerReturnPostingResult(ADMIN, scenario.entityId(), returnId));
            assertEquals(result, reloadedWorkflow.postReturnDispositionAndReverseCogs(
                    ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate));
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
        return createScenario(unitCost, BigDecimal.ONE, "");
    }

    private Scenario createScenario(BigDecimal unitCost, BigDecimal quantity) {
        return createScenario(unitCost, quantity, "");
    }

    private Scenario createScenario(BigDecimal unitCost, BigDecimal quantity, String label) {
        String key = suffix + (label.isBlank() ? "" : "-" + label);
        String customerReference = "WF-CUST-" + key;
        jdbc.update("INSERT INTO crm_account (entity_id, reference, name, account_type, customer_identifier, "
                        + "credit_status) VALUES (1, ?, ?, 'ORGANIZATION', ?, 'APPROVED')",
                customerReference, "Workflow customer " + key, "WF-CUSTOMER-" + key);
        long accountId = jdbc.queryForObject("SELECT id FROM crm_account WHERE entity_id = 1 AND reference = ?",
                Long.class, customerReference);
        String family = "WF-FAM-" + key;
        String category = "WF-CAT-" + key;
        catalog.createFamily(ADMIN, 1, family, "Workflow family " + key);
        catalog.createCategory(ADMIN, 1, category, "Workflow category " + key, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String skuCode = "WF-SKU-" + key;
        long skuId = catalog.createProduct(ADMIN, 1, skuCode, "Workflow pump " + key,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long taxCategoryId = jdbc.queryForObject("SELECT id FROM pricing_tax_category "
                + "WHERE entity_id = 1 AND code = 'STANDARD'", Long.class);
        String bookCode = "WF-BOOK-" + key;
        jdbc.update("INSERT INTO pricing_price_book (entity_id, code, name, channel, currency, markup_percent, "
                        + "status, created_by) VALUES (1, ?, ?, 'B2C', 'EUR', 0, 'ACTIVE', 'admin')",
                bookCode, "Workflow book " + key);
        long priceBookId = jdbc.queryForObject("SELECT id FROM pricing_price_book WHERE entity_id = 1 AND code = ?",
                Long.class, bookCode);
        jdbc.update("INSERT INTO pricing_price_book_item (entity_id, price_book_id, sku_id, unit_price, "
                        + "tax_category_id) VALUES (1, ?, ?, 100.00, ?)", priceBookId, skuId, taxCategoryId);
        long warehouseId = inventory.createWarehouse(ADMIN, 1, "WF-WH-" + key,
                "Workflow warehouse " + key, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "WF-BIN-" + key, "Workflow pick bin");
        long receiptId = inventory.createReceipt(ADMIN, 1, "WF-REC-" + key, binId, DATE,
                "Workflow shipment stock", List.of(new StockItemRequest(skuId, quantity, "EA",
                        unitCost, null, null, List.of(), "Workflow test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        long orderId = sales.createOrder(ADMIN, 1, "WF-ORDER-" + key, accountId, priceBookId,
                DATE, "DE", List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservationId = sales.reserveLine(ADMIN, 1, orderId, 1, "WF-RES-" + key,
                quantity, DATE, null, null);
        long waveId = fulfillment.createPickWave(ADMIN, 1, "WF-WAVE-" + key, orderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, 1, waveId);
        fulfillment.recordPick(ADMIN, 1, waveId, 1, quantity);
        long shipmentId = fulfillment.createShipment(ADMIN, 1, "WF-SHIP-" + key, waveId,
                "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, 1, shipmentId, "WF-PARCEL-" + key,
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipmentId, parcelId, 1, quantity);
        List<org.kitchensink.erp.fulfillment.api.ShippingRate> rates = fulfillment.simulateRates(
                ADMIN, 1, shipmentId, "WF-RATE-" + key);
        fulfillment.selectRate(ADMIN, 1, shipmentId, rates.getLast().id());
        fulfillment.markPacked(ADMIN, 1, shipmentId);
        return new Scenario(1, orderId, shipmentId, skuId, skuCode, warehouseId, binId);
    }

    private long approveReturn(Scenario scenario, String token, BigDecimal quantity) {
        String reference = "WF-RA-" + suffix + "-" + token;
        long returnId = sales.requestReturn(ADMIN, scenario.entityId(), scenario.orderId(), reference,
                reference + "-SOURCE", "Workflow return " + token,
                List.of(new SalesReturnLineRequest(1, quantity)));
        sales.decideReturn(ADMIN, scenario.entityId(), returnId, true, "Approve Workflow return " + token);
        return returnId;
    }

    private CustomerReturnPostingResult disposeAtGate(CountDownLatch ready, CountDownLatch start,
            Scenario scenario, long returnId, LocalDate dispositionDate) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("test start gate timed out");
            }
            return customerReturnWorkflow.postReturnDispositionAndReverseCogs(
                    ADMIN, scenario.entityId(), returnId, scenario.binId(), dispositionDate);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("test disposition caller was interrupted", exception);
        }
    }

    private long inspectedReturn(Scenario scenario, String token, long authorizationId,
                                 BigDecimal quantity, ReturnCondition condition) {
        long returnId = fulfillment.receiveReturn(ADMIN, scenario.entityId(),
                "WF-RET-" + suffix + "-" + token, authorizationId,
                List.of(new ReturnLineRequest(1, quantity)));
        fulfillment.inspectReturnLine(ADMIN, scenario.entityId(), returnId, 1, condition,
                "Workflow inspection " + token);
        return returnId;
    }

    private ReturnPeriod createReturnPeriod() {
        String name = "WF-RET-PERIOD-" + suffix;
        LocalDate startsOn = LocalDate.of(2040 + RUN.get(), 1, 1);
        platform.createFiscalPeriod(ADMIN, 1, name, startsOn, startsOn.withDayOfMonth(startsOn.lengthOfMonth()));
        long periodId = platform.fiscalPeriods(ADMIN, 1).stream().filter(period -> period.name().equals(name))
                .findFirst().orElseThrow().id();
        return new ReturnPeriod(periodId, startsOn);
    }

    private void assertReturnJournal(CustomerReturnPostingResult result, long entityId, BigDecimal amount) {
        assertNotNull(result.returnCogsJournalId());
        var journal = accounting.journal(ADMIN, entityId, result.returnCogsJournalId());
        assertEquals("CUST-RETURN-COGS", journal.sourceType());
        assertEquals(Long.toString(result.fulfillmentReturnId()), journal.sourceReference());
        assertEquals(result.dispositionDate(), journal.journalDate());
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(2, journal.lines().size());
        long inventoryId = accounting.requireMappedAccount(ADMIN, entityId, AccountRole.INVENTORY).id();
        long cogsId = accounting.requireMappedAccount(ADMIN, entityId, AccountRole.COGS).id();
        var inventoryLine = journal.lines().stream().filter(line -> line.accountId() == inventoryId)
                .findFirst().orElseThrow();
        var cogsLine = journal.lines().stream().filter(line -> line.accountId() == cogsId)
                .findFirst().orElseThrow();
        assertDecimal(amount, inventoryLine.debit());
        assertDecimal(BigDecimal.ZERO, inventoryLine.credit());
        assertDecimal(BigDecimal.ZERO, cogsLine.debit());
        assertDecimal(amount, cogsLine.credit());
    }

    private long returnJournalCount(long entityId, long returnId) {
        return accounting.sourceJournals(VIEWER, entityId, "CUST-RETURN-COGS",
                Long.toString(returnId), 0, 10).totalJournalCount();
    }

    private int returnJournalCountForOrder(long entityId, long orderId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_customer_return_posting "
                + "WHERE entity_id = ? AND sales_order_id = ? AND return_cogs_journal_id IS NOT NULL",
                Integer.class, entityId, orderId);
    }

    private void assertDecimal(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual), "Expected " + expected + " but was " + actual);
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
                            long skuId, String skuCode, long warehouseId, long binId) {}

    private record ReturnPeriod(long id, LocalDate date) {}
}