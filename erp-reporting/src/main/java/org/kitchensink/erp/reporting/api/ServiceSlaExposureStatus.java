// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Distinguishes a calculated SLA exposure rate from a cohort with no eligible tickets. */
public enum ServiceSlaExposureStatus {
    /** A positive eligible-ticket denominator produced a percentage. */
    CALCULATED,
    /** No active tickets opened in the selected interval; the breach rate is not applicable. */
    NO_ELIGIBLE_TICKETS
}