// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Lifecycle of an expense reimbursement source snapshot; Workforce never creates journals or payments. */
public enum WorkforceExpenseReimbursementStatus {
    /** Draft snapshot awaiting simulated administrative approval. */
    DRAFT_PREVIEW,
    /** Administratively accepted snapshot; still not paid or posted. */
    APPROVED_PREVIEW,
    /** A validated external Accounting journal is durably linked and its claims are consumed. */
    POSTED,
    /** The source and claim consumption remain retained after the linked journal reversal. */
    REVERSED,
    /** Retained cancelled snapshot; its month may be previewed again. */
    CANCELLED_PREVIEW
}
