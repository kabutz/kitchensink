// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Describes whether the selected period contains reported manufacturing output. */
public enum ManufacturingYieldReportStatus {
    /** At least one SKU/base-unit group has reported output. */
    CALCULATED,
    /** No manufacturing output was reported in the selected period. */
    NO_REPORTED_OUTPUT
}