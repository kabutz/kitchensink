// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Assets-owned approval state of a financial event source, distinct from journal status. */
public enum AssetPostingSourceStatus {
    /** An approved preview; approval still does not create a journal. */
    APPROVED_PREVIEW,
    /** A confirmed disposal estimate that remains explicitly not posted. */
    CONFIRMED_NOT_POSTED
}