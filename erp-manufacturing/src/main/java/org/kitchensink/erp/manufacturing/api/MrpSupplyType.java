// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Caller-supplied source classification for quantity available to MRP. */
public enum MrpSupplyType {
    /** Current usable stock available no later than the planning date. */
    ON_HAND,
    /** An open confirmed supplier quantity with a future availability date. */
    CONFIRMED_PURCHASE,
    /** An open firm work-order quantity with a future availability date. */
    FIRM_WORK_ORDER
}