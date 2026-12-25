// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Independent reasons why a Quality report measure has no denominator or source activity. */
public enum QualityDefectReportStatus {
    /** The selected period contains no inspected sample units. */
    NO_INSPECTED_UNITS,
    /** The selected period contains no terminal sample decisions. */
    NO_TERMINAL_SAMPLE_DECISIONS,
    /** Neither nonconformance cases nor inspection activity exists in the selected period. */
    NO_QUALITY_ACTIVITY
}
