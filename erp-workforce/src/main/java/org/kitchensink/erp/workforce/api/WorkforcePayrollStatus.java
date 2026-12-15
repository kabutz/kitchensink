// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Simulated payroll register lifecycle; no state posts a journal or sends payment. */
public enum WorkforcePayrollStatus {
    /** Calculated draft preview that locks its month; not a journal. */
    DRAFT,
    /** Administratively accepted simulation; still not posted or paid. */
    APPROVED,
    /** Cancelled snapshot retained for history; its period is available for an explicit fresh preview. */
    CANCELLED
}