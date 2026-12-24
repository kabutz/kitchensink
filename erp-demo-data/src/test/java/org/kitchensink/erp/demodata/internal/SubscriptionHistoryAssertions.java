// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablePaymentAllocation;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionUsage;
import org.kitchensink.erp.subscriptions.api.SubscriptionContract;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;

/** Independently checks subscription contracts, usage, catch-up previews and posted invoice lineage. */
final class SubscriptionHistoryAssertions {
    private static final int PAGE_SIZE = 100;

    private record PreviewAtEntity(long entityId, SubscriptionBillingPreview preview) {}

    private SubscriptionHistoryAssertions() {}

    /** Verifies target counts and all public source/result evidence for each demo company.
     * @param actor registered administrator
     * @param run completed demo manifest
     * @param platform entity owner
     * @param subscriptions plan, contract, usage and preview owner
     * @param billing persisted Workflow result owner
     * @param accounting ledger owner
     * @param currentBoundary whether this load's end date is the configured current date
     * @return deterministic contract/preview/invoice summaries
     */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
            SubscriptionService subscriptions, SubscriptionBillingWorkflowService billing,
            ReceivablesService receivables, AccountingService accounting, boolean currentBoundary) {
        List<String> summaries = new ArrayList<>();
        List<PreviewAtEntity> allPreviews = new ArrayList<>();
        Map<Long, ReceivablePaymentAllocation> subscriptionAllocations = new HashMap<>();
        long totalContracts = 0;
        long totalInvoices = 0;
        long totalPayments = 0;
        for (LegalEntity entity : platform.legalEntities(actor).stream().filter(row -> row.code().startsWith("DEMO-"))
                .sorted(Comparator.comparing(LegalEntity::code)).toList()) {
            int companyIndex = companyIndex(entity.code());
            int expectedContracts = DemoTargets.share(run.profile().targets().subscriptions(), companyIndex);
            List<SubscriptionContract> contracts = contracts(actor, subscriptions, entity.id());
            assertEquals(expectedContracts, contracts.size(), entity.code() + " subscription contract count");
            totalContracts += contracts.size();
            var plans = subscriptions.searchPlans(actor, entity.id(), "DEMO-SUB-", 0, 10);
            assertEquals(3, plans.entries().size(), entity.code() + " subscription plans: " + plans.entries());
            long meteredPlanId = plans.entries().stream().filter(plan -> plan.code().equals("DEMO-SUB-METERED"))
                    .findFirst().orElseThrow().id();
            long premiumPlanId = plans.entries().stream().filter(plan -> plan.code().equals("DEMO-SUB-PLUS"))
                    .findFirst().orElseThrow().id();
            List<SubscriptionBillingPreview> entityPreviews = billingPreviews(actor, subscriptions, entity.id());
            entityPreviews.forEach(preview -> allPreviews.add(new PreviewAtEntity(entity.id(), preview)));
            List<ReceivablePayment> entityPayments = subscriptionPayments(actor, receivables, entity.id());
            totalPayments += entityPayments.size();
            for (ReceivablePayment payment : entityPayments) {
                assertTrue(payment.reference().startsWith("DEMO-SUB-PAY-"), payment.reference());
                assertEquals(entity.id(), payment.entityId(), payment.reference());
                assertEquals(entity.currency(), payment.currency(), payment.reference());
                assertEquals(ReceivablePaymentStatus.ALLOCATED, payment.status(), payment.reference());
                assertEquals(0, payment.refundedAmount().signum(), payment.reference() + " has no refund");
                assertEquals(0, payment.remainingAmount().signum(), payment.reference() + " is fully allocated");
                assertEquals(payment.amount(), payment.allocatedAmount(), payment.reference());
                assertTrue(payment.paymentDate().isAfter(run.historyStartsOn())
                        && !payment.paymentDate().isAfter(run.endDate()), payment.reference());
                assertEquals(1, payment.allocations().size(), payment.reference() + " allocation count");
                for (ReceivablePaymentAllocation allocation : payment.allocations()) {
                    assertEquals(payment.id(), allocation.paymentId(), payment.reference());
                    assertTrue(subscriptionAllocations.putIfAbsent(allocation.invoiceId(), allocation) == null,
                            payment.reference() + " allocates a Subscription invoice once");
                }
            }

            boolean hasMeteredUsage = false;
            for (SubscriptionContract contract : contracts) {
                assertTrue(!contract.startsOn().isBefore(run.historyStartsOn())
                                && !contract.startsOn().isAfter(run.endDate()),
                        contract.reference() + " contract start is inside the history window");
                assertEquals(entity.currency(), contract.currency(), contract.reference());
                var rateHistory = subscriptions.rateHistory(actor, entity.id(), contract.id());
                assertFalse(rateHistory.isEmpty(), contract.reference() + " immutable rate snapshots");
                assertEquals(contract.planId(), rateHistory.getFirst().planId(),
                        contract.reference() + " original plan snapshot");
                if (rateHistory.stream().anyMatch(rate -> rate.planId() == meteredPlanId)) {
                    List<SubscriptionUsage> readings = subscriptions.usage(actor, entity.id(), contract.id(),
                            contract.startsOn());
                    assertEquals(1, readings.size(), contract.reference() + " recorded usage reading");
                    assertEquals(new java.math.BigDecimal("12.500000"), readings.getFirst().quantity(),
                            contract.reference() + " deterministic usage quantity");
                    List<SubscriptionBillingPreview> meteredPreviews = entityPreviews.stream()
                            .filter(preview -> preview.contractId() == contract.id()
                                    && preview.periodStart().equals(contract.startsOn())
                                    && preview.usageUnits().signum() > 0).toList();
                    assertTrue(meteredPreviews.size() <= 1, contract.reference() + " has at most one start-period preview");
                    for (SubscriptionBillingPreview preview : meteredPreviews) {
                        List<SubscriptionUsage> usage = subscriptions.usage(actor, entity.id(), contract.id(),
                                preview.periodStart());
                        assertTrue(usage.stream().anyMatch(row -> row.quantity().compareTo(
                                new java.math.BigDecimal("12.500000")) == 0), contract.reference());
                    }
                    hasMeteredUsage = true;
                }
                if (!currentBoundary) {
                    assertEquals(1, rateHistory.size(), contract.reference() + " historical rate remains unchanged");
                    assertEquals(SubscriptionContractStatus.ACTIVE, contract.status(), contract.reference());
                }
                summaries.add(entity.code() + "|" + contract.reference() + "|" + contract.startsOn() + "|"
                        + contract.planCode() + "|" + contract.status());
            }
            assertTrue(hasMeteredUsage, entity.code() + " has a metered usage example");
            if (currentBoundary) {
                currentPlanAndCancellationExamples(actor, entity, contracts, subscriptions, run.endDate(), premiumPlanId);
            }
        }

        assertTrue(allPreviews.stream().allMatch(row -> !row.preview().dueOn().isAfter(run.endDate())),
                "billing previews must not be dated after the selected end date");
        long invoiceCount = 0;
        for (PreviewAtEntity row : allPreviews) {
            SubscriptionBillingPreview preview = row.preview();
            if (run.profile().testOnly()) {
                assertEquals("PREVIEW", preview.status(), "Tiny keeps renewal calculations non-posting");
                continue;
            }
            SubscriptionBillingResult result = billing.subscriptionBillingResult(actor, row.entityId(), preview.id());
            assertEquals(SubscriptionBillingResult.Outcome.INVOICED, result.outcome());
            assertNotNull(result.invoice());
            assertEquals(ReceivableInvoiceSourceType.SUBSCRIPTION, result.invoice().sourceType());
            assertEquals(ReceivableInvoiceStatus.POSTED, result.invoice().status());
            assertEquals(preview.dueOn(), result.invoice().invoiceDate());
            assertEquals(preview.currency(), result.invoice().currency());
            assertEquals(0, preview.amount().compareTo(result.invoice().netAmount()));
            assertEquals(result.source().sourceKey(), result.invoice().sourceKey());
            assertNotNull(result.invoice().journalId());
            assertTrue(!result.invoice().invoiceDate().isAfter(run.endDate()));
            assertEquals(0, result.invoice().openBalance().signum(), "standard subscription invoice is settled");
            ReceivablePaymentAllocation allocation = subscriptionAllocations.remove(result.invoice().id());
            assertNotNull(allocation, result.invoice().reference() + " has a Subscription payment allocation");
            assertEquals(result.invoice().reference(), allocation.invoiceReference());
            assertEquals(result.invoice().grossAmount(), allocation.amount());
            invoiceCount++;
            summaries.add("BILL|" + preview.contractReference() + "|" + preview.periodStart() + "|"
                    + preview.dueOn() + "|" + preview.amount() + "|" + result.invoice().reference());
        }
        assertEquals(run.subscriptions(), totalContracts, "manifest subscription count");
        assertEquals(run.subscriptionInvoices(), invoiceCount, "manifest subscription-invoice count");
        assertEquals(run.subscriptionPayments(), totalPayments, "manifest subscription-payment count");
        assertTrue(subscriptionAllocations.isEmpty(), "no payment allocation is left outside the posted Subscription invoices");
        assertEquals(run.subscriptionInvoices(), totalPayments, "every posted subscription invoice is settled");
        if (run.profile().testOnly()) {
            assertEquals(0, invoiceCount, "Tiny keeps subscription billing previews non-posting");
            assertEquals(0, run.subscriptionPayments(), "Tiny has no subscription payments without invoices");
            assertTrue(!allPreviews.isEmpty(), "Tiny retains non-posting renewal previews");
        } else {
            assertTrue(invoiceCount > 0, "demo subscription history must post invoices");
        }
        for (LegalEntity entity : platform.legalEntities(actor).stream().filter(row -> row.code().startsWith("DEMO-"))
                .toList()) {
            var trialBalance = accounting.trialBalance(actor, entity.id(), run.endDate());
            var debits = trialBalance.stream().map(row -> row.debitTotal())
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            var credits = trialBalance.stream().map(row -> row.creditTotal())
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            assertEquals(0, debits.compareTo(credits), entity.code() + " subscription trial balance");
        }
        return List.copyOf(summaries);
    }

    private static void currentPlanAndCancellationExamples(Actor actor, LegalEntity entity,
            List<SubscriptionContract> contracts, SubscriptionService subscriptions, java.time.LocalDate endDate,
            long premiumPlanId) {
        if (entity.code().equals("DEMO-MFG")) {
            SubscriptionContract changed = contracts.stream().filter(contract -> contract.reference().endsWith("-0001"))
                    .findFirst().orElseThrow();
            var rateHistory = subscriptions.rateHistory(actor, entity.id(), changed.id());
            assertTrue(rateHistory.size() >= 2, "current-boundary plan change appends a rate snapshot");
            assertEquals(premiumPlanId, rateHistory.getLast().planId());
            assertEquals(endDate, rateHistory.getLast().effectiveOn());
        }
        if (entity.code().equals("DEMO-WHOLESALE")) {
            SubscriptionContract cancelled = contracts.stream()
                    .filter(contract -> contract.reference().endsWith("-0001")).findFirst().orElseThrow();
            assertEquals(SubscriptionContractStatus.CANCELLED, cancelled.status());
            assertEquals(endDate, cancelled.cancelledOn());
        }
    }

    private static List<SubscriptionContract> contracts(Actor actor, SubscriptionService service, long entityId) {
        List<SubscriptionContract> result = new ArrayList<>();
        for (int page = 0; ; page++) {
            var current = service.searchContracts(actor, entityId, "DEMO-SUB-", null, page, PAGE_SIZE);
            result.addAll(current.entries());
            if (!current.hasNext()) return List.copyOf(result);
        }
    }


    private static List<SubscriptionBillingPreview> billingPreviews(Actor actor, SubscriptionService service,
            long entityId) {
        List<SubscriptionBillingPreview> result = new ArrayList<>();
        for (int page = 0; ; page++) {
            var current = service.searchBillingPreviews(actor, entityId, "", page, PAGE_SIZE);
            result.addAll(current.entries());
            if (!current.hasNext()) return List.copyOf(result);
        }
    }

    private static List<ReceivablePayment> subscriptionPayments(Actor actor, ReceivablesService receivables,
            long entityId) {
        List<ReceivablePayment> result = new ArrayList<>();
        for (int page = 0; ; page++) {
            var current = receivables.searchPayments(actor, entityId, "DEMO-SUB-PAY-",
                    ReceivablePaymentStatus.ALLOCATED, page, PAGE_SIZE);
            result.addAll(current.entries().stream().filter(payment -> payment.reference().startsWith("DEMO-SUB-PAY-"))
                    .toList());
            if (!current.hasNext()) return List.copyOf(result);
        }
    }


    private static int companyIndex(String companyCode) {
        return switch (companyCode) {
            case "DEMO-MFG" -> 0;
            case "DEMO-WHOLESALE" -> 1;
            case "DEMO-RETAIL" -> 2;
            default -> throw new AssertionError("Unexpected demo company " + companyCode);
        };
    }
}