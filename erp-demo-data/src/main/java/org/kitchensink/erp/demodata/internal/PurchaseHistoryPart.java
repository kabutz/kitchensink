// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import org.kitchensink.erp.catalog.api.CatalogCategory;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;

/** Adds approved purchase history and Workflow-posted receipts for one company without supplier invoices. */
public final class PurchaseHistoryPart implements DemoPart {
    private static final BigDecimal B2B_COST_RATE = new BigDecimal("0.65");
    private static final BigDecimal OPEN_PURCHASE_WEEKS = new BigDecimal("6");
    private static final BigDecimal PARTIAL_RECEIPT_RATE = new BigDecimal("0.50");
    private static final BigDecimal MINIMUM_OPEN_PER_ORDER = new BigDecimal("0.10");
    private static final int WEEKS_PER_YEAR = 52;
    private static final String APPROVER_ID = "demo-procurement-approver";
    private static final int CATEGORY_COUNT = 6;
    private static final Set<String> PROTECTED_SCENARIO_SKUS = Set.of(
            "DEMO-SKU-00001", "DEMO-SKU-00004", "DEMO-SKU-00005");

    /** A category's active purchase SKU with its seeded acquisition cost. */
    private record PurchaseProduct(CatalogSku sku, BigDecimal unitCost) {}

    private final int companyIndex;
    private final String companyCode;
    private final String shortCode;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final InventoryService inventory;
    private final ProcurementService procurement;
    private final PurchaseReceiptPostingWorkflowService receiptPosting;
    private final ReceivablesService receivables;

    /** Captures the public owner-module operations required for one company's purchase history. */
    public PurchaseHistoryPart(int companyIndex, String companyCode, String shortCode,
                               PlatformService platform, CrmService crm, CatalogService catalog,
                               PricingService pricing, InventoryService inventory,
                               ProcurementService procurement, PurchaseReceiptPostingWorkflowService receiptPosting,
                               ReceivablesService receivables) {
        this.companyIndex = companyIndex;
        this.companyCode = companyCode;
        this.shortCode = shortCode;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.inventory = inventory;
        this.procurement = procurement;
        this.receiptPosting = receiptPosting;
        this.receivables = receivables;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "PURCHASE-HISTORY-" + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Purchase orders and physical receipts for " + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(companyCode)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + companyCode));
        int targetOrders = DemoTargets.share(context.profile().targets().purchaseOrders(), companyIndex);
        List<PurchaseOrder> previousOrders = purchaseOrders(actor, entity.id());
        int existingHistoryOrders = (int) previousOrders.stream()
                .filter(order -> !order.reference().startsWith("DEMO-PO-APPROVAL-")).count();
        int orderCount = targetOrders - existingHistoryOrders;
        if (orderCount < 0) {
            throw new IllegalStateException("Existing purchase orders exceed the profile target for " + companyCode);
        }
        if (orderCount == 0) return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0);

        Actor approver = platform.localActor(APPROVER_ID);
        if (approver.role() != Actor.Role.ADMIN) {
            throw new IllegalStateException("The demo procurement approver must be an administrator.");
        }
        List<PurchaseProduct> products = purchaseProducts(actor, entity.id(), context.profile());
        long supplierId = historySupplier(actor, entity.id());
        InventoryBin bin = mainBin(actor, entity.id());
        BigDecimal existingOpenValue = outstandingValue(previousOrders);
        BigDecimal targetOpenValue = targetOpenPurchaseValue(costOfSales(actor, entity.id(), context));
        BigDecimal newOpenValue = targetOpenValue.subtract(existingOpenValue);
        BigDecimal minimumOpenValue = MINIMUM_OPEN_PER_ORDER.multiply(BigDecimal.valueOf(orderCount));
        if (newOpenValue.compareTo(minimumOpenValue) < 0) newOpenValue = minimumOpenValue;

        int partialCount = Math.max(1, (orderCount + 4) / 5);
        BigDecimal orderWeight = BigDecimal.valueOf(orderCount)
                .subtract(PARTIAL_RECEIPT_RATE.multiply(BigDecimal.valueOf(partialCount)));
        BigDecimal orderValue = newOpenValue.divide(orderWeight, 10, RoundingMode.HALF_UP);
        SplittableRandom random = context.random(key());
        for (int index = 0; index < products.size(); index++) {
            PurchaseProduct product = products.get(index);
            procurement.setSupplierCatalogItem(actor, entity.id(), supplierId, product.sku().id(),
                    supplierItemCode(index), product.sku().unitCode(), product.unitCost(), entity.currency(), 14);
        }

