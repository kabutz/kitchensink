// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;

/** Adds an effective sink recipe and separately purchased, available component lots. */
public final class ManufacturingRecipeSupplyPart implements DemoPart {
    static final String PART_KEY = "MANUFACTURING-RECIPE-SUPPLY";
    private static final String ENTITY_CODE = "DEMO-MFG";
    private static final String FAMILY_CODE = "DEMO-KITCHEN";
    private static final String SUPPLIER_CODE = "DEMO-S-2";
    private static final String APPROVER_ID = "demo-procurement-approver";
    private static final String COMPONENT_A_CODE = "DEMO-MFG-COMP-BASIN-01";
    private static final String COMPONENT_B_CODE = "DEMO-MFG-COMP-BRACKET-01";
    private static final String FINISHED_CODE = "DEMO-MFG-FIN-SINK-01";
    private static final String COMPONENT_A_LOT = "DEMO-MFG-REC-BASIN-001";
    private static final String COMPONENT_B_LOT = "DEMO-MFG-REC-BRACKET-001";
    private static final String PO_REFERENCE = "DEMO-PO-REC-MFG-001";
    private static final String RECEIPT_KEY = "DEMO-PO-KEY-REC-MFG-001";
    private static final String RECEIPT_REFERENCE = "DEMO-DELIVERY-MFG-REC-001";
    private static final String ACKNOWLEDGEMENT_REFERENCE = "DEMO-ACK-MFG-REC-001";
    private static final String REQUEST_PREFIX = "DEMO-MFG-RECIPE-SUPPLY-V1";
    private static final String RECIPE_CODE = "R1";
    private static final int MIN_ASSEMBLY_UNITS = 15;
    private static final int MAX_ASSEMBLY_UNITS_EXCLUSIVE = 17;
    private static final BigDecimal BASIN_UNIT_COST = new BigDecimal("8.00");
    private static final BigDecimal BRACKET_UNIT_COST = new BigDecimal("12.00");
    private static final BigDecimal BASINS_PER_ASSEMBLY = new BigDecimal("2");

    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final InventoryService inventory;
    private final ProcurementService procurement;
    private final PurchaseReceiptPostingWorkflowService receiptPosting;
    private final BomRevisionService bomRevisions;
    private final RoutingService routings;
    private final WorkCenterRateService rates;

