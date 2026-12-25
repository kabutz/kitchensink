// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Completeness reported by one independently captured source. */
public enum QualityRecallEvidenceCompleteness {
    /** Every bounded page for this source was verified. */
    COMPLETE,
    /** Some source evidence could not be verified or exhausted. */
    INCOMPLETE,
    /** The source was unavailable at capture time. */
    UNAVAILABLE,
    /** The source identity cannot be physically traced by this source. */
    UNTRACEABLE
}