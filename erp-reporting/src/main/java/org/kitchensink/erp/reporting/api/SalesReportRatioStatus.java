// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Indicates whether a report average or share has an applicable denominator. */
public enum SalesReportRatioStatus {
    /** The average or percentage was calculated and rounded to two decimal places. */
    CALCULATED,
    /** The denominator is zero or non-positive, so no numeric value is reported. */
    NOT_APPLICABLE
}