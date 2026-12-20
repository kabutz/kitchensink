// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Derived fixed-asset ledger evidence state; estimates are never journal evidence. */
public enum AssetLedgerStatus {
    /** No capitalization evidence has ever been recorded. */
    NOT_POSTED,
    /** Reserved for estimate-only views; it is not derived from capitalization evidence. */
    PREVIEW_ONLY,
    /** At least one capitalization evidence entry remains active. */
    POSTED,
    /** Capitalization evidence exists, but every entry has linked reversal evidence. */
    REVERSED,
    /** Confirmed disposal has immutable evidence for its posted Accounting journal. */
    DISPOSAL_POSTED
}