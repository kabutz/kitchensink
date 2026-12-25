// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.CostKind;
import org.kitchensink.erp.manufacturing.api.OperationConfirmation;
import org.kitchensink.erp.manufacturing.api.OperationConfirmationRequest;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputOperationCostShareRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocationRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportLineRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.OutputTrackingIdentityRequest;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionCompletionRequest;
import org.kitchensink.erp.workflow.api.ProductionCompletionResult;
import org.kitchensink.erp.workflow.api.ProductionCompletionWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnRequest;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Independently accepts the composed Workflow close against production, WIP, identity and concurrency cases. */
class QaProductionCompletionAcceptanceIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2040, 6, 15);
    private static final LocalDate PERIOD_START = LocalDate.of(2040, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2040, 12, 31);
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    @Test
    void productionCloseReconcilesAndSerializesOutputAcrossRestart(@TempDir Path temporary) throws Exception {
        Path database = temporary.resolve("qa-production-completion").toAbsolutePath().normalize();
        Scenario main;
        ProductionCompletionResult committed;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            Fixture fixture = createFixture(context);
            main = createScenario(context, fixture, "M", new BigDecimal("60"), true, true);
            ProductionCompletionWorkflowService completions = context.getBean(ProductionCompletionWorkflowService.class);
            WorkOrderService workOrders = context.getBean(WorkOrderService.class);
            WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
            InventoryService inventory = context.getBean(InventoryService.class);
            AccountingService accounting = context.getBean(AccountingService.class);

            WorkOrder beforeDeniedClose = workOrders.workOrder(ADMIN, fixture.entityId(), main.workOrderId());
            assertThrows(SecurityException.class, () -> completions.completeWorkOrder(VIEWER, fixture.entityId(),
                    main.workOrderId(), main.completionRequest()));
            assertEquals(beforeDeniedClose, workOrders.workOrder(ADMIN, fixture.entityId(), main.workOrderId()));

            PlatformService platform = context.getBean(PlatformService.class);
            platform.createLegalEntity(ADMIN, "QA1558-OTHER", "QA completion isolation", "EUR");
            long otherEntityId = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("QA1558-OTHER")).findFirst().orElseThrow().id();
            assertThrows(IllegalArgumentException.class, () -> completions.completeWorkOrder(ADMIN, otherEntityId,
                    main.workOrderId(), new ProductionCompletionRequest("OTHER-ENTITY")));
            assertEquals(beforeDeniedClose, workOrders.workOrder(ADMIN, fixture.entityId(), main.workOrderId()));

            WorkOrder noRoute = createNoRouteOrder(context, fixture);
            assertThrows(IllegalStateException.class, () -> completions.completeWorkOrder(ADMIN, fixture.entityId(),
                    noRoute.id(), new ProductionCompletionRequest("NO-ROUTE")));
            assertEquals(noRoute, workOrders.workOrder(ADMIN, fixture.entityId(), noRoute.id()));

            List<InventoryMovement> movementsBeforeRollback = inventory.searchMovements(ADMIN, fixture.entityId(),
                    "", 0, 100).entries();
            List<TrialBalanceRow> balancesBeforeRollback = accounting.trialBalance(ADMIN, fixture.entityId(), DATE);
            TransactionTemplate transaction = transaction(context);
            assertThrows(InjectedRollback.class, () -> transaction.executeWithoutResult(status -> {
                completions.completeWorkOrder(ADMIN, fixture.entityId(), main.workOrderId(), main.completionRequest());
                throw new InjectedRollback();
            }));
            assertEquals(beforeDeniedClose, workOrders.workOrder(ADMIN, fixture.entityId(), main.workOrderId()));
            assertEquals(movementsBeforeRollback, inventory.searchMovements(ADMIN, fixture.entityId(), "", 0, 100)
                    .entries());
            assertEquals(balancesBeforeRollback, accounting.trialBalance(ADMIN, fixture.entityId(), DATE));

            committed = completions.completeWorkOrder(ADMIN, fixture.entityId(), main.workOrderId(),
                    main.completionRequest());
            assertCompletion(committed, main, "50.00", "40.00", "7.50", "2.50", "44.00", "18.00",
                    "10.00", "0.00", "12.50", 2);
            assertEquals(committed, completions.completeWorkOrder(ADMIN, fixture.entityId(), main.workOrderId(),
                    main.completionRequest()));
            assertThrows(IllegalArgumentException.class, () -> completions.completeWorkOrder(ADMIN,
                    fixture.entityId(), noRoute.id(), main.completionRequest()));
            assertThrows(IllegalStateException.class, () -> production.reverseConfirmation(ADMIN, fixture.entityId(),
                    main.confirmation().id(), "REVERSE-CLOSED", "Completion is final"));
            assertEquals(committed.completedWorkOrder(), workOrders.workOrder(ADMIN, fixture.entityId(),
                    main.workOrderId()));

            Scenario zeroMinutes = createScenario(context, fixture, "Z", ZERO, true, false);
            ProductionCompletionResult zeroResult = completions.completeWorkOrder(ADMIN, fixture.entityId(),
                    zeroMinutes.workOrderId(), zeroMinutes.completionRequest());
            assertCompletion(zeroResult, zeroMinutes, "50.00", "40.00", "0.00", "10.00", "20.00",
                    "10.00", "10.00", "0.00", "20.00", 0);

            Scenario outputFirst = createScenario(context, fixture, "O", new BigDecimal("60"), false, false);
            assertOutputWinsCloseRace(context, fixture, outputFirst);

            Scenario closeFirst = createScenario(context, fixture, "C", new BigDecimal("60"), true, true);
            assertCloseWinsLateOutputRace(context, fixture, closeFirst);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            ProductionCompletionResult replay = context.getBean(ProductionCompletionWorkflowService.class)
                    .completeWorkOrder(ADMIN, main.entityId(), main.workOrderId(), main.completionRequest());
            assertEquals(committed, replay);
            assertEquals(WorkOrderState.COMPLETED, replay.completedWorkOrder().state());
        }
    }

    private static Fixture createFixture(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        long entityId = platform.legalEntities(ADMIN).getFirst().id();
        platform.createFiscalPeriod(ADMIN, entityId, "QA1558-FY40", PERIOD_START, PERIOD_END);
        if (catalog.searchUnits(ADMIN, entityId, "EA", 0, 10).entries().isEmpty()) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        catalog.createFamily(ADMIN, entityId, "QA1558-FAMILY", "Production completion acceptance");
        catalog.createCategory(ADMIN, entityId, "QA1558-CATEGORY", "Production completion acceptance", null);
        long finishedSkuId = createSku(catalog, entityId, "QA1558-FG", "Finished production output");
        long componentSkuId = createSku(catalog, entityId, "QA1558-COMP", "Production component");
        Map<AccountRole, Long> postingAccounts = createPostingAccounts(accounting, entityId);
        long sourceOffsetAccountId = accounting.createAccount(ADMIN, entityId, "QA1558-OFFSET",
                "QA production source offset", AccountType.LIABILITY, null);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA1558-WH", "Production completion", null);
        long sourceBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA1558-RAW", "Component stock");
        long finishedBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA1558-FG", "Finished stock");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "QA1558-OPEN", sourceBinId, DATE.minusDays(1),
                "Opening production components", List.of(new StockItemRequest(componentSkuId,
                        new BigDecimal("200"), "EA", new BigDecimal("2.50"), null, null, List.of(),
                        "Opening production components")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        accounting.postBalanced(ADMIN, entityId, "QA1558-OPEN", "QA1558-OPENING", "RAW-STOCK", DATE.minusDays(1),
                "Opening component inventory", List.of(
                        new JournalLineRequest(postingAccounts.get(AccountRole.INVENTORY), new BigDecimal("500.00"),
                                ZERO, null, "Opening component inventory"),
                        new JournalLineRequest(sourceOffsetAccountId, ZERO, new BigDecimal("500.00"), null,
                                "Opening component inventory offset")));

        context.getBean(BomRevisionService.class).createRevision(ADMIN, entityId,
                new BomRevisionRequest("QA1558-BOM", finishedSkuId, "A", DATE.minusYears(1), null,
                        List.of(new BomComponent(1, componentSkuId, "EA", new BigDecimal("4"), ZERO))));
        RoutingService routings = context.getBean(RoutingService.class);
        WorkCenter center = routings.createWorkCenter(ADMIN, entityId,
                new WorkCenterRequest("QA1558-CENTER", "Production completion acceptance center"));
        context.getBean(WorkCenterRateService.class).createRate(ADMIN, entityId,
                new WorkCenterRateRequest("QA1558-RATE", center.id(), DATE.minusYears(1),
                        new BigDecimal("24.0000"), new BigDecimal("33.3333")));
        routings.createRoutingRevision(ADMIN, entityId, new RoutingRevisionRequest("QA1558-ROUTE", finishedSkuId,
                "A", DATE.minusYears(1), null, List.of(new RoutingOperation(10, center.id(), ZERO, BigDecimal.ONE))));
        return new Fixture(entityId, finishedSkuId, componentSkuId, sourceBinId, finishedBinId, postingAccounts,
                sourceOffsetAccountId);
    }

    private static Scenario createScenario(ConfigurableApplicationContext context, Fixture fixture, String key,
                                           BigDecimal actualMinutes, boolean recordOutput, boolean recordReturns) {
        WorkOrderService workOrders = context.getBean(WorkOrderService.class);
        WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
        WorkOrder draft = workOrders.createDraft(ADMIN, fixture.entityId(), new WorkOrderDraftRequest(
                "QA1558-ORDER-" + key, "QA1558-WO-" + key, fixture.finishedSkuId(), new BigDecimal("5"), DATE));
        WorkOrder released = production.release(ADMIN, fixture.entityId(), draft.id(), "Ready for acceptance");
        ProductionRun run = context.getBean(ProductionRunWorkflowService.class).issueComponents(ADMIN,
                fixture.entityId(), released.id(), new ProductionIssueCommand("RUN-" + key, DATE,
                        List.of(new ProductionIssueLine(1, fixture.sourceBinId(), new BigDecimal("20")))));
        OperationConfirmation confirmation = production.confirmOperation(ADMIN, fixture.entityId(), released.id(),
                new OperationConfirmationRequest("CONFIRM-" + key, 10, actualMinutes, DATE));
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, fixture.entityId(), released.id());
        ProductionCostAllocation labor = allocation(costs, CostKind.LABOR);
        ProductionCostAllocation overhead = allocation(costs, CostKind.OVERHEAD);
        postOperationCosts(context, fixture, key, labor.amount(), overhead.amount());
        ProductionRunLine sourceLine = run.lines().getFirst();
        OutputReportRequest request = outputRequest("OUTPUT-" + key, fixture, run, sourceLine, costs, labor, overhead);
        if (recordOutput) {
            context.getBean(OutputReportWorkflowService.class).recordOutputReport(ADMIN, fixture.entityId(),
                    released.id(), request, fixture.finishedBinId(), DATE);
        }
        if (recordReturns) {
            WipMaterialReturnWorkflowService returns = context.getBean(WipMaterialReturnWorkflowService.class);
            returns.returnWipMaterial(ADMIN, fixture.entityId(), returnRequest("RETURN-" + key + "-RESTOCK",
                    sourceLine, fixture.sourceBinId(), BigDecimal.ONE, true));
            returns.returnWipMaterial(ADMIN, fixture.entityId(), returnRequest("RETURN-" + key + "-SCRAP",
                    sourceLine, fixture.sourceBinId(), new BigDecimal("2"), false));
        }
        return new Scenario(fixture.entityId(), released.id(), confirmation, request,
                new ProductionCompletionRequest("CLOSE-" + key));
    }

    private static void postOperationCosts(ConfigurableApplicationContext context, Fixture fixture, String key,
                                           BigDecimal labor, BigDecimal overhead) {
        if (labor.signum() == 0 && overhead.signum() == 0) {
            return;
        }
        context.getBean(AccountingService.class).postBalanced(ADMIN, fixture.entityId(), "QA1558-COST-" + key,
                "QA1558-COSTS-" + key, "OP-COSTS", DATE, "Previously recognized production costs", List.of(
                        new JournalLineRequest(fixture.postingAccounts().get(AccountRole.PAYROLL_EXPENSE), labor,
                                ZERO, null, "Previously recognized production labor"),
                        new JournalLineRequest(fixture.postingAccounts().get(AccountRole.EXPENSE), overhead,
                                ZERO, null, "Previously recognized production overhead"),
                        new JournalLineRequest(fixture.sourceOffsetAccountId(), ZERO, labor.add(overhead), null,
                                "Production cost source offset")));
    }

    private static OutputReportRequest outputRequest(String key, Fixture fixture, ProductionRun run,
            ProductionRunLine sourceLine, List<ProductionCostAllocation> costs, ProductionCostAllocation labor,
            ProductionCostAllocation overhead) {
        List<Long> allocationIds = costs.stream().map(ProductionCostAllocation::allocationId).toList();
        return new OutputReportRequest(key, DATE,
                List.of(outputLine(fixture.finishedSkuId(), new BigDecimal("2"), OutputDisposition.GOOD,
                                run, sourceLine, new BigDecimal("8"),
                                List.of(new OutputOperationCostShareRequest(labor.allocationId(), labor.amount()))),
                        outputLine(fixture.finishedSkuId(), BigDecimal.ONE, OutputDisposition.SCRAP,
                                run, sourceLine, new BigDecimal("4"),
                                List.of(new OutputOperationCostShareRequest(overhead.allocationId(),
                                        overhead.amount()))),
                        outputLine(fixture.finishedSkuId(), BigDecimal.ONE, OutputDisposition.REWORK,
                                run, sourceLine, new BigDecimal("4"), List.of())), allocationIds, List.of());
    }

    private static OutputReportLineRequest outputLine(long finishedSkuId, BigDecimal quantity,
            OutputDisposition disposition, ProductionRun run, ProductionRunLine sourceLine,
            BigDecimal inputQuantity, List<OutputOperationCostShareRequest> costShares) {
        return new OutputReportLineRequest(finishedSkuId, "EA", quantity, disposition,
                List.of(new OutputReportInputAllocationRequest(run.id(), sourceLine.lineNumber(),
                        sourceLine.movementId(), sourceLine.movementLineNumber(), inputQuantity)),
                List.of(), costShares, OutputTrackingIdentityRequest.empty());
    }

    private static void assertOutputWinsCloseRace(ConfigurableApplicationContext context, Fixture fixture,
                                                  Scenario scenario)
            throws Exception {
        OutputReportWorkflowService outputs = context.getBean(OutputReportWorkflowService.class);
        ProductionCompletionWorkflowService completions = context.getBean(ProductionCompletionWorkflowService.class);
        TransactionTemplate transaction = transaction(context);
        CountDownLatch reportWritten = new CountDownLatch(1);
        CountDownLatch releaseReport = new CountDownLatch(1);
        CountDownLatch closeStarted = new CountDownLatch(1);
        AtomicReference<Thread> closeThread = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<WorkflowOutputReportResult> report = executor.submit(() -> transaction.execute(status -> {
                WorkflowOutputReportResult result = outputs.recordOutputReport(ADMIN, scenario.entityId(),
                        scenario.workOrderId(), scenario.outputRequest(), fixture.finishedBinId(), DATE);
                reportWritten.countDown();
                awaitRelease(releaseReport);
                return result;
            }));
            await(reportWritten, "output report transaction did not reach its commit barrier");
            Future<ProductionCompletionResult> close = executor.submit(() -> {
                closeThread.set(Thread.currentThread());
                closeStarted.countDown();
                return completions.completeWorkOrder(ADMIN, scenario.entityId(), scenario.workOrderId(),
                        scenario.completionRequest());
            });
            await(closeStarted, "completion request did not start");
            awaitDatabaseWait(closeThread, close);
            releaseReport.countDown();
            assertEquals(3, report.get(10, TimeUnit.SECONDS).report().lines().size());
            ProductionCompletionResult result = close.get(10, TimeUnit.SECONDS);
            assertEquals(1, result.outputReportCount());
            assertEquals(WorkOrderState.COMPLETED, result.completedWorkOrder().state());
        } finally {
            releaseReport.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS), "output-first race workers did not stop");
        }
    }

    private static void assertCloseWinsLateOutputRace(ConfigurableApplicationContext context, Fixture fixture,
                                                       Scenario scenario)
            throws Exception {
        ProductionCompletionWorkflowService completions = context.getBean(ProductionCompletionWorkflowService.class);
        OutputReportWorkflowService outputs = context.getBean(OutputReportWorkflowService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        TransactionTemplate transaction = transaction(context);
        CountDownLatch closeWritten = new CountDownLatch(1);
        CountDownLatch releaseClose = new CountDownLatch(1);
        CountDownLatch outputStarted = new CountDownLatch(1);
        AtomicReference<Thread> outputThread = new AtomicReference<>();
        List<InventoryMovement> movementsBefore = inventory.searchMovements(ADMIN, scenario.entityId(), "", 0, 100)
                .entries();
        OutputReportRequest lateRequest = new OutputReportRequest("LATE-" + scenario.outputRequest().requestKey(),
                scenario.outputRequest().businessDate(), scenario.outputRequest().lines(),
                scenario.outputRequest().operationAllocationIds(), scenario.outputRequest().residualWipOperationCostShares());
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ProductionCompletionResult> close = executor.submit(() -> transaction.execute(status -> {
                ProductionCompletionResult result = completions.completeWorkOrder(ADMIN, scenario.entityId(),
                        scenario.workOrderId(), scenario.completionRequest());
                closeWritten.countDown();
                awaitRelease(releaseClose);
                return result;
            }));
            await(closeWritten, "completion transaction did not reach its commit barrier");
            Future<WorkflowOutputReportResult> lateOutput = executor.submit(() -> {
                outputThread.set(Thread.currentThread());
                outputStarted.countDown();
                return outputs.recordOutputReport(ADMIN, scenario.entityId(), scenario.workOrderId(), lateRequest,
                        fixture.finishedBinId(), DATE);
            });
            await(outputStarted, "late output request did not start");
            awaitDatabaseWait(outputThread, lateOutput);
            releaseClose.countDown();
            assertEquals(WorkOrderState.COMPLETED,
                    close.get(10, TimeUnit.SECONDS).completedWorkOrder().state());
            ExecutionException rejection = assertThrows(ExecutionException.class,
                    () -> lateOutput.get(10, TimeUnit.SECONDS));
            assertTrue(rejection.getCause() instanceof IllegalArgumentException
                    || rejection.getCause() instanceof IllegalStateException);
            assertEquals(movementsBefore, inventory.searchMovements(ADMIN, scenario.entityId(), "", 0, 100)
                    .entries());
            assertEquals(WorkOrderState.COMPLETED,
                    context.getBean(WorkOrderService.class).workOrder(ADMIN, scenario.entityId(),
                            scenario.workOrderId()).state());
        } finally {
            releaseClose.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS), "close-first race workers did not stop");
        }
    }

    private static WorkOrder createNoRouteOrder(ConfigurableApplicationContext context, Fixture fixture) {
        CatalogService catalog = context.getBean(CatalogService.class);
        long noRouteSku = createSku(catalog, fixture.entityId(), "QA1558-NOROUTE", "Unrouted production output");
        context.getBean(BomRevisionService.class).createRevision(ADMIN, fixture.entityId(),
                new BomRevisionRequest("QA1558-NOROUTE-BOM", noRouteSku, "A", DATE.minusYears(1), null,
                        List.of(new BomComponent(1, fixture.componentSkuId(), "EA", new BigDecimal("4"), ZERO))));
        WorkOrder draft = context.getBean(WorkOrderService.class).createDraft(ADMIN, fixture.entityId(),
                new WorkOrderDraftRequest("QA1558-NOROUTE", "QA1558-NOROUTE-WO", noRouteSku,
                        new BigDecimal("5"), DATE));
        return context.getBean(WorkOrderProductionService.class).release(ADMIN, fixture.entityId(), draft.id(),
                "Released without a frozen routing");
    }

    private static void assertCompletion(ProductionCompletionResult result, Scenario scenario,
            String sourceMaterial, String productionMaterial, String returnMaterial, String residualMaterial,
            String goodOutput, String scrapOutput, String pendingRework, String residualOperation, String finalWip,
            int returnCount) {
        assertEquals(scenario.entityId(), result.entityId());
        assertEquals(scenario.workOrderId(), result.workOrderId());
        assertEquals(1, result.productionRunCount());
        assertEquals(1, result.outputReportCount());
        assertEquals(returnCount, result.returnCount());
        assertMoney(sourceMaterial, result.sourceMaterialCost());
        assertMoney(productionMaterial, result.productionMaterialCost());
        assertMoney(returnMaterial, result.returnMaterialCost());
        assertMoney(residualMaterial, result.residualMaterialCost());
        assertMoney(goodOutput, result.goodOutputCost());
        assertMoney(scrapOutput, result.scrapOutputCost());
        assertMoney(pendingRework, result.pendingReworkCost());
        assertMoney(residualOperation, result.residualOperationCost());
        assertMoney(finalWip, result.finalWorkInProgressCost());
        assertEquals(WorkOrderState.COMPLETED, result.completedWorkOrder().state());
    }

    private static Map<AccountRole, Long> createPostingAccounts(AccountingService accounting, long entityId) {
        Map<AccountRole, Long> accounts = new EnumMap<>(AccountRole.class);
        for (AccountRole role : List.of(AccountRole.INVENTORY, AccountRole.WORK_IN_PROGRESS,
                AccountRole.PRODUCTION_SCRAP_EXPENSE, AccountRole.PAYROLL_EXPENSE, AccountRole.EXPENSE)) {
            AccountType type = role == AccountRole.INVENTORY || role == AccountRole.WORK_IN_PROGRESS
                    ? AccountType.ASSET : AccountType.EXPENSE;
            long accountId = accounting.createAccount(ADMIN, entityId, "QA1558-" + role.ordinal(),
                    "QA production " + role.name(), type, null);
            accounting.mapAccount(ADMIN, entityId, role, accountId);
            accounts.put(role, accountId);
        }
        return Map.copyOf(accounts);
    }

    private static long createSku(CatalogService catalog, long entityId, String code, String name) {
        long skuId = catalog.createProduct(ADMIN, entityId, code, name, "QA1558-FAMILY", "QA1558-CATEGORY", "EA",
                TrackingPolicy.BULK, ZERO, ZERO, ZERO, ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private static WipMaterialReturnRequest returnRequest(String reference, ProductionRunLine sourceLine,
            long destinationBinId, BigDecimal quantity, boolean restockable) {
        return new WipMaterialReturnRequest(reference, sourceLine.movementId(), sourceLine.movementLineNumber(),
                quantity, destinationBinId, DATE, restockable, restockable ? "Unused component returned" : "Scrapped");
    }

    private static ProductionCostAllocation allocation(List<ProductionCostAllocation> costs, CostKind kind) {
        return costs.stream().filter(cost -> cost.kind() == kind).findFirst().orElseThrow();
    }

    private static TransactionTemplate transaction(ConfigurableApplicationContext context) {
        return new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }

    private static void awaitDatabaseWait(AtomicReference<Thread> threadReference, Future<?> operation)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (operation.isDone()) {
                fail("competing workflow call completed while the first transaction held its entity lock");
            }
            Thread thread = threadReference.get();
            if (thread != null && (thread.getState() == Thread.State.WAITING
                    || thread.getState() == Thread.State.TIMED_WAITING || thread.getState() == Thread.State.BLOCKED)) {
                return;
            }
            Thread.onSpinWait();
        }
        fail("competing workflow call did not wait for the in-flight entity transaction");
    }

    private static void await(CountDownLatch latch, String failure) throws InterruptedException {
        assertTrue(latch.await(5, TimeUnit.SECONDS), failure);
    }

    private static void awaitRelease(CountDownLatch release) {
        try {
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The concurrent workflow transaction was not released.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The concurrent workflow transaction was interrupted.", exception);
        }
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(Instant.parse("2040-06-15T12:00:00Z"), ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory ->
                        beanFactory.registerSingleton("manufacturingClock", clock)))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private record Fixture(long entityId, long finishedSkuId, long componentSkuId, long sourceBinId,
                           long finishedBinId, Map<AccountRole, Long> postingAccounts,
                           long sourceOffsetAccountId) {}

    private record Scenario(long entityId, long workOrderId, OperationConfirmation confirmation,
                            OutputReportRequest outputRequest, ProductionCompletionRequest completionRequest) {}

    private static final class InjectedRollback extends RuntimeException {}
}