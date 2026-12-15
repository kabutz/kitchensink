// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

/** Return authorization decision lifecycle; approval does not receive stock or issue a credit. */
public enum SalesReturnStatus {
    /** Requested and awaiting an administrator decision. */
    REQUESTED,
    /** Approved for later receipt through the Inventory/Workflow boundary. */
    APPROVED,
    /** Rejected; its quantity no longer reserves return eligibility. */
    REJECTED
}
