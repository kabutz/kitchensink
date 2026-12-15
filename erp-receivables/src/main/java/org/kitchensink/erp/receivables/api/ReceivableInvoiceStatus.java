// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Lifecycle states for a customer invoice. */
public enum ReceivableInvoiceStatus {
    /** Editable invoice before GL posting. */
    DRAFT,
    /** Immutable posted invoice with open balance tracking. */
    POSTED,
    /** Cancelled draft; never posted. */
    CANCELLED
}
