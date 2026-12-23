// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Completeness state for the order-intake and adjustment source reads. */
public enum SalesOrderIntakeStatus {
    /** Both complete Sales source cohorts contain no matching orders or adjustments. */
    NO_ACTIVITY,
    /** Both source cohorts were complete and at least one order or adjustment matched. */
    CALCULATED
}