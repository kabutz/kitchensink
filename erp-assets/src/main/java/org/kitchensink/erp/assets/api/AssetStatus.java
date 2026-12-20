// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Operational asset register state; it does not imply a posted accounting entry. */
public enum AssetStatus {
    /** Registered but not operationally in service. */
    DRAFT,
    /** Operational asset with a separate, evidence-derived ledger status. */
    IN_SERVICE,
    /** Removed from the operational register with a disposal preview. */
    DISPOSED
}