// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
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
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;

/** Adds dated B2B order, shipment, receivable and payment history for Manufacturing and Wholesale only. */
public final class B2BSalesHistoryPart implements DemoPart {
    private static final int WEEKS_PER_YEAR = 52;
    private static final int OPEN_ORDER_WEEKS = 2;
    private static final int DRAFT_PERCENT = 1;
    private static final int AR_OVERDUE_PERCENT = 20;
    private static final BigDecimal GROSS_MARGIN = new BigDecimal("0.35");
    private static final BigDecimal MANUFACTURING_STOCK_MONTHS = new BigDecimal("2");
    private static final BigDecimal WHOLESALE_STOCK_MONTHS = new BigDecimal("3");
    private static final int B2B_CUSTOMER_POOL = 20;
    private static final int FIRST_B2B_CUSTOMER = 2;
    private static final double[] SEASONAL_WEIGHTS = {0.82, 0.88, 0.98, 1.0, 1.05, 1.1,
            0.96, 0.9, 1.04, 1.1, 1.18, 1.25};
    private static final BigDecimal ONE = BigDecimal.ONE;

    private enum OpenOrderKind { OPEN, PARTIALLY_RESERVED, READY_TO_FULFILL, PARTIALLY_FULFILLED }

    private final int companyIndex;
    private final String companyCode;
    private final String shortCode;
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

    private record PlannedOrder(int orderNumber, LocalDate orderDate, B2BBuyer buyer,
                                TradeSku product, BigDecimal quantity) {}

    private record OpenOrder(int orderNumber, LocalDate orderDate, B2BBuyer buyer,
                             TradeSku product, OpenOrderKind kind, BigDecimal quantity) {}


    private record InvoiceRecord(long invoiceId, int orderNumber, LocalDate invoiceDate, LocalDate dueDate,
                                 BigDecimal grossAmount, B2BBuyer buyer) {}

    private record MonthAllocation(int index, int orders, double fraction) {}

