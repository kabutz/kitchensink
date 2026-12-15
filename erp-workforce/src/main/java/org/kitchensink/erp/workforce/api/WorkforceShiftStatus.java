// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Scheduled shift lifecycle. */
public enum WorkforceShiftStatus {
    /** Shift remains scheduled and blocks overlapping/rest-conflicting slots. */
    SCHEDULED,
    /** Future shift was cancelled and no longer reserves working time. */
    CANCELLED
}