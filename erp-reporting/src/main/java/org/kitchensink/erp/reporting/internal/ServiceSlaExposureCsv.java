// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Objects;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureReport;

/** Renders the aggregate Service SLA report as formula-safe CSV without ticket-level rows. */
public final class ServiceSlaExposureCsv {
    private ServiceSlaExposureCsv() {}

    /** Writes the same aggregate values used by the HTML and print views.
     * @param report authorized aggregate report
     * @return one CRLF-delimited CSV header and report record
     */
    public static String render(ServiceSlaExposureReport report) {
        Objects.requireNonNull(report, "report");
        StringBuilder csv = new StringBuilder("entityId,entityCode,entityName,startsOn,endsOn,timeZone,"
                + "openedAtFromInclusive,openedAtBeforeExclusive,generatedAt,sourceSnapshotAt,"
                + "eligibleOpenTickets,breachedOpenTickets,withinTargetOpenTickets,breachRatePercent,status\r\n");
        csv.append(report.entityId()).append(',').append(ProjectMarginCsv.text(report.entityCode())).append(',')
                .append(ProjectMarginCsv.text(report.entityName())).append(',')
                .append(report.startsOn()).append(',').append(report.endsOn()).append(',')
                .append(ProjectMarginCsv.text(report.timeZone().getId())).append(',')
                .append(report.openedAtFromInclusive()).append(',').append(report.openedAtBeforeExclusive()).append(',')
                .append(report.generatedAt()).append(',').append(report.sourceSnapshotAt()).append(',')
                .append(report.eligibleOpenTicketCount()).append(',').append(report.breachedOpenTicketCount()).append(',')
                .append(report.withinTargetOpenTicketCount()).append(',')
                .append(report.breachRatePercent() == null ? "" : report.breachRatePercent().toPlainString())
                .append(',').append(report.status().name()).append("\r\n");
        return csv.toString();
    }
}