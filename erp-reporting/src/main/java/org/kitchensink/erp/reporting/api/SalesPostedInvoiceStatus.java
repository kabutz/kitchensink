// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Completeness state for posted Sales invoices, linked notes, and Accounting reversals. */
public enum SalesPostedInvoiceStatus {
    /** The complete authorized document cohort contains no matching documents or reversal events. */
    NO_ACTIVITY,
    /** All selected posted documents and linked reversal evidence were complete. */
    CALCULATED,
    /** Receivables or immutable Sales origin evidence was incomplete; no partial totals are published. */
    UNAVAILABLE
}