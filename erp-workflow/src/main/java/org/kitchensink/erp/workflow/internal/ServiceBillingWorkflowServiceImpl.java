// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.service.api.ServiceBillableInvoiceLink;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.workflow.api.ServiceBillingResult;
import org.kitchensink.erp.workflow.api.ServiceBillingWorkflowService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Orchestrates posted Service invoices and durable no-charge outcomes through owner-module APIs. */
public class ServiceBillingWorkflowServiceImpl implements ServiceBillingWorkflowService {
    private static final int MAX_INVOICE_LINES = 40;

    private final PlatformService platform;
    private final PricingService pricing;
    private final ReceivablesService receivables;
    private final ServiceBillableWorkService service;

    /** Creates the cross-module Service billing coordinator.
     * @param platform entity authorization and functional currency
     * @param pricing invoice-date tax authority
     * @param receivables invoice creation, posting and journal owner
     * @param service completed-work, source identity and invoice-link owner
     */
    public ServiceBillingWorkflowServiceImpl(PlatformService platform, PricingService pricing,
                                             ReceivablesService receivables,
                                             ServiceBillableWorkService service) {
        this.platform = Objects.requireNonNull(platform);
        this.pricing = Objects.requireNonNull(pricing);
        this.receivables = Objects.requireNonNull(receivables);
        this.service = Objects.requireNonNull(service);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceBillingResult completeAndBillServiceWork(Actor actor, long entityId, long ticketId,
                                                           String requestKey,
                                                           ServiceBillableWorkRequest request) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(ticketId, "Service ticket");
        Objects.requireNonNull(request, "request");
        String normalizedRequestKey = requestKey == null ? "" : requestKey.strip().toLowerCase(Locale.ROOT);
        if (!request.requestKey().equals(normalizedRequestKey)) {
            throw new IllegalArgumentException("Workflow request key must match the Service completion request.");
        }
        LegalEntity entity = platform.legalEntity(actor, entityId);
        ServiceBillableWork work = service.recordCompletion(actor, entityId, ticketId, request);
        validateSource(work, entity);

        var existing = service.invoiceLink(actor, entityId, work.id());
        if (existing.isPresent()) {
            return result(actor, entityId, work, existing.get());
        }

        BigDecimal chargeableAmount = chargeableAmount(work);
        if (chargeableAmount.signum() == 0) {
            ServiceBillableInvoiceLink noCharge = service.recordNoCharge(
                    actor, entityId, work.id(), work.sourceKey());
            return new ServiceBillingResult(work, noCharge, null);
        }

        PreparedInvoice prepared = prepareInvoice(actor, entity, work);
        long invoiceId = receivables.createServiceInvoice(actor, entityId, invoiceReference(work),
                work.id(), work.authorization().customerAccountId(), work.authorization().currency(),
                work.invoiceDate(), work.authorization().billTo().countryCode(), prepared.invoiceLines());
        ReceivableInvoice invoice = receivables.invoice(actor, entityId, invoiceId);
        verifyInvoice(work, entity, prepared, invoice);
        if (invoice.status() == ReceivableInvoiceStatus.DRAFT) {
            receivables.postInvoice(actor, entityId, invoiceId);
            invoice = receivables.invoice(actor, entityId, invoiceId);
        }
        if (invoice.status() != ReceivableInvoiceStatus.POSTED) {
            throw new IllegalStateException("Workflow requires a posted Service invoice before linking the source.");
        }
        verifyInvoice(work, entity, prepared, invoice);
        ServiceBillableInvoiceLink link = service.linkInvoice(actor, entityId, work.id(),
                invoiceId, work.sourceKey(), prepared.lineLinks());
        return new ServiceBillingResult(work, link, invoice);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ServiceBillingResult serviceBillingResult(Actor actor, long entityId, long billableWorkId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(billableWorkId, "Service billable-work source");
        platform.legalEntity(actor, entityId);
        ServiceBillableWork work = service.billableWork(actor, entityId, billableWorkId);
        ServiceBillableInvoiceLink link = service.invoiceLink(actor, entityId, billableWorkId)
                .orElseThrow(() -> new IllegalArgumentException("Service work has no completed billing outcome."));
        return result(actor, entityId, work, link);
    }

    private ServiceBillingResult result(Actor actor, long entityId, ServiceBillableWork work,
                                        ServiceBillableInvoiceLink link) {
        if (link.outcome() == ServiceBillableInvoiceLink.Outcome.NO_CHARGE) {
            return new ServiceBillingResult(work, link, null);
        }
        ReceivableInvoice invoice = receivables.invoice(actor, entityId, link.invoiceId());
        return new ServiceBillingResult(work, link, invoice);
    }

    private PreparedInvoice prepareInvoice(Actor actor, LegalEntity entity, ServiceBillableWork work) {
        if (work.outcome() == ServiceBillableWork.Outcome.NO_CHARGE) {
            throw new IllegalStateException("A no-charge Service source cannot produce an invoice.");
        }
        List<ManualInvoiceLineRequest> invoiceLines = new ArrayList<>();
        List<ServiceBillableInvoiceLink.Line> lineLinks = new ArrayList<>();
        List<ExpectedInvoiceLine> expectations = new ArrayList<>();
        Map<Integer, ServiceChargeAuthorizationRequest.Line> authorizationLines = new HashMap<>();
        work.authorization().lines().forEach(line -> authorizationLines.put(line.lineNumber(), line));

        for (ServiceBillableWork.Line sourceLine : work.lines()) {
            ServiceChargeAuthorizationRequest.Line authorizationLine =
                    authorizationLines.get(sourceLine.authorizationLineNumber());
            if (authorizationLine == null) {
                throw new IllegalStateException("Service work references a missing authorization line.");
            }
            if (authorizationLine.disposition() != ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE) {
                if (sourceLine.extendedAmount().signum() != 0) {
                    throw new IllegalStateException("Covered or waived Service work cannot carry a charge.");
                }
                continue;
            }
            if (invoiceLines.size() >= MAX_INVOICE_LINES) {
                throw new IllegalArgumentException("A Service invoice supports at most 40 chargeable lines.");
            }
            BigDecimal quantity = validateRepresentable(sourceLine.actualQuantity(), "Service quantity");
            BigDecimal unitPrice = validateRepresentable(authorizationLine.approvedUnitRate(), "Approved unit rate");
            if (authorizationLine.taxCategory().length() > 30
                    || authorizationLine.description().length() > 160) {
                throw new IllegalArgumentException("Approved Service line exceeds Receivables text limits.");
            }
            PricingTaxRule taxRule = pricing.taxRule(actor, entity.id(),
                    authorizationLine.taxCategory(), work.invoiceDate());
            if (taxRule == null || taxRule.id() < 1
                    || !taxRule.categoryCode().equals(authorizationLine.taxCategory())) {
                throw new IllegalArgumentException("No matching invoice-date Pricing tax rule exists for Service work.");
            }
            boolean grossBasis = authorizationLine.priceBasis() == ServiceChargeAuthorizationRequest.PriceBasis.GROSS;
            if (taxRule.inclusive() != grossBasis || work.invoiceDate().isBefore(taxRule.startsOn())
                    || taxRule.endsOn() != null && work.invoiceDate().isAfter(taxRule.endsOn())) {
                throw new IllegalArgumentException("Pricing tax treatment does not match the authorized Service basis.");
            }
            if (sourceLine.extendedAmount().signum() < 0) {
                throw new IllegalStateException("Service source contains a negative charge extension.");
            }

            int invoiceLineNumber = invoiceLines.size() + 1;
            invoiceLines.add(new ManualInvoiceLineRequest(sourceLine.catalogSkuId(),
                    authorizationLine.description(), quantity, unitPrice, authorizationLine.taxCategory()));
            lineLinks.add(new ServiceBillableInvoiceLink.Line(sourceLine.lineNumber(),
                    invoiceLineNumber, taxRule.id()));
            expectations.add(new ExpectedInvoiceLine(sourceLine, authorizationLine, taxRule, invoiceLineNumber));
        }
        if (invoiceLines.isEmpty()) {
            throw new IllegalStateException("Chargeable Service source has no invoiceable lines.");
        }
        return new PreparedInvoice(List.copyOf(invoiceLines), List.copyOf(lineLinks), List.copyOf(expectations));
    }

    private void verifyInvoice(ServiceBillableWork work, LegalEntity entity, PreparedInvoice prepared,
                               ReceivableInvoice invoice) {
        if (invoice.entityId() != entity.id() || invoice.sourceType() != ReceivableInvoiceSourceType.SERVICE
                || invoice.salesOrderId() != null || !invoice.sourceKey().equals(work.sourceKey())
                || invoice.accountId() != work.authorization().customerAccountId()
                || !invoice.currency().equals(entity.currency())
                || !invoice.currency().equals(work.authorization().currency())
                || !invoice.invoiceDate().equals(work.invoiceDate())
                || !invoice.countryCode().equals(work.authorization().billTo().countryCode())
                || invoice.proForma() || invoice.lines().size() != prepared.expectations().size()) {
            throw new IllegalStateException("Receivables invoice snapshot does not match the completed Service source.");
        }
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        BigDecimal gross = BigDecimal.ZERO;
        for (ExpectedInvoiceLine expected : prepared.expectations()) {
            ReceivableInvoiceLine invoiceLine = invoice.lines().get(expected.invoiceLineNumber() - 1);
            ServiceBillableWork.Line sourceLine = expected.sourceLine();
            var authorizationLine = expected.authorizationLine();
            PricingTaxRule taxRule = expected.taxRule();
            BigDecimal expectedPriceBasisAmount = authorizationLine.priceBasis()
                    == ServiceChargeAuthorizationRequest.PriceBasis.GROSS
                    ? invoiceLine.grossAmount() : invoiceLine.netAmount();
            if (invoiceLine.lineNumber() != expected.invoiceLineNumber()
                    || invoiceLine.taxRuleId() == null || invoiceLine.taxRuleId() != taxRule.id()
                    || !invoiceLine.taxCategory().equals(authorizationLine.taxCategory())
                    || invoiceLine.taxRate().compareTo(taxRule.ratePercent()) != 0
                    || invoiceLine.taxInclusive() != taxRule.inclusive()
                    || invoiceLine.quantity().compareTo(sourceLine.actualQuantity()) != 0
                    || invoiceLine.unitPrice().compareTo(authorizationLine.approvedUnitRate()) != 0
                    || !Objects.equals(invoiceLine.skuId(), sourceLine.catalogSkuId())
                    || expectedPriceBasisAmount.compareTo(sourceLine.extendedAmount()) != 0) {
                throw new IllegalStateException("Receivables invoice line differs from its approved Service source.");
            }
            net = net.add(invoiceLine.netAmount());
            tax = tax.add(invoiceLine.taxAmount());
            gross = gross.add(invoiceLine.grossAmount());
        }
        if (invoice.netAmount().compareTo(net) != 0 || invoice.taxAmount().compareTo(tax) != 0
                || invoice.grossAmount().compareTo(gross) != 0) {
            throw new IllegalStateException("Receivables invoice totals do not reconcile to the Service lines.");
        }
    }

    private void validateSource(ServiceBillableWork work, LegalEntity entity) {
        if (work.entityId() != entity.id() || work.id() < 1 || work.ticket().entityId() != entity.id()
                || work.ticket().customerAccountId() != work.authorization().customerAccountId()
                || !work.authorization().currency().equals(entity.currency())
                || work.invoiceDate().isBefore(work.authorization().effectiveOn())
                || work.sourceKey() == null || !work.sourceKey().equals("SERVICE:" + work.id())
                || (work.ticket().state() != ServiceTicketState.COMPLETED_NO_PARTS
                && work.ticket().state() != ServiceTicketState.COMPLETED_WITH_PARTS)) {
            throw new IllegalArgumentException("Service work is not eligible for same-entity invoicing.");
        }
    }

    private BigDecimal chargeableAmount(ServiceBillableWork work) {
        Map<Integer, ServiceChargeAuthorizationRequest.Line> authorizationLines = new HashMap<>();
        work.authorization().lines().forEach(line -> authorizationLines.put(line.lineNumber(), line));
        BigDecimal total = BigDecimal.ZERO;
        for (ServiceBillableWork.Line line : work.lines()) {
            ServiceChargeAuthorizationRequest.Line authorizationLine =
                    authorizationLines.get(line.authorizationLineNumber());
            if (authorizationLine == null) {
                throw new IllegalStateException("Service work references a missing authorization line.");
            }
            if (authorizationLine.disposition() == ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE) {
                total = total.add(line.extendedAmount());
            } else if (line.extendedAmount().signum() != 0) {
                throw new IllegalStateException("Covered or waived Service work cannot carry a charge.");
            }
        }
        return total;
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may invoice completed Service work.");
        }
    }

    private void requirePositive(long identifier, String label) {
        if (identifier < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private BigDecimal validateRepresentable(BigDecimal amount, String label) {
        try {
            return amount.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(label + " exceeds Receivables precision.", exception);
        }
    }

    private String invoiceReference(ServiceBillableWork work) {
        return "SV-" + work.id();
    }

    private record ExpectedInvoiceLine(ServiceBillableWork.Line sourceLine,
                                       ServiceChargeAuthorizationRequest.Line authorizationLine,
                                       PricingTaxRule taxRule, int invoiceLineNumber) {}

    private record PreparedInvoice(List<ManualInvoiceLineRequest> invoiceLines,
                                   List<ServiceBillableInvoiceLink.Line> lineLinks,
                                   List<ExpectedInvoiceLine> expectations) {}
}