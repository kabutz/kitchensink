// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.kitchensink.erp.platform.api.LegalEntity;

/**
 * Administrator-facing cash conversion metrics and their entity-local ledger and document-date inputs.
 *
 * @param entity selected legal entity and functional currency
 * @param startsOn inclusive first reporting date
 * @param endsOn inclusive final reporting date
 * @param periodDays inclusive calendar day count
 * @param dso days sales outstanding and its inputs
 * @param dio days inventory outstanding and its inputs
 * @param dpo days payable outstanding and its inputs
 * @param cycle cash conversion cycle, available only when all components are available
 * @param limitationNote basis and exclusions that qualify the metrics
 */
public record CashConversionCycleReport(LegalEntity entity, LocalDate startsOn, LocalDate endsOn,
                                        long periodDays, CashConversionMetric dso, CashConversionMetric dio,
                                        CashConversionMetric dpo, CashConversionCycleValue cycle,
                                        String limitationNote) {
    /** Validates report scope, inclusive day count, and complete component objects. */
    public CashConversionCycleReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(dso, "dso");
        Objects.requireNonNull(dio, "dio");
        Objects.requireNonNull(dpo, "dpo");
        Objects.requireNonNull(cycle, "cycle");
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (startsOn.isAfter(endsOn) || periodDays != ChronoUnit.DAYS.between(startsOn, endsOn) + 1) {
            throw new IllegalArgumentException("Cash-conversion report dates and inclusive day count must agree.");
        }
    }
}