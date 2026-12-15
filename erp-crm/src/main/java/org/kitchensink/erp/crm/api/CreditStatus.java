// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/** Illustrative CRM credit review state; it is not a lending or accounting decision. */
public enum CreditStatus {
    /** No credit review has been recorded. */
    UNASSESSED,
    /** The account is marked eligible for simulated credit terms. */
    APPROVED,
    /** New credit activity should be held for review. */
    ON_HOLD,
    /** The account is marked ineligible for simulated credit terms. */
    REJECTED
}
