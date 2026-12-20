// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Persisted Service desk states, including distinct completion outcomes for no-parts and parts work. */
public enum ServiceTicketState {
    /** Ticket has been recorded but work has not started. */
    OPEN,
    /** Service repair work is in progress. */
    IN_PROGRESS,
    /** Work is paused pending an external parts workflow; no stock is reserved by Service. */
    WAITING_FOR_PARTS,
    /** Diagnostic/labour-only work completed without parts consumption. */
    COMPLETED_NO_PARTS,
    /** Verified billable work completed with ticket-linked Inventory part issues. */
    COMPLETED_WITH_PARTS,
    /** Ticket cancelled before work began. */
    CANCELLED
}