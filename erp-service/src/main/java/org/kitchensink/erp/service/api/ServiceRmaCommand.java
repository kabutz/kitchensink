// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Allowed administrator commands for a persisted Service RMA. */
public enum ServiceRmaCommand {
    /** Authorizes the customer's return request. */
    AUTHORIZE,
    /** Declines the return request. */
    DECLINE,
    /** Records operator-confirmed arrival in Service custody without an Inventory receipt. */
    RECORD_RECEIPT,
    /** Closes an RMA after its receipt has been recorded. */
    CLOSE
}