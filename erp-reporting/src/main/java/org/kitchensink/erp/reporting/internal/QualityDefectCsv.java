// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Objects;
import java.util.stream.Collectors;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.reporting.api.QualityDefectReport;

/** Renders the aggregate-only Quality defects report as formula-safe CSV. */
public final class QualityDefectCsv {
    /** Prevents construction of this stateless CSV renderer. */
    private QualityDefectCsv() {}

    /** Writes the report totals and current case-status counts without source-level detail.
     * @param report authorized aggregate report
     * @return one CRLF-delimited CSV header and aggregate record
     */
    public static String render(QualityDefectReport report) {
        Objects.requireNonNull(report, "report");
        String reportStatuses = report.statuses().stream().map(Enum::name).sorted().collect(Collectors.joining(";"));
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,startsOn,endsOn,timeZone,"
                + "fromInclusive,beforeExclusive,generatedAt,sourceSnapshotAt,nonconformanceCases,"
                + "casesOpenAtSnapshot,casesUnderReviewAtSnapshot,casesActionRequiredAtSnapshot,"
                + "casesResolvedAtSnapshot,casesClosedAtSnapshot,inspectedUnits,observedDefects,"
                + "observedSampleDefectPercent,terminalPlans,rejectedPlans,rejectedSampleRatePercent,reportStatuses\r\n");
        csv.append("QUALITY_DEFECTS_REPORT,").append(report.entityId()).append(',')
                .append(ProjectMarginCsv.text(report.entityCode())).append(',')
                .append(ProjectMarginCsv.text(report.entityName())).append(',')
                .append(report.startsOn()).append(',').append(report.endsOn()).append(',')
                .append(ProjectMarginCsv.text(report.timeZone().getId())).append(',')
                .append(report.fromInclusive()).append(',').append(report.beforeExclusive()).append(',')
                .append(report.generatedAt()).append(',').append(report.sourceSnapshotAt()).append(',')
                .append(report.nonconformanceCases()).append(',')
                .append(report.nonconformanceCasesByStatus().get(QualityRecordStatus.OPEN)).append(',')
                .append(report.nonconformanceCasesByStatus().get(QualityRecordStatus.UNDER_REVIEW)).append(',')
                .append(report.nonconformanceCasesByStatus().get(QualityRecordStatus.ACTION_REQUIRED)).append(',')
                .append(report.nonconformanceCasesByStatus().get(QualityRecordStatus.RESOLVED)).append(',')
                .append(report.nonconformanceCasesByStatus().get(QualityRecordStatus.CLOSED)).append(',')
                .append(report.inspectedUnits()).append(',').append(report.observedDefects()).append(',')
                .append(report.observedSampleDefectPercent() == null
                        ? "" : report.observedSampleDefectPercent().toPlainString())
                .append(',').append(report.terminalPlans()).append(',').append(report.rejectedPlans()).append(',')
                .append(report.rejectedSampleRatePercent() == null
                        ? "" : report.rejectedSampleRatePercent().toPlainString())
                .append(',').append(ProjectMarginCsv.text(reportStatuses)).append("\r\n");
        return csv.toString();
    }
}