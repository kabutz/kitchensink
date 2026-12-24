// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Availability state for a cash-conversion component or total. */
public enum CashConversionStatus {
    /** All required source inputs are present and the measure is defined. */
    AVAILABLE,
    /** A required mapping, balance, or nonzero period flow is unavailable. */
    UNAVAILABLE
}