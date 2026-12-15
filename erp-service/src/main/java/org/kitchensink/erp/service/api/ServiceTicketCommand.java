// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Explicit commands supported by the diagnostic-only Service ticket lifecycle. */
public enum ServiceTicketCommand {
    /** Begins diagnostic or labour-only work. */
    START_WORK,
    /** Pauses work while parts are arranged elsewhere. */
    WAIT_FOR_PARTS,
    /** Resumes work after the external parts dependency is resolved. */
    RESUME_WORK,
    /** Completes work that required no stock effect. */
    COMPLETE_NO_PARTS,
    /** Reopens a completed no-parts ticket for further diagnosis. */
    REOPEN,
    /** Cancels an open ticket before work begins. */
    CANCEL
}