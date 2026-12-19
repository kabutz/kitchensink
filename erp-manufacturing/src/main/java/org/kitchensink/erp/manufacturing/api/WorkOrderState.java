// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Work-order lifecycle states; completion does not receive finished stock. */
public enum WorkOrderState {
    /** Draft has not been released. */
    DRAFT,
    /** Released by workflow; this pure state rule does not reserve stock. */
    RELEASED,
    /** Production has started; this pure state rule does not issue stock. */
    IN_PROGRESS,
    /** Production met its operation-cost completion gate; this state does not receive finished stock. */
    COMPLETED,
    /** Work was cancelled before production started. */
    CANCELLED
}