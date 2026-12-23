// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedRefundRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditNote;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablePaymentAllocation;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesReturnAuthorization;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;

/** Adds deterministic post-shipment customer returns, physical dispositions and linked receivable refunds. */
public final class CustomerReturnHistoryPart implements DemoPart {
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final int PAGE_SIZE = 100;
    private static final int RETAIL_RETURN_BASIS_POINTS = 100;
    private static final int WHOLESALE_RETURN_BASIS_POINTS = 25;

    private record ReturnCandidate(SalesOrder order, SalesOrderLine salesLine, ReceivableInvoice invoice,
                                   ReceivableInvoiceLine invoiceLine, ReceivablePayment payment,
                                   String allocationReference, int orderNumber, LocalDate refundDate) {}

    private record ReturnPlan(List<ReturnCandidate> posted, ReturnCandidate awaitingInspection,
                              int frequentReturnCount) {}

    private record ReturnOutcome(long salesReturnId, long fulfillmentReturnId,
                                 CustomerReturnPostingResult disposition,
                                 ReceivableAllocatedPaymentRefund refund) {}

    private final String entityCode;
    private final String shortCode;
    private final boolean retail;
    private final PlatformService platform;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final InventoryService inventory;
    private final ReceivablesService receivables;
    private final CustomerReturnPostingWorkflowService returnPosting;

