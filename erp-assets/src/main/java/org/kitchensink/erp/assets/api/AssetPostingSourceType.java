// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Accepted Assets event categories that can supply immutable facts to a future posting consumer. */
public enum AssetPostingSourceType {
    /** Approved monthly depreciation preview. */
    DEPRECIATION,
    /** Approved impairment preview. */
    IMPAIRMENT,
    /** Operationally confirmed, non-posting disposal. */
    DISPOSAL
}