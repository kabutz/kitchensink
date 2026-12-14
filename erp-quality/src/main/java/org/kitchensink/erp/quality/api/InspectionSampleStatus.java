// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Sample evaluation state; an acceptable sample is not a physical-stock release. */
public enum InspectionSampleStatus {
    /** Required sample units have not yet been inspected and no rejection stop rule has fired. */
    IN_PROGRESS,
    /** Completed sample is within its acceptance number; no release effect is implied. */
    SAMPLE_ACCEPTABLE,
    /** Rejection stop rule fired or completed sample exceeded its acceptance number. */
    SAMPLE_REJECTED
}