// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Inclusive contract and posted-billing dates with a recorded-time cutoff for one recurring-revenue report.
 *
 * @param mrrAsOfDate inclusive entity-local date for the contract snapshot
 * @param billingFromDate inclusive invoice and adjustment document-date start
 * @param billingThroughDate inclusive invoice and adjustment document-date end
 * @param billingAsOf immutable Workflow/Receivables posting cutoff, or {@code null} to capture report generation time
 */
public record RecurringRevenueReportRequest(LocalDate mrrAsOfDate, LocalDate billingFromDate,
        LocalDate billingThroughDate, Instant billingAsOf) {
}