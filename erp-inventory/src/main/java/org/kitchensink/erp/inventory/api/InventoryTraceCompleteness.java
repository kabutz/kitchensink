// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Completeness of an entity-scoped movement trace at one snapshot cutoff. */
public enum InventoryTraceCompleteness {
    /** All matching rows are reachable within the requested page size and page bound. */
    COMPLETE,
    /** The exact total is known, but the page bound prevents traversing every matching row. */
    INCOMPLETE,
    /** The batch exists, but no movement evidence exists at or before the snapshot cutoff. */
    UNAVAILABLE
}