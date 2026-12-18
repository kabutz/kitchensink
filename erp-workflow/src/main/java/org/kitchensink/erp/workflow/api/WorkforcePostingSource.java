// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/** Workforce source kinds that Workflow may post through Accounting. */
public enum WorkforcePostingSource {
    /** Immutable monthly payroll snapshot. */
    PAYROLL,
    /** Immutable approved expense-reimbursement snapshot. */
    EXPENSE_REIMBURSEMENT
}