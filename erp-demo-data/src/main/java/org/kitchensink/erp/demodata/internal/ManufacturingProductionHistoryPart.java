// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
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
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.manufacturing.loader.WorkOrderProductionLoaderService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;

/** Adds date-bounded Manufacturing orders, material issues, operation confirmations and output reports. */
public final class ManufacturingProductionHistoryPart implements DemoPart {
    static final String PART_KEY = "MANUFACTURING-PRODUCTION-HISTORY";
    static final String FINISHED_SKU = "DEMO-MFG-FIN-SINK-01";
    static final BigDecimal TOTAL_ASSEMBLY_UNITS = new BigDecimal("15.000");
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String BASIN_SKU = "DEMO-MFG-COMP-BASIN-01";
    private static final String BRACKET_SKU = "DEMO-MFG-COMP-BRACKET-01";
    private static final String BASIN_LOT = "DEMO-MFG-REC-BASIN-001";
    private static final String BRACKET_LOT = "DEMO-MFG-REC-BRACKET-001";
    private static final BigDecimal PARTIAL_OUTPUT_RATIO = new BigDecimal("0.80");

    private final PlatformService platform;
    private final CatalogService catalog;
    private final InventoryService inventory;
    private final WorkOrderService workOrders;
    private final WorkOrderProductionService production;
    private final WorkOrderProductionLoaderService productionLoader;
    private final RoutingService routings;
    private final ProductionRunWorkflowService productionRuns;
    private final OutputReportWorkflowService outputReports;

