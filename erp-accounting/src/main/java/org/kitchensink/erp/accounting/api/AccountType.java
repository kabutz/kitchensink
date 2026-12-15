// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** Financial statement classification for a ledger account. */
public enum AccountType {
    /** Assets and expenses normally carry debit balances. */
    ASSET,
    /** Liabilities and equity normally carry credit balances. */
    LIABILITY,
    /** Equity and retained earnings. */
    EQUITY,
    /** Income accounts reported in profit and loss. */
    REVENUE,
    /** Operating and cost accounts reported in profit and loss. */
    EXPENSE
}
