// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

/** Availability of immutable receipt-time supplier price evidence for matching. */
public enum PurchaseReceiptValuationStatus {
    /** Source price is recorded in the entity's functional currency; no posting is implied. */
    AVAILABLE,
    /** Source price is recorded in a foreign currency and must not be used for valuation. */
    HELD,
    /** Historical receipt predates the snapshot schema and has no recoverable source price evidence. */
    UNAVAILABLE
}