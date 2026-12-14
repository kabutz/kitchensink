// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/**
 * Simulated dunning severity for overdue open invoices.
 * L1 from 1 day overdue, L2 from 30, L3 from 60 (non-posting, local only).
 */
public enum DunningLevel {
    /** First reminder once the invoice is at least one day past due. */
    L1,
    /** Escalation from 30 days overdue. */
    L2,
    /** Final simulated escalation from 60 days overdue. */
    L3
}
