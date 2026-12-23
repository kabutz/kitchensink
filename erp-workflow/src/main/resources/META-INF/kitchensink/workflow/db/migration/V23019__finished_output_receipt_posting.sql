-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE workflow_finished_output_posting (
    entity_id BIGINT NOT NULL,
    output_event_id BIGINT NOT NULL,
    report_request_fingerprint CHAR(64) NOT NULL,
    destination_bin_id BIGINT NOT NULL,
    receipt_date DATE NOT NULL,
    inventory_receipt_id BIGINT NOT NULL,
    inventory_movement_id BIGINT NOT NULL,
    inventory_reference VARCHAR(20) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_workflow_finished_output_posting PRIMARY KEY (entity_id, output_event_id),
    CONSTRAINT uq_workflow_finished_output_receipt UNIQUE (entity_id, inventory_receipt_id),
    CONSTRAINT uq_workflow_finished_output_movement UNIQUE (entity_id, inventory_movement_id),
    CONSTRAINT fk_workflow_finished_output_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_finished_output_ids CHECK (
        entity_id > 0 AND output_event_id > 0 AND destination_bin_id > 0
        AND inventory_receipt_id > 0 AND inventory_movement_id > 0),
    CONSTRAINT ck_workflow_finished_output_reference CHECK (
        LENGTH(TRIM(inventory_reference)) BETWEEN 1 AND 20),
    CONSTRAINT ck_workflow_finished_output_currency CHECK (
        LENGTH(currency) = 3 AND currency = UPPER(currency)),
    CONSTRAINT ck_workflow_finished_output_fingerprints CHECK (
        LENGTH(report_request_fingerprint) = 64 AND report_request_fingerprint = LOWER(report_request_fingerprint)
        AND LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash)),
    CONSTRAINT ck_workflow_finished_output_actor CHECK (LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);

CREATE TABLE workflow_finished_output_posting_line (
    entity_id BIGINT NOT NULL,
    output_event_id BIGINT NOT NULL,
    output_line_number INTEGER NOT NULL,
    inventory_receipt_line_number INTEGER NOT NULL,
    inventory_movement_line_number INTEGER NOT NULL,
    sku_id BIGINT NOT NULL,
    base_quantity DECIMAL(19, 6) NOT NULL,
    unit_cost DECIMAL(19, 6) NOT NULL,
    extended_cost DECIMAL(19, 2) NOT NULL,
    lot_code VARCHAR(60),
    expires_on DATE,
    serial_code VARCHAR(60),
    CONSTRAINT pk_workflow_finished_output_posting_line PRIMARY KEY (
        entity_id, output_event_id, inventory_movement_line_number),
    CONSTRAINT fk_workflow_finished_output_posting_line_posting FOREIGN KEY (entity_id, output_event_id)
        REFERENCES workflow_finished_output_posting (entity_id, output_event_id),
    CONSTRAINT ck_workflow_finished_output_posting_line_ids CHECK (
        output_line_number > 0 AND inventory_receipt_line_number > 0
        AND inventory_movement_line_number > 0 AND sku_id > 0),
    CONSTRAINT ck_workflow_finished_output_posting_line_values CHECK (
        base_quantity > 0 AND unit_cost >= 0 AND extended_cost >= 0),
    CONSTRAINT ck_workflow_finished_output_posting_line_tracking CHECK (
        (lot_code IS NULL OR LENGTH(TRIM(lot_code)) BETWEEN 1 AND 60)
        AND (serial_code IS NULL OR LENGTH(TRIM(serial_code)) BETWEEN 1 AND 60)
        AND NOT (lot_code IS NOT NULL AND serial_code IS NOT NULL)
        AND (lot_code IS NOT NULL OR expires_on IS NULL)
        AND (serial_code IS NULL OR (base_quantity = 1 AND expires_on IS NULL)))
);

CREATE INDEX ix_workflow_finished_output_source_line
    ON workflow_finished_output_posting_line (entity_id, output_event_id, output_line_number);