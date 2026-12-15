-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE accounting_account_mapping (
    entity_id BIGINT NOT NULL,
    role VARCHAR(32) NOT NULL,
    account_id BIGINT NOT NULL,
    changed_by VARCHAR(40) NOT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_id, role),
    CONSTRAINT ck_account_mapping_role CHECK (role IN (
        'CASH', 'ACCOUNTS_RECEIVABLE', 'ACCOUNTS_PAYABLE', 'INVENTORY',
        'RECEIPT_ACCRUAL', 'INPUT_VAT', 'OUTPUT_VAT', 'REVENUE', 'COGS', 'EXPENSE')),
    CONSTRAINT fk_account_mapping_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT fk_account_mapping_account FOREIGN KEY (entity_id, account_id)
        REFERENCES accounting_account(entity_id, id)
);

-- Seed entity 1 mappings to the walking-skeleton chart (codes remain configurable).
INSERT INTO accounting_account_mapping (entity_id, role, account_id, changed_by)
SELECT a.entity_id, m.role, a.id, 'system'
FROM accounting_account a
JOIN (
    SELECT 'CASH' AS role, '1000' AS code UNION ALL
    SELECT 'ACCOUNTS_RECEIVABLE', '1100' UNION ALL
    SELECT 'INVENTORY', '1200' UNION ALL
    SELECT 'INPUT_VAT', '1300' UNION ALL
    SELECT 'ACCOUNTS_PAYABLE', '2000' UNION ALL
    SELECT 'RECEIPT_ACCRUAL', '2100' UNION ALL
    SELECT 'OUTPUT_VAT', '2200' UNION ALL
    SELECT 'REVENUE', '4000' UNION ALL
    SELECT 'COGS', '5000' UNION ALL
    SELECT 'EXPENSE', '6000'
) m ON a.code = m.code
WHERE a.entity_id = 1;
