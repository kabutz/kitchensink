// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import org.kitchensink.erp.platform.api.LegalEntity;

/** Administrator-facing contracted MRR/ARR and separately posted Subscription billings. */
public record RecurringRevenueReport(LegalEntity entity, ZoneId timeZone, LocalDate mrrAsOfDate,
        LocalDate billingFromDate, LocalDate billingThroughDate, Instant billingAsOf, Instant generatedAt,
        RecurringRevenueMrr mrr, RecurringRevenueBilling billings, String limitationNote) {
    /** Validates report metadata and retains only complete aggregate sections. */
    public RecurringRevenueReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(mrrAsOfDate, "mrrAsOfDate");
        Objects.requireNonNull(billingFromDate, "billingFromDate");
        Objects.requireNonNull(billingThroughDate, "billingThroughDate");
        Objects.requireNonNull(billingAsOf, "billingAsOf");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(mrr, "mrr");
        Objects.requireNonNull(billings, "billings");
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (billingThroughDate.isBefore(billingFromDate)
                || !entity.currency().equals(mrr.currency()) || !entity.currency().equals(billings.currency())) {
            throw new IllegalArgumentException("Recurring-revenue report context does not match its source totals.");
        }
    }
}