    /**
     * Captures the public owner-module operations required for one B2B company.
     * @param companyIndex business profile allocation index (0 Manufacturing, 1 Wholesale)
     * @param companyCode stable demo-entity code
     * @param shortCode compact entity code for bounded source references
     * @param platform entity and fiscal-period owner
     * @param crm customer and credit-status owner
     * @param catalog product identity owner
     * @param pricing active trade-book and unit-price owner
     * @param inventory physical stock receipt and availability owner
     * @param sales order and reservation owner
     * @param fulfillment pick, pack and shipment owner
     * @param shipmentPosting atomic shipment confirmation and cost posting workflow
     * @param receivables invoice, payment and aging owner
     * @param accounting chart and journal owner
     */
    public B2BSalesHistoryPart(int companyIndex, String companyCode, String shortCode,
                               PlatformService platform, CrmService crm, CatalogService catalog,
                               PricingService pricing, InventoryService inventory, SalesService sales,
                               FulfillmentService fulfillment, ShipmentPostingWorkflowService shipmentPosting,
                               ReceivablesService receivables,
                               AccountingService accounting) {
        this.companyIndex = companyIndex;
        this.companyCode = companyCode;
        this.shortCode = shortCode;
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
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "B2B-HISTORY-" + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "B2B Sales and Receivables history for " + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream().filter(row -> row.code().equals(companyCode))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + companyCode));
        List<B2BBuyer> buyers = b2bBuyers(actor, entity.id());
        buyers.forEach(buyer -> crm.setCreditStatus(actor, entity.id(), buyer.account().id(), CreditStatus.APPROVED));
        PricingPriceBook book = tradeBook(actor, entity.id());
        List<TradeSku> products = tradeSkus(actor, entity.id(), book.id());
        InventoryBin bin = mainBin(actor, entity.id());
        mapFinancialAccounts(actor, entity.id());

        int targetOrders = orderTarget(context.profile().targets().salesOrders());
        int newOrders = targetOrders - 2;
        int openOrderCount = openOrderCount(targetOrders);
        int draftCount = Math.max(1, (int) Math.round(newOrders * DRAFT_PERCENT / 100.0));
        int completedCount = newOrders - openOrderCount - draftCount;
        if (completedCount < 1) throw new IllegalStateException("B2B target has no completed orders for " + companyCode);
        List<YearMonth> months = historyMonths(context.historyStartsOn(), context.endDate());
        SplittableRandom random = context.random(key() + ":sales-history");
        List<PlannedOrder> completedOrders = planCompletedOrders(completedCount, months,
                context.historyStartsOn(), context.endDate(), buyers, products, random);
        List<OpenOrder> openOrders = planOpenOrders(openOrderCount, completedCount + 1, context.endDate(),
                buyers, products, random);
        List<PlannedOrder> draftOrders = planDraftOrders(draftCount, completedCount + openOrderCount + 1,
                context.endDate(), buyers, products, random);
        List<StockItemRequest> stockLines = openingStock(actor, entity.id(), bin.id(), products,
                completedOrders, openOrders, months.size());
        int openingStockJournals = postOpeningStock(actor, entity.id(), bin.id(), stockLines,
                context.historyStartsOn());
        int movementCount = openingStockJournals;

        List<InvoiceRecord> invoices = new ArrayList<>(completedOrders.size());
        for (PlannedOrder order : completedOrders) {
            long orderId = createOrder(actor, entity.id(), book.id(), order.buyer(), order.product(),
                    order.orderNumber(), order.quantity(), order.orderDate());
            sales.submitOrder(actor, entity.id(), orderId);
            long reservationId = sales.reserveLine(actor, entity.id(), orderId, 1,
                    reservationKey(order.orderNumber()), order.quantity(), order.orderDate(), null, null);
            long shipmentId = shipReservation(actor, entity.id(), orderId, reservationId, order.buyer(),
                    order.orderNumber(), order.quantity(), order.orderDate());
            movementCount++;

            long invoiceId = receivables.createSalesInvoice(actor, entity.id(), invoiceReference(order.orderNumber()),
                    invoiceSourceKey(order.orderNumber()), orderId, order.orderDate(),
                    List.of(new ReceivableInvoiceLineRequest(1, order.quantity(), shipmentId)));
            receivables.postInvoice(actor, entity.id(), invoiceId);
            ReceivableInvoice invoice = receivables.invoice(actor, entity.id(), invoiceId);
            invoices.add(new InvoiceRecord(invoiceId, order.orderNumber(), order.orderDate(), invoice.dueDate(),
                    invoice.grossAmount(), order.buyer()));
        }

        for (OpenOrder order : openOrders) {
            createOpenOrder(actor, entity.id(), book.id(), order);
            if (order.kind() == OpenOrderKind.PARTIALLY_FULFILLED) movementCount++;
        }
        for (PlannedOrder order : draftOrders) {
            createOrder(actor, entity.id(), book.id(), order.buyer(), order.product(),
                    order.orderNumber(), order.quantity(), order.orderDate());
        }

        int latePayerCustomerNumber = companyIndex == 1 ? buyers.getFirst().customerNumber() : -1;
        Map<Long, BigDecimal> openBalances = desiredOpenBalances(invoices, context.endDate(), context.profile().testOnly(),
                latePayerCustomerNumber);
        int paymentCount = postCustomerPayments(actor, entity.id(), invoices, openBalances, context.endDate());
        if (companyIndex == 1 && invoices.stream().anyMatch(invoice ->
                invoice.buyer().customerNumber() == latePayerCustomerNumber
                        && openBalances.getOrDefault(invoice.invoiceId(), BigDecimal.ZERO).signum() > 0)) {
            crm.setCreditStatus(actor, entity.id(), buyers.getFirst().account().id(), CreditStatus.ON_HOLD);
        }
        return new DemoCounts(0, 0, 0, 0, 0, 0, movementCount, 0,
                newOrders, invoices.size(), paymentCount, openingStockJournals);
    }

    private List<B2BBuyer> b2bBuyers(Actor actor, long entityId) {
        List<B2BBuyer> buyers = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = crm.searchAccounts(actor, entityId, "DEMO-CUST-", pageNumber, 100);
            for (CrmAccount account : page.entries()) {
                int customerNumber = customerNumber(account.customerIdentifier());
                if (customerNumber < FIRST_B2B_CUSTOMER || customerNumber >= FIRST_B2B_CUSTOMER + B2B_CUSTOMER_POOL) {
                    continue;
                }
                List<CrmAddress> addresses = crm.addresses(actor, entityId, account.id());
                CrmAddress fallback = addresses.stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("B2B customer address is missing for " + companyCode));
                CrmAddress billingAddress = addresses.stream().filter(address -> address.type() == AddressType.BILLING)
                        .findFirst().orElse(fallback);
                CrmAddress shippingAddress = addresses.stream().filter(address -> address.type() == AddressType.SHIPPING)
                        .findFirst().orElse(billingAddress);
                buyers.add(new B2BBuyer(customerNumber, account, billingAddress, shippingAddress));
            }
            if (buyers.size() >= B2B_CUSTOMER_POOL || !page.hasNext()) break;
        }
        buyers.sort(Comparator.comparingInt(B2BBuyer::customerNumber));
        if (buyers.size() < 3) throw new IllegalStateException("B2B history requires three established customer accounts.");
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

    private PricingPriceBook tradeBook(Actor actor, long entityId) {
        return pricing.searchPriceBooks(actor, entityId, "DEMO-TRADE", PricingChannel.WHOLESALE,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(book -> book.code().equals("DEMO-TRADE"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Active trade book is missing for " + companyCode));
    }

    private List<TradeSku> tradeSkus(Actor actor, long entityId, long priceBookId) {
        List<TradeSku> products = new ArrayList<>();
        for (PricingBookItem item : pricing.bookItems(actor, entityId, priceBookId)) {
            CatalogSku sku = catalog.sku(actor, entityId, item.skuId());
            if (sku.sku().compareTo("DEMO-SKU-00021") >= 0 && sku.unitCode().equals("EA")
                    && sku.lifecycle() == CatalogLifecycle.ACTIVE && sku.trackingPolicy() == TrackingPolicy.BULK) {
                BigDecimal unitCost = item.unitPrice().multiply(ONE.subtract(GROSS_MARGIN))
                        .setScale(2, RoundingMode.HALF_UP);
                products.add(new TradeSku(sku.id(), sku.sku(), sku.unitCode(), item.unitPrice(), unitCost));
                if (products.size() == 12) break;
            }
        }
        if (products.isEmpty()) throw new IllegalStateException("B2B history requires a published active bulk SKU.");
        return List.copyOf(products);
    }

    private int orderTarget(int totalOrders) {
        return (int) Math.round(totalOrders * (companyIndex == 0 ? 0.15 : 0.40));
    }

    private int openOrderCount(int targetOrders) {
        int totalOpen = (int) Math.ceil((double) targetOrders * OPEN_ORDER_WEEKS / (WEEKS_PER_YEAR * 2.0));
        return Math.max(0, totalOpen - 1);
    }

    private List<PlannedOrder> planCompletedOrders(int count, List<YearMonth> months,
                                                   LocalDate startsOn, LocalDate endsOn,
                                                   List<B2BBuyer> buyers, List<TradeSku> products,
                                                   SplittableRandom random) {
        int[] monthlyCounts = allocateMonthlyOrders(count, months);
        List<PlannedOrder> planned = new ArrayList<>(count);
        int orderNumber = 1;
        int latePayerMonth = Math.max(0, months.size() - 12);
        for (int monthIndex = 0; monthIndex < months.size(); monthIndex++) {
            int monthOrders = monthlyCounts[monthIndex];
            if (monthOrders == 0) continue;
            List<LocalDate> workdays = workingDays(months.get(monthIndex), startsOn, endsOn);
            int offset = random.nextInt(workdays.size());
            for (int orderInMonth = 0; orderInMonth < monthOrders; orderInMonth++) {
                int dayIndex = (offset + (int) ((long) orderInMonth * workdays.size() / monthOrders))
                        % workdays.size();
                B2BBuyer buyer = companyIndex == 1 && monthIndex == latePayerMonth && orderInMonth == 0
                        ? buyers.getFirst() : chooseBuyer(buyers, random);
                BigDecimal quantity = companyIndex == 1 && buyer.customerNumber() == FIRST_B2B_CUSTOMER
                        && monthIndex == latePayerMonth && orderInMonth == 0 ? new BigDecimal("5") : orderQuantity(random);
                planned.add(new PlannedOrder(orderNumber++, workdays.get(dayIndex), buyer,
                        chooseProduct(products, random), quantity));
            }
        }
        if (planned.size() != count) throw new IllegalStateException("Monthly Sales allocations lost order volume.");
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
            remainders.add(new MonthAllocation(month, allocations[month], exact - allocations[month]));
        }
        remainders.sort(Comparator.comparingDouble(MonthAllocation::fraction).reversed()
                .thenComparingInt(MonthAllocation::index));
        for (int remainder = 0; remainder < total - assigned; remainder++) {
            allocations[remainders.get(remainder).index()]++;
        }
        return allocations;
    }

    private List<LocalDate> workingDays(YearMonth month, LocalDate startsOn, LocalDate endsOn) {
        LocalDate first = month.atDay(1).isBefore(startsOn) ? startsOn : month.atDay(1);
        LocalDate last = month.atEndOfMonth().isAfter(endsOn) ? endsOn : month.atEndOfMonth();
        List<LocalDate> workdays = new ArrayList<>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            if (day.getDayOfWeek().getValue() <= 5) workdays.add(day);
        }
        if (!workdays.isEmpty()) return workdays;
        for (LocalDate day = first.minusDays(1); !day.isBefore(startsOn); day = day.minusDays(1)) {
            if (day.getDayOfWeek().getValue() <= 5) return List.of(day);
        }
        throw new IllegalArgumentException("History range has no working day for " + month);
    }

    private List<OpenOrder> planOpenOrders(int count, int firstNumber, LocalDate endDate,
                                           List<B2BBuyer> buyers, List<TradeSku> products,
                                           SplittableRandom random) {
        List<OpenOrder> orders = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            OpenOrderKind kind = count >= 4 ? switch (index) {
                case 0 -> OpenOrderKind.OPEN;
                case 1 -> OpenOrderKind.PARTIALLY_RESERVED;
                case 2 -> OpenOrderKind.READY_TO_FULFILL;
                case 3 -> OpenOrderKind.PARTIALLY_FULFILLED;
                default -> OpenOrderKind.OPEN;
            } : OpenOrderKind.OPEN;
            BigDecimal quantity = switch (kind) {
                case PARTIALLY_RESERVED, PARTIALLY_FULFILLED -> new BigDecimal("2");
                default -> ONE;
            };
            orders.add(new OpenOrder(firstNumber + index, recentWorkingDay(endDate, index),
                    chooseBuyer(buyers, random), chooseProduct(products, random), kind, quantity));
        }
        return List.copyOf(orders);
    }

    private List<PlannedOrder> planDraftOrders(int count, int firstNumber, LocalDate endDate,
                                               List<B2BBuyer> buyers, List<TradeSku> products,
                                               SplittableRandom random) {
        List<PlannedOrder> drafts = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            drafts.add(new PlannedOrder(firstNumber + index, recentWorkingDay(endDate, index),
                    chooseBuyer(buyers, random), chooseProduct(products, random), orderQuantity(random)));
        }
        return List.copyOf(drafts);
    }

    private LocalDate recentWorkingDay(LocalDate endDate, int offset) {
        LocalDate date = endDate;
        int workdays = 0;
        while (workdays < offset) {
            date = date.minusDays(1);
            if (date.getDayOfWeek().getValue() <= 5) workdays++;
        }
        while (date.getDayOfWeek().getValue() > 5) date = date.minusDays(1);
        return date;
    }

    private B2BBuyer chooseBuyer(List<B2BBuyer> buyers, SplittableRandom random) {
        if (buyers.size() <= 3) return buyers.get(random.nextInt(buyers.size()));
        int choice = random.nextInt(100);
        if (choice < 50) return buyers.get(0);
        if (choice < 75) return buyers.get(1);
        if (choice < 85) return buyers.get(2);
        return buyers.get(3 + random.nextInt(buyers.size() - 3));
    }

    private TradeSku chooseProduct(List<TradeSku> products, SplittableRandom random) {
        if (products.size() <= 6) return products.get(random.nextInt(products.size()));
        int choice = random.nextInt(100);
        if (choice < 60) return products.get(random.nextInt(3));
        if (choice < 85) return products.get(3 + random.nextInt(3));
        return products.get(6 + random.nextInt(products.size() - 6));
    }

    private BigDecimal orderQuantity(SplittableRandom random) {
        int choice = random.nextInt(100);
        if (companyIndex == 1 && choice < 12) return new BigDecimal(5 + random.nextInt(4));
        if (choice < 30) return new BigDecimal("2");
        return ONE;
    }

    private Map<Long, BigDecimal> desiredOpenBalances(List<InvoiceRecord> invoices, LocalDate asOf,
                                                      boolean testOnly, int latePayerCustomerNumber) {
        if (testOnly) return Map.of();
        Map<Long, BigDecimal> openBalances = new HashMap<>();
        BigDecimal currentBalance = BigDecimal.ZERO;
        for (InvoiceRecord invoice : invoices) {
            if (agingBucket(invoice.dueDate(), asOf) == AgingBucketCode.CURRENT) {
                openBalances.put(invoice.invoiceId(), invoice.grossAmount());
                currentBalance = currentBalance.add(invoice.grossAmount());
            }
        }
        if (currentBalance.signum() <= 0) throw new IllegalStateException("B2B history has no current receivables.");
        BigDecimal overdueTarget = currentBalance.multiply(BigDecimal.valueOf(AR_OVERDUE_PERCENT))
                .divide(BigDecimal.valueOf(100 - AR_OVERDUE_PERCENT), 2, RoundingMode.HALF_UP);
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
                    .sorted(invoiceOrder(bucket, latePayerCustomerNumber)).toList();
            allocateBucket(candidates, targets.getOrDefault(bucket, BigDecimal.ZERO), bucket, openBalances);
        }
        return Map.copyOf(openBalances);
    }

    private int postCustomerPayments(Actor actor, long entityId, List<InvoiceRecord> invoices,
                                     Map<Long, BigDecimal> openBalances, LocalDate endDate) {
        int paymentCount = 0;
        for (InvoiceRecord invoice : invoices) {
            BigDecimal openBalance = openBalances.getOrDefault(invoice.invoiceId(), BigDecimal.ZERO);
            BigDecimal paymentAmount = invoice.grossAmount().subtract(openBalance).setScale(2, RoundingMode.HALF_UP);
            if (paymentAmount.signum() <= 0) continue;
            LocalDate paymentDate = invoice.invoiceDate().plusDays(10);
            if (paymentDate.isAfter(endDate)) paymentDate = endDate;
            while (paymentDate.getDayOfWeek().getValue() > 5 && paymentDate.isAfter(invoice.invoiceDate())) {
                paymentDate = paymentDate.minusDays(1);
            }
            long paymentId = receivables.recordPayment(actor, entityId, paymentReference(invoice.orderNumber()),
                    paymentSourceKey(invoice.orderNumber()), invoice.buyer().account().id(), paymentAmount,
                    platform.legalEntity(actor, entityId).currency(), paymentDate);
            receivables.allocatePayment(actor, entityId, paymentId, invoice.invoiceId(),
                    allocationReference(invoice.orderNumber()), paymentAmount);
            paymentCount++;
        }
        return paymentCount;
    }

    private Comparator<InvoiceRecord> invoiceOrder(AgingBucketCode bucket, int latePayerCustomerNumber) {
        if (bucket == AgingBucketCode.DAYS_90_PLUS && latePayerCustomerNumber > 0) {
            return Comparator.comparingInt((InvoiceRecord invoice) ->
                    invoice.buyer().customerNumber() == latePayerCustomerNumber ? 0 : 1)
                    .thenComparing(InvoiceRecord::invoiceDate).thenComparing(InvoiceRecord::orderNumber);
        }
        return Comparator.comparing(InvoiceRecord::grossAmount).thenComparing(InvoiceRecord::invoiceDate)
                .thenComparing(InvoiceRecord::orderNumber);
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
        throw new IllegalStateException("B2B invoices cannot meet the " + bucket + " receivables target.");
    }

    private AgingBucketCode agingBucket(LocalDate dueDate, LocalDate asOf) {
        long overdueDays = ChronoUnit.DAYS.between(dueDate, asOf);
        if (overdueDays <= 0) return AgingBucketCode.CURRENT;
        if (overdueDays <= 30) return AgingBucketCode.DAYS_1_30;
        if (overdueDays <= 60) return AgingBucketCode.DAYS_31_60;
        if (overdueDays <= 90) return AgingBucketCode.DAYS_61_90;
        return AgingBucketCode.DAYS_90_PLUS;
    }


    private InventoryBin mainBin(Actor actor, long entityId) {
        InventoryWarehouse warehouse = inventory.warehouses(actor, entityId).stream()
                .filter(row -> row.code().equals("DEMO-MAIN"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo warehouse is missing."));
        return inventory.bins(actor, entityId).stream()
                .filter(row -> row.warehouseId() == warehouse.id() && row.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo bin is missing."));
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

    private List<StockItemRequest> openingStock(Actor actor, long entityId, long binId, List<TradeSku> products,
                                               List<PlannedOrder> completedOrders, List<OpenOrder> openOrders,
                                               int monthCount) {
        Map<Long, BigDecimal> shipped = new HashMap<>();
        Map<Long, BigDecimal> reservations = new HashMap<>();
        for (PlannedOrder order : completedOrders) {
            shipped.merge(order.product().id(), order.quantity(), BigDecimal::add);
        }
        for (OpenOrder order : openOrders) {
            BigDecimal shippedQuantity = shipmentQuantity(order);
            BigDecimal remainingReservation = reservedQuantity(order).subtract(shippedQuantity);
            if (shippedQuantity.signum() > 0) shipped.merge(order.product().id(), shippedQuantity, BigDecimal::add);
            if (remainingReservation.signum() > 0) {
                reservations.merge(order.product().id(), remainingReservation, BigDecimal::add);
            }
        }

        List<StockItemRequest> receiptLines = new ArrayList<>();
        BigDecimal stockMonths = companyIndex == 0 ? MANUFACTURING_STOCK_MONTHS : WHOLESALE_STOCK_MONTHS;
        for (TradeSku product : products) {
            BigDecimal shippedQuantity = shipped.getOrDefault(product.id(), BigDecimal.ZERO);
            BigDecimal targetStock = shippedQuantity.signum() == 0 ? BigDecimal.ZERO
                    : shippedQuantity.multiply(stockMonths)
                    .divide(BigDecimal.valueOf(monthCount), 0, RoundingMode.CEILING);
            BigDecimal required = shippedQuantity.add(reservations.getOrDefault(product.id(), BigDecimal.ZERO))
                    .add(targetStock);
            BigDecimal requiredReceipt = required.subtract(currentAvailable(actor, entityId, binId, product));
            if (requiredReceipt.signum() > 0) {
                receiptLines.add(new StockItemRequest(product.id(), requiredReceipt, product.unitCode(),
                        product.unitCost(), null, null, List.of(), "B2B history stock for planned demand"));
            }
        }
        return List.copyOf(receiptLines);
    }

    private BigDecimal currentAvailable(Actor actor, long entityId, long binId, TradeSku product) {
        BigDecimal available = BigDecimal.ZERO;
        for (int page = 0; ; page++) {
            var balances = inventory.searchStock(actor, entityId, product.sku(), null, binId, page, 100);
            available = available.add(balances.entries().stream()
                    .filter(balance -> balance.skuId() == product.id() && balance.binId() == binId)
                    .map(org.kitchensink.erp.inventory.api.InventoryBalance::available)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            if (!balances.hasNext()) return available;
        }
    }

    private int postOpeningStock(Actor actor, long entityId, long binId,
                                 List<StockItemRequest> receiptLines, LocalDate startsOn) {
        if (receiptLines.isEmpty()) return 0;
        long receipt = inventory.createReceipt(actor, entityId, "B2B-REC-" + shortCode(), binId, startsOn,
                "B2B demo opening stock receipt", receiptLines);
        inventory.postReceipt(actor, entityId, receipt);
        DemoOpeningStockPosting.post(actor, entityId, receipt, inventory, accounting, platform);
        return 1;
    }

    private long createOrder(Actor actor, long entityId, long priceBookId, B2BBuyer customer, TradeSku sku,
                             int orderNumber, BigDecimal quantity, LocalDate orderDate) {
        String reference = orderReference(orderNumber);
        return sales.createOrder(actor, entityId, reference, customer.account().id(), priceBookId, orderDate,
                customer.billing().countryCode(),
                List.of(new SalesOrderLineRequest(sku.id(), quantity, null, null)));
    }

    private void createOpenOrder(Actor actor, long entityId, long bookId, OpenOrder order) {
        long orderId = createOrder(actor, entityId, bookId, order.buyer(), order.product(), order.orderNumber(),
                order.quantity(), order.orderDate());
        sales.submitOrder(actor, entityId, orderId);
        BigDecimal reserveQuantity = reservedQuantity(order);
        if (reserveQuantity.signum() == 0) return;
        long reservation = sales.reserveLine(actor, entityId, orderId, 1, reservationKey(order.orderNumber()),
                reserveQuantity, order.orderDate(), null, null);
        BigDecimal shipmentQuantity = shipmentQuantity(order);
        if (shipmentQuantity.signum() > 0) {
            shipReservation(actor, entityId, orderId, reservation, order.buyer(), order.orderNumber(),
                    shipmentQuantity, order.orderDate());
        }
    }

    private BigDecimal reservedQuantity(OpenOrder order) {
        return switch (order.kind()) {
            case OPEN -> BigDecimal.ZERO;
            case PARTIALLY_RESERVED, READY_TO_FULFILL -> ONE;
            case PARTIALLY_FULFILLED -> ONE;
        };
    }

    private BigDecimal shipmentQuantity(OpenOrder order) {
        return order.kind() == OpenOrderKind.PARTIALLY_FULFILLED ? ONE : BigDecimal.ZERO;
    }

    private long shipReservation(Actor actor, long entityId, long orderId, long reservationId,
                                 B2BBuyer customer, int orderNumber, BigDecimal quantity, LocalDate shippedOn) {
        long wave = fulfillment.createPickWave(actor, entityId, waveReference(orderNumber), orderId,
                List.of(reservationId));
        fulfillment.releasePickWave(actor, entityId, wave);
        fulfillment.recordPick(actor, entityId, wave, 1, quantity);
        long shipment = fulfillment.createShipment(actor, entityId, shipmentReference(orderNumber), wave,
                customer.account().name(), customer.shipping().line1(), customer.shipping().city(),
                customer.shipping().postalCode(), customer.shipping().countryCode());
        long parcel = fulfillment.createParcel(actor, entityId, shipment, parcelReference(orderNumber), "Carton",
                BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(actor, entityId, shipment, parcel, 1, quantity);
        List<ShippingRate> rates = fulfillment.simulateRates(actor, entityId, shipment, rateRequestKey(orderNumber));
        if (rates.isEmpty()) throw new IllegalStateException("Local Fulfillment rate simulator returned no rates.");
        fulfillment.selectRate(actor, entityId, shipment, rates.getFirst().id());
        fulfillment.markPacked(actor, entityId, shipment);
        shipmentPosting.confirmShipmentAndPostCogs(actor, entityId, shipment, shippedOn);
        fulfillment.dispatchShipment(actor, entityId, shipment);
        return shipment;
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

    private LocalDate dateForMonth(YearMonth month, LocalDate startsOn, LocalDate endsOn) {
        LocalDate date = month.atDay(10);
        if (date.isBefore(startsOn)) date = startsOn;
        if (date.isAfter(endsOn)) date = endsOn;
        return date;
    }

    private String shortCode() {
        return shortCode;
    }

    private String orderReference(int number) {
        return String.format(Locale.ROOT, "B2B-%s-%05d", shortCode(), number);
    }

    private String reservationKey(int number) {
        return String.format(Locale.ROOT, "B2BR-%s-%05d", shortCode(), number);
    }

    private String waveReference(int number) {
        return String.format(Locale.ROOT, "B2BW-%s-%05d", shortCode(), number);
    }

    private String shipmentReference(int number) {
        return String.format(Locale.ROOT, "B2BS-%s-%05d", shortCode(), number);
    }

    private String parcelReference(int number) {
        return String.format(Locale.ROOT, "B2BP-%s-%05d", shortCode(), number);
    }

    private String rateRequestKey(int number) {
        return String.format(Locale.ROOT, "B2BRATE-%s-%05d", shortCode(), number);
    }

    private String invoiceReference(int number) {
        return String.format(Locale.ROOT, "DEMO-B2B-INV-%s-%05d", shortCode(), number);
    }

    private String invoiceSourceKey(int number) {
        return String.format(Locale.ROOT, "DEMO-B2B-INVOICE-%s-%05d", shortCode(), number);
    }

    private String paymentReference(int number) {
        return String.format(Locale.ROOT, "DEMO-B2B-PAY-%s-%05d", shortCode(), number);
    }

    private String paymentSourceKey(int number) {
        return String.format(Locale.ROOT, "DEMO-B2B-PAYMENT-%s-%05d", shortCode(), number);
    }

    private String allocationReference(int number) {
        return String.format(Locale.ROOT, "DEMO-B2B-ALLOC-%s-%05d", shortCode(), number);
    }

    private record B2BBuyer(int customerNumber, CrmAccount account, CrmAddress billing, CrmAddress shipping) {}

    private record TradeSku(long id, String sku, String unitCode, BigDecimal unitPrice, BigDecimal unitCost) {}
}