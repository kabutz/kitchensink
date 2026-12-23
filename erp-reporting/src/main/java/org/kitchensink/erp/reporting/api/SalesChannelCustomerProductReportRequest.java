// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.time.LocalDate;

/** Inclusive date range, display page, and optional continuation of a Sales source snapshot.
 * @param startsOn inclusive first entity-local report date
 * @param endsOn inclusive final entity-local report date
 * @param page zero-based report group page from 0 through 1000
 * @param size requested report group page size from 1 through 100
 * @param generatedAt null to begin a new report snapshot, or the generation instant returned by a prior page
 * @param cohortSnapshotToken null to begin a new order cohort snapshot, or its opaque returned continuation token
 * @param adjustmentSnapshotToken null to begin a new adjustment snapshot, or its opaque returned continuation token
 */
public record SalesChannelCustomerProductReportRequest(LocalDate startsOn, LocalDate endsOn, int page, int size,
        Instant generatedAt, String cohortSnapshotToken, String adjustmentSnapshotToken) {}