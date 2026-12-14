// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

/** Lifecycle states for a supplier credit note. */
public enum PayableCreditStatus {
    /** Editable credit before GL posting. */
    DRAFT,
    /** Immutable posted credit that reduced invoice open balance. */
    POSTED,
    /** Cancelled draft credit. */
    CANCELLED
}
