-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_ck;
ALTER TABLE receivables_invoice ADD COLUMN source_type_replacement VARCHAR(12);
UPDATE receivables_invoice SET source_type_replacement = source_type;
ALTER TABLE receivables_invoice ALTER COLUMN source_type_replacement SET NOT NULL;
ALTER TABLE receivables_invoice DROP COLUMN source_type;
ALTER TABLE receivables_invoice RENAME COLUMN source_type_replacement TO source_type;

ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_ck CHECK (
    (source_type = 'SALES' AND sales_order_id IS NOT NULL)
    OR (source_type IN ('MANUAL', 'SERVICE') AND sales_order_id IS NULL)
);