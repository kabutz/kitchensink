// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** A rounded report average or dimension share with an explicit denominator state.
 * @param status calculated or not applicable
 * @param value two-decimal average or percentage, null when not applicable
 */
public record SalesReportRatio(SalesReportRatioStatus status, BigDecimal value) {
    /** Validates that a numeric value is present only for a calculated result.
     * @throws NullPointerException if status is missing
     * @throws IllegalArgumentException if the status and numeric value disagree or value is not two-decimal
     */
    public SalesReportRatio {
        Objects.requireNonNull(status, "status");
        if (status == SalesReportRatioStatus.CALCULATED && (value == null || value.scale() != 2)
                || status == SalesReportRatioStatus.NOT_APPLICABLE && value != null) {
            throw new IllegalArgumentException("Sales report ratio status and value are inconsistent.");
        }
    }

    /** Creates a calculated average or percentage.
     * @param value computed numeric result at scale two
     * @return calculated ratio
     */
    public static SalesReportRatio calculated(BigDecimal value) {
        return new SalesReportRatio(SalesReportRatioStatus.CALCULATED, value);
    }

    /** Creates an explicit result for a zero or non-positive denominator.
     * @return not-applicable ratio with no fabricated numeric value
     */
    public static SalesReportRatio notApplicable() {
        return new SalesReportRatio(SalesReportRatioStatus.NOT_APPLICABLE, null);
    }
}