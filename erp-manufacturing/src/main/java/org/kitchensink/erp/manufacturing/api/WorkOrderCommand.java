// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Requested descriptive transition for a future persisted production work order. */
public enum WorkOrderCommand {
    /** Transition a draft to released. */
    RELEASE,
    /** Transition a released order to in-progress. */
    START,
    /** Transition an in-progress order to completed. */
    COMPLETE,
    /** Cancel before production starts. */
    CANCEL
}