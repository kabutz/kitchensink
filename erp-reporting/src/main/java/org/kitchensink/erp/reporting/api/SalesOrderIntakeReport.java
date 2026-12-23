// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.util.List;
import java.util.Objects;

/** Whole-cohort order-intake totals plus one deterministic page of channel/customer/product groups.
 * @param status complete activity or no-activity state
 * @param submittedOrderCount distinct first-submitted orders across all source currencies
 * @param unclassifiedSubmittedOrderCount orders without a recognized immutable channel origin
 * @param currencyTotals full-period monetary and event totals, never converted across currencies
 * @param groupCount number of all currency-specific channel/customer/product groups
 * @param page zero-based requested detail page
 * @param size requested detail page size
 * @param hasNext whether a later detail group page exists
 * @param groups deterministic selected page of aggregate-only groups
 * @param cohortSnapshotWatermark Sales watermark for the submitted-order cohort
 * @param cohortSnapshotToken opaque Sales token to reuse for the next report page
 * @param adjustmentSnapshotWatermark Sales watermark for the adjustment-event cohort
 * @param adjustmentSnapshotToken opaque Sales token to reuse for the next report page
 */
public record SalesOrderIntakeReport(SalesOrderIntakeStatus status, long submittedOrderCount,
        long unclassifiedSubmittedOrderCount, List<SalesOrderIntakeCurrencyTotal> currencyTotals, long groupCount,
        int page, int size, boolean hasNext, List<SalesOrderIntakeGroup> groups,
        long cohortSnapshotWatermark, String cohortSnapshotToken,
        long adjustmentSnapshotWatermark, String adjustmentSnapshotToken) implements SalesReportSection {
    /** Defensively copies rows and checks full-cohort and page metadata.
     * @throws NullPointerException if required status, collections, or tokens are missing
     * @throws IllegalArgumentException if totals, source watermarks, or page metadata are inconsistent
     */
    public SalesOrderIntakeReport {
        Objects.requireNonNull(status, "status");
        currencyTotals = List.copyOf(currencyTotals);
        groups = List.copyOf(groups);
        Objects.requireNonNull(cohortSnapshotToken, "cohortSnapshotToken");
        Objects.requireNonNull(adjustmentSnapshotToken, "adjustmentSnapshotToken");
        long offset = (long) page * size;
        int expectedPageSize = (int) Math.min(size, Math.max(0, groupCount - offset));
        long currencyOrderCount = currencyTotals.stream()
                .mapToLong(total -> total.metrics().submittedOrderCount()).sum();
        long currencyUnclassifiedCount = currencyTotals.stream()
                .mapToLong(SalesOrderIntakeCurrencyTotal::unclassifiedSubmittedOrderCount).sum();
        if (submittedOrderCount < 0 || unclassifiedSubmittedOrderCount < 0
                || unclassifiedSubmittedOrderCount > submittedOrderCount || groupCount < 0
                || page < 0 || page > 1000 || size < 1 || size > 100 || groups.size() != expectedPageSize
                || hasNext != (page < 1000 && offset + expectedPageSize < groupCount)
                || cohortSnapshotWatermark < 0 || adjustmentSnapshotWatermark < 0
                || cohortSnapshotToken.isBlank() || adjustmentSnapshotToken.isBlank()
                || currencyOrderCount != submittedOrderCount
                || currencyUnclassifiedCount != unclassifiedSubmittedOrderCount
                || currencyTotals.isEmpty() != (status == SalesOrderIntakeStatus.NO_ACTIVITY)) {
            throw new IllegalArgumentException("Sales order-intake totals, snapshots, or page are inconsistent.");
        }
    }

    /** Identifies the immutable first-submission order-intake basis.
     * @return {@link SalesReportSectionType#ORDER_INTAKE}
     */
    @Override
    public SalesReportSectionType type() {
        return SalesReportSectionType.ORDER_INTAKE;
    }
}