// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Simulated payroll register lifecycle; neither state posts a journal or sends payment. */
public enum WorkforcePayrollStatus {
    /** Calculated draft preview that locks its month; not a journal. */
    DRAFT,
    /** Administratively accepted simulation; still not posted or paid. */
    APPROVED
}