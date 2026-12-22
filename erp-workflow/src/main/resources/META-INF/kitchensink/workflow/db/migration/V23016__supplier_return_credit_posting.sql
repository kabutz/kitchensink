-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE workflow_supplier_return_posting (
    entity_id BIGINT NOT NULL,
    supplier_return_id BIGINT NOT NULL,
    supplier_return_reference VARCHAR(40) NOT NULL,
    credit_note_id BIGINT NOT NULL,
    credit_note_reference VARCHAR(40) NOT NULL,
    invoice_id BIGINT NOT NULL,
    invoice_reference VARCHAR(40) NOT NULL,
    procurement_receipt_id BIGINT NOT NULL,
    receipt_line_number INTEGER NOT NULL,
    inventory_receipt_id BIGINT NOT NULL,
    inventory_movement_id BIGINT NOT NULL,
    inventory_source_bin_id BIGINT NOT NULL,
    returned_on DATE NOT NULL,
    credit_date DATE NOT NULL,
    return_unit_code VARCHAR(20) NOT NULL,
    return_quantity DECIMAL(19, 6) NOT NULL,
    base_unit_code VARCHAR(20) NOT NULL,
    base_quantity DECIMAL(19, 6) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    inventory_value_removed DECIMAL(19, 2) NOT NULL,
    credit_net_amount DECIMAL(19, 2) NOT NULL,
    credit_tax_amount DECIMAL(19, 2) NOT NULL,
    credit_gross_amount DECIMAL(19, 2) NOT NULL,
    receipt_accrual_journal_id BIGINT NOT NULL,
    invoice_journal_id BIGINT NOT NULL,
    return_journal_id BIGINT,
    credit_journal_id BIGINT NOT NULL,
    request_hash CHAR(64) NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    CONSTRAINT pk_workflow_supplier_return_posting PRIMARY KEY (entity_id, supplier_return_id),
    CONSTRAINT uq_workflow_supplier_return_credit UNIQUE (entity_id, credit_note_id),
    CONSTRAINT uq_workflow_supplier_return_movement UNIQUE (entity_id, inventory_movement_id),
    CONSTRAINT uq_workflow_supplier_return_journal UNIQUE (entity_id, return_journal_id),
    CONSTRAINT uq_workflow_supplier_credit_journal UNIQUE (entity_id, credit_journal_id),
    CONSTRAINT fk_workflow_supplier_return_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_supplier_return_identity CHECK (
        entity_id > 0 AND supplier_return_id > 0 AND credit_note_id > 0 AND invoice_id > 0
        AND procurement_receipt_id > 0 AND receipt_line_number > 0 AND inventory_receipt_id > 0
        AND inventory_movement_id > 0 AND inventory_source_bin_id > 0
        AND receipt_accrual_journal_id > 0 AND invoice_journal_id > 0
        AND credit_journal_id > 0),
    CONSTRAINT ck_workflow_supplier_return_amounts CHECK (
        return_quantity > 0 AND base_quantity > 0 AND inventory_value_removed >= 0
        AND ((inventory_value_removed = 0 AND return_journal_id IS NULL)
            OR (inventory_value_removed > 0 AND return_journal_id IS NOT NULL AND return_journal_id > 0))
        AND credit_net_amount >= 0 AND credit_tax_amount >= 0
        AND credit_gross_amount = credit_net_amount + credit_tax_amount),
    CONSTRAINT ck_workflow_supplier_return_currency CHECK (
        LENGTH(currency) = 3 AND currency = UPPER(currency)),
    CONSTRAINT ck_workflow_supplier_return_hash CHECK (
        LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash)),
    CONSTRAINT ck_workflow_supplier_return_actor CHECK (LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);

CREATE TABLE workflow_supplier_return_posting_allocation (
    entity_id BIGINT NOT NULL,
    supplier_return_id BIGINT NOT NULL,
    sequence_number INTEGER NOT NULL,
    movement_line_number INTEGER NOT NULL,
    source_layer_id BIGINT NOT NULL,
    batch_code VARCHAR(60) NOT NULL,
    serial_code VARCHAR(60),
    quantity DECIMAL(19, 6) NOT NULL,
    unit_cost DECIMAL(19, 6) NOT NULL,
    extended_cost DECIMAL(19, 2) NOT NULL,
    CONSTRAINT pk_workflow_supplier_return_allocation PRIMARY KEY (entity_id, supplier_return_id, sequence_number),
    CONSTRAINT uq_workflow_supplier_return_layer UNIQUE (entity_id, supplier_return_id, source_layer_id),
    CONSTRAINT uq_workflow_supplier_return_line UNIQUE (entity_id, supplier_return_id, movement_line_number),
    CONSTRAINT fk_workflow_supplier_return_allocation FOREIGN KEY (entity_id, supplier_return_id)
        REFERENCES workflow_supplier_return_posting(entity_id, supplier_return_id),
    CONSTRAINT ck_workflow_supplier_return_allocation CHECK (
        entity_id > 0 AND supplier_return_id > 0 AND sequence_number > 0 AND movement_line_number > 0
        AND source_layer_id > 0 AND quantity > 0 AND unit_cost >= 0 AND extended_cost >= 0
        AND LENGTH(TRIM(batch_code)) BETWEEN 1 AND 60)
);
