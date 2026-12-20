// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Lifecycle and settlement status of an asset-disposal receivable. */
public enum AssetDisposalReceivableStatus {
    /** Asserted but not posted; no journal or open balance. */
    DRAFT,
    /** Posted and wholly unpaid. */
    POSTED,
    /** Posted with some, but not all, of the gross amount allocated. */
    PARTIALLY_SETTLED,
    /** Posted and fully allocated. */
    SETTLED,
    /** Cancelled draft; never posted. */
    CANCELLED,
    /** Reserved for a future accepted disposal-reversal path; never produced today. */
    REVERSED
}
