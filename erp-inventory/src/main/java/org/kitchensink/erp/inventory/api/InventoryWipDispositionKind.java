// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Identifies one event type in Inventory's shared WIP source-line disposition stream. */
public enum InventoryWipDispositionKind {
    /** Source quantity allocated to a verified production event. */
    PRODUCTION,
    /** Unused source quantity returned from verified WIP. */
    RETURN
}