// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ShippingRate;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingBookItem;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.SupplierCatalogItem;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;

/** Adds late Retail supplier deliveries and the sales demand that repeatedly exhausts their replenished SKU. */
public final class RetailSupplyChainHistoryPart implements DemoPart {
    private static final String COMPANY_CODE = "DEMO-RETAIL";
    private static final String SUPPLIER_ITEM_CODE = "DEMO-LATE-RTL-STOCKOUT";
    private static final String SUPPLIER_APPROVER_ID = "demo-procurement-approver";
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal REORDER_POINT = new BigDecimal("2");
    private static final BigDecimal RETAIL_COST_RATE = new BigDecimal("0.48");
    private static final List<Integer> LATE_DAYS = List.of(1, 8, 15);

    /** One active Retail SKU and its functional-currency sales and receipt cost snapshots. */
    private record RetailProduct(CatalogSku sku, BigDecimal unitCost) {}

    /** A Retail customer whose approved credit and shipping address permit the demonstration orders. */
    private record RetailBuyer(CrmAccount account, CrmAddress shippingAddress) {}

    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final InventoryService inventory;
    private final ProcurementService procurement;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final PurchaseReceiptPostingWorkflowService receiptPosting;
    private final ShipmentPostingWorkflowService shipmentPosting;
    private final ReceivablesService receivables;

