// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Objects;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailRow;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationReport;

/** Renders an authorized utilization summary and one bounded employee page as formula-safe CSV. */
public final class WorkforceUtilizationCsv {
    private WorkforceUtilizationCsv() {}

    /** Writes the same summary and employee rows used by the HTML and print views.
     * @param report authorized whole-entity report
     * @param detailPage separately generated bounded administrator detail page
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String render(WorkforceUtilizationReport report, WorkforceUtilizationDetailPage detailPage) {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(detailPage, "detailPage");
        if (report.entity().id() != detailPage.entityId()
                || !report.startsOn().equals(detailPage.startsOn())
                || !report.endsOn().equals(detailPage.endsOn())) {
            throw new IllegalArgumentException("Workforce utilization CSV inputs must share entity and date scope.");
        }
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,startsOn,endsOn,timeZone,"
                + "generatedAt,page,pageSize,hasNext,employeeId,employeeReference,employeeName,scheduledSeconds,"
                + "approvedLeaveScheduledSeconds,availableSeconds,approvedWorkedSeconds,overPlanSeconds,scheduledHours,"
                + "approvedLeaveScheduledHours,availableHours,approvedWorkedHours,utilizationPercent,overPlanHours,"
                + "status,limitationNote\r\n");
        var entity = report.entity();
        record(csv, "REPORT", Long.toString(entity.id()), ProjectMarginCsv.text(entity.code()),
                ProjectMarginCsv.text(entity.name()), report.startsOn().toString(), report.endsOn().toString(),
                ProjectMarginCsv.text(report.timeZone().toString()), report.generatedAt().toString(),
                Integer.toString(detailPage.page()), Integer.toString(detailPage.pageSize()),
                Boolean.toString(detailPage.hasNext()), "", "", "", Long.toString(report.scheduledSeconds()),
                Long.toString(report.approvedLeaveScheduledSeconds()), Long.toString(report.availableSeconds()),
                Long.toString(report.approvedWorkedSeconds()), Long.toString(report.overPlanSeconds()),
                report.scheduledHours().toPlainString(), report.approvedLeaveScheduledHours().toPlainString(),
                report.availableHours().toPlainString(), report.approvedWorkedHours().toPlainString(),
                report.utilizationPercent() == null ? "" : report.utilizationPercent().toPlainString(),
                report.overPlanHours().toPlainString(), report.status().name(),
                ProjectMarginCsv.text(report.limitationNote()));
        for (WorkforceUtilizationDetailRow row : detailPage.rows()) {
            record(csv, "EMPLOYEE", Long.toString(entity.id()), ProjectMarginCsv.text(entity.code()),
                    ProjectMarginCsv.text(entity.name()), report.startsOn().toString(), report.endsOn().toString(),
                    ProjectMarginCsv.text(detailPage.timeZone().toString()), detailPage.generatedAt().toString(),
                    Integer.toString(detailPage.page()), Integer.toString(detailPage.pageSize()),
                    Boolean.toString(detailPage.hasNext()), Long.toString(row.employeeId()),
                    ProjectMarginCsv.text(row.reference()), ProjectMarginCsv.text(row.displayName()),
                    Long.toString(row.scheduledSeconds()), Long.toString(row.approvedLeaveScheduledSeconds()),
                    Long.toString(row.availableSeconds()), Long.toString(row.approvedWorkedSeconds()),
                    Long.toString(row.overPlanSeconds()), row.scheduledHours().toPlainString(),
                    row.approvedLeaveScheduledHours().toPlainString(), row.availableHours().toPlainString(),
                    row.approvedWorkedHours().toPlainString(), row.utilizationPercent() == null ? ""
                            : row.utilizationPercent().toPlainString(), row.overPlanHours().toPlainString(),
                    row.status().name(), ProjectMarginCsv.text(report.limitationNote()));
        }
        return csv.toString();
    }

    private static void record(StringBuilder csv, String... cells) {
        csv.append(String.join(",", cells)).append("\r\n");
    }
}