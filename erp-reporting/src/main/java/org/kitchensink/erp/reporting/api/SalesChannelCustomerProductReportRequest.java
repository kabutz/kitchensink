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
 * @param cohortSnapshotToken null to begin or retry the order cohort snapshot, or its opaque continuation token
 * @param adjustmentSnapshotToken null to begin or retry the adjustment snapshot, or its opaque continuation token
 * @param receivedReturnSnapshotToken null to begin or retry the return snapshot, or its opaque continuation token
 */
public record SalesChannelCustomerProductReportRequest(LocalDate startsOn, LocalDate endsOn, int page, int size,
        Instant generatedAt, String cohortSnapshotToken, String adjustmentSnapshotToken,
        String receivedReturnSnapshotToken) {
    /** Preserves the original constructor for requests without a return continuation token.
     * @param startsOn inclusive first entity-local report date
     * @param endsOn inclusive final entity-local report date
     * @param page zero-based report group page
     * @param size requested report group page size
     * @param generatedAt report snapshot generation time
     * @param cohortSnapshotToken Sales submitted-order continuation token
     * @param adjustmentSnapshotToken Sales adjustment continuation token
     */
    public SalesChannelCustomerProductReportRequest(LocalDate startsOn, LocalDate endsOn, int page, int size,
            Instant generatedAt, String cohortSnapshotToken, String adjustmentSnapshotToken) {
        this(startsOn, endsOn, page, size, generatedAt, cohortSnapshotToken, adjustmentSnapshotToken, null);
    }
}