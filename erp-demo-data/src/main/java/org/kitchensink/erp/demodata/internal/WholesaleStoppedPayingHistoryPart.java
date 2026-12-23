// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;

/** Adds a paid-then-stopped Wholesale customer's manual Receivables history using existing CRM master data. */
public final class WholesaleStoppedPayingHistoryPart implements DemoPart {
    private static final String COMPANY_CODE = "DEMO-WHOLESALE";
    private static final String REFERENCE_PREFIX = "DEMO-AR-STOP-WHL-";
    private static final String TAX_CATEGORY = "DEMO-STANDARD";
    private static final List<Integer> OVERDUE_DAYS = List.of(15, 45, 75, 120);
    private static final List<String> OVERDUE_BUCKETS = List.of("1–30", "31–60", "61–90", "90+");

    private final PlatformService platform;
    private final CrmService crm;
    private final ReceivablesService receivables;

    /** Captures the existing Wholesale CRM account and Receivables owner APIs.
     *
     * @param platform entity directory owner
     * @param crm customer and credit-status owner
     * @param receivables invoice, payment and aging owner
     */
    public WholesaleStoppedPayingHistoryPart(PlatformService platform, CrmService crm,
                                             ReceivablesService receivables) {
        this.platform = platform;
        this.crm = crm;
        this.receivables = receivables;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "WHOLESALE-STOPPED-PAYER";
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Paid-then-stopped Wholesale customer history";
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(row -> row.code().equals(COMPANY_CODE)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity is missing: " + COMPANY_CODE));
        int firstUnusedNumber = context.profile().testOnly() ? 1
                : Math.max(22, DemoTargets.share(context.profile().targets().subscriptions(), 1) + 1);
        CrmAccount customer = customerWithoutPayments(actor, entity.id(), firstUnusedNumber);

        int paymentTermsDays = receivables.paymentTermsDays(actor, entity.id());
        BigDecimal historicalNetAmount = context.profile().testOnly()
                ? new BigDecimal("1000.00") : new BigDecimal("5000.00");
        BigDecimal overdueNetAmount = context.profile().testOnly()
                ? new BigDecimal("1000.00") : new BigDecimal("500.00");
        ManualInvoiceLineRequest paidLine = new ManualInvoiceLineRequest(null,
                "Fictional wholesale kitchen installation service", BigDecimal.ONE, historicalNetAmount, TAX_CATEGORY);
        ManualInvoiceLineRequest overdueLine = new ManualInvoiceLineRequest(null,
                "Fictional wholesale kitchen installation service", BigDecimal.ONE, overdueNetAmount, TAX_CATEGORY);
        List<LocalDate> historicalPaymentDates = new ArrayList<>(2);
        for (int index = 0; index < 2; index++) {
            int daysBeforeEnd = index == 0 ? 540 : 480;
            LocalDate invoiceDate = context.endDate().minusDays(daysBeforeEnd);
            ReceivableInvoice invoice = postInvoice(actor, entity, customer, paidLine,
                    reference("PAID", index + 1), invoiceDate);
            LocalDate paymentDate = invoiceDate.plusDays(10);
            long paymentId = receivables.recordPayment(actor, entity.id(), paymentReference(index + 1),
                    paymentSourceKey(index + 1), customer.id(), invoice.grossAmount(), entity.currency(), paymentDate);
            receivables.allocatePayment(actor, entity.id(), paymentId, invoice.id(),
                    paymentAllocationReference(index + 1), invoice.grossAmount());
            if (receivables.invoice(actor, entity.id(), invoice.id()).openBalance().signum() != 0) {
                throw new IllegalStateException("Historical Wholesale service invoice did not settle completely.");
            }
            historicalPaymentDates.add(paymentDate);
        }

        List<ReceivableInvoice> overdueInvoices = new ArrayList<>(OVERDUE_DAYS.size());
        for (int index = 0; index < OVERDUE_DAYS.size(); index++) {
            LocalDate dueDate = context.endDate().minusDays(OVERDUE_DAYS.get(index));
            LocalDate invoiceDate = dueDate.minusDays(paymentTermsDays);
            if (invoiceDate.isBefore(context.historyStartsOn())) {
                throw new IllegalStateException("Wholesale stopped-payer invoices must fit the history window.");
            }
            ReceivableInvoice invoice = postInvoice(actor, entity, customer, overdueLine,
                    reference("OPEN", index + 1), invoiceDate);
            if (!invoice.dueDate().equals(dueDate) || invoice.openBalance().compareTo(invoice.grossAmount()) != 0) {
                throw new IllegalStateException("Wholesale stopped-payer invoice must remain fully open in its bucket.");
            }
            overdueInvoices.add(invoice);
        }
        if (customer.creditStatus() != CreditStatus.ON_HOLD) {
            crm.setCreditStatus(actor, entity.id(), customer.id(), CreditStatus.ON_HOLD);
        }

        List<ReceivableInvoice> savedInvoices = invoices(actor, entity.id(), customer.id());
        List<LocalDate> savedPaymentDates = paymentDates(actor, entity.id(), customer);
        CrmAccount savedCustomer = customerByReference(actor, entity.id(), customer.reference());
        if (savedInvoices.size() != 6 || !savedPaymentDates.equals(historicalPaymentDates)
                || savedPaymentDates.stream().anyMatch(date -> !date.isBefore(context.endDate().minusDays(365)))
                || savedCustomer.creditStatus() != CreditStatus.ON_HOLD) {
            throw new IllegalStateException("Wholesale stopped-payer history contains an unexpected recent payment.");
        }
        ReceivableInvoice oldestOverdue = overdueInvoices.getLast();
        context.scenarioSink().accept(new DemoScenario(0, entity.id(), "A large customer who has stopped paying",
                customer.name() + " paid two earlier invoices; four later invoices are fully open in the "
                        + String.join(", ", OVERDUE_BUCKETS) + " day aging buckets. Its last payment predates "
                        + "the past year and CRM credit is ON_HOLD.",
                "/receivables/invoices/" + oldestOverdue.id()));
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 6, 2,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Finds an unused existing Wholesale customer with no prior payments, preserving other customer histories. */
    private CrmAccount customerWithoutPayments(Actor actor, long entityId, int firstCustomerNumber) {
        List<CrmAccount> candidates = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, "DEMO-CUST-", page, 100);
            candidates.addAll(result.entries().stream()
                    .filter(row -> row.customerIdentifier() != null
                            && row.customerIdentifier().startsWith("DEMO-C-"))
                    .filter(row -> customerNumber(row) >= firstCustomerNumber).toList());
            if (!result.hasNext()) break;
        }
        candidates.sort(Comparator.comparingInt(this::customerNumber));
        return candidates.stream().filter(row -> paymentDates(actor, entityId, row).isEmpty()).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No existing Wholesale customer without prior payments is available for the stopped-payer story."));
    }

