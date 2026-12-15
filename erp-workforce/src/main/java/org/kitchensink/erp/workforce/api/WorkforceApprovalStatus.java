// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Approval lifecycle for leave, time and expense documents. */
public enum WorkforceApprovalStatus {
    /** Submitted and awaiting an administrator decision. */
    SUBMITTED,
    /** Approved within Workforce only; no financial posting is implied. */
    APPROVED,
    /** Rejected and excluded from approved-time/payroll totals. */
    REJECTED
}