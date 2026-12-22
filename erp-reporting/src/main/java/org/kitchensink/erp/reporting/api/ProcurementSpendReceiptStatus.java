// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Describes whether all receipt lines in the selected date range have snapshotted source-price values. */
public enum ProcurementSpendReceiptStatus {
    /** Every reported receipt line has available or held source-price evidence. */
    COMPLETE,
    /** One or more legacy receipt lines have no recorded source-price value. */
    UNAVAILABLE_LEGACY_VALUES,
    /** Procurement could not provide the selected date-range receipt summary. */
    UNAVAILABLE_SOURCE
}