// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ShippingRate;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingBookItem;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingQuoteResult;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontItem;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;

/** Adds date-bounded Retail B2C sales, shipment, receivable and payment history. */
public final class RetailSalesHistoryPart implements DemoPart {
    private static final String COMPANY_CODE = "DEMO-RETAIL";
    private static final int CUSTOMER_POOL = 20;
    private static final int PRODUCT_POOL = 12;
    private static final int WEEKS_PER_YEAR = 52;
    private static final int OPEN_ORDER_WEEKS = 2;
    private static final int AR_OVERDUE_PERCENT = 20;
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    static final BigDecimal STOCK_MONTHS = new BigDecimal("3");
    private static final double[] SEASONAL_WEIGHTS = {0.62, 0.68, 0.82, 0.9, 0.95, 0.95,
            1.0, 1.0, 1.05, 1.15, 1.4, 2.8};

    private record Buyer(int customerNumber, CrmAccount account, CrmAddress shipping) {}

    private record RetailSku(CatalogSku sku, StorefrontItem storefrontItem, BigDecimal unitCost) {}

    private record PlannedOrder(int orderNumber, LocalDate orderDate, Buyer buyer, RetailSku product,
                                BigDecimal quantity) {}

    private record InvoiceRecord(long invoiceId, int orderNumber, LocalDate invoiceDate, LocalDate dueDate,
                                 BigDecimal grossAmount, Buyer buyer) {}

    private record MonthAllocation(int index, double fraction) {}

    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final InventoryService inventory;
    private final StorefrontService storefront;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final ShipmentPostingWorkflowService shipmentPosting;
    private final ReceivablesService receivables;
    private final AccountingService accounting;

    /** Captures the public owner-module operations required for Retail's B2C sales history. */
    public RetailSalesHistoryPart(PlatformService platform, CrmService crm, CatalogService catalog,
                                  PricingService pricing, InventoryService inventory, StorefrontService storefront,
                                  SalesService sales, FulfillmentService fulfillment,
                                  ShipmentPostingWorkflowService shipmentPosting, ReceivablesService receivables,
                                  AccountingService accounting) {
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.inventory = inventory;
        this.storefront = storefront;
        this.sales = sales;
        this.fulfillment = fulfillment;
        this.shipmentPosting = shipmentPosting;
        this.receivables = receivables;
        this.accounting = accounting;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "RETAIL-HISTORY-" + COMPANY_CODE;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Retail B2C Sales and Receivables history for " + COMPANY_CODE;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream().filter(row -> row.code().equals(COMPANY_CODE))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + COMPANY_CODE));
        PricingPriceBook book = retailBook(actor, entity.id());
        List<Buyer> buyers = retailBuyers(actor, entity.id());
        buyers.forEach(buyer -> crm.setCreditStatus(actor, entity.id(), buyer.account().id(), CreditStatus.APPROVED));
        pricing.setShippingRule(actor, entity.id(), PricingChannel.B2C, "GB", entity.currency(), ZERO, ZERO,
                null, "DEMO-STANDARD");
        List<RetailSku> products = retailProducts(actor, entity.id(), book.id(), context.profile());
        verifyStorefrontQuotes(actor, entity, book, buyers.getFirst(), products, context.historyStartsOn());
        mapFinancialAccounts(actor, entity.id());

        int targetOrders = context.profile().salesOrdersForCompany(2);
        int additionalOpenOrders = additionalOpenOrderCount(context.profile());
        int orderCount = targetOrders - 2 - additionalOpenOrders;
        if (orderCount < 1) throw new IllegalStateException("Retail target has no generated B2C orders.");
        List<YearMonth> months = historyMonths(context.historyStartsOn(), context.endDate());
        List<PlannedOrder> orders = planOrders(orderCount, months, context.historyStartsOn(), context.endDate(),
                buyers, products, context.random(key() + ":sales-history"));
        List<PlannedOrder> openOrders = planOpenOrders(additionalOpenOrders, buyers, products, context.endDate(),
                context.random(key() + ":open-sales-orders"));
        InventoryBin bin = mainBin(actor, entity.id());
        int openingStockJournals = postOpeningStock(actor, entity.id(), bin.id(), products, orders,
                context.historyStartsOn(), months.size());
        int movementCount = openingStockJournals;

        List<InvoiceRecord> invoices = new ArrayList<>(orders.size());
        for (PlannedOrder order : orders) {
            verifyStorefrontAvailability(actor, entity.id(), order);
            previewStorefrontCart(actor, entity, book, order);
            long orderId = createOrder(actor, entity.id(), book.id(), order);
            sales.submitOrder(actor, entity.id(), orderId);
            long reservationId = sales.reserveLine(actor, entity.id(), orderId, 1,
                    reservationKey(order.orderNumber()), order.quantity(), order.orderDate(), null, null);
            long shipmentId = shipReservation(actor, entity.id(), orderId, reservationId, order);
            movementCount++;

            long invoiceId = receivables.createSalesInvoice(actor, entity.id(), invoiceReference(order.orderNumber()),
                    invoiceSourceKey(order.orderNumber()), orderId, order.orderDate(),
                    List.of(new ReceivableInvoiceLineRequest(1, order.quantity(), shipmentId)));
            receivables.postInvoice(actor, entity.id(), invoiceId);
            ReceivableInvoice invoice = receivables.invoice(actor, entity.id(), invoiceId);
            invoices.add(new InvoiceRecord(invoiceId, order.orderNumber(), order.orderDate(), invoice.dueDate(),
                    invoice.grossAmount(), order.buyer()));
        }

        Map<Long, BigDecimal> openBalances = desiredOpenBalances(invoices, context.endDate(),
                context.profile().testOnly());
        int paymentCount = postCustomerPayments(actor, entity.id(), invoices, openBalances, context.endDate(),
                entity.currency());
        openOrders.forEach(order -> createOpenOrder(actor, entity.id(), book.id(), order));
        return new DemoCounts(0, 0, 0, 0, 0, 0, movementCount, 0,
                orders.size() + openOrders.size(), invoices.size(), paymentCount, openingStockJournals);
    }

