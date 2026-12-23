// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ShippingRate;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingBookItem;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetRegistrationRequest;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.treasury.api.BankAccount;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.BankStatement;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.StatementLine;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;

/** Adds bounded delivered serial sales and installs their warranty-backed assets in Manufacturing and Wholesale. */
public final class SerialSalesAssetHistoryPart implements DemoPart {
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal B2B_COST_RATE = new BigDecimal("0.65");
    private static final List<Company> COMPANIES = List.of(
            new Company("DEMO-MFG", "MFG", "Manufacturing"),
            new Company("DEMO-WHOLESALE", "WHL", "Wholesale"));

    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final InventoryService inventory;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final ShipmentPostingWorkflowService shipmentPosting;
    private final ReceivablesService receivables;
    private final AccountingService accounting;
    private final TreasuryService treasury;
    private final InstalledAssetService installedAssets;

    /** Creates the separate serial order-to-installed-asset history package.
     * @param platform entity and audit owner
     * @param crm owner of existing approved demo buyers and shipping addresses
     * @param catalog owner of the existing active serial SKU
     * @param pricing owner of the active trade book
     * @param inventory owner of opening stock, reservations and shipment issue
     * @param sales owner of customer orders
     * @param fulfillment owner of picks, shipments and delivery evidence
     * @param shipmentPosting Workflow owner of atomic shipment COGS
     * @param receivables owner of sales invoices and customer payments
     * @param accounting owner of opening-stock and COGS journals
     * @param treasury owner of the simulated incoming-customer-receipt statement
     * @param installedAssets Service owner of evidence-backed asset registrations
     */
    public SerialSalesAssetHistoryPart(PlatformService platform, CrmService crm, CatalogService catalog,
            PricingService pricing, InventoryService inventory, SalesService sales, FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting, ReceivablesService receivables,
            AccountingService accounting, TreasuryService treasury, InstalledAssetService installedAssets) {
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.inventory = inventory;
        this.sales = sales;
        this.fulfillment = fulfillment;
        this.shipmentPosting = shipmentPosting;
        this.receivables = receivables;
        this.accounting = accounting;
        this.treasury = treasury;
        this.installedAssets = installedAssets;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "SERIAL-SALES-ASSETS";
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Delivered serial sales and installed assets";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        int ordersPerCompany = serialOrderCount(context.profile());
        int salesOrders = 0;
        int invoices = 0;
        int payments = 0;
        int movements = 0;
        int installedAssetCount = 0;
        for (Company company : COMPANIES) {
            LegalEntity entity = entity(actor, company.entityCode());
            CatalogSku sku = serialSku(actor, entity.id());
            PricingPriceBook book = tradeBook(actor, entity.id());
            PricingBookItem price = tradePrice(actor, entity.id(), book.id(), sku.id());
            String buyerIdentifier = company.code().equals("WHL") ? "DEMO-C-3" : "DEMO-C-2";
            CrmAccount buyer = approvedBuyer(actor, entity.id(), buyerIdentifier);
            CrmAddress address = shippingAddress(actor, entity.id(), buyer);
            InventoryBin bin = mainBin(actor, entity.id());
            BigDecimal openingCashBalance = cashBalance(actor, entity.id(), context.endDate());
            BigDecimal unitCost = price.unitPrice().multiply(B2B_COST_RATE).setScale(2, RoundingMode.HALF_UP);
            if (unitCost.signum() <= 0 || price.unitPrice().compareTo(unitCost) <= 0) {
                throw new IllegalStateException("Serial B2B opening cost is invalid for " + company.entityCode());
            }
            List<String> serials = IntStream.rangeClosed(1, ordersPerCompany)
                    .mapToObj(number -> serialCode(company, number)).toList();
            postOpeningSerials(actor, context, entity, company, sku, bin, unitCost, serials);
            movements++;

            List<ReceivablePayment> customerPayments = new ArrayList<>(ordersPerCompany);
            InstalledAsset scenarioAsset = null;
            for (int number = 1; number <= ordersPerCompany; number++) {
                SerialSaleResult sale = createDeliveredSale(actor, context, entity, company, sku, book,
                        buyer, address, ordersPerCompany, number, serials.get(number - 1));
                if (scenarioAsset == null) {
                    scenarioAsset = sale.asset();
                }
                customerPayments.add(sale.payment());
                salesOrders++;
                invoices++;
                payments++;
                movements++;
                installedAssetCount++;
            }
            reconcileCustomerReceipts(actor, entity, company, context.endDate(), openingCashBalance, customerPayments);
            context.scenarioSink().accept(new DemoScenario(0, entity.id(),
                    company.displayName() + " serial sales and installed assets",
                    "Delivered serial-tracked orders are invoiced and paid; every shipped serial has a registered "
                            + "installed-asset warranty record.",
                    "/service/assets/" + scenarioAsset.id()));
        }
        return new DemoCounts(0, 0, 0, 0, 0, 0, movements, 0, salesOrders, invoices, payments,
                0, 0, 0, 0, 0, 0, installedAssetCount);
    }