    /** Captures the owner APIs used for Retail replenishment and fulfillment history.
     *
     * @param platform entity and local approver owner
     * @param crm supplier and customer owner
     * @param catalog active SKU owner
     * @param pricing Retail price-book owner
     * @param inventory physical stock and reorder-threshold owner
     * @param procurement purchase-order and supplier-receipt owner
     * @param sales customer order and reservation owner
     * @param fulfillment pick, pack and shipment owner
     * @param receiptPosting atomic receipt Inventory and accrual workflow
     * @param shipmentPosting atomic shipment and COGS workflow
     * @param receivables invoice and customer-payment owner
     */
    public RetailSupplyChainHistoryPart(PlatformService platform, CrmService crm, CatalogService catalog,
                                        PricingService pricing, InventoryService inventory,
                                        ProcurementService procurement, SalesService sales,
                                        FulfillmentService fulfillment,
                                        PurchaseReceiptPostingWorkflowService receiptPosting,
                                        ShipmentPostingWorkflowService shipmentPosting,
                                        ReceivablesService receivables) {
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.inventory = inventory;
        this.procurement = procurement;
        this.sales = sales;
        this.fulfillment = fulfillment;
        this.receiptPosting = receiptPosting;
        this.shipmentPosting = shipmentPosting;
        this.receivables = receivables;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "SUPPLY-CHAIN-HISTORY-" + COMPANY_CODE;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Late supplier deliveries and recurring stockouts for " + COMPANY_CODE;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = entity(actor);
        RetailBuyer buyer = retailBuyer(actor, entity.id());
        CrmAccount supplier = supplier(actor, entity.id());
        InventoryBin bin = mainBin(actor, entity.id());
        RetailProduct product = stocklessRetailProduct(actor, entity.id(), context);
        inventory.setReorderPoint(actor, entity.id(), bin.id(), product.sku().id(), REORDER_POINT);

        procurement.setSupplierCatalogItem(actor, entity.id(), supplier.id(), product.sku().id(),
                SUPPLIER_ITEM_CODE, product.sku().unitCode(), product.unitCost(), entity.currency(), 14);
        SupplierCatalogItem supplierItem = supplierItem(actor, entity.id(), supplier.id());
        if (supplierItem.leadDays() != 14) {
            throw new IllegalStateException("Retail story supplier lead time must remain 14 days.");
        }
        Actor approver = platform.localActor(SUPPLIER_APPROVER_ID);
        if (approver.role() != Actor.Role.ADMIN || approver.id().equals(actor.id())) {
            throw new IllegalStateException("The demo supplier approver must be a distinct administrator.");
        }

        long lastPurchaseOrderId = 0;
        int movementCount = 0;
        for (int index = 0; index < LATE_DAYS.size(); index++) {
            int sequence = index + 1;
            LocalDate orderDate = context.historyStartsOn().plusMonths(2L + 7L * index);
            LocalDate promisedOn = orderDate.plusDays(supplierItem.leadDays());
            LocalDate receivedOn = promisedOn.plusDays(LATE_DAYS.get(index));
            LocalDate paidOn = receivedOn.plusDays(10);
            if (orderDate.isBefore(context.historyStartsOn()) || paidOn.isAfter(context.endDate())) {
                throw new IllegalStateException("Retail supply-chain story dates must fit the selected history window.");
            }

            long salesOrderId = createBackorderedSale(actor, entity.id(), buyer, product, promisedOn, sequence);
            long purchaseOrderId = createLatePurchaseOrder(actor, entity, supplier.id(), product, approver,
                    orderDate, sequence);
            lastPurchaseOrderId = purchaseOrderId;
            long receiptId = procurement.recordReceipt(actor, entity.id(), purchaseOrderId,
                    receiptSourceKey(sequence), receiptReference(sequence), receivedOn,
                    List.of(new PurchaseReceiptLineRequest(1, ONE, product.sku().unitCode(), null, null)));
            receiptPosting.postReceipt(actor, entity.id(), receiptId, bin.id());
            movementCount++;

            long reservationId = sales.reserveLine(actor, entity.id(), salesOrderId, 1,
                    reservationKey(sequence), ONE, receivedOn, null, null);
            long shipmentId = shipReservation(actor, entity.id(), buyer, salesOrderId, reservationId,
                    receivedOn, sequence);
            movementCount++;
            postSaleInvoiceAndPayment(actor, entity, buyer.account().id(), salesOrderId, shipmentId,
                    receivedOn, paidOn, sequence);
            requireStockout(actor, entity.id(), bin.id(), product.sku());
        }

        long backlogOrderId = createBackorderedSale(actor, entity.id(), buyer, product, context.endDate(), 4);
        requireStockout(actor, entity.id(), bin.id(), product.sku());
        if (sales.order(actor, entity.id(), backlogOrderId).status() != SalesOrderStatus.OPEN
                || !sales.reservations(actor, entity.id(), backlogOrderId).isEmpty()) {
            throw new IllegalStateException("The final Retail stockout order must remain open and unreserved.");
        }

        context.scenarioSink().accept(new DemoScenario(0, entity.id(), "A supplier whose deliveries are getting later",
                "DEMO-S-2 uses a 14-day catalog lead time; its three dated receipts arrived 1, 8 and 15 days after "
                        + "the corresponding order-date-plus-lead-time promise.",
                "/procurement/orders/" + lastPurchaseOrderId));
        context.scenarioSink().accept(new DemoScenario(0, entity.id(), "A product that repeatedly runs out",
                "Available stock returned to zero after each of three replenishment/fulfillment cycles; it is now "
                        + "at zero against reorder point 2 with open Sales order DEMO-OUT-RTL-BACKLOG.",
                "/inventory?text=" + product.sku().sku()));
        return new DemoCounts(0, 0, 0, 0, 0, 0, movementCount, LATE_DAYS.size(),
                LATE_DAYS.size() + 1, LATE_DAYS.size(), LATE_DAYS.size(), 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Finds the seeded Retail legal entity through the Platform owner. */
    private LegalEntity entity(Actor actor) {
        return platform.legalEntities(actor).stream().filter(row -> row.code().equals(COMPANY_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + COMPANY_CODE));
    }

    /** Resolves the second Retail customer and its established Shipping address. */
    private RetailBuyer retailBuyer(Actor actor, long entityId) {
        CrmAccount account = account(actor, entityId, "DEMO-C-2", false);
        if (account.creditStatus() != CreditStatus.APPROVED) {
            crm.setCreditStatus(actor, entityId, account.id(), CreditStatus.APPROVED);
        }
        CrmAddress address = crm.addresses(actor, entityId, account.id()).stream()
                .filter(row -> row.type() == AddressType.SHIPPING).findFirst()
                .orElseThrow(() -> new IllegalStateException("Retail story customer has no shipping address."));
        return new RetailBuyer(account, address);
    }

    /** Resolves the established Retail supplier used by the profile's purchase history. */
    private CrmAccount supplier(Actor actor, long entityId) {
        return account(actor, entityId, "DEMO-S-2", true);
    }

    /** Searches bounded CRM pages for one exact customer or supplier identifier. */
    private CrmAccount account(Actor actor, long entityId, String identifier, boolean supplier) {
        String text = supplier ? "DEMO-S-" : "DEMO-C-";
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, text, page, 100);
            var match = result.entries().stream()
                    .filter(row -> supplier ? identifier.equals(row.supplierIdentifier())
                            : identifier.equals(row.customerIdentifier()))
                    .findFirst();
            if (match.isPresent()) return match.get();
            if (!result.hasNext()) break;
        }
        throw new IllegalStateException("Demo CRM account is missing: " + identifier);
    }

