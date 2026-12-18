-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE accounting_account_mapping DROP CONSTRAINT ck_account_mapping_role;
ALTER TABLE accounting_account_mapping ALTER COLUMN role VARCHAR(64) NOT NULL;
ALTER TABLE accounting_account_mapping ADD CONSTRAINT ck_account_mapping_role CHECK (role IN (
    'CASH', 'ACCOUNTS_RECEIVABLE', 'ACCOUNTS_PAYABLE', 'INVENTORY',
    'RECEIPT_ACCRUAL', 'INPUT_VAT', 'OUTPUT_VAT', 'REVENUE', 'COGS', 'EXPENSE',
    'PAYROLL_EXPENSE', 'ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE', 'NET_PAYROLL_PAYABLE',
    'EMPLOYEE_REIMBURSEMENT_EXPENSE', 'EMPLOYEE_REIMBURSEMENT_PAYABLE'
));

-- Keep the existing seeded entity chart useful while requiring explicit role mapping.
INSERT INTO accounting_account (entity_id, code, name, account_type, created_by) VALUES
    (1, '2300', 'Illustrative payroll withholding payable', 'LIABILITY', 'system'),
    (1, '2310', 'Net payroll payable', 'LIABILITY', 'system'),
    (1, '2320', 'Employee reimbursement payable', 'LIABILITY', 'system'),
    (1, '6100', 'Payroll expense', 'EXPENSE', 'system'),
    (1, '6110', 'Employee reimbursement expense', 'EXPENSE', 'system');