// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/** Financial outcome for one immutable Inventory movement line. */
public enum MovementCostPostingStatus {
    /** A positive cost was posted to the ledger. */
    POSTED,
    /** The physical issue had no extended cost and correctly created no journal. */
    NO_VALUE
}