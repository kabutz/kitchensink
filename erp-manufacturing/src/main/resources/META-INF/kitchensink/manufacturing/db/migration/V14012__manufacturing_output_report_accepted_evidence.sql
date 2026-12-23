-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE manufacturing_output_report_line
    ADD COLUMN value_availability VARCHAR(11) DEFAULT 'UNAVAILABLE' NOT NULL;
ALTER TABLE manufacturing_output_report_line
    ADD COLUMN accepted_value_currency CHAR(3);
ALTER TABLE manufacturing_output_report_line
    ADD COLUMN accepted_value_amount VARCHAR(240);
ALTER TABLE manufacturing_output_report_line
    ADD COLUMN tracking_policy VARCHAR(6);
ALTER TABLE manufacturing_output_report_line
    ADD COLUMN tracking_lot_code VARCHAR(60);
ALTER TABLE manufacturing_output_report_line
    ADD COLUMN tracking_expiry_date DATE;
ALTER TABLE manufacturing_output_report_line
    ADD CONSTRAINT ck_mfg_output_report_value_availability
        CHECK (value_availability IN ('AVAILABLE', 'UNAVAILABLE'));
ALTER TABLE manufacturing_output_report_line
    ADD CONSTRAINT ck_mfg_output_report_accepted_value
        CHECK ((value_availability = 'AVAILABLE' AND accepted_value_currency IS NOT NULL
                    AND accepted_value_amount IS NOT NULL)
            OR (value_availability = 'UNAVAILABLE' AND accepted_value_currency IS NULL
                    AND accepted_value_amount IS NULL));
ALTER TABLE manufacturing_output_report_line
    ADD CONSTRAINT ck_mfg_output_report_tracking_policy
        CHECK (tracking_policy IS NULL OR tracking_policy IN ('BULK', 'LOT', 'SERIAL'));
ALTER TABLE manufacturing_output_report_line
    ADD CONSTRAINT ck_mfg_output_report_tracking_identity
        CHECK ((tracking_policy IS NULL AND tracking_lot_code IS NULL AND tracking_expiry_date IS NULL)
            OR (tracking_policy = 'BULK' AND tracking_lot_code IS NULL AND tracking_expiry_date IS NULL)
            OR (tracking_policy = 'LOT' AND tracking_lot_code IS NOT NULL)
            OR (tracking_policy = 'SERIAL' AND tracking_lot_code IS NULL AND tracking_expiry_date IS NULL));
ALTER TABLE manufacturing_output_report_line
    ADD CONSTRAINT uq_mfg_output_report_line_tracking_sku UNIQUE
        (output_report_id, entity_id, work_order_id, line_number, sku_id);

CREATE TABLE manufacturing_output_report_material_evidence (
    entity_id BIGINT NOT NULL,
    work_order_id BIGINT NOT NULL,
    output_report_id BIGINT NOT NULL,
    report_line_number INTEGER NOT NULL,
    evidence_number INTEGER NOT NULL,
    workflow_event_id BIGINT NOT NULL,
    issue_movement_id BIGINT NOT NULL,
    issue_line_number INTEGER NOT NULL,
    inventory_sequence INTEGER,
    quantity VARCHAR(240) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    allocated_source_cost VARCHAR(240),
    PRIMARY KEY (output_report_id, report_line_number, evidence_number),
    CONSTRAINT uq_mfg_output_report_material_event UNIQUE (entity_id, workflow_event_id),
    CONSTRAINT fk_mfg_output_report_material_line FOREIGN KEY
        (output_report_id, entity_id, work_order_id, report_line_number)
        REFERENCES manufacturing_output_report_line (output_report_id, entity_id, work_order_id, line_number),
    CONSTRAINT ck_mfg_output_report_material_numbers CHECK
        (report_line_number > 0 AND evidence_number > 0 AND workflow_event_id > 0
            AND issue_movement_id > 0 AND issue_line_number > 0),
    CONSTRAINT ck_mfg_output_report_material_hash CHECK (CHAR_LENGTH(request_hash) = 64),
    CONSTRAINT ck_mfg_output_report_material_inventory_event CHECK
        ((inventory_sequence IS NULL AND allocated_source_cost IS NULL)
            OR (inventory_sequence IS NOT NULL AND inventory_sequence > 0
                AND allocated_source_cost IS NOT NULL))
);

CREATE TABLE manufacturing_output_report_operation_cost_share (
    entity_id BIGINT NOT NULL,
    work_order_id BIGINT NOT NULL,
    output_report_id BIGINT NOT NULL,
    report_line_number INTEGER NOT NULL,
    operation_allocation_id BIGINT NOT NULL,
    amount VARCHAR(240) NOT NULL,
    PRIMARY KEY (output_report_id, report_line_number, operation_allocation_id),
    CONSTRAINT fk_mfg_output_report_operation_share_line FOREIGN KEY
        (output_report_id, entity_id, work_order_id, report_line_number)
        REFERENCES manufacturing_output_report_line (output_report_id, entity_id, work_order_id, line_number),
    CONSTRAINT fk_mfg_output_report_operation_share_allocation FOREIGN KEY
        (output_report_id, operation_allocation_id)
        REFERENCES manufacturing_output_report_operation_allocation (output_report_id, operation_allocation_id),
    CONSTRAINT ck_mfg_output_report_operation_share_numbers CHECK
        (report_line_number > 0 AND operation_allocation_id > 0)
);

CREATE TABLE manufacturing_output_report_residual_operation_cost_share (
    entity_id BIGINT NOT NULL,
    work_order_id BIGINT NOT NULL,
    output_report_id BIGINT NOT NULL,
    operation_allocation_id BIGINT NOT NULL,
    amount VARCHAR(240) NOT NULL,
    PRIMARY KEY (output_report_id, operation_allocation_id),
    CONSTRAINT fk_mfg_output_report_residual_share_report FOREIGN KEY
        (output_report_id, entity_id, work_order_id)
        REFERENCES manufacturing_output_report (id, entity_id, work_order_id),
    CONSTRAINT fk_mfg_output_report_residual_share_allocation FOREIGN KEY
        (output_report_id, operation_allocation_id)
        REFERENCES manufacturing_output_report_operation_allocation (output_report_id, operation_allocation_id),
    CONSTRAINT ck_mfg_output_report_residual_share_allocation CHECK (operation_allocation_id > 0)
);

CREATE TABLE manufacturing_output_report_serial_identity (
    entity_id BIGINT NOT NULL,
    work_order_id BIGINT NOT NULL,
    output_report_id BIGINT NOT NULL,
    report_line_number INTEGER NOT NULL,
    serial_number INTEGER NOT NULL,
    sku_id BIGINT NOT NULL,
    serial_code VARCHAR(60) NOT NULL,
    PRIMARY KEY (output_report_id, report_line_number, serial_number),
    CONSTRAINT uq_mfg_output_report_serial_identity UNIQUE (entity_id, sku_id, serial_code),
    CONSTRAINT fk_mfg_output_report_serial_line FOREIGN KEY
        (output_report_id, entity_id, work_order_id, report_line_number, sku_id)
        REFERENCES manufacturing_output_report_line
            (output_report_id, entity_id, work_order_id, line_number, sku_id),
    CONSTRAINT ck_mfg_output_report_serial_numbers CHECK
        (report_line_number > 0 AND serial_number > 0 AND CHAR_LENGTH(serial_code) BETWEEN 1 AND 60)
);