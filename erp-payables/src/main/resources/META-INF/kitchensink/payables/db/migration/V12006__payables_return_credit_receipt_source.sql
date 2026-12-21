-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE payables_credit_line ADD COLUMN supplier_return_id BIGINT;
ALTER TABLE payables_credit_line ADD COLUMN procurement_receipt_id BIGINT;
ALTER TABLE payables_credit_line ADD COLUMN receipt_line_number INTEGER;
ALTER TABLE payables_credit_line ADD COLUMN receipt_accrual_journal_id BIGINT;
ALTER TABLE payables_credit_line ADD COLUMN return_base_quantity DECIMAL(19, 6);
ALTER TABLE payables_credit_line ADD COLUMN receipt_source_accrual_amount DECIMAL(19, 2);

ALTER TABLE payables_credit_line ADD CONSTRAINT payables_credit_return_source_ck CHECK (
    (supplier_return_id IS NULL AND procurement_receipt_id IS NULL AND receipt_line_number IS NULL
        AND receipt_accrual_journal_id IS NULL AND return_base_quantity IS NULL
        AND receipt_source_accrual_amount IS NULL)
    OR
    (supplier_return_id IS NOT NULL AND supplier_return_id > 0
        AND procurement_receipt_id IS NOT NULL AND procurement_receipt_id > 0
        AND receipt_line_number IS NOT NULL AND receipt_line_number > 0
        AND ((receipt_accrual_journal_id IS NOT NULL AND receipt_accrual_journal_id > 0)
            OR (receipt_accrual_journal_id IS NULL AND receipt_source_accrual_amount = 0))
        AND return_base_quantity IS NOT NULL AND return_base_quantity > 0
        AND receipt_source_accrual_amount IS NOT NULL AND receipt_source_accrual_amount >= 0)
);

CREATE INDEX payables_credit_return_source_ix
    ON payables_credit_line(entity_id, supplier_return_id, credit_id);