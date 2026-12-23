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
 * Later report slices add typed sections while leaving this envelope and its existing accessors unchanged.
 * @param entityId selected legal entity identifier
 * @param entityCode selected legal entity code
 * @param entityName selected legal entity name
 * @param startsOn inclusive first entity-local date
 * @param endsOn inclusive last entity-local date
 * @param timeZone entity time zone used to interpret event instants
 * @param generatedAt report cutoff shared by its owner-module reads
 * @param sections available typed report bases; each section owns its currency totals and displayed page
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
        for (SalesReportSection section : sections) {
            if (section.type() == null || !sectionTypes.add(section.type())
                    || section.type() == SalesReportSectionType.ORDER_INTAKE
                    && !(section instanceof SalesOrderIntakeReport)) {
                throw new IllegalArgumentException("Sales report sections must have unique, matching types.");
            }
        }
        if (entityId < 1 || entityCode.isBlank() || entityName.isBlank() || startsOn.isAfter(endsOn)
                || endsOn.isAfter(LocalDate.ofInstant(generatedAt, timeZone))
                || !sectionTypes.contains(SalesReportSectionType.ORDER_INTAKE)) {
            throw new IllegalArgumentException("Sales report entity, dates, or required order-intake section is invalid.");
        }
    }

    /** Returns the required first-submission order-intake basis.
     * @return the order-intake section with complete currency totals and one independent detail page
     */
    public SalesOrderIntakeReport orderIntake() {
        return sections.stream().filter(SalesOrderIntakeReport.class::isInstance)
                .map(SalesOrderIntakeReport.class::cast).findFirst().orElseThrow();
    }
}