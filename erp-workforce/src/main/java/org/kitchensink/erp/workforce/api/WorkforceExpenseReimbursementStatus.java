// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/** Lifecycle of a non-posting expense reimbursement preview; approval never initiates payment. */
public enum WorkforceExpenseReimbursementStatus {
    /** Draft snapshot awaiting simulated administrative approval. */
    DRAFT_PREVIEW,
    /** Administratively accepted snapshot; still not paid or posted. */
    APPROVED_PREVIEW,
    /** Retained cancelled snapshot; its month may be previewed again. */
    CANCELLED_PREVIEW
}
