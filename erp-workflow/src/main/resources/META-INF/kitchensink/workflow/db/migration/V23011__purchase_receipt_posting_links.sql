-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE workflow_purchase_receipt_posting (
    entity_id BIGINT NOT NULL,
    procurement_receipt_id BIGINT NOT NULL,
    inventory_receipt_id BIGINT NOT NULL,
    inventory_movement_id BIGINT NOT NULL,
    destination_bin_id BIGINT NOT NULL,
    received_on DATE NOT NULL,
    currency VARCHAR(3) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_workflow_purchase_receipt_posting PRIMARY KEY (entity_id, procurement_receipt_id),
    CONSTRAINT uq_workflow_purchase_receipt_posting_receipt UNIQUE (entity_id, inventory_receipt_id),
    CONSTRAINT uq_workflow_purchase_receipt_posting_movement UNIQUE (entity_id, inventory_movement_id),
    CONSTRAINT fk_workflow_purchase_receipt_posting_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_purchase_receipt_posting_ids CHECK (
        entity_id > 0 AND procurement_receipt_id > 0 AND inventory_receipt_id > 0
        AND inventory_movement_id > 0 AND destination_bin_id > 0),
    CONSTRAINT ck_workflow_purchase_receipt_posting_currency CHECK (
        LENGTH(currency) = 3 AND currency = UPPER(currency)),
    CONSTRAINT ck_workflow_purchase_receipt_posting_hash CHECK (
        LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash)),
    CONSTRAINT ck_workflow_purchase_receipt_posting_actor CHECK (LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);

CREATE TABLE workflow_purchase_receipt_posting_line (
    entity_id BIGINT NOT NULL,
    procurement_receipt_id BIGINT NOT NULL,
    procurement_receipt_line_number INTEGER NOT NULL,
    inventory_receipt_line_number INTEGER NOT NULL,
    inventory_movement_line_number INTEGER NOT NULL,
    journal_id BIGINT,
    source_extension DECIMAL(19, 2) NOT NULL,
    base_quantity DECIMAL(19, 6) NOT NULL,
    unit_cost DECIMAL(19, 6) NOT NULL,
    CONSTRAINT pk_workflow_purchase_receipt_posting_line PRIMARY KEY (
        entity_id, procurement_receipt_id, procurement_receipt_line_number),
    CONSTRAINT uq_workflow_purchase_receipt_posting_journal UNIQUE (entity_id, journal_id),
    CONSTRAINT fk_workflow_purchase_receipt_posting_line_posting FOREIGN KEY (
        entity_id, procurement_receipt_id)
        REFERENCES workflow_purchase_receipt_posting (entity_id, procurement_receipt_id),
    CONSTRAINT ck_workflow_purchase_receipt_posting_line_values CHECK (
        procurement_receipt_line_number > 0 AND inventory_receipt_line_number > 0
        AND inventory_movement_line_number > 0 AND source_extension >= 0
        AND base_quantity > 0 AND unit_cost >= 0
        AND ((source_extension = 0 AND journal_id IS NULL)
            OR (source_extension > 0 AND journal_id IS NOT NULL AND journal_id > 0)))
);

CREATE INDEX ix_workflow_purchase_receipt_posting_movement
    ON workflow_purchase_receipt_posting_line (entity_id, inventory_movement_line_number);