    /** Finds the selected story customer again after changing its credit status. */
    private CrmAccount customerByReference(Actor actor, long entityId, String reference) {
        for (int page = 0; ; page++) {
            var result = crm.searchAccounts(actor, entityId, reference, page, 100);
            var match = result.entries().stream().filter(row -> row.reference().equals(reference)).findFirst();
            if (match.isPresent()) return match.get();
            if (!result.hasNext()) break;
        }
        throw new IllegalStateException("Wholesale stopped-payer customer disappeared: " + reference);
    }

    /** Parses the numeric sequence of a seeded customer identifier.
     *
     * @param account seeded customer account
     * @return numeric part of its `DEMO-C-` identifier
     */
    private int customerNumber(CrmAccount account) {
        return Integer.parseInt(account.customerIdentifier().substring("DEMO-C-".length()));
    }

    /** Creates and posts one functional-currency manual invoice using the normal dated Pricing tax rule. */
    private ReceivableInvoice postInvoice(Actor actor, LegalEntity entity, CrmAccount customer,
                                          ManualInvoiceLineRequest line, String reference, LocalDate invoiceDate) {
        long invoiceId = receivables.createManualInvoice(actor, entity.id(), reference, reference + "-KEY",
                customer.id(), entity.currency(), invoiceDate, "GB", List.of(line));
        receivables.postInvoice(actor, entity.id(), invoiceId);
        ReceivableInvoice invoice = receivables.invoice(actor, entity.id(), invoiceId);
        if (invoice.status() != ReceivableInvoiceStatus.POSTED || invoice.journalId() == null
                || !invoice.invoiceDate().equals(invoiceDate)) {
            throw new IllegalStateException("Wholesale manual invoice did not post with its requested date.");
        }
        return invoice;
    }

    /** Reads the six story invoices through Receivables and orders them by due date. */
    private List<ReceivableInvoice> invoices(Actor actor, long entityId, long customerId) {
        List<ReceivableInvoice> invoices = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = receivables.searchInvoices(actor, entityId, REFERENCE_PREFIX,
                    ReceivableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream().filter(row -> row.accountId() == customerId).toList());
            if (!result.hasNext()) return invoices.stream().sorted(Comparator.comparing(ReceivableInvoice::dueDate))
                    .toList();
        }
    }

    /** Reads all payments for this customer and returns their ordered business dates. */
    private List<LocalDate> paymentDates(Actor actor, long entityId, CrmAccount customer) {
        List<LocalDate> dates = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = receivables.searchPayments(actor, entityId, customer.name(), null, page, 100);
            result.entries().stream().filter(payment -> payment.accountId() == customer.id())
                    .map(payment -> payment.paymentDate()).forEach(dates::add);
            if (!result.hasNext()) return dates.stream().sorted().toList();
        }
    }

    /** Creates a stable Wholesale service invoice reference for one lifecycle stage. */
    private String reference(String stage, int sequence) {
        return REFERENCE_PREFIX + stage + "-" + String.format(java.util.Locale.ROOT, "%02d", sequence);
    }

    /** Creates a stable entity-unique payment reference. */
    private String paymentReference(int sequence) {
        return REFERENCE_PREFIX + "PMT-" + String.format(java.util.Locale.ROOT, "%02d", sequence);
    }

    /** Creates a stable payment source retry key. */
    private String paymentSourceKey(int sequence) {
        return paymentReference(sequence) + "-KEY";
    }

    /** Creates a stable allocation retry reference. */
    private String paymentAllocationReference(int sequence) {
        return REFERENCE_PREFIX + "ALLOC-" + String.format(java.util.Locale.ROOT, "%02d", sequence);
    }
}