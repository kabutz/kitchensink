// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Defines whether the selected period has a meaningful scheduled-hours denominator. */
public enum WorkforceUtilizationStatus {
    /** A positive scheduled availability denominator is present. */
    CALCULATED,
    /** No scheduled hours remain after approved leave; percentage is undefined. */
    NO_SCHEDULED_AVAILABILITY
}