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
    /** Asset balance for production costs not yet released to completed output or scrap. */
    WORK_IN_PROGRESS,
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
    EXPENSE,
    /** Gross expense for approved payroll runs. */
    PAYROLL_EXPENSE,
    /** Expense for costs assigned to accepted production scrap. */
    PRODUCTION_SCRAP_EXPENSE,
    /** Illustrative payroll withholding liability; this is not a tax determination. */
    ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE,
    /** Net amount payable to employees from approved payroll runs. */
    NET_PAYROLL_PAYABLE,
    /** Expense for approved employee reimbursement runs. */
    EMPLOYEE_REIMBURSEMENT_EXPENSE,
    /** Amount payable to employees for approved reimbursement runs. */
    EMPLOYEE_REIMBURSEMENT_PAYABLE,
    /** Gross capitalized fixed-asset cost. */
    FIXED_ASSET_COST,
    /** Credit-balance contra-asset for accumulated depreciation. */
    ACCUMULATED_DEPRECIATION,
    /** Expense for accepted depreciation. */
    DEPRECIATION_EXPENSE,
    /** Credit-balance contra-asset for accumulated impairment. */
    ACCUMULATED_IMPAIRMENT,
    /** Expense for accepted impairment. */
    IMPAIRMENT_LOSS,
    /** Non-cash proceeds receivable or clearing for asset disposals. */
    ASSET_DISPOSAL_CLEARING,
    /** Gain on fixed-asset derecognition. */
    ASSET_DISPOSAL_GAIN,
    /** Loss on fixed-asset derecognition. */
    ASSET_DISPOSAL_LOSS
}