    /** Returns the deliberately small company-level order count for each available seed profile. */
    static int serialOrderCount(DemoProfile profile) {
        return switch (profile) {
            case TINY -> 1;
            case SMALL -> 3;
            case MEDIUM -> 6;
            case BIG -> 12;
            case HUGE -> 24;
        };
    }

    private LegalEntity entity(Actor actor, String code) {
        return platform.legalEntities(actor).stream().filter(candidate -> candidate.code().equals(code))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + code));
    }

    private CatalogSku serialSku(Actor actor, long entityId) {
        CatalogSku sku = catalog.searchSkus(actor, entityId, "DEMO-SKU-00003", null, null,
                        CatalogLifecycle.ACTIVE, null, 0, 10).entries().stream()
                .filter(candidate -> candidate.sku().equals("DEMO-SKU-00003"))
                .findFirst().orElseThrow(() -> new IllegalStateException("The active demo serial SKU is missing."));
        if (sku.entityId() != entityId || sku.trackingPolicy() != TrackingPolicy.SERIAL
                || !sku.unitCode().equals("EA")) {
            throw new IllegalStateException("DEMO-SKU-00003 must remain an entity-owned EA serial SKU.");
        }
        return sku;
    }

    private PricingBookItem tradePrice(Actor actor, long entityId, long priceBookId, long skuId) {
        PricingPriceBook book = pricing.searchPriceBooks(actor, entityId, "DEMO-TRADE", PricingChannel.WHOLESALE,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(candidate -> candidate.id() == priceBookId && candidate.code().equals("DEMO-TRADE"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Active trade book is missing."));
        if (!book.currency().equals(platform.legalEntity(actor, entityId).currency())) {
            throw new IllegalStateException("Trade book currency does not match its legal entity.");
        }
        return pricing.bookItems(actor, entityId, book.id()).stream().filter(item -> item.skuId() == skuId)
                .findFirst().orElseThrow(() -> new IllegalStateException("Trade book omits the serial SKU."));
    }

    private CrmAccount approvedBuyer(Actor actor, long entityId, String customerIdentifier) {
        for (int pageNumber = 0; pageNumber <= 1000; pageNumber++) {
            var page = crm.searchAccounts(actor, entityId, "DEMO-CUST-", pageNumber, 100);
            var match = page.entries().stream().filter(account -> customerIdentifier.equals(account.customerIdentifier()))
                    .filter(account -> account.creditStatus() == CreditStatus.APPROVED
                            && account.mergedIntoAccountId() == null)
                    .findFirst();
            if (match.isPresent()) {
                return match.orElseThrow();
            }
            if (!page.hasNext()) {
                break;
            }
        }
        throw new IllegalStateException("Approved serial-sales demo buyer is missing: " + customerIdentifier);
    }

    private CrmAddress shippingAddress(Actor actor, long entityId, CrmAccount buyer) {
        List<CrmAddress> addresses = crm.addresses(actor, entityId, buyer.id());
        return addresses.stream().filter(address -> address.type() == AddressType.SHIPPING).findFirst()
                .or(() -> addresses.stream().findFirst())
                .orElseThrow(() -> new IllegalStateException("Serial-sales buyer has no shipping address."));
    }

    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(candidate -> candidate.code().equals("DEMO-MAIN"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing."));
        return inventory.bins(actor, entityId).stream()
                .filter(candidate -> candidate.warehouseId() == warehouse.id() && candidate.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing."));
    }

    private void postOpeningSerials(Actor actor, DemoLoadContext context, LegalEntity entity, Company company,
                                    CatalogSku sku, InventoryBin bin, BigDecimal unitCost, List<String> serials) {
        long receiptId = inventory.createReceipt(actor, entity.id(), "DEMO-SS-OPEN-" + company.code(), bin.id(),
                context.historyStartsOn(), "Serial-sales opening inventory for " + company.displayName(),
                List.of(new StockItemRequest(sku.id(), BigDecimal.valueOf(serials.size()), sku.unitCode(),
                        unitCost, null, null, serials, "Serial sales and installed-asset history")));
        inventory.postReceipt(actor, entity.id(), receiptId);
        DemoOpeningStockPosting.post(actor, entity.id(), receiptId, inventory, accounting, platform);
    }

    private SerialSaleResult createDeliveredSale(Actor actor, DemoLoadContext context, LegalEntity entity,
            Company company, CatalogSku sku, PricingPriceBook book, CrmAccount buyer, CrmAddress address,
            int ordersPerCompany, int number, String serial) {
        String suffix = String.format(java.util.Locale.ROOT, "%03d", number);
        String orderReference = "DEMO-SS-ORDER-" + company.code() + "-" + suffix;
        String reservationKey = "DEMO-SS-RES-" + company.code() + "-" + suffix;
        LocalDate orderDate = context.endDate().minusDays(5L * (ordersPerCompany - number + 1) + 10);
        LocalDate shippedOn = orderDate.plusDays(1);
        LocalDate deliveredOn = orderDate.plusDays(2);
        LocalDate paidOn = orderDate.plusDays(4);
        long orderId = sales.createOrder(actor, entity.id(), orderReference, buyer.id(),
                book.id(), orderDate, address.countryCode(),
                List.of(new SalesOrderLineRequest(sku.id(), ONE, null, null)));
        sales.submitOrder(actor, entity.id(), orderId);
        SalesOrder order = sales.order(actor, entity.id(), orderId);
        if (order.entityId() != entity.id() || order.id() != orderId || order.status() != SalesOrderStatus.OPEN) {
            throw new IllegalStateException("Serial-sales order did not open for the approved demo buyer.");
        }
        long reservationId = sales.reserveLine(actor, entity.id(), orderId, 1, reservationKey, ONE,
                orderDate, null, serial);
        long waveId = fulfillment.createPickWave(actor, entity.id(), "DEMO-SS-WAVE-" + company.code() + "-" + suffix,
                orderId, List.of(reservationId));
        fulfillment.releasePickWave(actor, entity.id(), waveId);
        fulfillment.recordPick(actor, entity.id(), waveId, 1, ONE);
        long shipmentId = fulfillment.createShipment(actor, entity.id(),
                "DEMO-SS-SHIP-" + company.code() + "-" + suffix, waveId, buyer.name(), address.line1(),
                address.city(), address.postalCode(), address.countryCode());
        long parcelId = fulfillment.createParcel(actor, entity.id(), shipmentId,
                "DEMO-SS-PARCEL-" + company.code() + "-" + suffix, "Carton", new BigDecimal("3.000"),
                new BigDecimal("60.00"), new BigDecimal("40.00"), new BigDecimal("30.00"));
        fulfillment.addParcelLine(actor, entity.id(), shipmentId, parcelId, 1, ONE);
        List<ShippingRate> rates = fulfillment.simulateRates(actor, entity.id(), shipmentId,
                "DEMO-SS-RATE-" + company.code() + "-" + suffix);
        if (rates.isEmpty()) {
            throw new IllegalStateException("Local serial-sales shipment has no available rate.");
        }
        fulfillment.selectRate(actor, entity.id(), shipmentId, rates.getFirst().id());
        fulfillment.markPacked(actor, entity.id(), shipmentId);
        shipmentPosting.confirmShipmentAndPostCogs(actor, entity.id(), shipmentId, shippedOn);
        fulfillment.dispatchShipment(actor, entity.id(), shipmentId);
        fulfillment.recordTrackingEvent(actor, entity.id(), shipmentId,
                "DEMO-SS-DELIVERY-" + company.code() + "-" + suffix, TrackingEventType.DELIVERED,
                deliveredOn.atTime(12, 0).toInstant(ZoneOffset.UTC),
                "Fictional serial-tracked equipment delivered to its named customer.", buyer.name(),
                "DEMO-SS-POD-" + company.code() + "-" + suffix);

        long invoiceId = receivables.createSalesInvoice(actor, entity.id(),
                "DEMO-SS-INV-" + company.code() + "-" + suffix,
                "DEMO-SS-INV-KEY-" + company.code() + "-" + suffix, orderId, deliveredOn,
                List.of(new ReceivableInvoiceLineRequest(1, ONE, shipmentId)));
        receivables.postInvoice(actor, entity.id(), invoiceId);
        ReceivableInvoice invoice = receivables.invoice(actor, entity.id(), invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED || invoice.grossAmount().signum() <= 0
                || invoice.openBalance().compareTo(invoice.grossAmount()) != 0) {
            throw new IllegalStateException("Serial-sales invoice was not posted for its full captured amount.");
        }
        long paymentId = receivables.recordPayment(actor, entity.id(),
                "DEMO-SS-PAY-" + company.code() + "-" + suffix,
                "DEMO-SS-PAY-KEY-" + company.code() + "-" + suffix, buyer.id(), invoice.grossAmount(),
                entity.currency(), paidOn);
        receivables.allocatePayment(actor, entity.id(), paymentId, invoiceId,
                "DEMO-SS-ALLOC-" + company.code() + "-" + suffix, invoice.grossAmount());
        if (receivables.invoice(actor, entity.id(), invoiceId).openBalance().signum() != 0) {
            throw new IllegalStateException("Serial-sales payment did not settle its invoice.");
        }

        InstalledAsset asset = installedAssets.registerFromDeliveredShipment(actor, entity.id(),
                new InstalledAssetRegistrationRequest("DEMO-SS-ASSET-" + company.code() + "-" + suffix,
                        shipmentId, serial, deliveredOn, deliveredOn.plusYears(2),
                        Set.of("MISUSE", "UNAUTHORISED_MODIFICATION"),
                        "DEMO-SS-WARRANTY-" + company.code() + "-" + suffix));
        if (asset.snapshot().entityId() != entity.id() || asset.snapshot().customerAccountId() != buyer.id()
                || asset.snapshot().skuId() != sku.id() || !asset.snapshot().serialCode().equals(serial)
                || asset.snapshot().sourceSalesOrderId() != orderId
                || asset.snapshot().sourceShipmentId() != shipmentId
                || asset.sourceSalesOrderReference().isBlank() || asset.sourceShipmentReference().isBlank()) {
            throw new IllegalStateException("Installed asset does not retain its exact delivered-sale source.");
        }
        return new SerialSaleResult(asset, receivables.payment(actor, entity.id(), paymentId));
    }

    private void reconcileCustomerReceipts(Actor actor, LegalEntity entity, Company company, LocalDate asOf,
            BigDecimal openingBalance, List<ReceivablePayment> payments) {
        if (payments.isEmpty() || payments.stream().anyMatch(payment -> payment.journalId() == null
                || !entity.currency().equals(payment.currency()) || payment.status().name().equals("UNALLOCATED")
                || payment.amount().compareTo(payment.allocatedAmount()) != 0)) {
            throw new IllegalStateException("Serial customer payments lack fully allocated functional-currency evidence.");
        }
        String bankCode = "DEMO-BANK-" + company.code();
        BankAccount bank = treasury.searchBankAccounts(actor, entity.id(), bankCode, true, 0, 10).entries().stream()
                .filter(account -> account.code().equals(bankCode)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Supplier settlement bank account is missing: " + bankCode));
        if (!bank.currency().equals(entity.currency())) {
            throw new IllegalStateException("Customer receipt bank account is not in the functional currency.");
        }
        BigDecimal receiptsTotal = payments.stream().map(ReceivablePayment::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal closingBalance = openingBalance.add(receiptsTotal).setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal currentCash = cashBalance(actor, entity.id(), asOf);
        BankReconciliation before = treasury.reconcileReport(actor, entity.id(), bank.id(), asOf);
        if (before.statementBalance().compareTo(openingBalance) != 0
                || before.bookBalance().compareTo(currentCash) != 0
                || currentCash.compareTo(closingBalance) != 0
                || before.difference().compareTo(openingBalance.subtract(closingBalance)) != 0) {
            throw new IllegalStateException("Supplier settlement statement does not match opening customer-receipt cash.");
        }

        long statementId = treasury.importStatement(actor, entity.id(), bank.id(),
                "DEMO-SS-STMT-" + company.code(), asOf, openingBalance, closingBalance,
                customerReceiptCsv(entity, payments), "DEMO-SS-STMT-KEY-" + company.code());
        BankStatement statement = treasury.statement(actor, entity.id(), statementId);
        Map<String, ReceivablePayment> paymentsByReference = payments.stream().collect(
                java.util.stream.Collectors.toMap(ReceivablePayment::reference, payment -> payment));
        if (statement.lines().size() != payments.size()) {
            throw new IllegalStateException("Customer receipt statement does not contain every posted payment.");
        }
        for (StatementLine line : statement.lines()) {
            ReceivablePayment payment = paymentsByReference.remove(line.reference());
            if (payment == null || !entity.currency().equals(line.currency())
                    || line.amount().compareTo(payment.amount()) != 0) {
                throw new IllegalStateException("Customer receipt statement line does not match its Receivables payment: "
                        + line.reference() + "/" + line.currency() + "/" + line.amount() + " versus "
                        + (payment == null ? "no exact reference match" : payment.reference() + "/"
                        + payment.currency() + "/" + payment.amount()) + "; available references "
                        + paymentsByReference.keySet() + ".");
            }
            treasury.matchLines(actor, entity.id(), line.id(), List.of(
                    new MatchTarget(MatchTargetType.RECEIVABLE_PAYMENT, payment.id(), payment.amount())));
        }
        if (!paymentsByReference.isEmpty()) {
            throw new IllegalStateException("A serial customer payment is missing from Treasury evidence.");
        }
        BankReconciliation reconciliation = treasury.reconcileReport(actor, entity.id(), bank.id(), asOf);
        if (statement.openingBalance().compareTo(openingBalance) != 0
                || statement.closingBalance().compareTo(closingBalance) != 0
                || reconciliation.statementBalance().compareTo(currentCash) != 0
                || reconciliation.bookBalance().compareTo(currentCash) != 0
                || reconciliation.difference().signum() != 0
                || !reconciliation.unmatchedStatementLines().isEmpty()) {
            throw new IllegalStateException("Serial customer receipts do not reconcile to the Cash ledger.");
        }
    }

    private BigDecimal cashBalance(Actor actor, long entityId, LocalDate asOf) {
        long cashAccountId = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH).id();
        TrialBalanceRow cash = accounting.trialBalance(actor, entityId, asOf).stream()
                .filter(row -> row.accountId() == cashAccountId).findFirst()
                .orElseThrow(() -> new IllegalStateException("Cash account is missing from the trial balance."));
        return cash.debitBalance().subtract(cash.creditBalance()).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String customerReceiptCsv(LegalEntity entity, List<ReceivablePayment> payments) {
        StringBuilder csv = new StringBuilder("bookingDate,valueDate,amount,currency,counterparty,reference,externalId\n");
        List<ReceivablePayment> ordered = payments.stream().sorted(Comparator.comparing(ReceivablePayment::paymentDate)
                .thenComparing(ReceivablePayment::reference)).toList();
        for (int index = 0; index < ordered.size(); index++) {
            ReceivablePayment payment = ordered.get(index);
            String externalId = "DEMO-SS-EXT-" + payment.reference();
            csv.append(payment.paymentDate()).append(',').append(payment.paymentDate()).append(',')
                    .append(payment.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString()).append(',')
                    .append(entity.currency()).append(",DEMO-SERIAL-CUSTOMER,")
                    .append(payment.reference()).append(',').append(externalId).append('\n');
        }
        return csv.toString();
    }

    private PricingPriceBook tradeBook(Actor actor, long entityId) {
        return pricing.searchPriceBooks(actor, entityId, "DEMO-TRADE", PricingChannel.WHOLESALE,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(candidate -> candidate.code().equals("DEMO-TRADE"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Active trade book is missing."));
    }

    private static String serialCode(Company company, int number) {
        return "DEMO-SS-" + company.code() + "-" + String.format(java.util.Locale.ROOT, "%03d", number);
    }

    private record Company(String entityCode, String code, String displayName) {}

    private record SerialSaleResult(InstalledAsset asset, ReceivablePayment payment) {}
}