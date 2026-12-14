// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Lifecycle states for a customer credit note. */
public enum ReceivableCreditStatus {
    /** Editable credit before GL posting. */
    DRAFT,
    /** Immutable posted credit that reduced invoice open balance. */
    POSTED,
    /** Cancelled draft credit. */
    CANCELLED
}
