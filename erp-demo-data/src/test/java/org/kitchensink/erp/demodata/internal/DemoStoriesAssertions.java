// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;

/** Public-owner assertions for profile-specific supplier, stockout and stopped-paying customer examples. */
final class DemoStoriesAssertions {
    private static final String RETAIL_STORY_PREFIX = "DEMO-OUT-RTL-";
    private static final String WHOLESALE_INVOICE_PREFIX = "DEMO-AR-STOP-WHL-";

    private DemoStoriesAssertions() {}

    /** Verifies the profile's issue stories against their public source APIs and returns deterministic summaries.
     *
     * @param actor authorized demo administrator
     * @param run completed seed manifest
     * @param platform entity directory
     * @param crm customer and credit owner
     * @param inventory physical stock and movement owner
     * @param procurement purchase-order and receipt owner
     * @param sales customer order and reservation owner
     * @param receivables customer invoice and payment owner
     * @return concise evidence for each story
     */
    static List<String> assertAll(Actor actor, DemoRun run, PlatformService platform, CrmService crm,
                                  InventoryService inventory, ProcurementService procurement,
                                  SalesService sales, ReceivablesService receivables) {
        LegalEntity retail = entity(actor, platform, "DEMO-RETAIL");
        LegalEntity wholesale = entity(actor, platform, "DEMO-WHOLESALE");
        List<String> summaries = new ArrayList<>();
        summaries.add(assertRetailSupplyChain(actor, run, retail, inventory, procurement, sales, receivables));
        if (run.profile().testOnly()) {
            assertTrue(invoices(actor, receivables, wholesale.id(), WHOLESALE_INVOICE_PREFIX).isEmpty(),
                    "test-only Tiny excludes the stopped-payer invoices");
            assertTrue(run.scenarios().stream().noneMatch(scenario ->
                    scenario.title().equals("A large customer who has stopped paying")),
                    "test-only Tiny omits the stopped-payer story");
        } else {
            summaries.add(assertWholesaleStoppedPayer(actor, run, wholesale, crm, receivables));
        }
        return List.copyOf(summaries);
    }

    /** Verifies three late receipts, three fulfillments, a final open order and zero available stock. */
    private static String assertRetailSupplyChain(Actor actor, DemoRun run, LegalEntity retail,
                                                   InventoryService inventory, ProcurementService procurement,
                                                   SalesService sales, ReceivablesService receivables) {
        List<PurchaseOrder> purchaseOrders = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = procurement.searchPurchaseOrders(actor, retail.id(), "DEMO-PO-LATE-RTL-",
                    null, page, 100);
            purchaseOrders.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        purchaseOrders.sort(Comparator.comparing(PurchaseOrder::orderDate));
        assertEquals(3, purchaseOrders.size(), "Retail story has three dated replenishment orders");

        List<PurchaseReceipt> receipts = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = procurement.searchReceipts(actor, retail.id(), "DEMO-PO-REC-RTL-LATE-", page, 100);
            receipts.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        assertEquals(3, receipts.size(), "each replenishment order has one physical receipt");
        List<Long> observedDelayDays = new ArrayList<>(3);
        for (PurchaseOrder purchaseOrder : purchaseOrders) {
            assertEquals(1, purchaseOrder.lines().size());
            assertEquals(0, purchaseOrder.lines().getFirst().orderedQuantity().compareTo(BigDecimal.ONE));
            PurchaseReceipt receipt = receipts.stream()
                    .filter(row -> row.purchaseOrderId() == purchaseOrder.id()).findFirst().orElseThrow();
            assertEquals(1, receipt.lines().size());
            assertEquals(0, receipt.lines().getFirst().quantity().compareTo(BigDecimal.ONE));
            long delay = ChronoUnit.DAYS.between(purchaseOrder.orderDate().plusDays(14), receipt.receivedOn());
            observedDelayDays.add(delay);
            assertTrue(!purchaseOrder.orderDate().isBefore(run.historyStartsOn()));
            assertTrue(!receipt.receivedOn().isAfter(run.endDate()));
        }
        assertEquals(List.of(1L, 8L, 15L), observedDelayDays);

        DemoScenario stockout = scenario(run, "A product that repeatedly runs out");
        String sku = stockout.path().substring(stockout.path().lastIndexOf('=') + 1);
        List<SalesOrder> storyOrders = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = sales.searchOrders(actor, retail.id(), RETAIL_STORY_PREFIX, null, page, 100);
            storyOrders.addAll(result.entries());
            if (!result.hasNext()) break;
        }
        assertEquals(4, storyOrders.size());
        assertEquals(3, storyOrders.stream().filter(row -> row.status() == SalesOrderStatus.FULFILLED).count());
        SalesOrder backlog = storyOrders.stream().filter(row -> row.reference().equals("DEMO-OUT-RTL-BACKLOG"))
                .findFirst().orElseThrow();
        assertEquals(SalesOrderStatus.OPEN, backlog.status());
        assertTrue(sales.reservations(actor, retail.id(), backlog.id()).isEmpty());
        assertTrue(storyOrders.stream().filter(row -> row.id() != backlog.id()).allMatch(row ->
                row.status() == SalesOrderStatus.FULFILLED && row.lines().size() == 1
                        && row.lines().getFirst().skuCode().equals(sku)));

