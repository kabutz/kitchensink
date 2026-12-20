// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** Calendar grouping for entity-scoped accounting revenue reads. */
public enum Granularity {
    /** One bucket for each calendar date. */
    DAY,
    /** One bucket for each calendar month, clipped to the requested date range. */
    MONTH
}