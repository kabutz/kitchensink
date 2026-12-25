// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.stream.Collectors;
import org.kitchensink.erp.reporting.api.InventoryTurnsReport;

/** Renders the aggregate on-hand inventory turns result as formula-safe CSV. */
public final class InventoryTurnsCsv {
    private InventoryTurnsCsv() {}

    /** Writes the report scope, source amounts, ratio status, and limitation note.
     * @param report authorized on-hand turns report
     * @return one CRLF-delimited CSV header and aggregate record
     */
    public static String render(InventoryTurnsReport report) {
        Objects.requireNonNull(report, "report");
        var entity = report.entity();
        String statuses = report.statuses().stream().map(Enum::name).sorted().collect(Collectors.joining(";"));
        return new StringBuilder("recordType,entityId,entityCode,entityName,currency,startsOn,endsOn,periodDays,"
                + "timeZone,generatedAt,postedCogs,averageOnHandInventoryValue,onHandTurns,statuses,limitationNote\r\n")
                .append("INVENTORY_TURNS,").append(entity.id()).append(',')
                .append(ProjectMarginCsv.text(entity.code())).append(',')
                .append(ProjectMarginCsv.text(entity.name())).append(',')
                .append(ProjectMarginCsv.text(entity.currency())).append(',')
                .append(report.startsOn()).append(',').append(report.endsOn()).append(',')
                .append(report.periodDays()).append(',')
                .append(ProjectMarginCsv.text(report.timeZone().getId())).append(',')
                .append(report.generatedAt()).append(',')
                .append(amount(report.postedCogs())).append(',')
                .append(amount(report.averageOnHandInventoryValue())).append(',')
                .append(amount(report.onHandTurns())).append(',')
                .append(ProjectMarginCsv.text(statuses)).append(',')
                .append(ProjectMarginCsv.text(report.limitationNote())).append("\r\n")
                .toString();
    }

    private static String amount(BigDecimal value) {
        return value == null ? ProjectMarginCsv.text("Not available") : value.toPlainString();
    }
}