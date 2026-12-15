// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

/** Lifecycle states for a supplier invoice. */
public enum PayableInvoiceStatus {
    /** Captured draft before or after match attempt. */
    DRAFT,
    /** Three-way match succeeded; awaiting approval when above auto-approve limit. */
    MATCHED,
    /** Match found quantity or price exceptions. */
    EXCEPTION,
    /** Submitted for administrator approval. */
    PENDING_APPROVAL,
    /** Approved for GL posting (including auto-approve under the limit). */
    APPROVED,
    /** Immutable posted invoice with AP open balance. */
    POSTED,
    /** Cancelled draft / pre-post document. */
    CANCELLED
}
