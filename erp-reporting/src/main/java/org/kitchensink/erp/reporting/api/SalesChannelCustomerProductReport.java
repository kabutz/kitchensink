// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Extensible report envelope for aggregate Sales bases, without order-level detail.
 * @param entityId selected legal entity identifier
 * @param entityCode selected legal entity code
 * @param entityName selected legal entity name
 * @param startsOn inclusive first entity-local date
 * @param endsOn inclusive last entity-local date
 * @param timeZone entity time zone used to interpret event instants
 * @param generatedAt report cutoff for token-bound Sales reads; Receivables reports its own source page time
 * @param sections required order-intake, posted-invoice, and received-return bases; each section owns its page
 */
public record SalesChannelCustomerProductReport(long entityId, String entityCode, String entityName,
        LocalDate startsOn, LocalDate endsOn, ZoneId timeZone, Instant generatedAt,
        List<SalesReportSection> sections) {
    /** Defensively copies the sections and validates the report envelope.
     * @throws NullPointerException if required report metadata or sections are missing
     * @throws IllegalArgumentException if the envelope or section identities are invalid
     */
    public SalesChannelCustomerProductReport {
        Objects.requireNonNull(entityCode, "entityCode");
        Objects.requireNonNull(entityName, "entityName");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        sections = List.copyOf(sections);
        Set<SalesReportSectionType> sectionTypes = new HashSet<>();
        boolean hasOrderIntake = false;
        boolean hasPostedInvoice = false;
        boolean hasReceivedReturns = false;
        for (SalesReportSection section : sections) {
            if (section.type() == null || !sectionTypes.add(section.type())
                    || section.type() == SalesReportSectionType.ORDER_INTAKE
                    && !(section instanceof SalesOrderIntakeReport)
                    || section.type() == SalesReportSectionType.POSTED_INVOICE
                    && !(section instanceof SalesPostedInvoiceReport)
                    || section.type() == SalesReportSectionType.RECEIVED_RETURN
                    && !(section instanceof SalesReceivedReturnReport)) {
                throw new IllegalArgumentException("Sales report sections must have unique, matching types.");
            }
            hasOrderIntake |= section.type() == SalesReportSectionType.ORDER_INTAKE;
            hasPostedInvoice |= section.type() == SalesReportSectionType.POSTED_INVOICE;
            hasReceivedReturns |= section.type() == SalesReportSectionType.RECEIVED_RETURN;
        }
        if (entityId < 1 || entityCode.isBlank() || entityName.isBlank() || startsOn.isAfter(endsOn)
                || endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))
                || !hasOrderIntake || !hasPostedInvoice || !hasReceivedReturns) {
            throw new IllegalArgumentException("Sales report entity, dates, or required sections are invalid.");
        }
    }

    /** Returns the required first-submission order-intake basis.
     * @return the order-intake section with complete currency totals and one independent detail page
     */
    public SalesOrderIntakeReport orderIntake() {
        return sections.stream().filter(SalesOrderIntakeReport.class::isInstance)
                .map(SalesOrderIntakeReport.class::cast).findFirst().orElseThrow();
    }

    /** Returns the primary posted-invoice financial basis.
     * @return the posted-invoice section with complete currency totals and one independent detail page
     */
    public SalesPostedInvoiceReport postedInvoiceSales() {
        return sections.stream().filter(SalesPostedInvoiceReport.class::isInstance)
                .map(SalesPostedInvoiceReport.class::cast).findFirst().orElseThrow();
    }

    /** Returns the separate physical received-return basis.
     * @return received receipt count and product/customer/order quantities, without a return-rate percentage
     */
    public SalesReceivedReturnReport receivedReturns() {
        return sections.stream().filter(SalesReceivedReturnReport.class::isInstance)
                .map(SalesReceivedReturnReport.class::cast).findFirst().orElseThrow();
    }
}