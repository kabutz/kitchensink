// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

/** Persisted lifecycle of a Treasury-owned executable Payables batch. */
public enum ExecutablePaymentBatchStatus {
    /** Reserved source proposals are awaiting an administrator decision. */
    DRAFT,
    /** The immutable payment date and source snapshot have been approved. */
    APPROVED,
    /** The batch was cancelled before execution. */
    CANCELLED,
    /** Payables execution results were verified and recorded. */
    EXECUTED,
    /** Payables reversal results were verified and recorded. */
    REVERSED
}