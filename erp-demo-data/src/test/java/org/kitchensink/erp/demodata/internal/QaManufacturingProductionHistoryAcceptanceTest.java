// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ProductionGenealogyCompleteness;
import org.kitchensink.erp.workflow.api.ProductionGenealogyLink;
import org.kitchensink.erp.workflow.api.ProductionGenealogyService;
import org.kitchensink.erp.workflow.api.ProductionLotIdentity;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Independently accepts the seeded production journey through owner APIs and persisted file-backed reloads. */
class QaManufacturingProductionHistoryAcceptanceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String FINISHED_SKU = "DEMO-MFG-FIN-SINK-01";
    private static final String BASIN_SKU = "DEMO-MFG-COMP-BASIN-01";
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private record Expected(int orders, int goodReceipts, BigDecimal good, BigDecimal scrap, BigDecimal rework) {}

    private record YieldEvidence(String sku, BigDecimal good, BigDecimal scrap, BigDecimal rework) {}

    private record ProductionSnapshot(List<String> orders, List<String> runs, List<String> operationCosts,
                                      List<YieldEvidence> yields, List<String> finishedStock,
                                      BigDecimal materialCost, BigDecimal operationCost,
                                      BigDecimal totalInventoryValue, BigDecimal finishedQuantity,
                                      BigDecimal finishedValue, Map<AccountRole, BigDecimal> ledgerBalances,
                                      BigDecimal totalDebits, BigDecimal totalCredits) {
        ProductionSnapshot {
            orders = List.copyOf(orders);
            runs = List.copyOf(runs);
            operationCosts = List.copyOf(operationCosts);
            yields = List.copyOf(yields);
            finishedStock = List.copyOf(finishedStock);
            ledgerBalances = Map.copyOf(ledgerBalances);
        }
    }

    private record OutputEvidence(List<String> receipts, String partialReport,
                                  BigDecimal receiptQuantity, BigDecimal receiptValue,
                                  BigDecimal residualMaterial, BigDecimal residualOperationCost) {
        OutputEvidence {
            receipts = List.copyOf(receipts);
        }
    }

    @Test
    void tinyProductionHistoryRetriesAndReloadsDeterministically(@TempDir Path temporary) {
        verifyProfile(temporary.resolve("qa-production-tiny"), DemoProfile.TINY);
    }

    @Test
    @Tag("slow")
    void smallProductionHistoryRetriesAndReloadsDeterministically(@TempDir Path temporary) {
        verifyProfile(temporary.resolve("qa-production-small"), DemoProfile.SMALL);
    }

    @Test
    @Tag("slow")
    void mediumProductionHistoryRetriesAndReloadsDeterministically(@TempDir Path temporary) {
        verifyProfile(temporary.resolve("qa-production-medium"), DemoProfile.MEDIUM);
    }

    private static void verifyProfile(Path database, DemoProfile profile) {
        Expected expected = expected(profile);
        DemoRun run;
        ProductionSnapshot finalSnapshot;
        OutputEvidence outputEvidence;

        try (ConfigurableApplicationContext context = start(database, profile, true)) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            FailureState failure = context.getBean(FailureState.class);
            assertThrows(IllegalStateException.class, () -> demo.seed(ADMIN, profile, END));

            assertEquals(1, failure.injectedFailures.get());
            assertNotNull(failure.beforeProduction);
            assertNull(failure.afterProduction);
            assertEquals("FAILED", demo.progress(ADMIN).state());
            assertTrue(demo.progress(ADMIN).currentPart().contains("Manufacturing production history"));
            assertTrue(demo.current(ADMIN).isEmpty());
            assertEquals(failure.beforeProduction, snapshot(context, END));

            run = demo.seed(ADMIN, profile, END);
            assertEquals(expected.orders(), run.productionOrders());
            assertEquals("COMPLETE", demo.progress(ADMIN).state());
            assertEquals(run, demo.current(ADMIN).orElseThrow());
            assertNotNull(failure.afterProduction);
            assertProductionEffects(expected, failure.beforeProduction, failure.afterProduction);

            finalSnapshot = snapshot(context, END);
            assertProductionStable(failure.afterProduction, finalSnapshot);
            outputEvidence = outputEvidence(context, expected, finalSnapshot);
            assertMoney(finalSnapshot.finishedQuantity(), outputEvidence.receiptQuantity(), "good receipt quantity");
            assertMoney(finalSnapshot.finishedValue(), outputEvidence.receiptValue(), "good receipt value");
            assertTrue(outputEvidence.residualMaterial().signum() > 0,
                    "the partial good report retains unallocated component value in WIP");
            assertTrue(outputEvidence.residualOperationCost().signum() > 0,
                    "the partial good report retains unallocated operation cost in WIP");
        }

        try (ConfigurableApplicationContext context = start(database, profile, false)) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            assertEquals(run, demo.current(ADMIN).orElseThrow());
            assertEquals(run, demo.seed(ADMIN, profile, END));
            assertEquals(finalSnapshot, snapshot(context, END));
            assertEquals(outputEvidence, outputEvidence(context, expected, finalSnapshot));
        }
    }

    private static void assertProductionEffects(Expected expected, ProductionSnapshot before,
                                                ProductionSnapshot after) {
        assertEquals(expected.orders(), after.orders().size());
        assertEquals(expected.orders(), after.runs().size());
        assertEquals(expected.orders() * 4, after.operationCosts().size());
        assertEquals(1, after.yields().size());
        YieldEvidence yield = after.yields().getFirst();
        assertEquals(FINISHED_SKU, yield.sku());
        assertMoney(expected.good(), yield.good(), "reported good output");
        assertMoney(expected.scrap(), yield.scrap(), "reported scrap output");
        assertMoney(expected.rework(), yield.rework(), "reported rework output");
        assertEquals(expected.goodReceipts(), after.finishedStock().size());
        assertMoney(expected.good(), after.finishedQuantity(), "finished stock quantity");
        assertTrue(after.finishedValue().signum() > 0, "accepted good output has FIFO value");
        assertTrue(after.ledgerBalances().get(AccountRole.WORK_IN_PROGRESS)
                .compareTo(before.ledgerBalances().get(AccountRole.WORK_IN_PROGRESS)) > 0,
                "uncompleted and residual production remains in mapped WIP");
        assertTrue(after.ledgerBalances().get(AccountRole.PRODUCTION_SCRAP_EXPENSE)
                .compareTo(before.ledgerBalances().get(AccountRole.PRODUCTION_SCRAP_EXPENSE)) > 0,
                "scrapped output posts to its mapped expense account");

        BigDecimal inventoryValueChange = after.totalInventoryValue().subtract(before.totalInventoryValue());
        BigDecimal inventoryLedgerChange = after.ledgerBalances().get(AccountRole.INVENTORY)
                .subtract(before.ledgerBalances().get(AccountRole.INVENTORY));
        assertMoney(inventoryValueChange, inventoryLedgerChange,
                "physical stock value change reconciles to the production Inventory ledger change");

        BigDecimal productionCost = after.materialCost().add(after.operationCost());
        BigDecimal scrapChange = after.ledgerBalances().get(AccountRole.PRODUCTION_SCRAP_EXPENSE)
                .subtract(before.ledgerBalances().get(AccountRole.PRODUCTION_SCRAP_EXPENSE));
        BigDecimal wipChange = after.ledgerBalances().get(AccountRole.WORK_IN_PROGRESS)
                .subtract(before.ledgerBalances().get(AccountRole.WORK_IN_PROGRESS));
        BigDecimal dispositionValue = after.finishedValue().subtract(before.finishedValue())
                .add(scrapChange).add(wipChange);
        assertMoney(productionCost, dispositionValue,
                "source material and operation costs reconcile to good output, scrap, and residual WIP");
        assertMoney(after.totalDebits(), after.totalCredits(), "trial balance at the production boundary");
    }

    private static void assertProductionStable(ProductionSnapshot production, ProductionSnapshot complete) {
        assertEquals(production.orders(), complete.orders());
        assertEquals(production.runs(), complete.runs());
        assertEquals(production.operationCosts(), complete.operationCosts());
        assertEquals(production.yields(), complete.yields());
        assertEquals(production.finishedStock(), complete.finishedStock());
        assertMoney(production.finishedQuantity(), complete.finishedQuantity(), "finished quantity after remaining parts");
        assertMoney(production.finishedValue(), complete.finishedValue(), "finished value after remaining parts");
        assertMoney(complete.totalDebits(), complete.totalCredits(), "final DEMO-MFG trial balance");
    }

    private static ProductionSnapshot snapshot(ConfigurableApplicationContext context, LocalDate endDate) {
        return snapshot(endDate, context.getBean(PlatformService.class), context.getBean(WorkOrderService.class),
                context.getBean(WorkOrderProductionService.class), context.getBean(InventoryService.class),
                context.getBean(AccountingService.class), context.getBean(Clock.class));
    }

    private static OutputEvidence outputEvidence(ConfigurableApplicationContext context, Expected expected,
                                                 ProductionSnapshot snapshot) {
        PlatformService platform = context.getBean(PlatformService.class);
        WorkOrderService workOrders = context.getBean(WorkOrderService.class);
        WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        ProductionGenealogyService genealogy = context.getBean(ProductionGenealogyService.class);
        Clock clock = context.getBean(Clock.class);
        long entityId = manufacturingEntity(platform);
        List<WorkOrder> orders = allWorkOrders(workOrders, entityId);
        Map<Long, WorkOrder> ordersById = new HashMap<>();
        orders.forEach(order -> ordersById.put(order.id(), order));
        WorkOrder firstOrder = orders.stream().filter(order -> order.reference().endsWith("000001"))
                .findFirst().orElseThrow();
        ProductionRun firstRun = production.searchProductionRuns(ADMIN, entityId, firstOrder.id(), 0, 10)
                .entries().stream().findFirst().orElseThrow();
        ProductionRunLine source = firstRun.lines().stream().filter(line -> line.skuCode().equals(BASIN_SKU))
                .findFirst().orElseThrow();
        var trace = genealogy.beginForwardTrace(ADMIN, entityId,
                new ProductionLotIdentity(source.skuId(), TrackingPolicy.LOT, source.batchCode(), null),
                clock.instant());
        assertEquals(ProductionGenealogyCompleteness.COMPLETE, trace.completeness());
        assertEquals(expected.goodReceipts(), trace.total());

        List<ProductionGenealogyLink> links = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = genealogy.tracePage(ADMIN, entityId, trace.snapshotToken(), pageNumber, 100);
            assertEquals(ProductionGenealogyCompleteness.COMPLETE, page.completeness());
            links.addAll(page.entries());
            if (!page.hasNext()) break;
        }
        assertEquals(expected.goodReceipts(), links.size());
        Set<Long> outputMovements = new HashSet<>();
        List<String> receiptRows = new ArrayList<>();
        BigDecimal receiptQuantity = ZERO;
        BigDecimal receiptValue = ZERO;
        BigDecimal firstReceiptValue = ZERO;
        Long firstReportId = null;
        for (ProductionGenealogyLink link : links) {
            assertTrue(outputMovements.add(link.outputMovementId()), "each good receipt is unique");
            WorkOrder owner = ordersById.get(link.workOrderId());
            assertNotNull(owner, "receipt genealogy belongs to the seeded production history");
            InventoryMovement movement = inventory.movement(ADMIN, entityId, link.outputMovementId());
            InventoryMovementLine line = movement.lines().stream()
                    .filter(candidate -> candidate.lineNumber() == link.outputMovementLineNumber())
                    .findFirst().orElseThrow();
            assertEquals("POSTED", movement.status());
            assertEquals(FINISHED_SKU, line.sku());
            assertTrue(line.batchCode().startsWith("DEMO-MFG-OUT-"));
            assertMoney(link.outputQuantity(), line.quantity(), "genealogy quantity matches the physical receipt");
            receiptQuantity = receiptQuantity.add(line.quantity());
            receiptValue = receiptValue.add(line.extendedCost());
            receiptRows.add(owner.reference() + "|" + movement.reference() + "|" + movement.movementDate() + "|"
                    + line.batchCode() + "|" + decimal(line.quantity()) + "|" + decimal(line.extendedCost()));
            if (owner.id() == firstOrder.id()) {
                firstReportId = link.outputReportId();
                firstReceiptValue = line.extendedCost();
            }
        }
        receiptRows.sort(String::compareTo);
        assertNotNull(firstReportId, "the partial first order has a traceable good receipt");
        OutputReport partialReport = production.outputReport(ADMIN, entityId, firstReportId);
        OutputReportLine partialLine = partialReport.lines().getFirst();
        assertEquals(OutputDisposition.GOOD, partialLine.disposition());
        assertTrue(partialLine.acceptedValue().isPresent());
        assertMoney(partialLine.acceptedValue().orElseThrow().amount(), firstReceiptValue,
                "accepted report value matches its Workflow-posted Inventory receipt");
        BigDecimal residualOperationCost = partialReport.residualWipOperationCostShares().stream()
                .map(share -> share.amount()).reduce(ZERO, BigDecimal::add);
        BigDecimal residualMaterial = ZERO;
        for (ProductionRunLine runLine : firstRun.lines()) {
            var evidence = partialLine.materialDispositionEvidence().stream()
                    .filter(candidate -> candidate.issueMovementId() == runLine.movementId()
                            && candidate.issueLineNumber() == runLine.movementLineNumber())
                    .findFirst().orElseThrow();
            BigDecimal allocated = evidence.allocatedSourceCost().orElseThrow();
            residualMaterial = residualMaterial.add(runLine.extendedCost().subtract(allocated));
        }
        String reportSignature = partialReport.requestKey() + "|" + partialReport.businessDate() + "|"
                + partialLine.disposition() + "|" + decimal(partialLine.quantity()) + "|"
                + decimal(partialLine.acceptedValue().orElseThrow().amount()) + "|"
                + decimal(residualMaterial) + "|" + decimal(residualOperationCost);
        assertMoney(snapshot.finishedQuantity(), receiptQuantity, "all good outputs have a physical receipt");
        assertMoney(snapshot.finishedValue(), receiptValue, "all good receipt values equal finished-goods stock");
        return new OutputEvidence(receiptRows, reportSignature, receiptQuantity, receiptValue,
                residualMaterial, residualOperationCost);
    }

    private static List<WorkOrder> allWorkOrders(WorkOrderService service, long entityId) {
        List<WorkOrder> orders = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = service.searchWorkOrders(ADMIN, entityId, "DEMO-MFG-PROD-", null, pageNumber, 100);
            orders.addAll(page.entries());
            if (!page.hasNext()) return List.copyOf(orders);
        }
    }

    private static long manufacturingEntity(PlatformService platform) {
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(ENTITY_CODE))
                .mapToLong(LegalEntity::id).findFirst().orElseThrow();
    }

    private static String runLine(ProductionRunLine line) {
        return line.skuCode() + "|" + line.batchCode() + "|" + decimal(line.quantity()) + "|"
                + decimal(line.unitCost()) + "|" + decimal(line.extendedCost());
    }

    private static String stockBalance(InventoryBalance row) {
        return row.sku() + "|" + row.warehouseCode() + "|" + row.binCode() + "|" + row.batchCode() + "|"
                + decimal(row.onHand()) + "|" + decimal(row.available()) + "|" + decimal(row.qualityHeld());
    }

    private static Expected expected(DemoProfile profile) {
        return switch (profile) {
            case TINY -> new Expected(3, 1, new BigDecimal("4.000"), new BigDecimal("5.000"),
                    new BigDecimal("5.000"));
            case SMALL -> new Expected(60, 6, new BigDecimal("1.450"), new BigDecimal("6.000"),
                    new BigDecimal("7.500"));
            case MEDIUM -> new Expected(300, 30, new BigDecimal("1.490"), new BigDecimal("6.000"),
                    new BigDecimal("7.500"));
            default -> throw new IllegalArgumentException("Unsupported QA acceptance profile: " + profile);
        };
    }

    private static ConfigurableApplicationContext start(Path database, DemoProfile profile, boolean injectFailure) {
        SpringApplicationBuilder builder = injectFailure
                ? new SpringApplicationBuilder(DemoDataTestApplication.class, QaProductionFailureConfiguration.class)
                : new SpringApplicationBuilder(DemoDataTestApplication.class);
        return builder.web(WebApplicationType.NONE).properties(
                "spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                        + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000",
                "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                "spring.flyway.locations=" + DemoDataTinyTest.LOCATIONS,
                "spring.aop.proxy-target-class=false",
                "kitchensink.demo.allow-tiny=" + (profile == DemoProfile.TINY)).run();
    }

    private static String decimal(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static void assertMoney(BigDecimal expected, BigDecimal actual, String message) {
        assertEquals(0, expected.compareTo(actual), message + ": expected " + expected + " but was " + actual);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class QaProductionFailureConfiguration {
        @Bean
        static FailureState qaProductionFailureState() {
            return new FailureState();
        }

        @Bean
        static BeanPostProcessor failProductionPartAfterLoad(FailureState state) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof DemoPart part
                            && ManufacturingProductionHistoryPart.PART_KEY.equals(part.key())) {
                        return new FailOnceProductionPart(part, state);
                    }
                    return bean;
                }
            };
        }

        @Bean
        @Order(429)
        DemoPart recordProductionBaseline(FailureState state, PlatformService platform,
                                          WorkOrderService workOrders, WorkOrderProductionService production,
                                          InventoryService inventory, AccountingService accounting, Clock clock) {
            return new ProductionSnapshotPart("QA-PRODUCTION-BASELINE", "QA production baseline",
                    state, false, platform, workOrders, production, inventory, accounting, clock);
        }

        @Bean
        @Order(435)
        DemoPart recordProductionResult(FailureState state, PlatformService platform,
                                        WorkOrderService workOrders, WorkOrderProductionService production,
                                        InventoryService inventory, AccountingService accounting, Clock clock) {
            return new ProductionSnapshotPart("QA-PRODUCTION-RESULT", "QA production result",
                    state, true, platform, workOrders, production, inventory, accounting, clock);
        }
    }

    private static final class FailureState {
        private final AtomicBoolean failAfterLoad = new AtomicBoolean(true);
        private final AtomicInteger injectedFailures = new AtomicInteger();
        private volatile ProductionSnapshot beforeProduction;
        private volatile ProductionSnapshot afterProduction;
    }

    private static final class FailOnceProductionPart implements DemoPart, Ordered {
        private final DemoPart delegate;
        private final FailureState state;

        private FailOnceProductionPart(DemoPart delegate, FailureState state) {
            this.delegate = delegate;
            this.state = state;
        }

        @Override
        public String key() {
            return delegate.key();
        }

        @Override
        public String title() {
            return delegate.title();
        }

        @Override
        public int getOrder() {
            return 430;
        }

        @Override
        public DemoCounts load(DemoLoadContext context) {
            DemoCounts counts = delegate.load(context);
            if (state.failAfterLoad.compareAndSet(true, false)) {
                state.injectedFailures.incrementAndGet();
                throw new IllegalStateException("Injected QA failure after production API writes.");
            }
            return counts;
        }
    }

    private static final class ProductionSnapshotPart implements DemoPart {
        private final String key;
        private final String title;
        private final FailureState state;
        private final boolean afterProduction;
        private final PlatformService platform;
        private final WorkOrderService workOrders;
        private final WorkOrderProductionService production;
        private final InventoryService inventory;
        private final AccountingService accounting;
        private final Clock clock;

        private ProductionSnapshotPart(String key, String title, FailureState state, boolean afterProduction,
                                        PlatformService platform, WorkOrderService workOrders,
                                        WorkOrderProductionService production, InventoryService inventory,
                                        AccountingService accounting, Clock clock) {
            this.key = key;
            this.title = title;
            this.state = state;
            this.afterProduction = afterProduction;
            this.platform = platform;
            this.workOrders = workOrders;
            this.production = production;
            this.inventory = inventory;
            this.accounting = accounting;
            this.clock = clock;
        }

        @Override
        public String key() {
            return key;
        }

        @Override
        public String title() {
            return title;
        }

        @Override
        public DemoCounts load(DemoLoadContext context) {
            ProductionSnapshot snapshot = snapshot(context.endDate(), platform, workOrders,
                    production, inventory, accounting, clock);
            if (afterProduction) state.afterProduction = snapshot;
            else state.beforeProduction = snapshot;
            return DemoCounts.NONE;
        }
    }

    private static ProductionSnapshot snapshot(LocalDate endDate, PlatformService platform, WorkOrderService workOrders,
                                              WorkOrderProductionService production, InventoryService inventory,
                                              AccountingService accounting, Clock clock) {
        long entityId = manufacturingEntity(platform);
        List<WorkOrder> orders = allWorkOrders(workOrders, entityId);
        List<String> orderRows = new ArrayList<>();
        List<String> runRows = new ArrayList<>();
        List<String> operationRows = new ArrayList<>();
        BigDecimal materialCost = ZERO;
        BigDecimal operationCost = ZERO;
        for (WorkOrder order : orders) {
            orderRows.add(order.reference() + "|" + order.skuCode() + "|" + decimal(order.quantity()) + "|"
                    + order.requiredOn() + "|" + order.state());
            var runPage = production.searchProductionRuns(ADMIN, entityId, order.id(), 0, 10);
            for (ProductionRun run : runPage.entries()) {
                runRows.add(order.reference() + "|" + run.issueDate() + "|" + run.lines().stream()
                        .map(QaManufacturingProductionHistoryAcceptanceTest::runLine).sorted()
                        .collect(java.util.stream.Collectors.joining(",")));
                materialCost = materialCost.add(run.lines().stream().map(ProductionRunLine::extendedCost)
                        .reduce(ZERO, BigDecimal::add));
            }
            for (ProductionCostAllocation allocation : production.costAllocations(ADMIN, entityId, order.id())) {
                operationRows.add(order.reference() + "|" + allocation.operationSequence() + "|"
                        + allocation.kind() + "|" + decimal(allocation.amount()) + "|" + allocation.reversed()
                        + "|" + allocation.workflowReference().orElse(""));
                if (!allocation.reversed()) operationCost = operationCost.add(allocation.amount());
            }
        }
        orderRows.sort(String::compareTo);
        runRows.sort(String::compareTo);
        operationRows.sort(String::compareTo);

        List<YieldEvidence> yields = production.yieldSnapshot(ADMIN, entityId,
                endDate.minusMonths(24).plusDays(1), endDate, clock.instant()).rows().stream()
                .map(row -> new YieldEvidence(row.skuCode(), row.goodQuantity(), row.scrapQuantity(),
                        row.reworkQuantity())).toList();
        var valuation = inventory.valuation(ADMIN, entityId, null);
        BigDecimal finishedQuantity = valuation.rows().stream().filter(row -> row.sku().equals(FINISHED_SKU))
                .map(row -> row.quantity()).reduce(ZERO, BigDecimal::add);
        BigDecimal finishedValue = valuation.rows().stream().filter(row -> row.sku().equals(FINISHED_SKU))
                .map(row -> row.value()).reduce(ZERO, BigDecimal::add);
        List<String> finishedStock = inventory.searchStock(ADMIN, entityId, FINISHED_SKU, null, null, 0, 100)
                .entries().stream().filter(row -> row.sku().equals(FINISHED_SKU))
                .map(QaManufacturingProductionHistoryAcceptanceTest::stockBalance).sorted().toList();

        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, endDate);
        Map<AccountRole, BigDecimal> balances = new EnumMap<>(AccountRole.class);
        for (AccountRole role : List.of(AccountRole.INVENTORY, AccountRole.WORK_IN_PROGRESS,
                AccountRole.PRODUCTION_SCRAP_EXPENSE)) {
            long accountId = accounting.requireMappedAccount(ADMIN, entityId, role).id();
            balances.put(role, rows.stream().filter(row -> row.accountId() == accountId)
                    .findFirst().map(row -> row.debitBalance().subtract(row.creditBalance())).orElse(ZERO));
        }
        BigDecimal totalDebits = rows.stream().map(TrialBalanceRow::debitTotal).reduce(ZERO, BigDecimal::add);
        BigDecimal totalCredits = rows.stream().map(TrialBalanceRow::creditTotal).reduce(ZERO, BigDecimal::add);
        return new ProductionSnapshot(orderRows, runRows, operationRows, yields, finishedStock, materialCost,
                operationCost, valuation.totalValue(), finishedQuantity, finishedValue, balances,
                totalDebits, totalCredits);
    }
}