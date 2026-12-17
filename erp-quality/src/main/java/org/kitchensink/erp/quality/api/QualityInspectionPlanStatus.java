// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Finding-only state of one receipt-line inspection plan; no state releases or quarantines stock. */
public enum QualityInspectionPlanStatus {
    /** Plan exists and no observations have been recorded. */
    OPEN,
    /** Cumulative sample is incomplete. */
    IN_PROGRESS,
    /** Sample met its acceptance criterion; this is not an Inventory release. */
    SAMPLE_ACCEPTABLE,
    /** Sample met its rejection criterion; this does not create an Inventory hold. */
    SAMPLE_REJECTED
}