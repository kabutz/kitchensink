// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Persisted Service RMA case states; receipt records custody only and does not post stock. */
public enum ServiceRmaStatus {
    /** RMA request recorded and awaiting an authorization decision. */
    REQUESTED,
    /** RMA is authorized for the customer to return the installed equipment. */
    AUTHORIZED,
    /** RMA request was declined and is terminal. */
    DECLINED,
    /** Operator recorded physical arrival into Service custody. */
    RECEIVED,
    /** RMA recordkeeping is closed after receipt. */
    CLOSED
}