    /** Captures the owners needed for one Retail or Wholesale return-history part.
     * @param entityCode stable legal-entity code
     * @param shortCode compact code used in deterministic return references
     * @param retail whether this is the higher-frequency Retail recipe
     * @param platform entity and authorization owner
     * @param sales Sales order and return-authorization owner
     * @param fulfillment physical return-receipt and inspection owner
     * @param inventory owner of the restock destination bin
     * @param receivables invoice-credit and allocated-refund owner
     * @param returnPosting atomic physical disposition and source-cost COGS owner
     */
    public CustomerReturnHistoryPart(String entityCode, String shortCode, boolean retail,
                                     PlatformService platform, SalesService sales,
                                     FulfillmentService fulfillment, InventoryService inventory,
                                     ReceivablesService receivables,
                                     CustomerReturnPostingWorkflowService returnPosting) {
        this.entityCode = entityCode;
        this.shortCode = shortCode;
        this.retail = retail;
        this.platform = platform;
        this.sales = sales;
        this.fulfillment = fulfillment;
        this.inventory = inventory;
        this.receivables = receivables;
        this.returnPosting = returnPosting;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "CUSTOMER-RETURNS-" + shortCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Customer return and credit history for " + entityCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream().filter(row -> row.code().equals(entityCode))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + entityCode));
        List<ReturnCandidate> candidates = returnCandidates(actor, entity, context.endDate());
        ReturnPlan plan = planReturns(candidates, context.random(key()));
        InventoryBin destination = inventory.bins(actor, entity.id()).stream()
                .filter(bin -> bin.code().equals("DEMO-RACK"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Main demo return bin is missing."));

        ReturnOutcome pending = createReturn(actor, entity, destination, plan.awaitingInspection(), null);
        List<ReturnOutcome> frequentReturns = new ArrayList<>();
        int movementCount = 0;
        for (int index = 0; index < plan.posted().size(); index++) {
            ReturnCondition condition = index % 4 == 3 ? ReturnCondition.DAMAGED : ReturnCondition.RESTOCKABLE;
            ReturnOutcome outcome = createReturn(actor, entity, destination, plan.posted().get(index), condition);
            Set<Long> returnMovementIds = new HashSet<>();
            outcome.disposition().lines().forEach(line -> returnMovementIds.add(line.returnMovementId()));
            movementCount += returnMovementIds.size();
            if (index < plan.frequentReturnCount()) frequentReturns.add(outcome);
        }

        if (retail) {
            SalesReturnAuthorization frequentAuthorization = sales.returnAuthorization(
                    actor, entity.id(), frequentReturns.getFirst().salesReturnId());
            SalesOrder frequentOrder = sales.order(actor, entity.id(), frequentAuthorization.orderId());
            context.scenarioSink().accept(new DemoScenario(0, entity.id(),
                    "A customer who returns goods unusually often",
                    frequentOrder.accountName() + " has " + plan.frequentReturnCount()
                            + " posted return credits; other Retail customers each have at most one.",
                    "/sales/returns/" + frequentReturns.getFirst().salesReturnId()));
            context.scenarioSink().accept(new DemoScenario(0, entity.id(),
                    "Recent customer return awaiting inspection",
                    "The latest available Retail shipment has an approved return in Fulfillment quarantine; "
                            + "it has no stock disposition, credit or cash refund.",
                    "/fulfillment/returns/" + pending.fulfillmentReturnId()));
        }

        int salesReturns = plan.posted().size() + 1;
        int postedReturns = plan.posted().size();
        return new DemoCounts(0, 0, 0, 0, 0, 0, movementCount, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                salesReturns, salesReturns, postedReturns, postedReturns, postedReturns, retail ? 2 : 0);
    }

    private List<ReturnCandidate> returnCandidates(Actor actor, LegalEntity entity, LocalDate endDate) {
        String orderPrefix = retail ? "RETAIL-WEB-" : "B2B-" + shortCode + "-";
        List<ReturnCandidate> candidates = new ArrayList<>();
        for (int page = 0; ; page++) {
            var orders = sales.searchOrders(actor, entity.id(), orderPrefix, SalesOrderStatus.FULFILLED,
                    page, PAGE_SIZE);
            for (SalesOrder order : orders.entries()) {
                int orderNumber = orderNumber(order.reference(), orderPrefix);
                if (orderNumber < 1) continue;
                SalesOrderLine shippedLine = order.lines().stream()
                        .filter(line -> line.shippedQuantity().signum() > 0)
                        .findFirst().orElse(null);
                if (shippedLine == null) continue;
                ReceivableInvoice invoice = invoice(actor, entity.id(), invoiceReference(orderNumber), order.id());
                if (invoice == null) continue;
                ReceivableInvoiceLine invoiceLine = invoice.lines().stream()
                        .filter(line -> line.salesOrderLineNumber() != null
                                && line.salesOrderLineNumber() == shippedLine.lineNumber()
                                && line.shipmentId() != null)
                        .findFirst().orElse(null);
                if (invoiceLine == null || invoiceLine.quantity().compareTo(shippedLine.shippedQuantity()) != 0) {
                    continue;
                }
                ReceivablePayment payment = payment(actor, entity.id(), paymentReference(orderNumber));
                if (payment == null || payment.accountId() != order.accountId()
                        || !payment.currency().equals(invoice.currency())) continue;
                String allocationReference = allocationReference(orderNumber);
                List<ReceivablePaymentAllocation> invoiceAllocations = payment.allocations().stream()
                        .filter(allocation -> allocation.invoiceId() == invoice.id()).toList();
                if (invoiceAllocations.size() != 1
                        || invoiceAllocations.getFirst().amount().compareTo(invoiceLine.grossAmount()) < 0) {
                    continue;
                }
                LocalDate refundDate = payment.paymentDate().isAfter(order.orderDate().plusDays(1))
                        ? payment.paymentDate() : order.orderDate().plusDays(1);
                if (refundDate.isAfter(endDate)) continue;
                candidates.add(new ReturnCandidate(order, shippedLine, invoice, invoiceLine, payment,
                        allocationReference, orderNumber, refundDate));
            }
            if (!orders.hasNext()) break;
        }
        candidates.sort(Comparator.comparing((ReturnCandidate candidate) -> candidate.order().orderDate())
                .thenComparingInt(ReturnCandidate::orderNumber));
        return List.copyOf(candidates);
    }

    private ReceivableInvoice invoice(Actor actor, long entityId, String reference, long orderId) {
        return receivables.searchInvoices(actor, entityId, reference, ReceivableInvoiceStatus.POSTED, 0, 10)
                .entries().stream().filter(invoice -> invoice.reference().equals(reference)
                        && invoice.salesOrderId() != null && invoice.salesOrderId() == orderId)
                .findFirst().orElse(null);
    }

    private ReceivablePayment payment(Actor actor, long entityId, String reference) {
        return receivables.searchPayments(actor, entityId, reference, null, 0, 10)
                .entries().stream().filter(payment -> payment.reference().equals(reference))
                .findFirst().orElse(null);
    }

    private ReturnPlan planReturns(List<ReturnCandidate> candidates, SplittableRandom random) {
        int minimum = retail ? 5 : 2;
        if (candidates.size() < minimum) {
            throw new IllegalStateException(entityCode + " has only " + candidates.size()
                    + " fully allocated shipped invoices for return examples; requires " + minimum + ".");
        }
        int basisPoints = retail ? RETAIL_RETURN_BASIS_POINTS : WHOLESALE_RETURN_BASIS_POINTS;
        int desired = Math.max(minimum, (int) Math.round(candidates.size() * basisPoints / 10_000.0));
        int returnCount = Math.min(candidates.size(), desired);
        ReturnCandidate pending = candidates.getLast();
        List<ReturnCandidate> postedSources = candidates.stream()
                .filter(candidate -> candidate.order().id() != pending.order().id()).toList();
        int postedCount = returnCount - 1;
        if (!retail) {
            return new ReturnPlan(randomSample(postedSources, postedCount, random), pending, 0);
        }

        Map<Long, List<ReturnCandidate>> byCustomer = new TreeMap<>();
        for (ReturnCandidate candidate : postedSources) {
            byCustomer.computeIfAbsent(candidate.order().accountId(), ignored -> new ArrayList<>()).add(candidate);
        }
        List<Map.Entry<Long, List<ReturnCandidate>>> frequentCustomers = byCustomer.entrySet().stream()
                .filter(entry -> entry.getValue().size() >= 3).toList();
        if (frequentCustomers.isEmpty()) {
            throw new IllegalStateException("Retail history has no customer with three eligible returns.");
        }
        int desiredFrequentCount = Math.min(postedCount, Math.max(3, (int) Math.round(postedCount * 0.60)));
        Map.Entry<Long, List<ReturnCandidate>> frequentCustomer =
                frequentCustomers.get(random.nextInt(frequentCustomers.size()));
        int frequentCount = Math.min(desiredFrequentCount, frequentCustomer.getValue().size());
        List<ReturnCandidate> frequent = randomSample(frequentCustomer.getValue(), frequentCount, random);
        int otherCount = postedCount - frequent.size();
        Map<Long, List<ReturnCandidate>> otherCustomers = new TreeMap<>();
        for (ReturnCandidate candidate : postedSources) {
            if (candidate.order().accountId() != frequentCustomer.getKey()) {
                otherCustomers.computeIfAbsent(candidate.order().accountId(), ignored -> new ArrayList<>())
                        .add(candidate);
            }
        }
        List<Long> otherAccountIds = randomSample(List.copyOf(otherCustomers.keySet()),
                Math.min(otherCount, otherCustomers.size()), random);
        List<ReturnCandidate> otherReturns = new ArrayList<>();
        for (Long accountId : otherAccountIds) {
            otherReturns.add(randomSample(otherCustomers.get(accountId), 1, random).getFirst());
        }
        List<ReturnCandidate> posted = new ArrayList<>(frequent);
        posted.addAll(otherReturns);
        return new ReturnPlan(List.copyOf(posted), pending, frequent.size());
    }

    private <T> List<T> randomSample(List<T> candidates, int count, SplittableRandom random) {
        if (count < 0 || count > candidates.size()) {
            throw new IllegalStateException("Return plan exceeds available source orders.");
        }
        List<T> remaining = new ArrayList<>(candidates);
        List<T> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            int selectedIndex = random.nextInt(index, remaining.size());
            T selected = remaining.get(selectedIndex);
            remaining.set(selectedIndex, remaining.get(index));
            remaining.set(index, selected);
            result.add(remaining.get(index));
        }
        return List.copyOf(result);
    }

    private ReturnOutcome createReturn(Actor actor, LegalEntity entity, InventoryBin destination,
                                       ReturnCandidate candidate, ReturnCondition condition) {
        int number = candidate.orderNumber();
        String suffix = String.format(Locale.ROOT, "%05d", number);
        String salesReference = "DEMO-RET-SALES-" + shortCode + "-" + suffix;
        String sourceKey = "DEMO-RET-SOURCE-" + shortCode + "-" + suffix;
        String fulfillmentReference = "DEMO-RET-FUL-" + shortCode + "-" + suffix;
        String creditReference = "DEMO-RET-CREDIT-" + shortCode + "-" + suffix;
        String refundReference = "DEMO-RET-REFUND-" + shortCode + "-" + suffix;
        String reason = "Customer return from shipped demo order " + candidate.order().reference();
        BigDecimal quantity = candidate.salesLine().shippedQuantity().compareTo(ONE) > 0
                ? ONE : candidate.salesLine().shippedQuantity();
        long salesReturnId = sales.requestReturn(actor, entity.id(), candidate.order().id(), salesReference,
                sourceKey, reason, List.of(new SalesReturnLineRequest(candidate.salesLine().lineNumber(), quantity)));
        SalesReturnAuthorization authorization = sales.returnAuthorization(actor, entity.id(), salesReturnId);
        if (authorization.status() == SalesReturnStatus.REQUESTED) {
            sales.decideReturn(actor, entity.id(), salesReturnId, true, "Approved deterministic demo return.");
            authorization = sales.returnAuthorization(actor, entity.id(), salesReturnId);
        }
        if (authorization.status() != SalesReturnStatus.APPROVED
                || authorization.orderId() != candidate.order().id()) {
            throw new IllegalStateException("Demo Sales return was not approved for its source order.");
        }
        long fulfillmentReturnId = fulfillment.receiveReturn(actor, entity.id(), fulfillmentReference,
                salesReturnId, List.of(new ReturnLineRequest(candidate.salesLine().lineNumber(), quantity)));
        FulfillmentReturn receipt = fulfillment.returnDocument(actor, entity.id(), fulfillmentReturnId);
        if (!"QUARANTINED".equals(receipt.status())) {
            throw new IllegalStateException("Demo Fulfillment receipt did not enter the expected quarantine state.");
        }
        if (condition == null) return new ReturnOutcome(salesReturnId, fulfillmentReturnId, null, null);

        fulfillment.inspectReturnLine(actor, entity.id(), fulfillmentReturnId, receipt.lines().getFirst().lineNumber(),
                condition, inspectionNotes(condition));
        CustomerReturnPostingResult disposition = returnPosting.postReturnDispositionAndReverseCogs(
                actor, entity.id(), fulfillmentReturnId, destination.id(), candidate.refundDate());
        if (disposition.salesReturnId() != salesReturnId || disposition.fulfillmentReturnId() != fulfillmentReturnId
                || disposition.lines().size() != 1) {
            throw new IllegalStateException("Demo customer-return disposition differs from its received lines.");
        }
        ReceivableAllocatedRefundRequest refundRequest = new ReceivableAllocatedRefundRequest(
                candidate.payment().id(), candidate.invoice().id(), candidate.allocationReference(),
                salesReturnId, fulfillmentReturnId, creditReference, candidate.refundDate(), reason,
                List.of(new ReceivableCreditLineRequest(candidate.invoiceLine().lineNumber(), quantity)));
        ReceivableAllocatedPaymentRefund refund = receivables.refundAllocatedPayment(
                actor, entity.id(), refundReference, refundRequest);
        ReceivableCreditNote credit = receivables.creditNote(actor, entity.id(), refund.creditNoteId());
        if (refund.entityId() != entity.id() || refund.paymentId() != candidate.payment().id()
                || refund.invoiceId() != candidate.invoice().id() || refund.salesReturnId() != salesReturnId
                || refund.fulfillmentReturnId() != fulfillmentReturnId || refund.amount().signum() <= 0
                || !refund.refundDate().equals(candidate.refundDate())
                || credit.status() != ReceivableCreditStatus.POSTED
                || credit.grossAmount().compareTo(refund.amount()) != 0
                || !credit.reference().equals(creditReference)) {
            throw new IllegalStateException("Demo customer-return credit and refund failed source reconciliation.");
        }
        return new ReturnOutcome(salesReturnId, fulfillmentReturnId, disposition, refund);
    }

    private String inspectionNotes(ReturnCondition condition) {
        return condition == ReturnCondition.RESTOCKABLE
                ? "Opened packaging; all parts present and safe to restock."
                : "Customer reported damage; item remains outside on-hand stock.";
    }

    private int orderNumber(String reference, String prefix) {
        if (!reference.startsWith(prefix)) return -1;
        String suffix = reference.substring(prefix.length());
        if (!suffix.matches("[0-9]{5}")) return -1;
        return Integer.parseInt(suffix);
    }

    private String invoiceReference(int orderNumber) {
        return retail ? "DEMO-RETAIL-INV-" + String.format(Locale.ROOT, "%05d", orderNumber)
                : "DEMO-B2B-INV-" + shortCode + "-" + String.format(Locale.ROOT, "%05d", orderNumber);
    }

    private String paymentReference(int orderNumber) {
        return retail ? "DEMO-RETAIL-PAY-" + String.format(Locale.ROOT, "%05d", orderNumber)
                : "DEMO-B2B-PAY-" + shortCode + "-" + String.format(Locale.ROOT, "%05d", orderNumber);
    }

    private String allocationReference(int orderNumber) {
        return retail ? "DEMO-RETAIL-ALLOC-" + String.format(Locale.ROOT, "%05d", orderNumber)
                : "DEMO-B2B-ALLOC-" + shortCode + "-" + String.format(Locale.ROOT, "%05d", orderNumber);
    }
}