// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Independent calculation and evidence states for the on-hand turns ratio. */
public enum InventoryTurnsStatus {
    /** Both owner sources are complete and a nonnegative COGS amount has a positive inventory denominator. */
    CALCULATED,
    /** Complete sources report no average on-hand carrying value, so division is undefined. */
    NO_INVENTORY_DENOMINATOR,
    /** Complete Accounting evidence reports negative net COGS, so no turnover ratio is shown. */
    NEGATIVE_NET_COGS,
    /** Inventory or Accounting evidence is missing, incomplete, or inconsistent. */
    UNAVAILABLE
}