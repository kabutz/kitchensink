// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** States whether historical COGS attribution and posting completeness are proven for a requested period. */
public enum CogsPeriodAvailability {
    /** The mapping history proves the period result. */
    AVAILABLE,
    /** Mapping continuity, timestamp ordering or posting completeness cannot be proven for the full period. */
    UNAVAILABLE
}