// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.CostKind;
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
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FinishedOutputPostingResult;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowFinishedOutputService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnRequest;
import org.kitchensink.erp.workflow.api.WipMaterialReturnResult;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Reconciles accepted production output, unused-material returns, physical stock and WIP after restart. */
class QaProductionOutputWipAcceptanceIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2040, 6, 15);
    private static final LocalDate PERIOD_START = LocalDate.of(2040, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2040, 12, 31);
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    @Test
    void productionOutputAndWipReturnsReconcileAcrossRollbackAndRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-production-output-wip").toAbsolutePath().normalize();
        Scenario scenario;
        Snapshot committed;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createScenario(context);
            verifyCommittedScenario(context, scenario);

            PlatformService platform = context.getBean(PlatformService.class);
            platform.closeFiscalPeriod(ADMIN, scenario.entityId(), scenario.periodId());
            Snapshot beforeFailedReturn = snapshot(context, scenario);
            assertThrows(IllegalArgumentException.class, () -> context.getBean(WipMaterialReturnWorkflowService.class)
                    .returnWipMaterial(ADMIN, scenario.entityId(), scenario.failedReturnRequest()));
            assertEquals(beforeFailedReturn, snapshot(context, scenario));
            committed = beforeFailedReturn;
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            verifyExactRetries(context, scenario);
            assertEquals(committed, snapshot(context, scenario));
            assertThrows(IllegalArgumentException.class, () -> context.getBean(WipMaterialReturnWorkflowService.class)
                    .returnWipMaterial(ADMIN, scenario.entityId(), scenario.failedReturnRequest()));
            assertEquals(committed, snapshot(context, scenario));
        }
    }

    private static Scenario createScenario(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        long entityId = platform.legalEntities(ADMIN).getFirst().id();
        platform.createFiscalPeriod(ADMIN, entityId, "QA1530-FY40", PERIOD_START, PERIOD_END);
        Map<AccountRole, Long> accounts = createPostingAccounts(accounting, entityId);
        long sourceOffsetAccountId = accounting.createAccount(ADMIN, entityId, "QA1530-OFFSET",
                "QA production source offset", AccountType.LIABILITY, null);

        if (catalog.searchUnits(ADMIN, entityId, "EA", 0, 10).entries().isEmpty()) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        catalog.createFamily(ADMIN, entityId, "QA1530-FAMILY", "Production output acceptance");
        catalog.createCategory(ADMIN, entityId, "QA1530-CATEGORY", "Production output acceptance", null);
        long finishedSkuId = createSku(catalog, entityId, "QA1530-FG", "Finished output");
        long componentSkuId = createSku(catalog, entityId, "QA1530-COMP", "Production component");

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA1530-WH",
                "Production output acceptance warehouse", null);
        long sourceBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA1530-RAW", "Component stock");
        long finishedBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA1530-FG", "Finished stock");
        long receiptId = inventory.createReceipt(ADMIN, entityId, "QA1530-RAW-RCP", sourceBinId, DATE.minusDays(1),
                "Opening production components", List.of(new StockItemRequest(componentSkuId,
                        new BigDecimal("20"), "EA", new BigDecimal("2.50"), null, null, List.of(),
                        "Opening production components")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
        accounting.postBalanced(ADMIN, entityId, "QA1530-OPEN", "QA1530-OPENING", "RAW-STOCK", DATE.minusDays(1),
                "Opening component inventory", List.of(
                        new JournalLineRequest(accounts.get(AccountRole.INVENTORY), new BigDecimal("50.00"), ZERO,
                                null, "Opening component inventory"),
                        new JournalLineRequest(sourceOffsetAccountId, ZERO, new BigDecimal("50.00"), null,
                                "Opening component inventory offset")));

        BomRevisionService bomRevisions = context.getBean(BomRevisionService.class);
        bomRevisions.createRevision(ADMIN, entityId, new BomRevisionRequest("QA1530-BOM", finishedSkuId, "A",
                DATE.minusYears(1), null,
                List.of(new BomComponent(1, componentSkuId, "EA", new BigDecimal("4"), ZERO))));
        WorkOrderService workOrders = context.getBean(WorkOrderService.class);
        WorkOrder draft = workOrders.createDraft(ADMIN, entityId, new WorkOrderDraftRequest("QA1530-ORDER",
                "QA1530-WORK-ORDER", finishedSkuId, new BigDecimal("5"), DATE));
        RoutingService routings = context.getBean(RoutingService.class);
        WorkCenter center = routings.createWorkCenter(ADMIN, entityId,
                new WorkCenterRequest("QA1530-CENTER", "Production output acceptance center"));
        context.getBean(WorkCenterRateService.class).createRate(ADMIN, entityId,
                new WorkCenterRateRequest("QA1530-RATE", center.id(), DATE.minusYears(1),
                        new BigDecimal("24.0000"), new BigDecimal("33.3333")));
        routings.createRoutingRevision(ADMIN, entityId, new RoutingRevisionRequest("QA1530-ROUTE", finishedSkuId,
                "A", DATE.minusYears(1), null,
                List.of(new RoutingOperation(10, center.id(), ZERO, BigDecimal.ONE))));

        WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
        WorkOrder released = production.release(ADMIN, entityId, draft.id(), "Ready for acceptance production");
        ProductionRun run = context.getBean(ProductionRunWorkflowService.class).issueComponents(ADMIN, entityId,
                released.id(), new ProductionIssueCommand("QA1530-RUN", DATE,
                        List.of(new ProductionIssueLine(1, sourceBinId, new BigDecimal("20")))));
        production.confirmOperation(ADMIN, entityId, released.id(),
                new OperationConfirmationRequest("QA1530-CONFIRM", 10, new BigDecimal("60"), DATE));
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, entityId, released.id());
        ProductionCostAllocation labor = allocation(costs, CostKind.LABOR);
        ProductionCostAllocation overhead = allocation(costs, CostKind.OVERHEAD);
        assertMoney("24.00", labor.amount());
        assertMoney("8.00", overhead.amount());
        accounting.postBalanced(ADMIN, entityId, "QA1530-COST-SOURCE", "QA1530-COSTS", "OP-COSTS", DATE,
                "Previously recognized production costs", List.of(
                        new JournalLineRequest(accounts.get(AccountRole.PAYROLL_EXPENSE), labor.amount(), ZERO,
                                null, "Previously recognized production labor"),
                        new JournalLineRequest(accounts.get(AccountRole.EXPENSE), overhead.amount(), ZERO,
                                null, "Previously recognized production overhead"),
                        new JournalLineRequest(sourceOffsetAccountId, ZERO,
                                labor.amount().add(overhead.amount()), null, "Production cost source offset")));

        ProductionRunLine sourceLine = run.lines().getFirst();
        OutputReportRequest outputRequest = new OutputReportRequest("QA1530-OUTPUT", DATE,
                List.of(outputLine(finishedSkuId, "EA", new BigDecimal("2"), OutputDisposition.GOOD,
                                run, sourceLine, new BigDecimal("8"),
                                List.of(new OutputOperationCostShareRequest(labor.allocationId(), labor.amount()))),
                        outputLine(finishedSkuId, "EA", BigDecimal.ONE, OutputDisposition.SCRAP,
                                run, sourceLine, new BigDecimal("4"),
                                List.of(new OutputOperationCostShareRequest(overhead.allocationId(),
                                        overhead.amount()))),
                        outputLine(finishedSkuId, "EA", BigDecimal.ONE, OutputDisposition.REWORK,
                                run, sourceLine, new BigDecimal("4"), List.of())),
                costs.stream().map(ProductionCostAllocation::allocationId).toList(), List.of());
        WorkflowOutputReportResult outputResult = context.getBean(OutputReportWorkflowService.class)
                .recordOutputReport(ADMIN, entityId, released.id(), outputRequest, finishedBinId, DATE);

        WipMaterialReturnWorkflowService returns = context.getBean(WipMaterialReturnWorkflowService.class);
        WipMaterialReturnRequest restockRequest = returnRequest("QA1530-RESTOCK", sourceLine, sourceBinId,
                BigDecimal.ONE, true);
        WipMaterialReturnResult restocked = returns.returnWipMaterial(ADMIN, entityId, restockRequest);
        WipMaterialReturnRequest scrapRequest = returnRequest("QA1530-SCRAP", sourceLine, sourceBinId,
                new BigDecimal("2"), false);
        WipMaterialReturnResult scrapped = returns.returnWipMaterial(ADMIN, entityId, scrapRequest);
        WipMaterialReturnRequest failedReturnRequest = returnRequest("QA1530-ROLLBACK", sourceLine, sourceBinId,
                BigDecimal.ONE, true);
        long periodId = platform.fiscalPeriods(ADMIN, entityId).stream()
                .filter(period -> period.name().equals("QA1530-FY40")).findFirst().orElseThrow().id();
        return new Scenario(entityId, periodId, warehouseId, sourceBinId, finishedBinId, componentSkuId,
                finishedSkuId, released.id(), run, outputRequest, outputResult, restockRequest, restocked,
                scrapRequest, scrapped, failedReturnRequest, accounts);
    }

    private static void verifyCommittedScenario(ConfigurableApplicationContext context, Scenario scenario) {
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
        WorkflowOutputReportResult output = scenario.outputResult();
        FinishedOutputPostingResult receipt = output.finishedOutputPosting().orElseThrow();

        assertEquals(3, output.report().lines().size());
        assertEquals(OutputDisposition.GOOD, output.report().lines().get(0).disposition());
        assertEquals(OutputDisposition.SCRAP, output.report().lines().get(1).disposition());
        assertEquals(OutputDisposition.REWORK, output.report().lines().get(2).disposition());
        assertMoney("44.00", output.report().lines().get(0).acceptedValue().orElseThrow().amount());
        assertEquals(1, receipt.lines().size());
        InventoryMovement finishedMovement = inventory.movement(ADMIN, scenario.entityId(),
                receipt.inventoryMovementId());
        assertEquals(1, finishedMovement.lines().size());
        assertMoney("2", finishedMovement.lines().getFirst().quantity());
        assertMoney("44.00", finishedMovement.lines().getFirst().extendedCost());
        assertMoney("50.00", inventory.movement(ADMIN, scenario.entityId(),
                scenario.run().lines().getFirst().movementId()).lines().getFirst().extendedCost());

        assertEquals(InventoryWipDispositionOutcome.RESTOCKED,
                scenario.restocked().inventoryDisposition().outcome());
        assertEquals(InventoryWipDispositionOutcome.SCRAPPED,
                scenario.scrapped().inventoryDisposition().outcome());
        assertMoney("2.50", scenario.restocked().allocatedSourceCost());
        assertMoney("5.00", scenario.scrapped().allocatedSourceCost());
        assertMoney("17", scenario.restocked().inventoryDisposition().cumulativeQuantity());
        assertMoney("42.50", scenario.restocked().inventoryDisposition().cumulativeSourceCost());
        assertMoney("19", scenario.scrapped().inventoryDisposition().cumulativeQuantity());
        assertMoney("47.50", scenario.scrapped().inventoryDisposition().cumulativeSourceCost());

        assertMoney("2.50", inventory.movement(ADMIN, scenario.entityId(),
                scenario.restocked().inventoryDisposition().movementId()).lines().getFirst().extendedCost());
        InventoryMovement scrappedMovement = inventory.movement(ADMIN, scenario.entityId(),
                scenario.scrapped().inventoryDisposition().movementId());
        assertMoney("0.00", scrappedMovement.lines().getFirst().extendedCost());
        assertMoney("2", scrappedMovement.lines().getFirst().quantity());
        assertJournalLine(accounting.journal(ADMIN, scenario.entityId(), scenario.restocked().journalId()),
                scenario.postingAccounts().get(AccountRole.INVENTORY), "2.50", "0.00");
        assertJournalLine(accounting.journal(ADMIN, scenario.entityId(), scenario.restocked().journalId()),
                scenario.postingAccounts().get(AccountRole.WORK_IN_PROGRESS), "0.00", "2.50");
        assertJournalLine(accounting.journal(ADMIN, scenario.entityId(), scenario.scrapped().journalId()),
                scenario.postingAccounts().get(AccountRole.PRODUCTION_SCRAP_EXPENSE), "5.00", "0.00");
        assertJournalLine(accounting.journal(ADMIN, scenario.entityId(), scenario.scrapped().journalId()),
                scenario.postingAccounts().get(AccountRole.WORK_IN_PROGRESS), "0.00", "5.00");

        assertMoney("1", onHand(inventory, scenario.entityId(), scenario.componentSkuId(), scenario.sourceBinId()));
        assertMoney("2", onHand(inventory, scenario.entityId(), scenario.finishedSkuId(), scenario.finishedBinId()));
        assertMoney("46.50", inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()).totalValue());
        assertAccountBalance(accounting, scenario, AccountRole.INVENTORY, "46.50", "0.00");
        assertAccountBalance(accounting, scenario, AccountRole.WORK_IN_PROGRESS, "12.50", "0.00");
        assertAccountBalance(accounting, scenario, AccountRole.PRODUCTION_SCRAP_EXPENSE, "23.00", "0.00");
        assertAccountBalance(accounting, scenario, AccountRole.PAYROLL_EXPENSE, "0.00", "0.00");
        assertAccountBalance(accounting, scenario, AccountRole.EXPENSE, "0.00", "0.00");
        BigDecimal sourceCost = inventory.movement(ADMIN, scenario.entityId(),
                scenario.run().lines().getFirst().movementId()).lines().getFirst().extendedCost()
                .add(context.getBean(WorkOrderProductionService.class)
                        .costAllocations(ADMIN, scenario.entityId(), scenario.workOrderId()).stream()
                        .map(ProductionCostAllocation::amount).reduce(ZERO, BigDecimal::add));
        BigDecimal accountedCost = balance(accounting, scenario, AccountRole.INVENTORY).debitBalance()
                .add(balance(accounting, scenario, AccountRole.WORK_IN_PROGRESS).debitBalance())
                .add(balance(accounting, scenario, AccountRole.PRODUCTION_SCRAP_EXPENSE).debitBalance());
        assertMoney("82.00", sourceCost);
        assertEquals(0, sourceCost.compareTo(accountedCost));
        assertEquals(0, balance(accounting, scenario, AccountRole.INVENTORY).debitBalance()
                .compareTo(inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()).totalValue()));
        assertTrialBalanceBalances(accounting, scenario.entityId());
        assertEquals(scenario.outputResult().report(), production.outputReport(ADMIN, scenario.entityId(),
                scenario.outputResult().report().id()));

        Snapshot beforeReplay = snapshot(context, scenario);
        verifyExactRetries(context, scenario);
        assertEquals(beforeReplay, snapshot(context, scenario));
    }

    private static void verifyExactRetries(ConfigurableApplicationContext context, Scenario scenario) {
        WorkflowOutputReportResult replay = context.getBean(OutputReportWorkflowService.class).recordOutputReport(
                ADMIN, scenario.entityId(), scenario.workOrderId(), scenario.outputRequest(),
                scenario.finishedBinId(), DATE);
        assertEquals(scenario.outputResult(), replay);
        FinishedOutputPostingResult posting = context.getBean(WorkflowFinishedOutputService.class)
                .postAcceptedOutput(ADMIN, scenario.entityId(), scenario.outputResult().report().id(),
                        scenario.finishedBinId(), DATE);
        assertEquals(scenario.outputResult().finishedOutputPosting().orElseThrow(), posting);
        WipMaterialReturnWorkflowService returns = context.getBean(WipMaterialReturnWorkflowService.class);
        assertEquals(scenario.restocked(), returns.returnWipMaterial(ADMIN, scenario.entityId(),
                scenario.restockRequest()));
        assertEquals(scenario.scrapped(), returns.returnWipMaterial(ADMIN, scenario.entityId(),
                scenario.scrapRequest()));
    }

    private static Snapshot snapshot(ConfigurableApplicationContext context, Scenario scenario) {
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        PlatformService platform = context.getBean(PlatformService.class);
        WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
        FiscalPeriod period = platform.fiscalPeriods(ADMIN, scenario.entityId()).stream()
                .filter(candidate -> candidate.id() == scenario.periodId()).findFirst().orElseThrow();
        return new Snapshot(inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()).totalValue(),
                inventory.searchStock(ADMIN, scenario.entityId(), "", scenario.warehouseId(), null, 0, 100).entries(),
                inventory.searchMovements(ADMIN, scenario.entityId(), "", 0, 100).entries(),
                accounting.searchJournals(ADMIN, scenario.entityId(), "", JournalStatus.POSTED, 0, 100).entries(),
                accounting.trialBalance(ADMIN, scenario.entityId(), DATE),
                production.outputReport(ADMIN, scenario.entityId(), scenario.outputResult().report().id()), period);
    }

    private static Map<AccountRole, Long> createPostingAccounts(AccountingService accounting, long entityId) {
        Map<AccountRole, Long> accounts = new EnumMap<>(AccountRole.class);
        for (AccountRole role : List.of(AccountRole.INVENTORY, AccountRole.WORK_IN_PROGRESS,
                AccountRole.PRODUCTION_SCRAP_EXPENSE, AccountRole.PAYROLL_EXPENSE, AccountRole.EXPENSE)) {
            AccountType type = role == AccountRole.INVENTORY || role == AccountRole.WORK_IN_PROGRESS
                    ? AccountType.ASSET : AccountType.EXPENSE;
            long accountId = accounting.createAccount(ADMIN, entityId, "QA1530-" + role.ordinal(),
                    "QA production " + role.name(), type, null);
            accounting.mapAccount(ADMIN, entityId, role, accountId);
            accounts.put(role, accountId);
        }
        return Map.copyOf(accounts);
    }

    private static long createSku(CatalogService catalog, long entityId, String code, String name) {
        long skuId = catalog.createProduct(ADMIN, entityId, code, name, "QA1530-FAMILY", "QA1530-CATEGORY", "EA",
                TrackingPolicy.BULK, ZERO, ZERO, ZERO, ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private static OutputReportLineRequest outputLine(long finishedSkuId, String unitCode, BigDecimal quantity,
                                                       OutputDisposition disposition, ProductionRun run,
                                                       ProductionRunLine sourceLine, BigDecimal inputQuantity,
                                                       List<OutputOperationCostShareRequest> costShares) {
        return new OutputReportLineRequest(finishedSkuId, unitCode, quantity, disposition,
                List.of(new OutputReportInputAllocationRequest(run.id(), sourceLine.lineNumber(),
                        sourceLine.movementId(), sourceLine.movementLineNumber(), inputQuantity)),
                List.of(), costShares, OutputTrackingIdentityRequest.empty());
    }

    private static WipMaterialReturnRequest returnRequest(String reference, ProductionRunLine sourceLine,
                                                           long destinationBinId, BigDecimal quantity,
                                                           boolean restockable) {
        return new WipMaterialReturnRequest(reference, sourceLine.movementId(), sourceLine.movementLineNumber(),
                quantity, destinationBinId, DATE, restockable,
                restockable ? "Unused component returned to stock" : "Unused component scrapped");
    }

    private static ProductionCostAllocation allocation(List<ProductionCostAllocation> allocations, CostKind kind) {
        return allocations.stream().filter(allocation -> allocation.kind() == kind).findFirst().orElseThrow();
    }

    private static BigDecimal onHand(InventoryService inventory, long entityId, long skuId, long binId) {
        return inventory.searchStock(ADMIN, entityId, "", null, binId, 0, 100).entries().stream()
                .filter(balance -> balance.skuId() == skuId)
                .map(InventoryBalance::onHand)
                .reduce(ZERO, BigDecimal::add);
    }

    private static void assertAccountBalance(AccountingService accounting, Scenario scenario, AccountRole role,
                                             String debit, String credit) {
        TrialBalanceRow row = balance(accounting, scenario, role);
        assertMoney(debit, row.debitBalance());
        assertMoney(credit, row.creditBalance());
    }

    private static TrialBalanceRow balance(AccountingService accounting, Scenario scenario, AccountRole role) {
        long accountId = scenario.postingAccounts().get(role);
        return accounting.trialBalance(ADMIN, scenario.entityId(), DATE).stream()
                .filter(row -> row.accountId() == accountId).findFirst().orElseThrow();
    }

    private static void assertJournalLine(JournalEntry journal, long accountId, String debit, String credit) {
        JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        assertMoney(debit, line.debit());
        assertMoney(credit, line.credit());
    }

    private static void assertTrialBalanceBalances(AccountingService accounting, long entityId) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, DATE);
        BigDecimal debits = rows.stream().map(TrialBalanceRow::debitTotal).reduce(ZERO, BigDecimal::add);
        BigDecimal credits = rows.stream().map(TrialBalanceRow::creditTotal).reduce(ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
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

    private record Scenario(long entityId, long periodId, long warehouseId, long sourceBinId, long finishedBinId,
                            long componentSkuId, long finishedSkuId, long workOrderId, ProductionRun run,
                            OutputReportRequest outputRequest, WorkflowOutputReportResult outputResult,
                            WipMaterialReturnRequest restockRequest, WipMaterialReturnResult restocked,
                            WipMaterialReturnRequest scrapRequest, WipMaterialReturnResult scrapped,
                            WipMaterialReturnRequest failedReturnRequest, Map<AccountRole, Long> postingAccounts) {}

    private record Snapshot(BigDecimal inventoryValue, List<InventoryBalance> stock,
                             List<InventoryMovement> movements, List<JournalEntry> journals,
                             List<TrialBalanceRow> trialBalance,
                             org.kitchensink.erp.manufacturing.api.OutputReport outputReport,
                             FiscalPeriod fiscalPeriod) {}
}