// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** A depreciation preview can be operationally accepted but remains unposted to the general ledger. */
public enum DepreciationPreviewStatus {
    /** Calculated and awaiting register acceptance. */
    PREVIEW,
    /** Accepted for Assets calculations only; no journal has been posted. */
    APPROVED_PREVIEW
}