-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE payables_invoice_receipt_allocation (
    entity_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    invoice_line_number INTEGER NOT NULL,
    procurement_receipt_id BIGINT NOT NULL CHECK (procurement_receipt_id > 0),
    receipt_line_number INTEGER NOT NULL CHECK (receipt_line_number > 0),
    matched_base_quantity DECIMAL(19, 6) NOT NULL CHECK (matched_base_quantity > 0),
    functional_currency_source_amount DECIMAL(19, 2)
        CHECK (functional_currency_source_amount IS NULL OR functional_currency_source_amount >= 0),
    PRIMARY KEY (entity_id, invoice_id, invoice_line_number, procurement_receipt_id, receipt_line_number),
    FOREIGN KEY (entity_id, invoice_id, invoice_line_number)
        REFERENCES payables_invoice_line(entity_id, invoice_id, line_number)
);

CREATE INDEX payables_invoice_receipt_allocation_source_ix
    ON payables_invoice_receipt_allocation(entity_id, procurement_receipt_id, receipt_line_number, invoice_id);