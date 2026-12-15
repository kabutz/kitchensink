// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Inventory document categories whose status history is publicly readable. */
public enum InventoryDocumentType {
    /** Goods receipt document. */
    RECEIPT,
    /** Inter-bin transfer document. */
    TRANSFER,
    /** Physical cycle-count document. */
    COUNT
}