    /** Selects a deterministic, priced bulk SKU with no prior Inventory movements. */
    private RetailProduct stocklessRetailProduct(Actor actor, long entityId, DemoLoadContext context) {
        PricingPriceBook book = pricing.searchPriceBooks(actor, entityId, "DEMO-RETAIL", PricingChannel.B2C,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(row -> row.code().equals("DEMO-RETAIL")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Active Retail B2C price book is missing."));
        var prices = pricing.bookItems(actor, entityId, book.id()).stream()
                .collect(java.util.stream.Collectors.toMap(PricingBookItem::skuId, PricingBookItem::unitPrice));
        List<CatalogSku> skus = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = catalog.searchSkus(actor, entityId, "DEMO-SKU-", null, null,
                    CatalogLifecycle.ACTIVE, null, page, 100);
            skus.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        List<RetailProduct> candidates = skus.stream().filter(row -> row.unitCode().equals("EA")
                        && row.trackingPolicy() == TrackingPolicy.BULK && prices.containsKey(row.id()))
                .sorted(Comparator.comparing(CatalogSku::sku))
                .map(row -> new RetailProduct(row, prices.get(row.id())
                        .multiply(RETAIL_COST_RATE).setScale(2, RoundingMode.HALF_UP)))
                .filter(row -> row.unitCost().signum() > 0)
                .toList();
        if (candidates.isEmpty()) {
            throw new IllegalStateException("Retail has no priced bulk SKU for the stockout story.");
        }
        SplittableRandom random = context.random(key() + ":stockout-sku");
        int firstCandidate = random.nextInt(candidates.size());
        for (int offset = 0; offset < candidates.size(); offset++) {
            RetailProduct candidate = candidates.get((firstCandidate + offset) % candidates.size());
            if (inventory.searchMovements(actor, entityId, candidate.sku().sku(), 0, 1).entries().isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Retail has no priced bulk SKU without prior stock movements.");
    }

    /** Finds the main Retail receiving bin through Inventory's public storage queries. */
    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(row -> row.code().equals("DEMO-MAIN")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Retail main warehouse is missing."));
        return inventory.bins(actor, entityId).stream()
                .filter(row -> row.warehouseId() == warehouse.id() && row.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Retail main bin is missing."));
    }

    /** Reads the configured supplier lead-time snapshot for the new item. */
    private SupplierCatalogItem supplierItem(Actor actor, long entityId, long supplierId) {
        return procurement.searchSupplierCatalog(actor, entityId, SUPPLIER_ITEM_CODE, supplierId, 0, 10).entries()
                .stream().filter(row -> row.supplierItemCode().equals(SUPPLIER_ITEM_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Retail late-delivery supplier item is missing."));
    }

    /** Creates and submits the customer's order before the promised supplier receipt arrives. */
    private long createBackorderedSale(Actor actor, long entityId, RetailBuyer buyer, RetailProduct product,
                                       LocalDate orderDate, int sequence) {
        PricingPriceBook book = pricing.searchPriceBooks(actor, entityId, "DEMO-RETAIL", PricingChannel.B2C,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(row -> row.code().equals("DEMO-RETAIL")).findFirst().orElseThrow();
        String reference = sequence == 4 ? backlogOrderReference() : salesOrderReference(sequence);
        long orderId = sales.createOrder(actor, entityId, reference, buyer.account().id(), book.id(), orderDate,
                buyer.shippingAddress().countryCode(),
                List.of(new SalesOrderLineRequest(product.sku().id(), ONE, null, null)));
        sales.submitOrder(actor, entityId, orderId);
        if (sales.order(actor, entityId, orderId).status() != SalesOrderStatus.OPEN) {
            throw new IllegalStateException("Retail stockout demand must remain open until replenishment: " + reference);
        }
        return orderId;
    }

    /** Creates one acknowledged, fully receivable PO using the story supplier's lead-time item. */
    private long createLatePurchaseOrder(Actor actor, LegalEntity entity, long supplierId, RetailProduct product,
                                         Actor approver, LocalDate orderDate, int sequence) {
        String reference = purchaseOrderReference(sequence);
        long orderId = procurement.createPurchaseOrder(actor, entity.id(), reference, supplierId, entity.currency(),
                orderDate, List.of(new PurchaseOrderLineRequest(product.sku().id(), ONE, product.sku().unitCode(),
                        product.unitCost(), product.sku().name())));
        procurement.submitPurchaseOrder(actor, entity.id(), orderId);
        procurement.approvePurchaseOrder(approver, entity.id(), orderId, "Approved fictional late-delivery history");
        procurement.acknowledgePurchaseOrder(actor, entity.id(), orderId,
                "DEMO-ACK-LATE-RTL-" + number(sequence), orderDate.plusDays(1));
        return orderId;
    }

    /** Builds and dispatches a picked parcel through Workflow's shipment-cost boundary. */
    private long shipReservation(Actor actor, long entityId, RetailBuyer buyer, long orderId, long reservationId,
                                 LocalDate shippedOn, int sequence) {
        long wave = fulfillment.createPickWave(actor, entityId, "DEMO-OUT-RTL-WAVE-" + number(sequence), orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(actor, entityId, wave);
        fulfillment.recordPick(actor, entityId, wave, 1, ONE);
        CrmAddress address = buyer.shippingAddress();
        long shipment = fulfillment.createShipment(actor, entityId, "DEMO-OUT-RTL-SHIP-" + number(sequence), wave,
                buyer.account().name(), address.line1(), address.city(), address.postalCode(), address.countryCode());
        long parcel = fulfillment.createParcel(actor, entityId, shipment, "DEMO-OUT-RTL-PARCEL-" + number(sequence),
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(actor, entityId, shipment, parcel, 1, ONE);
        List<ShippingRate> rates = fulfillment.simulateRates(actor, entityId, shipment,
                "DEMO-OUT-RTL-RATE-" + number(sequence));
        if (rates.isEmpty()) throw new IllegalStateException("Local Retail shipping simulator returned no rates.");
        fulfillment.selectRate(actor, entityId, shipment, rates.getFirst().id());
        fulfillment.markPacked(actor, entityId, shipment);
        shipmentPosting.confirmShipmentAndPostCogs(actor, entityId, shipment, shippedOn);
        fulfillment.dispatchShipment(actor, entityId, shipment);
        return shipment;
    }

    /** Posts the shipment's exact Sales invoice and immediately allocates its customer payment. */
    private void postSaleInvoiceAndPayment(Actor actor, LegalEntity entity, long customerId, long salesOrderId,
                                           long shipmentId, LocalDate invoiceDate, LocalDate paymentDate,
                                           int sequence) {
        long invoiceId = receivables.createSalesInvoice(actor, entity.id(), invoiceReference(sequence),
                invoiceSourceKey(sequence), salesOrderId, invoiceDate,
                List.of(new ReceivableInvoiceLineRequest(1, ONE, shipmentId)));
        receivables.postInvoice(actor, entity.id(), invoiceId);
        ReceivableInvoice invoice = receivables.invoice(actor, entity.id(), invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED || invoice.openBalance().signum() <= 0) {
            throw new IllegalStateException("Retail stockout shipment did not produce its posted invoice.");
        }
        long paymentId = receivables.recordPayment(actor, entity.id(), paymentReference(sequence),
                paymentSourceKey(sequence), customerId, invoice.grossAmount(), entity.currency(), paymentDate);
        receivables.allocatePayment(actor, entity.id(), paymentId, invoiceId,
                paymentAllocationReference(sequence), invoice.grossAmount());
        if (receivables.invoice(actor, entity.id(), invoiceId).openBalance().signum() != 0) {
            throw new IllegalStateException("Retail stockout customer payment did not settle its invoice.");
        }
    }

    /** Confirms a depleted SKU is visible below its reorder point in Inventory. */
    private void requireStockout(Actor actor, long entityId, long binId, CatalogSku sku) {
        var balance = inventory.searchStock(actor, entityId, sku.sku(), null, binId, 0, 20).entries().stream()
                .filter(row -> row.skuId() == sku.id() && row.binId() == binId).findFirst()
                .orElseThrow(() -> new IllegalStateException("Retail reorder row is missing for " + sku.sku()));
        if (balance.available().signum() != 0 || balance.reorderPoint().compareTo(REORDER_POINT) != 0) {
            throw new IllegalStateException("Retail story should leave " + sku.sku()
                    + " at zero available against reorder point " + REORDER_POINT + ".");
        }
    }

    /** @return stable entity-unique story purchase-order reference */
    private String purchaseOrderReference(int sequence) {
        return "DEMO-PO-LATE-RTL-" + number(sequence);
    }

    /** @return stable entity-unique story supplier acknowledgement reference */
    private String receiptReference(int sequence) {
        return "DEMO-PO-REC-RTL-LATE-" + number(sequence);
    }

    /** @return stable entity-scoped Procurement receipt retry key */
    private String receiptSourceKey(int sequence) {
        return receiptReference(sequence) + "-KEY";
    }

    /** @return stable entity-unique stockout Sales order reference */
    private String salesOrderReference(int sequence) {
        return "DEMO-OUT-RTL-ORDER-" + number(sequence);
    }

    /** @return stable entity-scoped Sales reservation retry key */
    private String reservationKey(int sequence) {
        return "DEMO-OUT-RTL-RES-" + number(sequence);
    }

    /** @return stable final unreserved backorder reference */
    private String backlogOrderReference() {
        return "DEMO-OUT-RTL-BACKLOG";
    }

    /** @return stable entity-unique posted Sales invoice reference */
    private String invoiceReference(int sequence) {
        return "DEMO-OUT-RTL-INV-" + number(sequence);
    }

    /** @return stable entity-scoped Sales invoice source key */
    private String invoiceSourceKey(int sequence) {
        return invoiceReference(sequence) + "-KEY";
    }

    /** @return stable entity-unique customer payment reference */
    private String paymentReference(int sequence) {
        return "DEMO-OUT-RTL-PMT-" + number(sequence);
    }

    /** @return stable entity-scoped payment source key */
    private String paymentSourceKey(int sequence) {
        return paymentReference(sequence) + "-KEY";
    }

    /** @return stable entity-scoped payment allocation reference */
    private String paymentAllocationReference(int sequence) {
        return "DEMO-OUT-RTL-ALLOC-" + number(sequence);
    }

    /** Formats a stable two-digit document sequence. */
    private String number(int sequence) {
        return String.format(Locale.ROOT, "%02d", sequence);
    }
}