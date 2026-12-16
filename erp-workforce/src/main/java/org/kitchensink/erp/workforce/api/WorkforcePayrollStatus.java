// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Workforce payroll source lifecycle; journal creation and payment remain outside this module. */
public enum WorkforcePayrollStatus {
    /** Calculated draft preview that locks its month; not a journal. */
    DRAFT,
    /** Administratively accepted simulation; still not posted or paid. */
    APPROVED,
    /** A validated external Accounting journal is durably linked to this immutable source snapshot. */
    POSTED,
    /** The posted source is retained with its linked reversal; it cannot be cancelled or reopened. */
    REVERSED,
    /** Cancelled snapshot retained for history; its period is available for an explicit fresh preview. */
    CANCELLED
}