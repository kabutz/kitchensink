// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Physical inventory effect; none of these states asserts a journal was posted. */
public enum StockEffectType {
    /** Stock and inventory value leave the entity's bins. */
    SHIPMENT_ISSUE,
    /** Resalable returned stock and its captured value re-enter a bin. */
    RETURN_RESTOCK,
    /** Damaged goods leave quarantine without increasing on-hand stock or value. */
    RETURN_SCRAP
}
