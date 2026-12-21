// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** State of the matured quote-conversion denominator. */
public enum QuoteConversionRateStatus {
    /** At least one accepted quote completed its 30-day observation window. */
    CALCULATED,
    /** No quote completed its 30-day observation window. */
    NO_DATA
}