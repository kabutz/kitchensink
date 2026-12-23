// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Completeness state for physical Sales return receipts. */
public enum SalesReceivedReturnStatus {
    /** The complete authorized received-return cohort contains no matching receipts. */
    NO_ACTIVITY,
    /** All selected receipt and Sales-line identity evidence was complete. */
    CALCULATED,
    /** Fulfillment or linked Sales evidence was incomplete; no partial return totals are published. */
    UNAVAILABLE
}