    /** Captures the owner APIs used by the deterministic production history. */
    public ManufacturingProductionHistoryPart(PlatformService platform, CatalogService catalog,
            InventoryService inventory, WorkOrderService workOrders, WorkOrderProductionService production,
            WorkOrderProductionLoaderService productionLoader, RoutingService routings,
            ProductionRunWorkflowService productionRuns, OutputReportWorkflowService outputReports) {
        this.platform = platform;
        this.catalog = catalog;
        this.inventory = inventory;
        this.workOrders = workOrders;
        this.production = production;
        this.productionLoader = productionLoader;
        this.routings = routings;
        this.productionRuns = productionRuns;
        this.outputReports = outputReports;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return PART_KEY;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Manufacturing production history and accepted output";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(ENTITY_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo Manufacturing entity is missing."));
        CatalogSku finished = catalog.searchSkus(actor, entity.id(), FINISHED_SKU, null, null, null, null, 0, 100)
                .entries().stream().filter(candidate -> candidate.sku().equals(FINISHED_SKU)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo Manufacturing finished SKU is missing."));
        CatalogSku basin = sku(actor, entity.id(), BASIN_SKU);
        CatalogSku bracket = sku(actor, entity.id(), BRACKET_SKU);
        Map<Long, String> componentLots = Map.of(basin.id(), BASIN_LOT, bracket.id(), BRACKET_LOT);
        InventoryBin bin = mainBin(actor, entity.id());
        List<ManufacturingSourceCostPart.MonthBudget> budgets = ManufacturingSourceCostPart.monthlyBudgets(
                context.profile(), ManufacturingSourceCostPart.completeMonths(context.historyStartsOn(),
                        context.endDate()));
        int targetOrders = context.profile().targets().productionOrders();
        if (targetOrders <= 0 || budgets.stream().mapToInt(ManufacturingSourceCostPart.MonthBudget::orders).sum()
                != targetOrders) {
            throw new IllegalStateException("The selected demo profile has no complete Manufacturing order plan.");
        }
        int sequence = 0;
        int movements = 0;
        int records = 0;
        WorkOrder scenarioOrder = null;
        for (ManufacturingSourceCostPart.MonthBudget budget : budgets) {
            LocalDate businessDate = budget.month().atEndOfMonth();
            if (businessDate.isAfter(context.endDate())) {
                throw new IllegalStateException("Manufacturing business date exceeds the demo end date: "
                        + businessDate);
            }
            for (int monthOrder = 0; monthOrder < budget.orders(); monthOrder++) {
                sequence++;
                BigDecimal quantity = quantityForOrder(targetOrders, sequence);
                WorkOrder order = createReleasedOrder(actor, entity.id(), finished, quantity, businessDate,
                        context.profile(), sequence);
                ProductionRun run = issueComponents(actor, entity.id(), bin, componentLots, order, businessDate,
                        context.profile(), sequence);
                movements += (int) run.lines().stream().map(line -> line.movementId()).distinct().count();
                records++;
                confirmOperations(actor, entity.id(), order, budget.month(), quantity,
                        context.profile(), sequence);
                records += order.operations().size();
                WorkflowOutputReportResult result = recordOutput(actor, entity.id(), bin, order, run, businessDate,
                        context.profile(), sequence);
                movements += result.finishedOutputPosting().isPresent() ? 1 : 0;
                if (result.finishedOutputPosting().isPresent() && scenarioOrder == null) {
                    scenarioOrder = order;
                }
                records++;
                if (workOrders.workOrder(actor, entity.id(), order.id()).state() != WorkOrderState.IN_PROGRESS) {
                    throw new IllegalStateException("Demo Manufacturing output unexpectedly completed its work order.");
                }
            }
        }
        if (sequence != targetOrders || scenarioOrder == null) {
            throw new IllegalStateException("Demo Manufacturing production history is incomplete.");
        }
        context.scenarioSink().accept(new DemoScenario(0, entity.id(), "DEMO-MFG accepted production output",
                scenarioOrder.reference() + " has a date-bounded output report and a real finished-goods receipt.",
                "/manufacturing/work-orders/" + scenarioOrder.id()));
        return DemoCounts.forProductionHistory(movements, sequence, records);
    }

    /**
     * Distributes the fixed component supply over the selected number of orders at Inventory's three-decimal precision.
     * The first order is rounded up to a five-milliunit multiple so its 80% partial output is exact; the remaining
     * quantity is divided deterministically across the other sequence numbers.
     * @param orderCount number of production orders in the profile
     * @param sequence one-based stable order sequence
     * @return the positive quantity assigned to this production order
     */
    static BigDecimal quantityForOrder(int orderCount, int sequence) {
        int totalMilliUnits = TOTAL_ASSEMBLY_UNITS.movePointRight(3).intValueExact();
        if (orderCount <= 0 || sequence < 1 || sequence > orderCount || orderCount > totalMilliUnits) {
            throw new IllegalArgumentException("Production quantity requires a valid order count and sequence.");
        }
        int firstCeiling = (totalMilliUnits + orderCount - 1) / orderCount;
        int firstQuantityMilliUnits = ((firstCeiling + 4) / 5) * 5;
        int remainingOrders = orderCount - 1;
        if (remainingOrders == 0) {
            return BigDecimal.valueOf(firstQuantityMilliUnits, 3);
        }
        int remainingMilliUnits = totalMilliUnits - firstQuantityMilliUnits;
        if (remainingMilliUnits < remainingOrders) {
            throw new IllegalArgumentException("Production quantity cannot give every order a positive amount.");
        }
        if (sequence == 1) {
            return BigDecimal.valueOf(firstQuantityMilliUnits, 3);
        }
        int baseMilliUnits = remainingMilliUnits / remainingOrders;
        int remainder = remainingMilliUnits % remainingOrders;
        int remainingSequence = sequence - 2;
        return BigDecimal.valueOf(baseMilliUnits + (remainingSequence < remainder ? 1 : 0), 3);
    }

    static BigDecimal outputQuantity(BigDecimal orderQuantity, boolean partial) {
        return partial ? orderQuantity.multiply(PARTIAL_OUTPUT_RATIO).setScale(3, RoundingMode.UNNECESSARY)
                : orderQuantity;
    }

    private WorkOrder createReleasedOrder(Actor actor, long entityId, CatalogSku finished, BigDecimal quantity,
                                          LocalDate businessDate, DemoProfile profile, int sequence) {
        String identity = orderNumber(sequence);
        String reference = "DEMO-MFG-PROD-" + identity;
        WorkOrder draft = workOrders.createDraft(actor, entityId, new WorkOrderDraftRequest(
                "MFG4B-WO-" + profileCode(profile) + "-" + identity, reference, finished.id(), quantity,
                businessDate));
        if (draft.state() != org.kitchensink.erp.manufacturing.api.WorkOrderState.DRAFT
                || draft.materials().size() != 2) {
            throw new IllegalStateException("Demo Manufacturing work-order draft is not backed by its two BOM inputs.");
        }
        WorkOrder released = productionLoader.releaseAsOf(actor, entityId, draft.id(),
                "Release deterministic demo Manufacturing order " + identity, businessDate);
        if (released.state() != org.kitchensink.erp.manufacturing.api.WorkOrderState.RELEASED
                || released.operations().size() != 2 || !released.requiredOn().equals(businessDate)) {
            throw new IllegalStateException("Demo Manufacturing work order did not release with its dated route.");
        }
        return released;
    }

    private ProductionRun issueComponents(Actor actor, long entityId, InventoryBin bin,
                                          Map<Long, String> componentLots, WorkOrder order,
                                          LocalDate businessDate, DemoProfile profile, int sequence) {
        List<ProductionIssueLine> lines = order.materials().stream().map(material -> {
            String lotCode = componentLot(componentLots, material.component().skuId());
            return new ProductionIssueLine(material.lineNumber(), bin.id(), material.component().requiredQuantity(),
                    lotCode, List.of());
        }).toList();
        ProductionRun run = productionRuns.issueComponents(actor, entityId, order.id(), new ProductionIssueCommand(
                requestKey(profile, 'I', sequence), businessDate, lines));
        if (run.workOrderId() != order.id() || !run.issueDate().equals(businessDate)
                || run.lines().size() != order.materials().size()) {
            throw new IllegalStateException("Workflow did not persist the complete dated Manufacturing component issue.");
        }
        return run;
    }

    private void confirmOperations(Actor actor, long entityId, WorkOrder order, YearMonth month,
                                   BigDecimal quantity, DemoProfile profile, int sequence) {
        var routing = routings.effectiveRouting(actor, entityId, order.skuId(), month.atEndOfMonth());
        Map<Integer, RoutingOperation> estimates = routing.operations().stream()
                .collect(java.util.stream.Collectors.toMap(RoutingOperation::sequence, operation -> operation));
        if (estimates.size() != order.operations().size()) {
            throw new IllegalStateException("Released DEMO-MFG order does not match its effective routing.");
        }
        for (var operation : order.operations()) {
            RoutingOperation estimate = estimates.get(operation.operationSequence());
            if (estimate == null) {
                throw new IllegalStateException("A released DEMO-MFG operation is missing its effective estimate.");
            }
            BigDecimal actualMinutes = estimate.setupMinutes()
                    .add(estimate.runMinutesPerUnit().multiply(quantity)).setScale(3, RoundingMode.HALF_UP);
            OperationConfirmation confirmation = production.confirmOperation(actor, entityId, order.id(),
                    new OperationConfirmationRequest("MFG4B-" + profileCode(profile) + "-" + orderNumber(sequence)
                            + "-" + String.format(Locale.ROOT, "%02d", operation.operationSequence()),
                            operation.operationSequence(), actualMinutes, month.atEndOfMonth()));
            if (confirmation.workOrderId() != order.id() || !confirmation.confirmedOn().equals(month.atEndOfMonth())
                    || confirmation.actualMinutes().signum() <= 0 || confirmation.reversal().isPresent()) {
                throw new IllegalStateException("Demo Manufacturing operation confirmation is invalid or undated.");
            }
        }
    }

    private WorkflowOutputReportResult recordOutput(Actor actor, long entityId, InventoryBin bin, WorkOrder order,
                                                    ProductionRun run, LocalDate businessDate,
                                                    DemoProfile profile, int sequence) {
        OutputDisposition disposition = disposition(sequence);
        boolean partial = sequence == 1;
        BigDecimal outputQuantity = outputQuantity(order.quantity(), partial);
        BigDecimal inputRatio = outputQuantity.divide(order.quantity(), 6, RoundingMode.UNNECESSARY);
        List<OutputReportInputAllocationRequest> inputAllocations = run.lines().stream()
                .map(line -> new OutputReportInputAllocationRequest(run.id(), line.lineNumber(), line.movementId(),
                        line.movementLineNumber(), line.quantity().multiply(inputRatio)
                                .setScale(3, RoundingMode.UNNECESSARY)))
                .toList();
        List<ProductionCostAllocation> allocations = production.costAllocations(actor, entityId, order.id()).stream()
                .filter(allocation -> !allocation.reversed()).toList();
        if (allocations.size() != order.operations().size() * 2) {
            throw new IllegalStateException("Every frozen Manufacturing operation must have labor and overhead evidence.");
        }
        List<OutputOperationCostShareRequest> outputShares = new ArrayList<>();
        List<OutputOperationCostShareRequest> residualShares = new ArrayList<>();
        for (ProductionCostAllocation allocation : allocations) {
            BigDecimal outputAmount = partial ? allocation.amount().multiply(PARTIAL_OUTPUT_RATIO)
                    .setScale(2, RoundingMode.HALF_UP) : allocation.amount();
            outputShares.add(new OutputOperationCostShareRequest(allocation.allocationId(), outputAmount));
            if (partial) {
                residualShares.add(new OutputOperationCostShareRequest(allocation.allocationId(),
                        allocation.amount().subtract(outputAmount)));
            }
        }
        Optional<String> lot = Optional.of("DEMO-MFG-OUT-" + orderNumber(sequence));
        OutputReportLineRequest line = new OutputReportLineRequest(order.skuId(), order.unitCode(), outputQuantity,
                disposition, inputAllocations, List.of(), outputShares,
                new OutputTrackingIdentityRequest(lot, Optional.empty(), List.of()));
        List<Long> allocationIds = allocations.stream().map(ProductionCostAllocation::allocationId).toList();
        OutputReportRequest request = new OutputReportRequest("MFG4B-OUT-" + profileCode(profile) + "-"
                + orderNumber(sequence), businessDate, List.of(line), allocationIds, residualShares);
        WorkflowOutputReportResult result = outputReports.recordOutputReport(actor, entityId, order.id(), request,
                bin.id(), businessDate);
        if (result.report().workOrderId() != order.id() || !result.report().businessDate().equals(businessDate)
                || result.report().lines().size() != 1 || result.report().lines().getFirst().disposition() != disposition
                || result.report().lines().getFirst().quantity().compareTo(outputQuantity) != 0
                || result.finishedOutputPosting().isPresent() != (disposition == OutputDisposition.GOOD)) {
            throw new IllegalStateException("Workflow did not persist the requested Manufacturing output disposition.");
        }
        return result;
    }

    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(candidate -> candidate.code().equals("DEMO-MAIN")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing for Manufacturing."));
        return inventory.bins(actor, entityId).stream()
                .filter(candidate -> candidate.warehouseId() == warehouse.id() && candidate.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing for Manufacturing."));
    }

    private CatalogSku sku(Actor actor, long entityId, String code) {
        return catalog.searchSkus(actor, entityId, code, null, null, null, null, 0, 100).entries().stream()
                .filter(candidate -> candidate.sku().equals(code)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo Manufacturing component SKU is missing: " + code));
    }

    private static String componentLot(Map<Long, String> componentLots, long skuId) {
        String lotCode = componentLots.get(skuId);
        if (lotCode == null) {
            throw new IllegalStateException("Unexpected component in the DEMO-MFG work-order BOM: " + skuId);
        }
        return lotCode;
    }

    static String requestKey(DemoProfile profile, char operation, int sequence) {
        return "M4B" + profileCode(profile) + operation + orderNumber(sequence);
    }

    static OutputDisposition disposition(int sequence) {
        return switch ((sequence - 1) % 10) {
            case 0 -> OutputDisposition.GOOD;
            case 1, 3, 4, 5 -> OutputDisposition.SCRAP;
            default -> OutputDisposition.REWORK;
        };
    }

    static int dispositionCount(int orderCount, OutputDisposition disposition) {
        int count = 0;
        for (int sequence = 1; sequence <= orderCount; sequence++) {
            if (disposition(sequence) == disposition) {
                count++;
            }
        }
        return count;
    }

    private static String profileCode(DemoProfile profile) {
        return profile.name().substring(0, 1);
    }

    static String orderNumber(int sequence) {
        return String.format(Locale.ROOT, "%06d", sequence);
    }
}