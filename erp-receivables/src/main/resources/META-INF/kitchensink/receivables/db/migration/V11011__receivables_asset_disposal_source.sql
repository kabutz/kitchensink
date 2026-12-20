-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_ck;
ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_type_ck;
ALTER TABLE receivables_invoice ALTER COLUMN source_type VARCHAR(16) NOT NULL;
ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_type_ck CHECK (
    source_type IN ('SALES', 'MANUAL', 'SUBSCRIPTION', 'SERVICE', 'ASSET_DISPOSAL')
);
ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_ck CHECK (
    (source_type = 'SALES' AND sales_order_id IS NOT NULL)
    OR (source_type IN ('MANUAL', 'SUBSCRIPTION', 'SERVICE', 'ASSET_DISPOSAL') AND sales_order_id IS NULL)
);

-- Immutable buyer-obligation assertion for one confirmed Assets disposal. No Assets or Workflow
-- foreign key: the disposal identifier is verified by Workflow through the public Assets contract.
CREATE TABLE receivables_asset_disposal (
    entity_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    confirmed_disposal_id BIGINT NOT NULL,
    buyer_obligation_reference VARCHAR(80) NOT NULL,
    tax_category VARCHAR(30) NOT NULL,
    asserted_by VARCHAR(40) NOT NULL,
    asserted_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_id, invoice_id),
    CONSTRAINT receivables_asset_disposal_disposal_uq UNIQUE (entity_id, confirmed_disposal_id),
    CONSTRAINT receivables_asset_disposal_invoice_fk FOREIGN KEY (entity_id, invoice_id)
        REFERENCES receivables_invoice (entity_id, id),
    CONSTRAINT receivables_asset_disposal_positive_ck CHECK (confirmed_disposal_id > 0)
);