        List<InventoryBalance> stockRows = inventory.searchStock(actor, retail.id(), sku, null, null, 0, 100)
                .entries().stream().filter(row -> row.sku().equals(sku)).toList();
        assertTrue(stockRows.stream().anyMatch(row -> row.onHand().signum() == 0 && row.reserved().signum() == 0
                && row.available().signum() == 0 && row.reorderPoint().compareTo(new BigDecimal("2")) == 0),
                "the published stockout SKU ends at zero against its reorder point");
        assertEquals(6, inventory.searchMovements(actor, retail.id(), sku, 0, 100).entries().size(),
                "three posted supplier receipts and three shipment issues form the repeated cycles");

        List<ReceivableInvoice> invoices = invoices(actor, receivables, retail.id(), "DEMO-OUT-RTL-INV-");
        assertEquals(3, invoices.size());
        assertTrue(invoices.stream().allMatch(invoice -> invoice.status() == ReceivableInvoiceStatus.POSTED
                && invoice.sourceType() == ReceivableInvoiceSourceType.SALES && invoice.openBalance().signum() == 0
                && !invoice.invoiceDate().isAfter(run.endDate())));
        var payments = receivables.searchPayments(actor, retail.id(), "DEMO-OUT-RTL-PMT-",
                ReceivablePaymentStatus.ALLOCATED, 0, 100).entries();
        assertEquals(3, payments.size());
        assertTrue(payments.stream().allMatch(payment -> payment.allocatedAmount().compareTo(payment.amount()) == 0));
        return "Retail: receipt delays " + observedDelayDays + " days; " + sku
                + " has three complete replenishment/fulfillment cycles, zero available stock and one open order.";
    }

    /** Verifies six Wholesale invoices, two old allocated payments, four overdue balances and a CRM hold. */
    private static String assertWholesaleStoppedPayer(Actor actor, DemoRun run, LegalEntity wholesale,
                                                       CrmService crm, ReceivablesService receivables) {
        List<ReceivableInvoice> invoices = invoices(actor, receivables, wholesale.id(), WHOLESALE_INVOICE_PREFIX);
        assertEquals(6, invoices.size());
        List<ReceivableInvoice> paidInvoices = invoices.stream()
                .filter(row -> row.reference().contains("-PAID-")).toList();
        List<ReceivableInvoice> overdueInvoices = invoices.stream()
                .filter(row -> row.reference().contains("-OPEN-")).toList();
        assertEquals(2, paidInvoices.size());
        assertEquals(4, overdueInvoices.size());
        assertTrue(invoices.stream().allMatch(invoice -> invoice.status() == ReceivableInvoiceStatus.POSTED
                && invoice.journalId() != null && !invoice.invoiceDate().isBefore(run.historyStartsOn())
                && !invoice.invoiceDate().isAfter(run.endDate())));
        assertTrue(paidInvoices.stream().allMatch(invoice -> invoice.openBalance().signum() == 0));
        assertTrue(overdueInvoices.stream().allMatch(invoice ->
                invoice.openBalance().compareTo(invoice.grossAmount()) == 0));
        assertEquals(List.of(15L, 45L, 75L, 120L), overdueInvoices.stream()
                .map(invoice -> ChronoUnit.DAYS.between(invoice.dueDate(), run.endDate())).sorted().toList());

        long customerId = invoices.getFirst().accountId();
        assertTrue(invoices.stream().allMatch(invoice -> invoice.accountId() == customerId));
        CrmAccount customer = account(actor, crm, wholesale.id(), invoices.getFirst().accountReference());
        assertEquals(customerId, customer.id());
        assertEquals(CreditStatus.ON_HOLD, customer.creditStatus());
        var payments = receivables.searchPayments(actor, wholesale.id(), WHOLESALE_INVOICE_PREFIX + "PMT-",
                ReceivablePaymentStatus.ALLOCATED, 0, 100).entries();
        assertEquals(2, payments.size());
        assertTrue(payments.stream().allMatch(payment -> payment.accountId() == customerId
                && payment.allocatedAmount().compareTo(payment.amount()) == 0
                && payment.paymentDate().isBefore(run.endDate().minusDays(365))));
        DemoScenario scenario = scenario(run, "A large customer who has stopped paying");
        assertTrue(scenario.path().startsWith("/receivables/invoices/"));
        return "Wholesale: two historical payments; four open invoices age 15/45/75/120 days; CRM credit is ON_HOLD.";
    }

    /** Reads one company's invoices matching a literal story-reference prefix. */
    private static List<ReceivableInvoice> invoices(Actor actor, ReceivablesService receivables, long entityId,
                                                     String prefix) {
        List<ReceivableInvoice> invoices = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = receivables.searchInvoices(actor, entityId, prefix, ReceivableInvoiceStatus.POSTED,
                    page, 100);
            invoices.addAll(result.entries());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    /** Finds the customer snapshot named by a story invoice. */
    private static CrmAccount account(Actor actor, CrmService crm, long entityId, String accountReference) {
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, "DEMO-CUST-", page, 100);
            var customer = result.entries().stream().filter(row -> row.reference().equals(accountReference))
                    .findFirst();
            if (customer.isPresent()) return customer.get();
            if (!result.hasNext()) break;
        }
        throw new AssertionError("Story invoice customer was not found: " + accountReference);
    }

    /** Finds one manifest scenario by exact visible title. */
    private static DemoScenario scenario(DemoRun run, String title) {
        return run.scenarios().stream().filter(row -> row.title().equals(title)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing demo story scenario: " + title));
    }

    /** Resolves one seeded legal entity by code. */
    private static LegalEntity entity(Actor actor, PlatformService platform, String code) {
        return platform.legalEntities(actor).stream().filter(row -> row.code().equals(code)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing demo entity: " + code));
    }
}