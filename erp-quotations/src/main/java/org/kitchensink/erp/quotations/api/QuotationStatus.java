// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

/** Lifecycle of a single immutable quotation revision. */
public enum QuotationStatus {
    /** Editable draft. */
    DRAFT,
    /** Submitted for administrator review. */
    SUBMITTED,
    /** Approved and eligible for customer acceptance before expiry. */
    APPROVED,
    /** Rejected by the reviewer. */
    REJECTED,
    /** Approved revision past its valid-through date. */
    EXPIRED,
    /** Current unaccepted revision withdrawn by cancellation. */
    CANCELLED,
    /** Customer accepted an immutable alternative and optional-line selection. */
    ACCEPTED,
    /** Replaced by a later revision. */
    SUPERSEDED
}
