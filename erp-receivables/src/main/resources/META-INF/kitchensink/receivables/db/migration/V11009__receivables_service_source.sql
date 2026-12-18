-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_ck;
ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_type_ck;
ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_type_ck CHECK (
    source_type IN ('SALES', 'MANUAL', 'SUBSCRIPTION', 'SERVICE')
);
ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_ck CHECK (
    (source_type = 'SALES' AND sales_order_id IS NOT NULL)
    OR (source_type IN ('MANUAL', 'SUBSCRIPTION', 'SERVICE') AND sales_order_id IS NULL)
);
