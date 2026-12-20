// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.service.api.ServiceBillableInvoiceLink;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceChargeAuthorizationRequest;

/** Durable Workflow outcome for one immutable Service completed-work source.
 * @param work exact completed-work source and accepted charge authorization
 * @param link Service-owned invoice or no-charge outcome and line correspondence
 * @param invoice posted Receivables invoice, or {@code null} when the source has no charge
 */
public record ServiceBillingResult(ServiceBillableWork work, ServiceBillableInvoiceLink link,
                                   ReceivableInvoice invoice) {
    /** Validates that source, Service link and optional invoice retain matching line evidence.
     * @throws IllegalArgumentException when the result values disagree
     */
    public ServiceBillingResult {
        Objects.requireNonNull(work, "work");
        Objects.requireNonNull(link, "link");
        if (link.entityId() != work.entityId() || link.billableWorkId() != work.id()
                || !link.sourceKey().equals(work.sourceKey())) {
            throw new IllegalArgumentException("Service billing result does not match its completed-work source.");
        }
        if (link.outcome() == ServiceBillableInvoiceLink.Outcome.NO_CHARGE) {
            if (invoice != null || !link.lines().isEmpty()
                    || !link.currency().equals(work.authorization().currency())
                    || !link.invoiceDate().equals(work.invoiceDate())
                    || work.lines().stream().anyMatch(line -> line.extendedAmount().signum() != 0)) {
                throw new IllegalArgumentException("No-charge Service work cannot have a Receivables invoice.");
            }
        } else if (invoice == null || invoice.entityId() != work.entityId()
                || invoice.id() != link.invoiceId() || invoice.sourceType() != ReceivableInvoiceSourceType.SERVICE
                || !invoice.sourceKey().equals(work.sourceKey()) || invoice.status() != ReceivableInvoiceStatus.POSTED
                || invoice.accountId() != work.authorization().customerAccountId()
                || !invoice.currency().equals(link.currency())
                || !invoice.currency().equals(work.authorization().currency())
                || !link.currency().equals(work.authorization().currency())
                || !invoice.invoiceDate().equals(link.invoiceDate())
                || !invoice.invoiceDate().equals(work.invoiceDate())
                || !invoice.countryCode().equals(work.authorization().billTo().countryCode())
                || invoice.proForma() || invoice.lines().size() != link.lines().size()) {
            throw new IllegalArgumentException("Invoiced Service work requires its matching posted invoice.");
        } else {
            validateLineCorrespondence(work, link, invoice);
        }
    }

    /** Returns whether the Service source produced a posted Receivables invoice.
     * @return {@code true} only for the durable {@code INVOICED} outcome
     */
    public boolean invoiced() {
        return link.outcome() == ServiceBillableInvoiceLink.Outcome.INVOICED;
    }

    private static void validateLineCorrespondence(ServiceBillableWork work, ServiceBillableInvoiceLink link,
                                                   ReceivableInvoice invoice) {
        Map<Integer, ServiceChargeAuthorizationRequest.Line> authorizationLines = new HashMap<>();
        work.authorization().lines().forEach(line -> authorizationLines.put(line.lineNumber(), line));
        Map<Integer, ServiceBillableWork.Line> workLines = new HashMap<>();
        Set<Integer> expectedServiceLines = new HashSet<>();
        for (ServiceBillableWork.Line line : work.lines()) {
            workLines.put(line.lineNumber(), line);
            ServiceChargeAuthorizationRequest.Line authorization =
                    authorizationLines.get(line.authorizationLineNumber());
            if (authorization == null) {
                throw new IllegalArgumentException("Service billing result references missing authorization evidence.");
            }
            if (authorization.disposition() == ServiceChargeAuthorizationRequest.Disposition.CHARGEABLE) {
                expectedServiceLines.add(line.lineNumber());
            } else if (line.extendedAmount().signum() != 0) {
                throw new IllegalArgumentException("Covered or waived Service work cannot appear on an invoice.");
            }
        }
        if (!expectedServiceLines.equals(link.lines().stream()
                .map(ServiceBillableInvoiceLink.Line::serviceLineNumber).collect(java.util.stream.Collectors.toSet()))) {
            throw new IllegalArgumentException("Service invoice link does not cover the chargeable work lines.");
        }
        for (ServiceBillableInvoiceLink.Line mapping : link.lines()) {
            ServiceBillableWork.Line workLine = workLines.get(mapping.serviceLineNumber());
            ReceivableInvoiceLine invoiceLine = invoice.lines().stream()
                    .filter(line -> line.lineNumber() == mapping.receivableInvoiceLineNumber())
                    .findFirst().orElseThrow(() -> new IllegalArgumentException(
                            "Service invoice link references a missing Receivables line."));
            ServiceChargeAuthorizationRequest.Line authorization =
                    authorizationLines.get(workLine.authorizationLineNumber());
            BigDecimal basisAmount = authorization.priceBasis() == ServiceChargeAuthorizationRequest.PriceBasis.GROSS
                    ? invoiceLine.grossAmount() : invoiceLine.netAmount();
            if (invoiceLine.taxRuleId() == null || invoiceLine.taxRuleId() != mapping.taxRuleId()
                    || invoiceLine.quantity().compareTo(workLine.actualQuantity()) != 0
                    || invoiceLine.unitPrice().compareTo(authorization.approvedUnitRate()) != 0
                    || !invoiceLine.taxCategory().equals(authorization.taxCategory())
                    || invoiceLine.taxInclusive() != (authorization.priceBasis()
                    == ServiceChargeAuthorizationRequest.PriceBasis.GROSS)
                    || !Objects.equals(invoiceLine.skuId(), workLine.catalogSkuId())
                    || basisAmount.compareTo(workLine.extendedAmount()) != 0) {
                throw new IllegalArgumentException("Service invoice line does not match its immutable work source.");
            }
        }
    }
}