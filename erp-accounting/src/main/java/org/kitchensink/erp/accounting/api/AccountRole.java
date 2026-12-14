// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/**
 * Stable business roles mapped to entity chart accounts.
 * Downstream modules resolve ledger accounts through these roles instead of
 * hard-coded account identifiers or codes.
 */
public enum AccountRole {
    /** Bank or cash control account. */
    CASH,
    /** Trade receivables control. */
    ACCOUNTS_RECEIVABLE,
    /** Trade payables control. */
    ACCOUNTS_PAYABLE,
    /** On-hand inventory asset. */
    INVENTORY,
    /** Goods received not invoiced (receipt accrual). */
    RECEIPT_ACCRUAL,
    /** Recoverable input VAT / sales tax asset. */
    INPUT_VAT,
    /** Output VAT / sales tax liability. */
    OUTPUT_VAT,
    /** Product or service revenue. */
    REVENUE,
    /** Cost of goods sold expense. */
    COGS,
    /** Default operating expense. */
    EXPENSE
}
