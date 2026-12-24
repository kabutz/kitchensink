// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Indicates whether immutable Inventory movement evidence proves every requested daily value. */
public enum InventoryValuationCompleteness {
    /** Movement history reconciles to current on-hand quantities and FIFO value. */
    COMPLETE,
    /** Missing, inconsistent, or impossible movement history prevents a trustworthy series. */
    INCOMPLETE
}