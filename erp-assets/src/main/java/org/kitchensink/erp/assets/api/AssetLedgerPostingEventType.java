// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Fixed-asset ledger event categories defined by the evidence contract. */
public enum AssetLedgerPostingEventType {
    /** Capitalization of an approved AP line allocation. */
    CAPITALIZATION,
    /** Depreciation; not recordable by the current Assets evidence slice. */
    DEPRECIATION,
    /** Impairment; not recordable by the current Assets evidence slice. */
    IMPAIRMENT,
    /** Disposal; not recordable by the current Assets evidence slice. */
    DISPOSAL,
    /** Reversal of one capitalization allocation. */
    CAPITALIZATION_REVERSAL
}