// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Lifecycle states for a customer debit note. */
public enum ReceivableDebitStatus {
    /** Editable debit before GL posting. */
    DRAFT,
    /** Immutable posted debit that increased invoice open balance. */
    POSTED,
    /** Cancelled draft debit. */
    CANCELLED
}
