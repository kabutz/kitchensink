// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;

/** Seeds subscription contracts and previews, posting and settling invoices for loadable demo profiles. */
public final class SubscriptionHistoryPart implements DemoPart {
    private static final String TAX_CATEGORY = "DEMO-STANDARD";
    private static final BigDecimal USAGE_QUANTITY = new BigDecimal("12.500000");
    private static final int PAGE_SIZE = 100;

    private record Plans(long basic, long metered, long premium) {
        private long forContract(int index, int companyIndex) {
            if (index == 0) {
                return metered;
            }
            return switch (Math.floorMod(index - companyIndex, 3)) {
                case 0 -> basic;
                case 1 -> metered;
                default -> premium;
            };
        }
    }

    private record CustomerSeed(long id, int customerNumber, String countryCode) {}

    private final String companyCode;
    private final String shortCode;
    private final int companyIndex;
    private final Clock subscriptionClock;
    private final PlatformService platform;
    private final CrmService crm;
    private final SubscriptionService subscriptions;
    private final SubscriptionBillingWorkflowService billing;
    private final ReceivablesService receivables;

    /** Captures the entity, CRM, Subscriptions and Workflow APIs for one company's history.
     * @param companyCode demo legal entity
     * @param shortCode stable fictional document prefix
     * @param companyIndex zero-based entity index in the target split
     * @param subscriptionClock owner clock that governs non-retroactive plan and cancellation dates
     * @param platform entity and functional-currency owner
     * @param crm customer-account owner
     * @param subscriptions plan, contract, usage and non-posting preview owner
     * @param billing atomic preview-to-Receivables Workflow operation
     * @param receivables public customer-payment and allocation owner
     */
    public SubscriptionHistoryPart(String companyCode, String shortCode, int companyIndex,
            Clock subscriptionClock, PlatformService platform, CrmService crm, SubscriptionService subscriptions,
            SubscriptionBillingWorkflowService billing, ReceivablesService receivables) {
        this.companyCode = companyCode;
        this.shortCode = shortCode;
        this.companyIndex = companyIndex;
        this.subscriptionClock = subscriptionClock;
        this.platform = platform;
        this.crm = crm;
        this.subscriptions = subscriptions;
        this.billing = billing;
        this.receivables = receivables;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "SUBSCRIPTION-HISTORY-" + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Subscription contracts and billing history for " + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(companyCode)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + companyCode));
        int contractCount = DemoTargets.share(context.profile().targets().subscriptions(), companyIndex);
        if (contractCount == 0) {
            return DemoCounts.NONE;
        }
        List<CustomerSeed> customers = customers(actor, entity.id(), contractCount);
        Plans plans = createPlans(actor, entity.id(), entity.currency());
        boolean currentEndDate = context.endDate().equals(LocalDate.now(subscriptionClock));
        List<Long> contractIds = new ArrayList<>(contractCount);
        Map<Long, CustomerSeed> customerByContract = new HashMap<>(contractCount);
        int usageCount = 0;
        for (int index = 0; index < contractCount; index++) {
            LocalDate startsOn = startDate(context.historyStartsOn(), context.endDate(), index, contractCount);
            String reference = "DEMO-SUB-" + shortCode + "-" + sequence(index + 1);
            long planId = plans.forContract(index, companyIndex);
            CustomerSeed customer = customers.get(index);
            long contractId = subscriptions.createContract(actor, entity.id(), reference, customer.id(),
                    planId, startsOn);
            boolean metered = planId == plans.metered();
            if (metered) {
                LocalDate periodStart = subscriptions.currentPeriodStart(actor, entity.id(), contractId);
                subscriptions.recordUsage(actor, entity.id(), contractId, periodStart,
                        reference + "-USAGE-" + periodStart.toString().replace("-", ""),
                        USAGE_QUANTITY, periodStart);
                usageCount++;
            }
            contractIds.add(contractId);
            customerByContract.put(contractId, customer);
        }

        LocalDate catchUpThrough = currentEndDate ? context.endDate().minusDays(1) : context.endDate();
        subscriptions.previewRenewals(actor, entity.id(), catchUpThrough);
        int planChanges = 0;
        int cancellations = 0;
        if (currentEndDate && companyIndex == 0) {
            LocalDate changedOn = context.endDate();
            subscriptions.changePlan(actor, entity.id(), contractIds.getFirst(), plans.premium(), changedOn,
                    "Fictional subscription plan change at the current history boundary.");
            planChanges++;
        }
        if (currentEndDate && companyIndex == 1) {
            LocalDate cancelledOn = context.endDate();
            subscriptions.cancelContract(actor, entity.id(), contractIds.getFirst(), cancelledOn,
                    "Fictional same-day subscription cancellation.");
            cancellations++;
        }
        subscriptions.previewRenewals(actor, entity.id(), context.endDate());

        List<SubscriptionBillingPreview> previews = billingPreviews(actor, entity.id());
        int invoiceCount = 0;
        int paymentCount = 0;
        for (SubscriptionBillingPreview preview : previews) {
            if (preview.dueOn().isAfter(context.endDate())) {
                throw new IllegalStateException("Demo subscription preview falls after the selected history end date.");
            }
            if (context.profile().testOnly()) {
                continue;
            }
            SubscriptionBillingResult result = billing.billPreview(actor, entity.id(), preview.id(),
                    customerByContract.get(preview.contractId()).countryCode(), TAX_CATEGORY);
            if (result.outcome() != SubscriptionBillingResult.Outcome.INVOICED || result.invoice() == null
                    || result.invoice().journalId() == null) {
                throw new IllegalStateException("Demo subscription preview did not post a Receivables invoice.");
            }
            invoiceCount++;
            var invoice = result.invoice();
            BigDecimal openBalance = invoice.openBalance();
            String paymentReference = "DEMO-SUB-PAY-" + shortCode + "-" + preview.contractId() + "-"
                    + java.time.YearMonth.from(preview.dueOn()).toString().replace("-", "");
            LocalDate paymentDate = invoice.invoiceDate().plusDays(10);
            if (paymentDate.isAfter(context.endDate())) {
                paymentDate = context.endDate();
            }
            long paymentId = receivables.recordPayment(actor, entity.id(), paymentReference,
                    paymentReference + "-SOURCE", customerByContract.get(preview.contractId()).id(), openBalance,
                    entity.currency(), paymentDate);
            receivables.allocatePayment(actor, entity.id(), paymentId, invoice.id(),
                    paymentReference + "-ALLOC", openBalance);
            paymentCount++;
        }
        int items = 3 + contractCount * 2 + planChanges * 2 + usageCount * 2
                + previews.size() * (context.profile().testOnly() ? 1 : 3) + cancellations + paymentCount * 2;
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                contractCount, invoiceCount, paymentCount, 0, items);
    }

    private Plans createPlans(Actor actor, long entityId, String currency) {
        long basic = subscriptions.createPlan(actor, entityId, "DEMO-SUB-BASIC", "Fictional kitchen care",
                new BigDecimal("25.00"), currency, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("25.00"));
        long metered = subscriptions.createPlan(actor, entityId, "DEMO-SUB-METERED", "Fictional metered service",
                new BigDecimal("20.00"), currency, new BigDecimal("5.000000"), new BigDecimal("2.00"),
                new BigDecimal("20.00"));
        long premium = subscriptions.createPlan(actor, entityId, "DEMO-SUB-PLUS", "Fictional extended care",
                new BigDecimal("45.00"), currency, new BigDecimal("25.000000"), new BigDecimal("1.50"),
                new BigDecimal("45.00"));
        return new Plans(basic, metered, premium);
    }

    private List<CustomerSeed> customers(Actor actor, long entityId, int required) {
        List<CustomerSeed> customers = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, "DEMO-CUST-", page, PAGE_SIZE);
            for (CrmAccount account : result.entries()) {
                int customerNumber = customerNumber(account.customerIdentifier());
                if (customerNumber > 0 && account.mergedIntoAccountId() == null) {
                    String country = invoiceCountryCode(actor, entityId, account.id());
                    if (country != null) {
                        customers.add(new CustomerSeed(account.id(), customerNumber, country));
                    }
                }
            }
            if (customers.size() >= required || !result.hasNext()) {
                break;
            }
        }
        if (customers.size() < required) {
            throw new IllegalStateException("Demo customer accounts are insufficient for the subscription target.");
        }
        return customers.stream().sorted(Comparator.comparingInt(CustomerSeed::customerNumber))
                .limit(required).toList();
    }

    private String invoiceCountryCode(Actor actor, long entityId, long accountId) {
        List<CrmAddress> addresses = crm.addresses(actor, entityId, accountId);
        return addresses.stream().filter(address -> address.type() == AddressType.BILLING)
                .map(CrmAddress::countryCode).findFirst()
                .or(() -> addresses.stream().filter(address -> address.type() == AddressType.SHIPPING)
                        .map(CrmAddress::countryCode).findFirst())
                .filter(country -> country.matches("[A-Z]{2}")).orElse(null);
    }

    private static int customerNumber(String identifier) {
        if (identifier == null || !identifier.startsWith("DEMO-C-")) return -1;
        try {
            return Integer.parseInt(identifier.substring("DEMO-C-".length()));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private List<SubscriptionBillingPreview> billingPreviews(Actor actor, long entityId) {
        List<SubscriptionBillingPreview> previews = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = subscriptions.searchBillingPreviews(actor, entityId, "", page, PAGE_SIZE);
            previews.addAll(result.entries());
            if (!result.hasNext()) {
                break;
            }
        }
        return previews.stream().sorted(Comparator.comparingLong(SubscriptionBillingPreview::contractId)
                .thenComparing(SubscriptionBillingPreview::periodStart).thenComparingLong(SubscriptionBillingPreview::id))
                .toList();
    }

    private static LocalDate startDate(LocalDate historyStartsOn, LocalDate endDate, int index, int count) {
        long dayCount = java.time.temporal.ChronoUnit.DAYS.between(historyStartsOn, endDate);
        long offset = count == 1 ? 0 : dayCount * index / count;
        return historyStartsOn.plusDays(offset);
    }

    private static String sequence(int number) {
        return String.format(Locale.ROOT, "%04d", number);
    }
}