        int movements = 0;
        for (int index = 0; index < orderCount; index++) {
            PurchaseProduct product = products.get(index % products.size());
            BigDecimal quantity = orderValue.divide(product.unitCost(), 6, RoundingMode.HALF_UP);
            if (index < partialCount) quantity = exactHalfReceiptQuantity(quantity, product.unitCost());
            if (quantity.compareTo(new BigDecimal("0.000002")) < 0) quantity = new BigDecimal("0.000002");
            LocalDate orderDate = context.endDate().minusDays(random.nextLong(3, 43));
            String orderReference = orderReference(index + 1);
            long purchaseOrderId = procurement.createPurchaseOrder(actor, entity.id(), orderReference, supplierId,
                    entity.currency(), orderDate, List.of(new PurchaseOrderLineRequest(product.sku().id(), quantity,
                            product.sku().unitCode(), product.unitCost(), product.sku().name())));
            procurement.submitPurchaseOrder(actor, entity.id(), purchaseOrderId);
            procurement.approvePurchaseOrder(approver, entity.id(), purchaseOrderId, "Approved demo replenishment");
            procurement.acknowledgePurchaseOrder(actor, entity.id(), purchaseOrderId,
                    acknowledgementReference(index + 1), orderDate.plusDays(1));
            if (index < partialCount) {
                BigDecimal received = quantity.multiply(PARTIAL_RECEIPT_RATE).setScale(6, RoundingMode.UNNECESSARY);
                LocalDate receivedOn = orderDate.plusDays(2);
                String receiptReference = receiptReference(index + 1);
                long receiptId = procurement.recordReceipt(actor, entity.id(), purchaseOrderId, sourceKey(index + 1),
                        receiptReference, receivedOn, List.of(new PurchaseReceiptLineRequest(1, received,
                                product.sku().unitCode(), null, null)));
                receiptPosting.postReceipt(actor, entity.id(), receiptId, bin.id());
                movements++;
            }
        }
        return new DemoCounts(0, 0, 0, 0, 0, 0, movements, orderCount, 0, 0, 0, 0);
    }

    static BigDecimal targetOpenPurchaseValue(BigDecimal annualCostOfSales) {
        return annualCostOfSales.multiply(OPEN_PURCHASE_WEEKS)
                .divide(BigDecimal.valueOf(WEEKS_PER_YEAR), 2, RoundingMode.HALF_UP);
    }

    /** Reads the existing profile orders through the public Procurement query. */
    private List<PurchaseOrder> purchaseOrders(Actor actor, long entityId) {
        List<PurchaseOrder> orders = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = procurement.searchPurchaseOrders(actor, entityId, "", "", page, 100);
            orders.addAll(result.entries());
            if (!result.hasNext()) return List.copyOf(orders);
        }
    }

    /** Selects one active, bulk, each-unit SKU in each of the company's six categories. */
    private List<PurchaseProduct> purchaseProducts(Actor actor, long entityId, DemoProfile profile) {
        PricingPriceBook book = pricing.searchPriceBooks(actor, entityId, "DEMO-TRADE", PricingChannel.WHOLESALE,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(candidate -> candidate.code().equals("DEMO-TRADE")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Active trade book is missing for " + companyCode));
        Map<Long, BigDecimal> prices = pricing.bookItems(actor, entityId, book.id()).stream()
                .collect(java.util.stream.Collectors.toMap(item -> item.skuId(), item -> item.unitPrice()));
        List<CatalogCategory> categories = catalog.categories(actor, entityId).stream()
                .sorted(Comparator.comparing(CatalogCategory::code)).toList();
        if (categories.size() < CATEGORY_COUNT) {
            throw new IllegalStateException("Six inventory categories are required for " + companyCode);
        }
        List<PurchaseProduct> products = new ArrayList<>(CATEGORY_COUNT);
        BigDecimal costRate = companyIndex == 2 ? DemoProfileFinancialPlan.retailCostRate(profile) : B2B_COST_RATE;
        for (CatalogCategory category : categories) {
            CatalogSku sku = activeBulkSku(actor, entityId, category.code());
            BigDecimal tradePrice = prices.get(sku.id());
            if (tradePrice == null) {
                throw new IllegalStateException("Active trade price is missing for " + sku.sku());
            }
            BigDecimal unitCost = tradePrice.multiply(costRate).setScale(2, RoundingMode.HALF_UP);
            if (unitCost.signum() <= 0) throw new IllegalStateException("Purchase cost must be positive for " + sku.sku());
            products.add(new PurchaseProduct(sku, unitCost));
            if (products.size() == CATEGORY_COUNT) break;
        }
        return List.copyOf(products);
    }

    /** Aligns a partial order so its half-receipt extension is exact to currency cents. */
    private static BigDecimal exactHalfReceiptQuantity(BigDecimal quantity, BigDecimal unitCost) {
        BigInteger centsPerUnit = unitCost.movePointRight(2).toBigIntegerExact();
        BigInteger cents = BigInteger.valueOf(100);
        BigInteger orderStepCents = cents.divide(centsPerUnit.gcd(cents)).multiply(BigInteger.TWO);
        BigDecimal orderStep = new BigDecimal(orderStepCents, 2);
        BigDecimal aligned = quantity.divide(orderStep, 0, RoundingMode.HALF_UP).multiply(orderStep);
        return aligned.signum() > 0 ? aligned : orderStep;
    }

    /** Finds the first eligible SKU for one category using bounded Catalog pages. */
    private CatalogSku activeBulkSku(Actor actor, long entityId, String categoryCode) {
        List<CatalogSku> candidates = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = catalog.searchSkus(actor, entityId, "", null, categoryCode, CatalogLifecycle.ACTIVE,
                    null, page, 100);
            candidates.addAll(result.entries().stream()
                    .filter(candidate -> candidate.unitCode().equals("EA")
                            && candidate.trackingPolicy() == TrackingPolicy.BULK
                            && !PROTECTED_SCENARIO_SKUS.contains(candidate.sku()))
                    .toList());
            if (!result.hasNext()) break;
        }
        if (companyIndex < 2) {
            CatalogSku tradeSku = candidates.stream()
                    .filter(candidate -> candidate.sku().compareTo("DEMO-SKU-00020") > 0)
                    .findFirst().orElse(null);
            if (tradeSku != null) return tradeSku;
        }
        if (!candidates.isEmpty()) return candidates.getFirst();
        throw new IllegalStateException("No active bulk SKU is available in category " + categoryCode);
    }

    /** Resolves the second fictional supplier, preserving the original supplier-catalog scenario. */
    private long historySupplier(Actor actor, long entityId) {
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, "DEMO-S-2", page, 100);
            CrmAccount supplier = result.entries().stream()
                    .filter(account -> "DEMO-S-2".equals(account.supplierIdentifier())).findFirst().orElse(null);
            if (supplier != null) return supplier.id();
            if (!result.hasNext()) break;
        }
        throw new IllegalStateException("Demo history supplier DEMO-S-2 is missing for " + companyCode);
    }

    /** Finds the main receiving bin through Inventory's public storage queries. */
    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(candidate -> candidate.code().equals("DEMO-MAIN")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing for " + companyCode));
        return inventory.bins(actor, entityId).stream()
                .filter(candidate -> candidate.warehouseId() == warehouse.id() && candidate.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing for " + companyCode));
    }

    /** Computes the selected company's modeled cost of sales from posted sales invoices in the last twelve months. */
    private BigDecimal costOfSales(Actor actor, long entityId, DemoLoadContext context) {
        LocalDate firstDay = context.endDate().minusMonths(12).plusDays(1);
        BigDecimal netSales = BigDecimal.ZERO;
        for (int page = 0; ; page++) {
            var result = receivables.searchInvoices(actor, entityId, null, null, page, 100);
            for (ReceivableInvoice invoice : result.entries()) {
                if (invoice.sourceType() == ReceivableInvoiceSourceType.SALES
                        && !invoice.invoiceDate().isBefore(firstDay) && !invoice.invoiceDate().isAfter(context.endDate())) {
                    netSales = netSales.add(invoice.netAmount());
                }
            }
            if (!result.hasNext()) break;
        }
        BigDecimal rate = companyIndex == 2
                ? DemoProfileFinancialPlan.retailCostRate(context.profile()) : B2B_COST_RATE;
        BigDecimal costOfSales = netSales.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        if (costOfSales.signum() <= 0) {
            throw new IllegalStateException("Sales history has no cost of sales for " + companyCode);
        }
        return costOfSales;
    }

    /** Sums outstanding order lines in the entity's functional currency. */
    private BigDecimal outstandingValue(List<PurchaseOrder> orders) {
        return orders.stream().flatMap(order -> order.lines().stream())
                .map(line -> line.outstandingQuantity().multiply(line.unitPrice()).setScale(2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Creates stable supplier-catalog identifiers for one category. */
    private String supplierItemCode(int categoryIndex) {
        return "DEMO-HISTORY-" + shortCode + "-" + String.format(java.util.Locale.ROOT, "%02d", categoryIndex + 1);
    }

    /** Creates a stable purchase-order reference. */
    private String orderReference(int number) {
        return "DEMO-PO-HIST-" + shortCode + "-" + String.format(java.util.Locale.ROOT, "%04d", number);
    }

    /** Creates a stable supplier acknowledgement reference. */
    private String acknowledgementReference(int number) {
        return "DEMO-ACK-" + shortCode + "-" + String.format(java.util.Locale.ROOT, "%04d", number);
    }

    /** Creates a stable supplier-receipt reference. */
    private String receiptReference(int number) {
        return "DEMO-DELIVERY-" + shortCode + "-" + String.format(java.util.Locale.ROOT, "%04d", number);
    }

    /** Creates an entity-scoped idempotency key for the purchasing receipt. */
    private String sourceKey(int number) {
        return "DEMO-PO-KEY-" + shortCode + "-" + String.format(java.util.Locale.ROOT, "%04d", number);
    }

    /** Creates a distinct Inventory receipt reference for the same physical delivery. */
    private String inventoryReference(int number) {
        return "DEMO-STOCK-" + shortCode + "-" + String.format(java.util.Locale.ROOT, "%04d", number);
    }
}