    static int additionalOpenOrderCount(DemoProfile profile) {
        if (profile != DemoProfile.BIG && profile != DemoProfile.HUGE) return 0;
        int targetOrders = profile.salesOrdersForCompany(2);
        int targetOpenOrders = (int) Math.ceil((double) targetOrders * OPEN_ORDER_WEEKS
                / (WEEKS_PER_YEAR * 2));
        return Math.max(0, targetOpenOrders - 1);
    }

    private PricingPriceBook retailBook(Actor actor, long entityId) {
        return pricing.searchPriceBooks(actor, entityId, "DEMO-RETAIL", PricingChannel.B2C,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(book -> book.code().equals("DEMO-RETAIL"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Active Retail B2C price book is missing."));
    }

    private List<Buyer> retailBuyers(Actor actor, long entityId) {
        List<Buyer> buyers = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = crm.searchAccounts(actor, entityId, "DEMO-CUST-", pageNumber, 100);
            for (CrmAccount account : page.entries()) {
                int customerNumber = customerNumber(account.customerIdentifier());
                if (customerNumber < 1 || customerNumber > CUSTOMER_POOL) continue;
                CrmAddress shipping = crm.addresses(actor, entityId, account.id()).stream()
                        .filter(address -> address.type() == AddressType.SHIPPING).findFirst()
                        .orElseThrow(() -> new IllegalStateException("Retail customer shipping address is missing."));
                buyers.add(new Buyer(customerNumber, account, shipping));
                if (buyers.size() == CUSTOMER_POOL) break;
            }
            if (buyers.size() == CUSTOMER_POOL || !page.hasNext()) break;
        }
        buyers.sort(Comparator.comparingInt(Buyer::customerNumber));
        if (buyers.size() < 3) throw new IllegalStateException("Retail history requires three established customers.");
        return List.copyOf(buyers);
    }

    private int customerNumber(String identifier) {
        if (identifier == null || !identifier.startsWith("DEMO-C-")) return -1;
        try {
            return Integer.parseInt(identifier.substring("DEMO-C-".length()));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private List<RetailSku> retailProducts(Actor actor, long entityId, long priceBookId, DemoProfile profile) {
        Map<Long, PricingBookItem> pricedSkus = new HashMap<>();
        for (PricingBookItem item : pricing.bookItems(actor, entityId, priceBookId)) {
            pricedSkus.put(item.skuId(), item);
        }
        List<RetailSku> products = new ArrayList<>(PRODUCT_POOL);
        for (int pageNumber = 0; ; pageNumber++) {
            var page = storefront.searchProducts(actor, entityId, "", pageNumber, 100);
            for (StorefrontItem item : page.entries()) {
                if (item.available().signum() <= 0) continue;
                CatalogSku sku = catalog.sku(actor, entityId, item.skuId());
                PricingBookItem priced = pricedSkus.get(item.skuId());
                if (sku.lifecycle() != CatalogLifecycle.ACTIVE || sku.trackingPolicy() != TrackingPolicy.BULK
                        || priced == null || priced.unitPrice().signum() <= 0) continue;
                products.add(new RetailSku(sku, item,
                        priced.unitPrice().multiply(DemoProfileFinancialPlan.retailCostRate(profile))
                                .setScale(2, RoundingMode.HALF_UP)));
                if (products.size() == PRODUCT_POOL) break;
            }
            if (products.size() == PRODUCT_POOL || !page.hasNext()) break;
        }
        if (products.size() < 3) {
            throw new IllegalStateException("Retail history requires three published, priced and stocked bulk SKUs.");
        }
        return List.copyOf(products);
    }

    private void verifyStorefrontQuotes(Actor actor, LegalEntity entity, PricingPriceBook book, Buyer buyer,
                                        List<RetailSku> products, LocalDate asOf) {
        for (RetailSku product : products) {
            storefront.setCartQuantity(actor, entity.id(), product.sku().id(), ONE);
            try {
                PricingQuoteResult quote = storefront.previewCart(actor, entity.id(), buyer.account().id(), book.id(),
                        "", entity.currency(), buyer.shipping().countryCode(), asOf);
                if (quote.lines().size() != 1 || quote.lines().getFirst().skuId() != product.sku().id()
                        || quote.targetMerchandiseNet().signum() <= 0) {
                    throw new IllegalStateException("Storefront did not return a positive Retail product quote.");
                }
            } finally {
                storefront.removeCartLine(actor, entity.id(), product.sku().id());
            }
        }
    }

    private List<PlannedOrder> planOrders(int count, List<YearMonth> months, LocalDate startsOn, LocalDate endsOn,
                                          List<Buyer> buyers, List<RetailSku> products, SplittableRandom random) {
        int[] monthlyCounts = allocateMonthlyOrders(count, months);
        List<PlannedOrder> planned = new ArrayList<>(count);
        int orderNumber = 1;
        for (int monthIndex = 0; monthIndex < months.size(); monthIndex++) {
            int monthOrders = monthlyCounts[monthIndex];
            if (monthOrders == 0) continue;
            List<LocalDate> calendarDays = calendarDays(months.get(monthIndex), startsOn, endsOn);
            int offset = random.nextInt(calendarDays.size());
            for (int orderInMonth = 0; orderInMonth < monthOrders; orderInMonth++) {
                int dayIndex = (offset + (int) ((long) orderInMonth * calendarDays.size() / monthOrders))
                        % calendarDays.size();
                planned.add(new PlannedOrder(orderNumber++, calendarDays.get(dayIndex),
                        chooseBuyer(buyers, random), chooseProduct(products, random), orderQuantity(random)));
            }
        }
        if (planned.size() != count) throw new IllegalStateException("Monthly Retail allocations lost order volume.");
        return List.copyOf(planned);
    }

    private List<PlannedOrder> planOpenOrders(int count, List<Buyer> buyers, List<RetailSku> products,
                                               LocalDate endDate, SplittableRandom random) {
        List<PlannedOrder> planned = new ArrayList<>(count);
        for (int number = 1; number <= count; number++) {
            LocalDate orderDate = endDate.minusDays(random.nextLong(1, 15));
            planned.add(new PlannedOrder(number, orderDate, chooseBuyer(buyers, random),
                    chooseProduct(products, random), orderQuantity(random)));
        }
        return List.copyOf(planned);
    }

    private int[] allocateMonthlyOrders(int total, List<YearMonth> months) {
        double weightTotal = 0.0;
        double[] weights = new double[months.size()];
        for (int month = 0; month < months.size(); month++) {
            double growth = month < months.size() / 2 ? 0.9 : 1.1;
            weights[month] = SEASONAL_WEIGHTS[months.get(month).getMonthValue() - 1] * growth;
            weightTotal += weights[month];
        }
        int[] allocations = new int[months.size()];
        List<MonthAllocation> remainders = new ArrayList<>(months.size());
        int assigned = 0;
        for (int month = 0; month < months.size(); month++) {
            double exact = total * weights[month] / weightTotal;
            allocations[month] = (int) Math.floor(exact);
            assigned += allocations[month];
            remainders.add(new MonthAllocation(month, exact - allocations[month]));
        }
        remainders.sort(Comparator.comparingDouble(MonthAllocation::fraction).reversed()
                .thenComparingInt(MonthAllocation::index));
        for (int remainder = 0; remainder < total - assigned; remainder++) {
            allocations[remainders.get(remainder).index()]++;
        }
        return allocations;
    }

    private List<LocalDate> calendarDays(YearMonth month, LocalDate startsOn, LocalDate endsOn) {
        LocalDate first = month.atDay(1).isBefore(startsOn) ? startsOn : month.atDay(1);
        LocalDate last = month.atEndOfMonth().isAfter(endsOn) ? endsOn : month.atEndOfMonth();
        if (month.getMonthValue() == 12 && first.getDayOfMonth() <= 24) {
            LocalDate beforeChristmas = month.atDay(24);
            if (last.isAfter(beforeChristmas)) last = beforeChristmas;
        }
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) days.add(day);
        if (!days.isEmpty()) return List.copyOf(days);
        for (LocalDate day = first; !day.isAfter(endsOn) && YearMonth.from(day).equals(month); day = day.plusDays(1)) {
            days.add(day);
        }
        if (days.isEmpty()) throw new IllegalArgumentException("History range has no calendar day for " + month);
        return List.copyOf(days);
    }

    private Buyer chooseBuyer(List<Buyer> buyers, SplittableRandom random) {
        if (buyers.size() <= 3) return buyers.get(random.nextInt(buyers.size()));
        int choice = random.nextInt(100);
        if (choice < 50) return buyers.get(0);
        if (choice < 75) return buyers.get(1);
        if (choice < 85) return buyers.get(2);
        return buyers.get(3 + random.nextInt(buyers.size() - 3));
    }

    private RetailSku chooseProduct(List<RetailSku> products, SplittableRandom random) {
        if (products.size() <= 6) return products.get(random.nextInt(products.size()));
        int choice = random.nextInt(100);
        if (choice < 60) return products.get(random.nextInt(3));
        if (choice < 85) return products.get(3 + random.nextInt(3));
        return products.get(6 + random.nextInt(products.size() - 6));
    }

    private BigDecimal orderQuantity(SplittableRandom random) {
        return random.nextInt(100) < 15 ? new BigDecimal("2") : ONE;
    }

    private void verifyStorefrontAvailability(Actor actor, long entityId, PlannedOrder order) {
        StorefrontItem item = storefront.product(actor, entityId, order.product().sku().id());
        if (item.available().compareTo(order.quantity()) < 0) {
            throw new IllegalStateException("Planned Retail order exceeds published Storefront availability for "
                    + item.sku());
        }
    }

    private void previewStorefrontCart(Actor actor, LegalEntity entity, PricingPriceBook book, PlannedOrder order) {
        long skuId = order.product().sku().id();
        storefront.setCartQuantity(actor, entity.id(), skuId, order.quantity());
        try {
            PricingQuoteResult quote = storefront.previewCart(actor, entity.id(), order.buyer().account().id(),
                    book.id(), "", entity.currency(), order.buyer().shipping().countryCode(), order.orderDate());
            if (quote.lines().size() != 1 || quote.lines().getFirst().skuId() != skuId
                    || quote.targetMerchandiseNet().signum() <= 0) {
                throw new IllegalStateException("Storefront did not return a positive quote for a planned Retail order.");
            }
        } finally {
            storefront.removeCartLine(actor, entity.id(), skuId);
        }
    }

    private int postOpeningStock(Actor actor, long entityId, long binId, List<RetailSku> products,
                                 List<PlannedOrder> orders, LocalDate startsOn, int monthCount) {
        Map<Long, BigDecimal> demand = new HashMap<>();
        for (PlannedOrder order : orders) {
            demand.merge(order.product().sku().id(), order.quantity(), BigDecimal::add);
        }
        List<StockItemRequest> receiptLines = new ArrayList<>();
        for (RetailSku product : products) {
            BigDecimal shipped = demand.getOrDefault(product.sku().id(), ZERO);
            if (shipped.signum() == 0) continue;
            BigDecimal reserve = shipped.multiply(STOCK_MONTHS)
                    .divide(BigDecimal.valueOf(monthCount), 0, RoundingMode.CEILING);
            BigDecimal required = shipped.add(reserve);
            BigDecimal receiptQuantity = required.subtract(product.storefrontItem().available());
            if (receiptQuantity.signum() > 0) {
                receiptLines.add(new StockItemRequest(product.sku().id(), receiptQuantity, product.sku().unitCode(),
                        product.unitCost(), null, null, List.of(), "Retail B2C history stock for planned demand"));
            }
        }
        if (receiptLines.isEmpty()) return 0;
        long receipt = inventory.createReceipt(actor, entityId, "RETAIL-HISTORY-STOCK", binId, startsOn,
                "Retail B2C opening stock receipt", receiptLines);
        inventory.postReceipt(actor, entityId, receipt);
        DemoOpeningStockPosting.post(actor, entityId, receipt, inventory, accounting, platform);
        return 1;
    }

    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(row -> row.code().equals("DEMO-MAIN"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing."));
        return inventory.bins(actor, entityId).stream()
                .filter(row -> row.warehouseId() == warehouse.id() && row.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing."));
    }

    private long createOrder(Actor actor, long entityId, long priceBookId, PlannedOrder order) {
        return sales.createOrder(actor, entityId, orderReference(order.orderNumber()), order.buyer().account().id(),
                priceBookId, order.orderDate(), order.buyer().shipping().countryCode(),
                List.of(new SalesOrderLineRequest(order.product().sku().id(), order.quantity(), null, null)));
    }

    private void createOpenOrder(Actor actor, long entityId, long priceBookId, PlannedOrder order) {
        long orderId = sales.createOrder(actor, entityId, openOrderReference(order.orderNumber()),
                order.buyer().account().id(), priceBookId, order.orderDate(), order.buyer().shipping().countryCode(),
                List.of(new SalesOrderLineRequest(order.product().sku().id(), order.quantity(), null, null)));
        sales.submitOrder(actor, entityId, orderId);
    }

    private long shipReservation(Actor actor, long entityId, long orderId, long reservationId, PlannedOrder order) {
        int orderNumber = order.orderNumber();
        long wave = fulfillment.createPickWave(actor, entityId, waveReference(orderNumber), orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(actor, entityId, wave);
        fulfillment.recordPick(actor, entityId, wave, 1, order.quantity());
        CrmAddress address = order.buyer().shipping();
        long shipment = fulfillment.createShipment(actor, entityId, shipmentReference(orderNumber), wave,
                order.buyer().account().name(), address.line1(), address.city(), address.postalCode(),
                address.countryCode());
        long parcel = fulfillment.createParcel(actor, entityId, shipment, parcelReference(orderNumber), "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(actor, entityId, shipment, parcel, 1, order.quantity());
        List<ShippingRate> rates = fulfillment.simulateRates(actor, entityId, shipment, rateRequestKey(orderNumber));
        if (rates.isEmpty()) throw new IllegalStateException("Local Fulfillment rate simulator returned no rates.");
        fulfillment.selectRate(actor, entityId, shipment, rates.getFirst().id());
        fulfillment.markPacked(actor, entityId, shipment);
        shipmentPosting.confirmShipmentAndPostCogs(actor, entityId, shipment, order.orderDate());
        fulfillment.dispatchShipment(actor, entityId, shipment);
        return shipment;
    }

    private void mapFinancialAccounts(Actor actor, long entityId) {
        List<AccountingAccount> accounts = accounting.accounts(actor, entityId, true);
        long cash = accountId(accounts, "1000", AccountType.ASSET);
        long receivablesAccount = accounting.createAccount(actor, entityId, "1100", "Trade receivables",
                AccountType.ASSET, null);
        long outputVat = accounting.createAccount(actor, entityId, "2200", "Output VAT payable",
                AccountType.LIABILITY, null);
        long revenue = accounting.createAccount(actor, entityId, "4000", "Sales revenue",
                AccountType.REVENUE, null);
        long cogs = accounting.createAccount(actor, entityId, "5000", "Cost of goods sold",
                AccountType.EXPENSE, null);
        accounting.mapAccount(actor, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(actor, entityId, AccountRole.ACCOUNTS_RECEIVABLE, receivablesAccount);
        accounting.mapAccount(actor, entityId, AccountRole.OUTPUT_VAT, outputVat);
        accounting.mapAccount(actor, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(actor, entityId, AccountRole.COGS, cogs);
    }

    private long accountId(List<AccountingAccount> accounts, String code, AccountType type) {
        return accounts.stream().filter(account -> account.code().equals(code) && account.type() == type)
                .findFirst().orElseThrow(() -> new IllegalStateException("Required opening account " + code + " is missing."))
                .id();
    }

    private Map<Long, BigDecimal> desiredOpenBalances(List<InvoiceRecord> invoices, LocalDate asOf, boolean testOnly) {
        if (testOnly) return Map.of();
        Map<Long, BigDecimal> openBalances = new HashMap<>();
        BigDecimal currentBalance = ZERO;
        for (InvoiceRecord invoice : invoices) {
            if (agingBucket(invoice.dueDate(), asOf) == AgingBucketCode.CURRENT) {
                openBalances.put(invoice.invoiceId(), invoice.grossAmount());
                currentBalance = currentBalance.add(invoice.grossAmount());
            }
        }
        if (currentBalance.signum() <= 0) throw new IllegalStateException("Retail history has no current receivables.");
        BigDecimal overdueTarget = overdueTargetForCurrentBalance(currentBalance);
        BigDecimal bucketTarget = overdueTarget.divide(BigDecimal.valueOf(4), 2, RoundingMode.DOWN);
        Map<AgingBucketCode, BigDecimal> targets = new java.util.EnumMap<>(AgingBucketCode.class);
        targets.put(AgingBucketCode.DAYS_1_30, bucketTarget);
        targets.put(AgingBucketCode.DAYS_31_60, bucketTarget);
        targets.put(AgingBucketCode.DAYS_61_90, bucketTarget);
        targets.put(AgingBucketCode.DAYS_90_PLUS, overdueTarget.subtract(bucketTarget.multiply(BigDecimal.valueOf(3))));
        for (AgingBucketCode bucket : List.of(AgingBucketCode.DAYS_1_30, AgingBucketCode.DAYS_31_60,
                AgingBucketCode.DAYS_61_90, AgingBucketCode.DAYS_90_PLUS)) {
            List<InvoiceRecord> candidates = invoices.stream()
                    .filter(invoice -> agingBucket(invoice.dueDate(), asOf) == bucket)
                    .sorted(Comparator.comparing(InvoiceRecord::grossAmount).thenComparing(InvoiceRecord::invoiceDate)
                            .thenComparingInt(InvoiceRecord::orderNumber)).toList();
            allocateBucket(candidates, targets.getOrDefault(bucket, ZERO), bucket, openBalances);
        }
        return Map.copyOf(openBalances);
    }

    static BigDecimal overdueTargetForCurrentBalance(BigDecimal currentBalance) {
        return currentBalance.multiply(BigDecimal.valueOf(AR_OVERDUE_PERCENT))
                .divide(BigDecimal.valueOf(100 - AR_OVERDUE_PERCENT), 2, RoundingMode.HALF_UP);
    }

    private void allocateBucket(List<InvoiceRecord> invoices, BigDecimal target, AgingBucketCode bucket,
                                Map<Long, BigDecimal> openBalances) {
        if (target.signum() == 0) return;
        BigDecimal remaining = target;
        for (InvoiceRecord invoice : invoices) {
            BigDecimal balance = invoice.grossAmount().min(remaining);
            if (balance.signum() > 0) openBalances.put(invoice.invoiceId(), balance);
            remaining = remaining.subtract(balance);
            if (remaining.signum() == 0) return;
        }
        throw new IllegalStateException("Retail invoices cannot meet the " + bucket + " receivables target.");
    }

    private AgingBucketCode agingBucket(LocalDate dueDate, LocalDate asOf) {
        long overdueDays = ChronoUnit.DAYS.between(dueDate, asOf);
        if (overdueDays <= 0) return AgingBucketCode.CURRENT;
        if (overdueDays <= 30) return AgingBucketCode.DAYS_1_30;
        if (overdueDays <= 60) return AgingBucketCode.DAYS_31_60;
        if (overdueDays <= 90) return AgingBucketCode.DAYS_61_90;
        return AgingBucketCode.DAYS_90_PLUS;
    }

    private int postCustomerPayments(Actor actor, long entityId, List<InvoiceRecord> invoices,
                                     Map<Long, BigDecimal> openBalances, LocalDate endDate, String currency) {
        int paymentCount = 0;
        for (InvoiceRecord invoice : invoices) {
            BigDecimal openBalance = openBalances.getOrDefault(invoice.invoiceId(), ZERO);
            BigDecimal paymentAmount = invoice.grossAmount().subtract(openBalance).setScale(2, RoundingMode.HALF_UP);
            if (paymentAmount.signum() <= 0) continue;
            LocalDate paymentDate = invoice.invoiceDate().plusDays(10);
            if (paymentDate.isAfter(endDate)) paymentDate = endDate;
            long paymentId = receivables.recordPayment(actor, entityId, paymentReference(invoice.orderNumber()),
                    paymentSourceKey(invoice.orderNumber()), invoice.buyer().account().id(), paymentAmount,
                    currency, paymentDate);
            receivables.allocatePayment(actor, entityId, paymentId, invoice.invoiceId(),
                    allocationReference(invoice.orderNumber()), paymentAmount);
            paymentCount++;
        }
        return paymentCount;
    }

    private List<YearMonth> historyMonths(LocalDate startsOn, LocalDate endsOn) {
        List<YearMonth> months = new ArrayList<>();
        YearMonth current = YearMonth.from(startsOn);
        while (!current.atDay(1).isAfter(endsOn)) {
            months.add(current);
            current = current.plusMonths(1);
        }
        return List.copyOf(months);
    }

    private String orderReference(int number) {
        return String.format(Locale.ROOT, "RETAIL-WEB-%05d", number);
    }

    static String openOrderReference(int number) {
        return String.format(Locale.ROOT, "RETAIL-OPEN-%05d", number);
    }

    private String reservationKey(int number) {
        return String.format(Locale.ROOT, "RETAIL-RSV-%05d", number);
    }

    private String waveReference(int number) {
        return String.format(Locale.ROOT, "RETAIL-WAVE-%05d", number);
    }

    private String shipmentReference(int number) {
        return String.format(Locale.ROOT, "RETAIL-SHIP-%05d", number);
    }

    private String parcelReference(int number) {
        return String.format(Locale.ROOT, "RETAIL-PARCEL-%05d", number);
    }

    private String rateRequestKey(int number) {
        return String.format(Locale.ROOT, "RETAIL-RATE-%05d", number);
    }

    private String invoiceReference(int number) {
        return String.format(Locale.ROOT, "DEMO-RETAIL-INV-%05d", number);
    }

    private String invoiceSourceKey(int number) {
        return String.format(Locale.ROOT, "DEMO-RETAIL-INVOICE-%05d", number);
    }

    private String paymentReference(int number) {
        return String.format(Locale.ROOT, "DEMO-RETAIL-PAY-%05d", number);
    }

    private String paymentSourceKey(int number) {
        return String.format(Locale.ROOT, "DEMO-RETAIL-PAYMENT-%05d", number);
    }

    private String allocationReference(int number) {
        return String.format(Locale.ROOT, "DEMO-RETAIL-ALLOC-%05d", number);
    }
}