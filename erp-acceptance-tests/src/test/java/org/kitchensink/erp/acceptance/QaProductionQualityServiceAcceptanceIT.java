// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.inventory.api.InventoryService;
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
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityDispositionRequest;
import org.kitchensink.erp.quality.api.QualityDispositionType;
import org.kitchensink.erp.quality.api.QualityInspectionDisposition;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.quality.api.QualityRecallIdentityType;
import org.kitchensink.erp.quality.api.QualityRecallReport;
import org.kitchensink.erp.quality.api.QualityRecallReportService;
import org.kitchensink.erp.quality.api.QualityRecallReportStatus;
import org.kitchensink.erp.quality.api.QualityRecallRequest;
import org.kitchensink.erp.quality.api.QualityRecallSourceIdentity;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetRegistrationRequest;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorization;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationService;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServicePartLineRequest;
import org.kitchensink.erp.service.api.ServiceSkillMappingEntry;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException;
import org.kitchensink.erp.service.api.WarrantyCoverageStatus;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionCompletionRequest;
import org.kitchensink.erp.workflow.api.ProductionCompletionResult;
import org.kitchensink.erp.workflow.api.ProductionCompletionWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.ServiceAppointmentBookingRequest;
import org.kitchensink.erp.workflow.api.ServiceAppointmentRelationship;
import org.kitchensink.erp.workflow.api.ServiceAppointmentState;
import org.kitchensink.erp.workflow.api.ServiceAppointmentWorkflowService;
import org.kitchensink.erp.workflow.api.ServiceBillingResult;
import org.kitchensink.erp.workflow.api.ServiceBillingWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentStatus;
import org.kitchensink.erp.workforce.api.WorkforceSkillLevel;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Exercises a manufactured serial from lot genealogy and receipt inspection through delivery and Service repair. */
class QaProductionQualityServiceAcceptanceIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2025, 6, 15);
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final String RAW_LOT = "QA235-RAW-LOT";
    private static final String SUBASSEMBLY_LOT = "QA235-SUB-LOT";
    private static final String FINISHED_SERIAL = "QA235-PUMP-0001";

    @Test
    void lotGenealogyInspectionDeliveryRecallAndServiceBillingPersistAcrossRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-production-quality-service").toAbsolutePath().normalize();
        MutableTestClock evidenceClock = new MutableTestClock(DATE.atTime(7, 0).toInstant(ZoneOffset.UTC),
                ZoneOffset.UTC);
        Journey journey;
        try (ConfigurableApplicationContext context = startDatabase(database, evidenceClock)) {
            Fixture fixture = createFixture(context);
            postRawMaterialReceipt(context, fixture);

            ProductionStage subassembly = produce(context, fixture, "SUB", fixture.subassemblySkuId(),
                    fixture.rawSkuId(), fixture.rawBinId(), fixture.subassemblyBinId(), RAW_LOT, "10.00",
                    new OutputTrackingIdentityRequest(Optional.of(SUBASSEMBLY_LOT), Optional.empty(), List.of()));
            ProductionStage finished = produce(context, fixture, "PUMP", fixture.finishedSkuId(),
                    fixture.subassemblySkuId(), fixture.subassemblyBinId(), fixture.finishedBinId(), SUBASSEMBLY_LOT,
                    "40.00",
                    new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(), List.of(FINISHED_SERIAL)));
            assertProductionStage(subassembly, "10.00", "40.00");
            assertProductionStage(finished, "40.00", "70.00");

            QualityInspectionPlanRequest inspectionRequest = new QualityInspectionPlanRequest(
                    "00000000-0000-4000-8000-000000000001",
                    finished.output().finishedOutputPosting().orElseThrow().inventoryReceiptId(), 1,
                    new InspectionSamplingPolicy(1, 0, 1), "QA235-FINAL-INSPECTION",
                    "Inspect the completed serialized pump before release to sellable stock");
            QualityInspectionPlanService inspections = context.getBean(QualityInspectionPlanService.class);
            QualityInspectionDispositionService dispositions =
                    context.getBean(QualityInspectionDispositionService.class);
            assertThrows(SecurityException.class, () -> inspections.openPlan(VIEWER, fixture.entityId(),
                    inspectionRequest));
            QualityInspectionPlan plan = inspections.openPlan(ADMIN, fixture.entityId(), inspectionRequest);
            QualityDispositionRequest quarantineRequest = new QualityDispositionRequest(
                    "00000000-0000-4000-8000-000000000002", QualityDispositionType.QUARANTINE, null,
                    "QA235-INSPECTION-HOLD", "Hold the serial until the sample is accepted");
            QualityInspectionDisposition quarantine = dispositions.record(ADMIN, fixture.entityId(), plan.id(),
                    quarantineRequest);
            QualityInspectionResultRequest resultRequest = new QualityInspectionResultRequest(
                    "00000000-0000-4000-8000-000000000003", 1, 0, "QA235-SAMPLE-RESULT",
                    "One inspected unit passed with no observed defects");
            QualityInspectionPlan accepted = inspections.recordResult(ADMIN, fixture.entityId(), plan.id(),
                    resultRequest);
            assertEquals(QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE, accepted.status());
            assertEquals(accepted, inspections.recordResult(ADMIN, fixture.entityId(), plan.id(), resultRequest));
            QualityDispositionRequest releaseRequest = new QualityDispositionRequest(
                    "00000000-0000-4000-8000-000000000004", QualityDispositionType.RELEASE, ONE,
                    "QA235-INSPECTION-RELEASE", "Release the accepted serialized unit");
            QualityInspectionDisposition release = dispositions.record(ADMIN, fixture.entityId(), plan.id(),
                    releaseRequest);
            assertMoney("1", quarantine.quantity());
            assertMoney("1", release.quantity());
            assertEquals(release, dispositions.record(ADMIN, fixture.entityId(), plan.id(), releaseRequest));

            CustomerShipment shipment = shipFinishedSerial(context, fixture);
            QualityRecallRequest recallRequest = new QualityRecallRequest(new QualityRecallSourceIdentity(
                    fixture.rawSkuId(), QualityRecallIdentityType.LOT, RAW_LOT, null),
                    "Trace customer impact for the fictional raw-material lot");
            evidenceClock.setInstant(Instant.now().truncatedTo(ChronoUnit.MICROS));
            QualityRecallReportService recalls = context.getBean(QualityRecallReportService.class);
            QualityRecallReport recall = recalls.createReport(ADMIN, fixture.entityId(), "QA235-RECALL-RAW-LOT",
                    recallRequest);
            assertRecallEvidence(recall, fixture, shipment.customerId());

            ServiceJourney service = repairDeliveredSerial(context, fixture, shipment);
            assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS,
                    context.getBean(ServiceTicketService.class).ticket(ADMIN, fixture.entityId(), service.ticketId())
                            .state());
            context.getBean(PlatformService.class).createLegalEntity(ADMIN, "QA235-OTHER",
                    "Acceptance isolation entity", "EUR");
            long otherEntityId = context.getBean(PlatformService.class).legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("QA235-OTHER"))
                    .findFirst().orElseThrow().id();
            assertThrows(IllegalArgumentException.class,
                    () -> recalls.report(ADMIN, otherEntityId, recall.id()));
            assertThrows(IllegalArgumentException.class,
                    () -> recalls.report(VIEWER, otherEntityId, recall.id()));
            journey = new Journey(fixture, subassembly, finished, inspectionRequest, accepted, resultRequest,
                    quarantineRequest, quarantine, releaseRequest, release, recallRequest, recall, shipment, service);
        }

        try (ConfigurableApplicationContext context = startDatabase(database, evidenceClock)) {
            verifyPersistedJourney(context, journey);
        }
    }

    private static Fixture createFixture(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        long entityId = platform.legalEntities(ADMIN).getFirst().id();
        platform.setViewerEntityAccess(ADMIN, entityId, true);
        platform.createFiscalPeriod(ADMIN, entityId, "QA235-FY25", DATE.withDayOfYear(1), DATE.withDayOfYear(365));
        if (catalog.searchUnits(ADMIN, entityId, "EA", 0, 10).entries().isEmpty()) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", ONE);
        }
        catalog.createFamily(ADMIN, entityId, "QA235-FAMILY", "Manufacturing and service acceptance");
        catalog.createCategory(ADMIN, entityId, "QA235-CATEGORY", "Manufacturing and service acceptance", null);
        long rawSkuId = createSku(catalog, entityId, "QA235-RAW", "Fictional raw component", TrackingPolicy.LOT);
        long subassemblySkuId = createSku(catalog, entityId, "QA235-SUB", "Fictional motor subassembly",
                TrackingPolicy.LOT);
        long finishedSkuId = createSku(catalog, entityId, "QA235-PUMP", "Fictional serialized pump",
                TrackingPolicy.SERIAL);
        long chargeableSkuId = createSku(catalog, entityId, "QA235-CHARGEABLE", "Fictional replacement part",
                TrackingPolicy.BULK);
        long coveredSkuId = createSku(catalog, entityId, "QA235-COVERED", "Fictional warranty seal",
                TrackingPolicy.BULK);

        Map<AccountRole, Long> postingAccounts = createPostingAccounts(accounting, entityId);
        long sourceOffsetAccountId = accounting.createAccount(ADMIN, entityId, "QA235-SOURCE-OFFSET",
                "QA production source offset", AccountType.LIABILITY, null);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA235-WH", "Acceptance warehouse", null);
        long rawBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA235-RAW-BIN", "Raw components");
        long subassemblyBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA235-SUB-BIN",
                "Subassemblies");
        long finishedBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA235-FG-BIN", "Finished goods");
        long serviceBinId = inventory.createBin(ADMIN, entityId, warehouseId, "QA235-SERVICE-BIN", "Service parts");

        CrmService crm = context.getBean(CrmService.class);
        long customerId = crm.createAccount(ADMIN, entityId, "QA235-CUSTOMER", "Fictional pump customer",
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "QA235-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, entityId, customerId, org.kitchensink.erp.crm.api.CreditStatus.APPROVED);
        long billingAddressId = crm.createAddress(ADMIN, entityId, customerId, AddressType.BILLING,
                "1 Example Road", "", "Rotterdam", "South Holland", "3011AA", "NL");

        PricingService pricing = context.getBean(PricingService.class);
        pricing.createTaxCategory(ADMIN, entityId, "QA235-SERVICE-TAX", "Fictional service VAT");
        pricing.createTaxRule(ADMIN, entityId, "QA235-SERVICE-TAX", new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, "QA235-PRICEBOOK", "Acceptance sales book",
                PricingChannel.B2C, "EUR", null, ZERO);
        pricing.setBookItem(ADMIN, entityId, priceBookId, finishedSkuId, new BigDecimal("120.00"),
                "QA235-SERVICE-TAX");
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "NL", "EUR", ZERO, ZERO, null,
                "QA235-SERVICE-TAX");
        receiveServicePart(inventory, entityId, serviceBinId, chargeableSkuId, "QA235-CHG-STOCK");
        receiveServicePart(inventory, entityId, serviceBinId, coveredSkuId, "QA235-COV-STOCK");
        return new Fixture(entityId, rawSkuId, subassemblySkuId, finishedSkuId, chargeableSkuId, coveredSkuId,
                rawBinId, subassemblyBinId, finishedBinId, serviceBinId, customerId, billingAddressId, priceBookId,
                sourceOffsetAccountId, postingAccounts);
    }

    private static ProductionStage produce(ConfigurableApplicationContext context, Fixture fixture, String key,
            long outputSkuId, long componentSkuId, long componentBinId, long outputBinId, String componentLot,
            String expectedInputCost, OutputTrackingIdentityRequest outputIdentity) {
        String prefix = "QA235-" + key;
        BomRevisionService bomRevisions = context.getBean(BomRevisionService.class);
        bomRevisions.createRevision(ADMIN, fixture.entityId(), new BomRevisionRequest(prefix + "-BOM", outputSkuId,
                "A", DATE.minusDays(1), null,
                List.of(new BomComponent(1, componentSkuId, "EA", ONE, ZERO))));
        WorkOrderService workOrders = context.getBean(WorkOrderService.class);
        WorkOrder draft = workOrders.createDraft(ADMIN, fixture.entityId(),
                new WorkOrderDraftRequest(prefix + "-ORDER", prefix + "-WO", outputSkuId, ONE, DATE));
        RoutingService routings = context.getBean(RoutingService.class);
        WorkCenter center = routings.createWorkCenter(ADMIN, fixture.entityId(),
                new WorkCenterRequest(prefix + "-CENTER", "Fictional assembly center"));
        WorkCenterRateService rates = context.getBean(WorkCenterRateService.class);
        rates.createRate(ADMIN, fixture.entityId(), new WorkCenterRateRequest(prefix + "-RATE", center.id(),
                DATE.minusDays(1), new BigDecimal("24.0000"), new BigDecimal("25.0000")));
        routings.createRoutingRevision(ADMIN, fixture.entityId(), new RoutingRevisionRequest(prefix + "-ROUTE",
                outputSkuId, "A", DATE.minusDays(1), null,
                List.of(new RoutingOperation(10, center.id(), ZERO, ONE))));
        WorkOrder released = context.getBean(WorkOrderProductionService.class).release(ADMIN, fixture.entityId(),
                draft.id(), "Released for the acceptance journey");
        ProductionRun run = context.getBean(ProductionRunWorkflowService.class).issueComponents(ADMIN,
                fixture.entityId(), released.id(), new ProductionIssueCommand("Q235-" + key + "-R", DATE,
                        List.of(new ProductionIssueLine(1, componentBinId, ONE, componentLot, List.of()))));
        WorkOrderProductionService production = context.getBean(WorkOrderProductionService.class);
        production.confirmOperation(ADMIN, fixture.entityId(), released.id(),
                new OperationConfirmationRequest(prefix + "-CONFIRM", 10, new BigDecimal("60.00"), DATE));
        List<ProductionCostAllocation> costs = production.costAllocations(ADMIN, fixture.entityId(), released.id());
        postOperationCosts(context, fixture, prefix, costs);

        ProductionRunLine sourceLine = run.lines().getFirst();
        assertMoney("1", sourceLine.quantity());
        assertMoney(expectedInputCost, sourceLine.extendedCost());
        List<OutputOperationCostShareRequest> costShares = costs.stream()
                .map(cost -> new OutputOperationCostShareRequest(cost.allocationId(), cost.amount())).toList();
        OutputReportLineRequest outputLine = new OutputReportLineRequest(outputSkuId, "EA", ONE,
                OutputDisposition.GOOD,
                List.of(new OutputReportInputAllocationRequest(run.id(), sourceLine.lineNumber(),
                        sourceLine.movementId(), sourceLine.movementLineNumber(), ONE)),
                List.of(), costShares, outputIdentity);
        OutputReportRequest outputRequest = new OutputReportRequest(prefix + "-OUTPUT", DATE,
                List.of(outputLine), costs.stream().map(ProductionCostAllocation::allocationId).toList());
        WorkflowOutputReportResult output = context.getBean(OutputReportWorkflowService.class)
                .recordOutputReport(ADMIN, fixture.entityId(), released.id(), outputRequest, outputBinId, DATE);
        assertMoney("1", output.report().lines().getFirst().quantity());
        ProductionCompletionResult completion = context.getBean(ProductionCompletionWorkflowService.class)
                .completeWorkOrder(ADMIN, fixture.entityId(), released.id(),
                        new ProductionCompletionRequest(prefix + "-CLOSE"));
        assertEquals(1, output.finishedOutputPosting().orElseThrow().lines().size());
        return new ProductionStage(released.id(), outputRequest, output, completion);
    }

    private static void assertProductionStage(ProductionStage stage, String expectedMaterialCost,
                                              String expectedOutputCost) {
        ProductionCompletionResult completion = stage.completion();
        assertEquals(1, completion.productionRunCount());
        assertEquals(1, completion.outputReportCount());
        assertEquals(0, completion.returnCount());
        assertMoney(expectedMaterialCost, completion.sourceMaterialCost());
        assertMoney(expectedMaterialCost, completion.productionMaterialCost());
        assertMoney("0", completion.returnMaterialCost());
        assertMoney("0", completion.residualMaterialCost());
        assertMoney(expectedOutputCost, completion.goodOutputCost());
        assertMoney("0", completion.scrapOutputCost());
        assertMoney("0", completion.pendingReworkCost());
        assertMoney("0", completion.residualOperationCost());
        assertMoney("0", completion.finalWorkInProgressCost());
        assertEquals(WorkOrderState.COMPLETED, completion.completedWorkOrder().state());
        assertMoney("1", stage.output().report().lines().getFirst().quantity());
        assertMoney(expectedOutputCost, stage.output().report().lines().getFirst().acceptedValue()
                .orElseThrow().amount());
    }

    private static void postRawMaterialReceipt(ConfigurableApplicationContext context, Fixture fixture) {
        InventoryService inventory = context.getBean(InventoryService.class);
        long receiptId = inventory.createReceipt(ADMIN, fixture.entityId(), "QA235-RAW-RECEIPT", fixture.rawBinId(),
                DATE.minusDays(1), "Fictional raw-material receipt",
                List.of(new StockItemRequest(fixture.rawSkuId(), new BigDecimal("2"), "EA",
                        new BigDecimal("10.00"), RAW_LOT, null, List.of(), "Fictional production lot")));
        inventory.postReceipt(ADMIN, fixture.entityId(), receiptId);
        context.getBean(AccountingService.class).postBalanced(ADMIN, fixture.entityId(), "QA235-RAW-OPENING",
                "MANUAL", "QA235-RAW-RECEIPT", DATE.minusDays(1),
                "Opening raw-material inventory", List.of(
                        new JournalLineRequest(fixture.postingAccounts().get(AccountRole.INVENTORY),
                                new BigDecimal("20.00"), ZERO, null, "Raw-material inventory"),
                        new JournalLineRequest(fixture.sourceOffsetAccountId(), ZERO, new BigDecimal("20.00"),
                                null, "Raw-material source offset")));
    }

    private static void postOperationCosts(ConfigurableApplicationContext context, Fixture fixture, String key,
                                           List<ProductionCostAllocation> costs) {
        BigDecimal labor = costs.stream().filter(cost -> cost.kind() == CostKind.LABOR)
                .map(ProductionCostAllocation::amount).reduce(ZERO, BigDecimal::add);
        BigDecimal overhead = costs.stream().filter(cost -> cost.kind() == CostKind.OVERHEAD)
                .map(ProductionCostAllocation::amount).reduce(ZERO, BigDecimal::add);
        context.getBean(AccountingService.class).postBalanced(ADMIN, fixture.entityId(), "Q235-" + key + "-C",
                "MANUAL", "QA235-" + key + "-COST", DATE, "Previously recognized production costs",
                List.of(new JournalLineRequest(fixture.postingAccounts().get(AccountRole.PAYROLL_EXPENSE), labor,
                                ZERO, null, "Fictional production labor"),
                        new JournalLineRequest(fixture.postingAccounts().get(AccountRole.EXPENSE), overhead,
                                ZERO, null, "Fictional production overhead"),
                        new JournalLineRequest(fixture.sourceOffsetAccountId(), ZERO, labor.add(overhead), null,
                                "Production cost source offset")));
    }

    private static CustomerShipment shipFinishedSerial(ConfigurableApplicationContext context, Fixture fixture) {
        SalesService sales = context.getBean(SalesService.class);
        long orderId = sales.createOrder(ADMIN, fixture.entityId(), "QA235-SALES-ORDER", fixture.customerId(),
                fixture.priceBookId(), DATE, "NL", List.of(new SalesOrderLineRequest(fixture.finishedSkuId(), ONE,
                        null, null)));
        sales.submitOrder(ADMIN, fixture.entityId(), orderId);
        long reservationId = sales.reserveLine(ADMIN, fixture.entityId(), orderId, 1, "QA235-SERIAL-RESERVATION",
                ONE, DATE, null, FINISHED_SERIAL);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        long waveId = fulfillment.createPickWave(ADMIN, fixture.entityId(), "QA235-PICK-WAVE", orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, fixture.entityId(), waveId);
        fulfillment.recordPick(ADMIN, fixture.entityId(), waveId, 1, ONE);
        long shipmentId = fulfillment.createShipment(ADMIN, fixture.entityId(), "QA235-SHIPMENT", waveId,
                "Fictional customer recipient", "1 Example Road", "Rotterdam", "3011AA", "NL");
        long parcelId = fulfillment.createParcel(ADMIN, fixture.entityId(), shipmentId, "QA235-PARCEL", "Carton",
                ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, fixture.entityId(), shipmentId, parcelId, 1, ONE);
        var rates = fulfillment.simulateRates(ADMIN, fixture.entityId(), shipmentId, "QA235-RATE-REQUEST");
        fulfillment.selectRate(ADMIN, fixture.entityId(), shipmentId, rates.getFirst().id());
        fulfillment.markPacked(ADMIN, fixture.entityId(), shipmentId);
        context.getBean(ShipmentPostingWorkflowService.class).confirmShipmentAndPostCogs(ADMIN, fixture.entityId(),
                shipmentId, DATE);
        fulfillment.dispatchShipment(ADMIN, fixture.entityId(), shipmentId);
        long deliveryEventId = fulfillment.recordTrackingEvent(ADMIN, fixture.entityId(), shipmentId,
                "QA235-DELIVERY-EVENT", TrackingEventType.DELIVERED, DATE.atTime(7, 0).toInstant(ZoneOffset.UTC),
                "Fictional pump delivered", "Fictional customer recipient", "QA235-DELIVERY-PROOF");
        return new CustomerShipment(shipmentId, fixture.customerId());
    }

    private static ServiceJourney repairDeliveredSerial(ConfigurableApplicationContext context, Fixture fixture,
                                                          CustomerShipment shipment) {
        InstalledAssetRegistrationRequest registrationRequest = new InstalledAssetRegistrationRequest(
                "QA235-ASSET-REGISTRATION", shipment.shipmentId(), FINISHED_SERIAL, DATE, DATE.plusYears(1),
                Set.of(), "QA235-FICTIONAL-WARRANTY");
        InstalledAssetService installedAssets = context.getBean(InstalledAssetService.class);
        InstalledAsset asset = installedAssets.registerFromDeliveredShipment(ADMIN, fixture.entityId(),
                registrationRequest);
        var warranty = installedAssets.evaluateWarranty(ADMIN, fixture.entityId(), asset.id(), DATE,
                "MECHANICAL_FAILURE");
        assertEquals(WarrantyCoverageStatus.COVERED, warranty.status());
        assertEquals(DATE, warranty.coverageStartsOn());
        assertEquals(DATE.plusYears(1), warranty.coverageEndsOnInclusive());
        assertEquals(WarrantyCoverageStatus.COVERED, installedAssets.evaluateWarranty(ADMIN, fixture.entityId(),
                asset.id(), DATE.plusYears(1), "MECHANICAL_FAILURE").status());
        assertEquals(WarrantyCoverageStatus.EXPIRED, installedAssets.evaluateWarranty(ADMIN, fixture.entityId(),
                asset.id(), DATE.plusYears(1).plusDays(1), "MECHANICAL_FAILURE").status());

        ServiceSkillMappingService skillMappings = context.getBean(ServiceSkillMappingService.class);
        skillMappings.publishRevision(ADMIN, fixture.entityId(), "QA235-SKILL-MAP", List.of(
                new ServiceSkillMappingEntry("MECHANICAL_FAILURE", List.of(
                        new ServiceTicketSkillRequirement("MECH", "INTERMEDIATE")))));
        WorkforceService workforce = context.getBean(WorkforceService.class);
        long teamId = workforce.createTeam(ADMIN, fixture.entityId(), "QA235-SERVICE-TEAM", "Fictional repair team");
        long employeeId = workforce.createEmployee(ADMIN, fixture.entityId(), teamId, "QA235-TECHNICIAN",
                "Fictional qualified technician", new BigDecimal("28.0000"), 20);
        workforce.recordSkillAssessment(ADMIN, fixture.entityId(), employeeId, "MECH", "Fictional mechanical repair",
                WorkforceSkillLevel.ADVANCED, DATE.minusDays(1), null, "QA235-SKILL-ASSESSMENT");
        LocalDateTime appointmentStart = DATE.atTime(11, 0);
        LocalDateTime appointmentEnd = DATE.atTime(13, 0);
        workforce.scheduleShift(ADMIN, fixture.entityId(), employeeId, DATE.atTime(8, 0), DATE.atTime(17, 0));

        ServiceTicketService tickets = context.getBean(ServiceTicketService.class);
        ServiceTicket ticket = tickets.openTicket(ADMIN, fixture.entityId(), new ServiceTicketOpenRequest(
                "QA235-SERVICE-TICKET", asset.id(), "MECHANICAL_FAILURE", "Fictional pump repair",
                new ServiceSlaPolicy(Duration.ofHours(8)), businessCalendar(), "QA235-SLA-EVIDENCE"));
        assertEquals(DATE.atTime(7, 0).toInstant(ZoneOffset.UTC), ticket.openedAt());
        Instant afterHours = DATE.plusDays(1).atTime(17, 0).toInstant(ZoneOffset.UTC).plusSeconds(1);
        var afterHoursStatus = tickets.slaStatus(ADMIN, fixture.entityId(), ticket.id(), afterHours).evaluation();
        assertEquals(Duration.ofHours(8), afterHoursStatus.elapsedBusinessTime());
        assertFalse(afterHoursStatus.breached());
        Instant slaBoundary = DATE.plusDays(2).atTime(9, 0).toInstant(ZoneOffset.UTC);
        var atSlaBoundary = tickets.slaStatus(ADMIN, fixture.entityId(), ticket.id(), slaBoundary).evaluation();
        assertEquals(Duration.ofHours(8), atSlaBoundary.elapsedBusinessTime());
        assertEquals(Duration.ZERO, atSlaBoundary.remainingBusinessTime());
        assertFalse(atSlaBoundary.breached());
        assertTrue(tickets.slaStatus(ADMIN, fixture.entityId(), ticket.id(), slaBoundary.plusSeconds(1))
                .evaluation().breached());
        ServiceAppointmentWorkflowService appointments = context.getBean(ServiceAppointmentWorkflowService.class);
        ServiceAppointmentBookingRequest appointmentRequest = new ServiceAppointmentBookingRequest(employeeId,
                "QA235-APPOINTMENT", appointmentStart, null, appointmentEnd, null);
        assertThrows(SecurityException.class, () -> appointments.bookServiceAppointment(VIEWER, fixture.entityId(),
                ticket.id(), appointmentRequest));
        ServiceAppointmentRelationship appointment = appointments.bookServiceAppointment(ADMIN, fixture.entityId(),
                ticket.id(), appointmentRequest);
        assertEquals(ServiceAppointmentState.ACTIVE, appointment.state());
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED,
                workforce.serviceAppointment(ADMIN, fixture.entityId(), appointment.appointmentId()).status());

        ServiceChargeAuthorizationRequest authorizationRequest = authorizationRequest(fixture,
                fixture.billingAddressId());
        ServiceChargeAuthorization authorization = context.getBean(ServiceChargeAuthorizationService.class)
                .authorize(ADMIN, fixture.entityId(), ticket.id(), authorizationRequest);
        ServicePartConsumptionRequest partsRequest = new ServicePartConsumptionRequest(
                "00000000-0000-4000-8000-000000000005", fixture.serviceBinId(), DATE,
                "Fictional service replacement parts", List.of(
                        new ServicePartLineRequest(fixture.chargeableSkuId(), ONE, "EA", null, List.of(),
                                "Customer-approved replacement component"),
                        new ServicePartLineRequest(fixture.coveredSkuId(), ONE, "EA", null, List.of(),
                                "Warranty-covered seal")));
        ServicePartConsumptionService consumptions = context.getBean(ServicePartConsumptionService.class);
        ServicePartConsumption consumption = consumptions.consumeParts(ADMIN, fixture.entityId(), ticket.id(),
                partsRequest);
        assertEquals(ServiceTicketState.IN_PROGRESS, tickets.ticket(ADMIN, fixture.entityId(), ticket.id()).state());
        ServiceBillableWorkRequest completionRequest = completionRequest(authorization, consumption);
        ServiceTicket beforeBlockedCompletion = tickets.ticket(ADMIN, fixture.entityId(), ticket.id());
        assertThrows(ServiceTicketTransitionConflictException.class, () -> context
                .getBean(ServiceBillingWorkflowService.class).completeAndBillServiceWork(ADMIN, fixture.entityId(),
                        ticket.id(), completionRequest.requestKey(), completionRequest));
        assertEquals(beforeBlockedCompletion, tickets.ticket(ADMIN, fixture.entityId(), ticket.id()));

        ServiceAppointmentRelationship cancelled = appointments.cancelServiceAppointment(ADMIN, fixture.entityId(),
                ticket.id(), "QA235-APPOINTMENT-CANCEL", "Release the qualified technician after booking check");
        assertEquals(ServiceAppointmentState.CANCELLED, cancelled.state());
        assertEquals(WorkforceServiceAppointmentStatus.CANCELLED,
                workforce.serviceAppointment(ADMIN, fixture.entityId(), appointment.appointmentId()).status());
        ServiceBillingWorkflowService billing = context.getBean(ServiceBillingWorkflowService.class);
        ServiceBillingResult result = billing.completeAndBillServiceWork(ADMIN, fixture.entityId(), ticket.id(),
                completionRequest.requestKey(), completionRequest);
        assertTrue(result.invoiced());
        assertEquals(ServiceBillableWork.Outcome.MIXED, result.work().outcome());
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS, result.work().ticket().state());
        assertEquals(ReceivableInvoiceStatus.POSTED, result.invoice().status());
        assertEquals(ReceivableInvoiceSourceType.SERVICE, result.invoice().sourceType());
        assertEquals(fixture.customerId(), result.invoice().accountId());
        assertMoney("50.00", result.invoice().netAmount());
        assertMoney("10.00", result.invoice().taxAmount());
        assertMoney("60.00", result.invoice().grossAmount());
        assertEquals(result, billing.completeAndBillServiceWork(ADMIN, fixture.entityId(), ticket.id(),
                completionRequest.requestKey(), completionRequest));
        return new ServiceJourney(asset, registrationRequest, ticket.id(), cancelled,
                partsRequest, consumption, completionRequest, result);
    }

    private static ServiceChargeAuthorizationRequest authorizationRequest(Fixture fixture, long addressId) {
        List<ServiceChargeAuthorizationRequest.Line> lines = List.of(
                new ServiceChargeAuthorizationRequest.Line(1, ServiceChargeAuthorizationRequest.LineType.PART,
                        "Customer-approved replacement component", fixture.chargeableSkuId(), "EA",
                        new BigDecimal("50.00"), ServiceChargeAuthorizationRequest.PriceBasis.NET,
                        "WORK_AUTHORIZATION", "QA235-AUTHORIZED-RATE", "REV-1", DATE,
                        "QA235-SERVICE-TAX", ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE, null),
                new ServiceChargeAuthorizationRequest.Line(2, ServiceChargeAuthorizationRequest.LineType.PART,
                        "Warranty-covered seal", fixture.coveredSkuId(), "EA", ZERO, null, null, null, null,
                        null, null, ServiceChargeAuthorizationRequest.Disposition.COVERED,
                        "QA235-WARRANTY-COVERAGE"));
        return new ServiceChargeAuthorizationRequest("00000000-0000-4000-8000-000000000006",
                "WORK_AUTHORIZATION", "QA235-WORK-AUTHORIZATION", "REV-1", DATE,
                "QA235-CUSTOMER-APPROVAL", addressId, 1, "EUR", lines);
    }

    private static ServiceBillableWorkRequest completionRequest(ServiceChargeAuthorization authorization,
                                                                 ServicePartConsumption consumption) {
        int chargeableMovementLine = consumption.inventoryMovement().lines().stream()
                .filter(line -> line.skuId() == authorization.lines().getFirst().catalogSkuId())
                .mapToInt(line -> line.lineNumber()).findFirst().orElseThrow();
        int coveredMovementLine = consumption.inventoryMovement().lines().stream()
                .filter(line -> line.skuId() == authorization.lines().get(1).catalogSkuId())
                .mapToInt(line -> line.lineNumber()).findFirst().orElseThrow();
        return new ServiceBillableWorkRequest("00000000-0000-4000-8000-000000000007", authorization.id(),
                "QA235-COMPLETED-REPAIR", DATE, List.of(
                        new ServiceBillableWorkRequest.Line(1, 1, ONE, consumption.id(), chargeableMovementLine),
                        new ServiceBillableWorkRequest.Line(2, 2, ONE, consumption.id(), coveredMovementLine)));
    }

    private static void assertRecallEvidence(QualityRecallReport report, Fixture fixture, long customerId) {
        assertEquals(QualityRecallReportStatus.COMPLETE, report.status(), report.evidence().sources().toString());
        assertEquals(fixture.entityId(), report.evidence().entityId());
        assertTrue(report.evidence().complete());
        assertEquals(2, report.evidence().genealogy().size());
        assertMoney("1", report.evidence().genealogy().getFirst().inputQuantity());
        assertMoney("1", report.evidence().genealogy().getFirst().outputQuantity());
        assertEquals(RAW_LOT, report.evidence().genealogy().getFirst().inputIdentity().batchCode());
        assertMoney("1", report.evidence().genealogy().getLast().inputQuantity());
        assertMoney("1", report.evidence().genealogy().getLast().outputQuantity());
        assertEquals(SUBASSEMBLY_LOT,
                report.evidence().genealogy().getFirst().outputIdentity().batchCode());
        assertEquals(SUBASSEMBLY_LOT,
                report.evidence().genealogy().getLast().inputIdentity().batchCode());
        assertEquals(FINISHED_SERIAL, report.evidence().genealogy().getLast().outputIdentity().serialCode());
        assertEquals(1, report.evidence().deliveries().size());
        assertEquals(customerId, report.evidence().deliveries().getFirst().customerAccountId());
        assertMoney("1", report.evidence().deliveries().getFirst().quantity());
        assertEquals(FINISHED_SERIAL, report.evidence().deliveries().getFirst().identity().serialCode());
        assertEquals(6, report.evidence().inventory().size());
        assertEquals(3, report.evidence().sources().size());
    }

    private static void verifyPersistedJourney(ConfigurableApplicationContext context, Journey journey) {
        Fixture fixture = journey.fixture();
        QualityRecallReportService recalls = context.getBean(QualityRecallReportService.class);
        assertEquals(journey.recall(), recalls.report(ADMIN, fixture.entityId(), journey.recall().id()));
        assertEquals(journey.recall(), recalls.createReport(ADMIN, fixture.entityId(), "QA235-RECALL-RAW-LOT",
                journey.recallRequest()));

        QualityInspectionPlanService inspections = context.getBean(QualityInspectionPlanService.class);
        QualityInspectionDispositionService dispositions =
                context.getBean(QualityInspectionDispositionService.class);
        QualityInspectionPlan reloadedPlan = inspections.plan(ADMIN, fixture.entityId(), journey.plan().id());
        assertEquals(journey.plan(), reloadedPlan);
        assertEquals(journey.plan(), inspections.openPlan(ADMIN, fixture.entityId(), journey.inspectionRequest()));
        assertEquals(journey.plan(), inspections.recordResult(ADMIN, fixture.entityId(), journey.plan().id(),
                journey.resultRequest()));
        assertEquals(journey.quarantine(), dispositions.record(ADMIN, fixture.entityId(), journey.plan().id(),
                journey.quarantineRequest()));
        assertEquals(journey.release(), dispositions.record(ADMIN, fixture.entityId(), journey.plan().id(),
                journey.releaseRequest()));

        OutputReportWorkflowService outputs = context.getBean(OutputReportWorkflowService.class);
        assertEquals(journey.subassembly().output(), outputs.recordOutputReport(ADMIN, fixture.entityId(),
                journey.subassembly().workOrderId(), journey.subassembly().outputRequest(),
                fixture.subassemblyBinId(), DATE));
        assertEquals(journey.finished().output(), outputs.recordOutputReport(ADMIN, fixture.entityId(),
                journey.finished().workOrderId(), journey.finished().outputRequest(), fixture.finishedBinId(), DATE));
        ProductionCompletionWorkflowService completions = context.getBean(ProductionCompletionWorkflowService.class);
        assertEquals(journey.subassembly().completion(), completions.completeWorkOrder(ADMIN, fixture.entityId(),
                journey.subassembly().workOrderId(), new ProductionCompletionRequest("QA235-SUB-CLOSE")));
        assertEquals(journey.finished().completion(), completions.completeWorkOrder(ADMIN, fixture.entityId(),
                journey.finished().workOrderId(), new ProductionCompletionRequest("QA235-PUMP-CLOSE")));

        InstalledAssetService assets = context.getBean(InstalledAssetService.class);
        assertEquals(journey.service().asset(), assets.installedAsset(ADMIN, fixture.entityId(),
                journey.service().asset().id()));
        assertEquals(journey.service().asset(), assets.registerFromDeliveredShipment(ADMIN, fixture.entityId(),
                journey.service().registrationRequest()));
        assertEquals(journey.service().cancelledAppointment(), context.getBean(ServiceAppointmentWorkflowService.class)
                .serviceAppointment(ADMIN, fixture.entityId(), journey.service().ticketId()));
        assertEquals(journey.service().consumption(), context.getBean(ServicePartConsumptionService.class)
                .consumeParts(ADMIN, fixture.entityId(), journey.service().ticketId(),
                        journey.service().partsRequest()));
        ServiceBillingWorkflowService billing = context.getBean(ServiceBillingWorkflowService.class);
        assertEquals(journey.service().billing(), billing.serviceBillingResult(ADMIN, fixture.entityId(),
                journey.service().billing().work().id()));
        assertEquals(journey.service().billing(), billing.completeAndBillServiceWork(ADMIN, fixture.entityId(),
                journey.service().ticketId(), journey.service().completionRequest().requestKey(),
                journey.service().completionRequest()));
        assertEquals(ServiceTicketState.COMPLETED_WITH_PARTS, context.getBean(ServiceTicketService.class)
                .ticket(ADMIN, fixture.entityId(), journey.service().ticketId()).state());
        assertEquals(WorkforceServiceAppointmentStatus.CANCELLED, context.getBean(WorkforceService.class)
                .serviceAppointment(ADMIN, fixture.entityId(), journey.service().cancelledAppointment().appointmentId())
                .status());
        assertEquals(1, context.getBean(ReceivablesService.class).searchInvoices(ADMIN, fixture.entityId(),
                "SV-" + journey.service().billing().work().id(), ReceivableInvoiceStatus.POSTED, 0, 10)
                .entries().size());
    }

    private static void receiveServicePart(InventoryService inventory, long entityId, long binId, long skuId,
                                           String reference) {
        long receiptId = inventory.createReceipt(ADMIN, entityId, reference, binId, DATE.minusDays(1),
                "Fictional Service replacement stock", List.of(new StockItemRequest(skuId, ONE, "EA",
                        new BigDecimal("4.00"), null, null, List.of(), "Fictional service stock")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
    }

    private static long createSku(CatalogService catalog, long entityId, String code, String name,
                                  TrackingPolicy trackingPolicy) {
        long skuId = catalog.createProduct(ADMIN, entityId, code, name, "QA235-FAMILY", "QA235-CATEGORY", "EA",
                trackingPolicy, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private static Map<AccountRole, Long> createPostingAccounts(AccountingService accounting, long entityId) {
        Map<AccountRole, Long> accounts = new EnumMap<>(AccountRole.class);
        int accountNumber = 1;
        for (AccountRole role : List.of(AccountRole.INVENTORY, AccountRole.WORK_IN_PROGRESS,
                AccountRole.PRODUCTION_SCRAP_EXPENSE, AccountRole.PAYROLL_EXPENSE, AccountRole.EXPENSE,
                AccountRole.COGS, AccountRole.ACCOUNTS_RECEIVABLE, AccountRole.REVENUE, AccountRole.OUTPUT_VAT)) {
            AccountType type = switch (role) {
                case INVENTORY, WORK_IN_PROGRESS, ACCOUNTS_RECEIVABLE -> AccountType.ASSET;
                case OUTPUT_VAT -> AccountType.LIABILITY;
                case REVENUE -> AccountType.REVENUE;
                default -> AccountType.EXPENSE;
            };
            long accountId = accounting.createAccount(ADMIN, entityId, "QA235-" + accountNumber++,
                    "QA production and service " + role.name(), type, null);
            accounting.mapAccount(ADMIN, entityId, role, accountId);
            accounts.put(role, accountId);
        }
        return Map.copyOf(accounts);
    }

    private static BusinessHoursCalendar businessCalendar() {
        return new BusinessHoursCalendar(ZoneId.of("UTC"), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of());
    }

    private static ConfigurableApplicationContext startDatabase(Path database, Clock evidenceClock)
            throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
        Clock serviceClock = Clock.fixed(Instant.parse("2025-06-15T07:00:00Z"), ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("manufacturingClock", evidenceClock);
                    beanFactory.registerSingleton("quotationClock", evidenceClock);
                    beanFactory.registerSingleton("fulfillmentClock", serviceClock);
                    beanFactory.registerSingleton("serviceClock", serviceClock);
                    beanFactory.registerSingleton("workforceClock", serviceClock);
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected " + expected + " but was " + actual);
    }

    private static final class MutableTestClock extends Clock {
        private volatile Instant instant;
        private final ZoneId zone;

        private MutableTestClock(Instant instant, ZoneId zone) {
            this.instant = Objects.requireNonNull(instant);
            this.zone = Objects.requireNonNull(zone);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId requestedZone) {
            return zone.equals(requestedZone) ? this : new MutableTestClock(instant, requestedZone);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        private void setInstant(Instant value) {
            instant = Objects.requireNonNull(value);
        }
    }

    private record Fixture(long entityId, long rawSkuId, long subassemblySkuId, long finishedSkuId,
                           long chargeableSkuId, long coveredSkuId, long rawBinId, long subassemblyBinId,
                           long finishedBinId, long serviceBinId, long customerId, long billingAddressId,
                           long priceBookId, long sourceOffsetAccountId, Map<AccountRole, Long> postingAccounts) {}

    private record ProductionStage(long workOrderId, OutputReportRequest outputRequest,
                                   WorkflowOutputReportResult output, ProductionCompletionResult completion) {}

    private record CustomerShipment(long shipmentId, long customerId) {}

    private record ServiceJourney(InstalledAsset asset, InstalledAssetRegistrationRequest registrationRequest,
                                  long ticketId, ServiceAppointmentRelationship cancelledAppointment,
                                  ServicePartConsumptionRequest partsRequest, ServicePartConsumption consumption,
                                  ServiceBillableWorkRequest completionRequest, ServiceBillingResult billing) {}

    private record Journey(Fixture fixture, ProductionStage subassembly, ProductionStage finished,
                           QualityInspectionPlanRequest inspectionRequest, QualityInspectionPlan plan,
                           QualityInspectionResultRequest resultRequest,
                           QualityDispositionRequest quarantineRequest, QualityInspectionDisposition quarantine,
                           QualityDispositionRequest releaseRequest, QualityInspectionDisposition release,
                           QualityRecallRequest recallRequest, QualityRecallReport recall,
                           CustomerShipment shipment, ServiceJourney service) {}
}