    /** Captures the owner APIs used by the recipe, route and component-supply slice. */
    public ManufacturingRecipeSupplyPart(PlatformService platform, CrmService crm, CatalogService catalog,
                                         InventoryService inventory, ProcurementService procurement,
                                         PurchaseReceiptPostingWorkflowService receiptPosting,
                                         BomRevisionService bomRevisions, RoutingService routings,
                                         WorkCenterRateService rates) {
        this.platform = Objects.requireNonNull(platform);
        this.crm = Objects.requireNonNull(crm);
        this.catalog = Objects.requireNonNull(catalog);
        this.inventory = Objects.requireNonNull(inventory);
        this.procurement = Objects.requireNonNull(procurement);
        this.receiptPosting = Objects.requireNonNull(receiptPosting);
        this.bomRevisions = Objects.requireNonNull(bomRevisions);
        this.routings = Objects.requireNonNull(routings);
        this.rates = Objects.requireNonNull(rates);
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return PART_KEY;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Manufacturing recipes and available component supply";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(ENTITY_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo Manufacturing entity is missing."));
        LocalDate effectiveFrom = context.historyStartsOn();
        int assemblyUnits = context.random(key()).nextInt(MIN_ASSEMBLY_UNITS, MAX_ASSEMBLY_UNITS_EXCLUSIVE);
        BigDecimal basinQuantity = BASINS_PER_ASSEMBLY.multiply(BigDecimal.valueOf(assemblyUnits));
        BigDecimal bracketQuantity = BigDecimal.valueOf(assemblyUnits);

        CatalogSku basin = activeSku(actor, entity.id(), COMPONENT_A_CODE, "Pressed stainless sink basin",
                "DEMO-COMPONENTS", "Stamped stainless basin for the DEMO-MFG sink assembly.");
        CatalogSku bracket = activeSku(actor, entity.id(), COMPONENT_B_CODE, "Sink mounting bracket",
                "DEMO-COMPONENTS", "Zinc-plated bracket set for securing a DEMO-MFG sink.");
        CatalogSku finished = activeSku(actor, entity.id(), FINISHED_CODE, "Stainless steel sink assembly",
                "DEMO-ASSEMBLIES", "Single-bowl stainless sink with finished rim and mounting brackets.");

        createComponentReceipt(actor, entity, mainBin(actor, entity.id()), historySupplier(actor, entity.id()),
                basin, bracket, basinQuantity, bracketQuantity, context.historyStartsOn(),
                componentReceiptDate(context.historyStartsOn()));
        createBom(actor, entity.id(), finished, basin, bracket, effectiveFrom);
        createRouting(actor, entity.id(), finished, effectiveFrom);
        assertAvailableLot(actor, entity.id(), basin, COMPONENT_A_LOT, basinQuantity);
        assertAvailableLot(actor, entity.id(), bracket, COMPONENT_B_LOT, bracketQuantity);
        return new DemoCounts(0, 3, 0, 0, 0, 0, 1, 1, 12);
    }

    private CatalogSku activeSku(Actor actor, long entityId, String code, String name, String category,
                                 String description) {
        long skuId = catalog.createProduct(actor, entityId, code, name, FAMILY_CODE, category, "EA",
                TrackingPolicy.LOT, null, null, null, null, null, Map.of("DESCRIPTION", description));
        catalog.changeLifecycle(actor, entityId, skuId, CatalogLifecycle.ACTIVE);
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE || sku.trackingPolicy() != TrackingPolicy.LOT
                || !sku.unitCode().equals("EA")
                || !catalog.productBaseUnit(actor, entityId, skuId).code().equals("EA")) {
            throw new IllegalStateException("Manufacturing recipe SKU is not active, lot-tracked and each-based: " + code);
        }
        return sku;
    }

    private void createBom(Actor actor, long entityId, CatalogSku finished, CatalogSku basin, CatalogSku bracket,
                           LocalDate effectiveFrom) {
        bomRevisions.createRevision(actor, entityId, new BomRevisionRequest(REQUEST_PREFIX + "-BOM",
                finished.id(), RECIPE_CODE, effectiveFrom, null,
                List.of(new BomComponent(1, basin.id(), basin.unitCode(), BASINS_PER_ASSEMBLY, BigDecimal.ZERO),
                        new BomComponent(2, bracket.id(), bracket.unitCode(), BigDecimal.ONE, BigDecimal.ZERO))));
        if (bomRevisions.explode(actor, entityId, finished.id(), BigDecimal.ONE, effectiveFrom)
                .components().size() != 2) {
            throw new IllegalStateException("The effective DEMO-MFG recipe did not retain both purchased components.");
        }
    }

    private void createRouting(Actor actor, long entityId, CatalogSku finished, LocalDate effectiveFrom) {
        WorkCenter forming = routings.createWorkCenter(actor, entityId,
                new WorkCenterRequest("DEMO-MFG-FORMING", "Sink basin forming"));
        WorkCenter assembly = routings.createWorkCenter(actor, entityId,
                new WorkCenterRequest("DEMO-MFG-ASSEMBLY", "Sink assembly and test"));
        rates.createRate(actor, entityId, new WorkCenterRateRequest(REQUEST_PREFIX + "-RATE-FORMING",
                forming.id(), effectiveFrom, new BigDecimal("42.00"), new BigDecimal("25.00")));
        rates.createRate(actor, entityId, new WorkCenterRateRequest(REQUEST_PREFIX + "-RATE-ASSEMBLY",
                assembly.id(), effectiveFrom, new BigDecimal("36.00"), new BigDecimal("20.00")));
        routings.createRoutingRevision(actor, entityId, new RoutingRevisionRequest(REQUEST_PREFIX + "-ROUTING",
                finished.id(), RECIPE_CODE, effectiveFrom, null,
                List.of(new RoutingOperation(1, forming.id(), new BigDecimal("15"), new BigDecimal("2")),
                        new RoutingOperation(2, assembly.id(), new BigDecimal("10"), new BigDecimal("6")))));
        if (routings.effectiveRouting(actor, entityId, finished.id(), effectiveFrom).operations().size() != 2) {
            throw new IllegalStateException("The effective DEMO-MFG route did not retain both operations.");
        }
        rates.rateInForce(actor, entityId, forming.id(), effectiveFrom);
        rates.rateInForce(actor, entityId, assembly.id(), effectiveFrom);
    }

    private void createComponentReceipt(Actor actor, LegalEntity entity, InventoryBin bin, long supplierId,
                                        CatalogSku basin, CatalogSku bracket, BigDecimal basinQuantity,
                                        BigDecimal bracketQuantity, LocalDate historyStartsOn, LocalDate receiptDate) {
        procurement.setSupplierCatalogItem(actor, entity.id(), supplierId, basin.id(),
                "DEMO-REC-MFG-BASIN", basin.unitCode(), BASIN_UNIT_COST, entity.currency(), 14);
        procurement.setSupplierCatalogItem(actor, entity.id(), supplierId, bracket.id(),
                "DEMO-REC-MFG-BRACKET", bracket.unitCode(), BRACKET_UNIT_COST, entity.currency(), 14);
        LocalDate orderDate = receiptDate.minusDays(14).isBefore(historyStartsOn)
                ? historyStartsOn : receiptDate.minusDays(14);
        long orderId = procurement.createPurchaseOrder(actor, entity.id(), PO_REFERENCE, supplierId,
                entity.currency(), orderDate, List.of(
                        new PurchaseOrderLineRequest(basin.id(), basinQuantity, basin.unitCode(), BASIN_UNIT_COST,
                                "Purchased basin stock for the DEMO-MFG sink recipe"),
                        new PurchaseOrderLineRequest(bracket.id(), bracketQuantity, bracket.unitCode(),
                                BRACKET_UNIT_COST, "Purchased bracket stock for the DEMO-MFG sink recipe")));
        procurement.submitPurchaseOrder(actor, entity.id(), orderId);
        Actor approver = platform.localActor(APPROVER_ID);
        if (approver.role() != Actor.Role.ADMIN) {
            throw new IllegalStateException("The demo procurement approver must be an administrator.");
        }
        procurement.approvePurchaseOrder(approver, entity.id(), orderId,
                "Approved fictional component supply for Manufacturing recipes");
        procurement.acknowledgePurchaseOrder(actor, entity.id(), orderId, ACKNOWLEDGEMENT_REFERENCE,
                orderDate.plusDays(1).isAfter(receiptDate) ? receiptDate : orderDate.plusDays(1));
        long receiptId = procurement.recordReceipt(actor, entity.id(), orderId, RECEIPT_KEY, RECEIPT_REFERENCE,
                receiptDate, List.of(new PurchaseReceiptLineRequest(1, basinQuantity, basin.unitCode(),
                                COMPONENT_A_LOT, null),
                        new PurchaseReceiptLineRequest(2, bracketQuantity, bracket.unitCode(), COMPONENT_B_LOT, null)));
        var posted = receiptPosting.postReceipt(actor, entity.id(), receiptId, bin.id());
        InventoryReceipt receipt = inventory.receipt(actor, entity.id(), posted.inventoryReceiptId());
        if (!"POSTED".equals(receipt.status()) || receipt.lines().size() != 2
                || posted.inventoryMovementId() < 1) {
            throw new IllegalStateException("Workflow did not post the complete DEMO-MFG component receipt.");
        }
    }

    static LocalDate componentReceiptDate(LocalDate historyStartsOn) {
        LocalDate firstProductionDate = YearMonth.from(historyStartsOn).atEndOfMonth();
        LocalDate plannedReceiptDate = historyStartsOn.plusDays(14);
        return plannedReceiptDate.isAfter(firstProductionDate) ? firstProductionDate : plannedReceiptDate;
    }

    private void assertAvailableLot(Actor actor, long entityId, CatalogSku sku, String lotCode,
                                    BigDecimal expectedQuantity) {
        List<InventoryBalance> balances = inventory.searchStock(actor, entityId, sku.sku(), null, null, 0, 100)
                .entries().stream().filter(balance -> balance.skuId() == sku.id()
                        && lotCode.equals(balance.batchCode())).toList();
        if (balances.size() != 1 || balances.getFirst().available().compareTo(expectedQuantity) != 0
                || balances.getFirst().qualityHeld().signum() != 0) {
            throw new IllegalStateException("The purchased DEMO-MFG component lot is not fully available: " + sku.sku());
        }
    }

    private long historySupplier(Actor actor, long entityId) {
        for (int page = 0; page <= 1000; page++) {
            var result = crm.searchAccounts(actor, entityId, SUPPLIER_CODE, page, 100);
            CrmAccount supplier = result.entries().stream()
                    .filter(account -> SUPPLIER_CODE.equals(account.supplierIdentifier())).findFirst().orElse(null);
            if (supplier != null) {
                return supplier.id();
            }
            if (!result.hasNext()) {
                break;
            }
        }
        throw new IllegalStateException("Demo Manufacturing history supplier is missing: " + SUPPLIER_CODE);
    }

    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(candidate -> candidate.code().equals("DEMO-MAIN")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing for Manufacturing."));
        return inventory.bins(actor, entityId).stream()
                .filter(candidate -> candidate.warehouseId() == warehouse.id() && candidate.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing for Manufacturing."));
    }
}