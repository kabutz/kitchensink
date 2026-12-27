// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OperationConfirmation;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.PlatformService;

/** Behavioral checks for the public Manufacturing, Inventory and Accounting production evidence. */
final class ManufacturingProductionHistoryAssertions {
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String BASIN_LOT = "DEMO-MFG-REC-BASIN-001";
    private static final String BRACKET_LOT = "DEMO-MFG-REC-BRACKET-001";

    private ManufacturingProductionHistoryAssertions() {}

    static void assertHistory(Actor actor, DemoRun demoRun, PlatformService platform, WorkOrderService workOrders,
                              WorkOrderProductionService production, InventoryService inventory,
                              AccountingService accounting, Clock clock) {
        long entityId = platform.legalEntities(actor).stream().filter(entity -> entity.code().equals(ENTITY_CODE))
                .findFirst().orElseThrow().id();
        int targetOrders = demoRun.profile().targets().productionOrders();
        assertEquals(targetOrders, demoRun.productionOrders());
        List<WorkOrder> orders = new ArrayList<>();
        int pageNumber = 0;
        while (true) {
            var page = workOrders.searchWorkOrders(actor, entityId, "DEMO-MFG-PROD-", null, pageNumber, 100);
            orders.addAll(page.entries());
            if (!page.hasNext()) {
                break;
            }
            pageNumber++;
        }
        assertEquals(targetOrders, orders.size());

        for (WorkOrder order : orders) {
            assertEquals("IN_PROGRESS", order.state().name());
            assertEquals(2, order.materials().size());
            assertEquals(2, order.operations().size());
            assertFalse(order.requiredOn().isAfter(demoRun.endDate()));
            assertEquals(order.requiredOn(), YearMonth.from(order.requiredOn()).atEndOfMonth());

            var runs = production.searchProductionRuns(actor, entityId, order.id(), 0, 10);
            assertEquals(1, runs.entries().size());
            ProductionRun run = runs.entries().getFirst();
            assertEquals(order.requiredOn(), run.issueDate());
            assertEquals(2, run.lines().size());
            assertEquals(Set.of(BASIN_LOT, BRACKET_LOT), run.lines().stream()
                    .map(line -> line.batchCode()).collect(Collectors.toSet()));

            List<ProductionCostAllocation> allocations = production.costAllocations(actor, entityId, order.id());
            assertEquals(4, allocations.size());
            assertTrue(allocations.stream().allMatch(allocation -> !allocation.reversed()
                    && allocation.workflowReference().isPresent() && allocation.postedAt().isPresent()));
            Map<Integer, List<ProductionCostAllocation>> byOperation = allocations.stream()
                    .collect(Collectors.groupingBy(ProductionCostAllocation::operationSequence));
            assertEquals(Set.of(1, 2), byOperation.keySet());
            assertTrue(byOperation.values().stream().allMatch(rows -> rows.size() == 2));
            Set<Long> confirmationIds = allocations.stream().map(ProductionCostAllocation::confirmationId)
                    .collect(Collectors.toSet());
            assertEquals(2, confirmationIds.size());
            for (long confirmationId : confirmationIds) {
                OperationConfirmation confirmation = production.confirmation(actor, entityId, confirmationId);
                assertEquals(order.id(), confirmation.workOrderId());
                assertEquals(order.requiredOn(), confirmation.confirmedOn());
                assertTrue(confirmation.actualMinutes().signum() > 0);
                assertTrue(confirmation.reversal().isEmpty());
            }
        }

        int goodOrders = ManufacturingProductionHistoryPart.dispositionCount(targetOrders, OutputDisposition.GOOD);
        BigDecimal firstOrderQuantity = ManufacturingProductionHistoryPart.quantityForOrder(targetOrders, 1);
        BigDecimal firstOutputQuantity = ManufacturingProductionHistoryPart.outputQuantity(firstOrderQuantity, true);
        BigDecimal expectedGood = quantityForDisposition(targetOrders, OutputDisposition.GOOD)
                .subtract(firstOrderQuantity.subtract(firstOutputQuantity));
        var yield = production.yieldSnapshot(actor, entityId, demoRun.historyStartsOn(), demoRun.endDate(),
                clock.instant());
        assertEquals(1, yield.rows().size());
        ManufacturingYieldRow row = yield.rows().getFirst();
        assertEquals(ManufacturingProductionHistoryPart.FINISHED_SKU, row.skuCode());
        assertEquals(0, expectedGood.compareTo(row.goodQuantity()));
        assertEquals(0, quantityForDisposition(targetOrders, OutputDisposition.SCRAP).compareTo(row.scrapQuantity()));
        assertEquals(0, quantityForDisposition(targetOrders, OutputDisposition.REWORK).compareTo(row.reworkQuantity()));

        var stock = inventory.searchStock(actor, entityId, ManufacturingProductionHistoryPart.FINISHED_SKU,
                null, null, 0, 100);
        List<InventoryBalance> finishedLots = stock.entries().stream()
                .filter(balance -> balance.skuId() == row.skuId()).toList();
        assertEquals(goodOrders, finishedLots.size());
        assertTrue(finishedLots.stream().allMatch(balance -> balance.batchCode().startsWith("DEMO-MFG-OUT-")));
        BigDecimal onHand = finishedLots.stream().map(InventoryBalance::onHand)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, expectedGood.compareTo(onHand));
        assertFalse(stock.hasNext());

        assertPositiveDebit(actor, entityId, demoRun, accounting, AccountRole.WORK_IN_PROGRESS);
        assertPositiveDebit(actor, entityId, demoRun, accounting, AccountRole.PRODUCTION_SCRAP_EXPENSE);
    }

    private static void assertPositiveDebit(Actor actor, long entityId, DemoRun demoRun,
                                            AccountingService accounting, AccountRole role) {
        AccountingAccount account = accounting.requireMappedAccount(actor, entityId, role);
        TrialBalanceRow row = accounting.trialBalance(actor, entityId, demoRun.endDate()).stream()
                .filter(candidate -> candidate.accountId() == account.id()).findFirst().orElseThrow();
        assertTrue(row.debitBalance().signum() > 0, role + " has no recognized production cost");
    }

    private static BigDecimal quantityForDisposition(int orderCount, OutputDisposition disposition) {
        BigDecimal total = BigDecimal.ZERO;
        for (int sequence = 1; sequence <= orderCount; sequence++) {
            if (ManufacturingProductionHistoryPart.disposition(sequence) == disposition) {
                total = total.add(ManufacturingProductionHistoryPart.quantityForOrder(orderCount, sequence));
            }
        }
        return total;
    }
}