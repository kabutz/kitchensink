// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Pure warranty eligibility result; it is not a ticket disposition or billing decision. */
public enum WarrantyCoverageStatus {
    /** Ticket date precedes the inclusive coverage start. */
    NOT_YET_ACTIVE,
    /** Ticket date follows the inclusive coverage end. */
    EXPIRED,
    /** Ticket issue code is excluded while coverage dates are active. */
    EXCLUDED,
    /** Ticket date and issue code are covered by the snapshot terms. */
    COVERED
}