// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** Local journal lifecycle; posted entries are corrected only by reversal. */
public enum JournalStatus {
    /** Editable, unposted journal. */
    DRAFT,
    /** Immutable posted journal. */
    POSTED,
    /** Posted journal with a linked reversal. */
    REVERSED,
    /** Cancelled draft that can never be posted. */
    CANCELLED
}
