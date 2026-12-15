// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Explicit financial boundary for assets registered before fixed-asset posting mappings are accepted. */
public enum AssetLedgerStatus {
    /** No fixed-asset capitalization or follow-up journal has been created. */
    NOT_POSTED,
    /** A financial estimate exists but requires an accepted posting path. */
    PREVIEW_ONLY
}