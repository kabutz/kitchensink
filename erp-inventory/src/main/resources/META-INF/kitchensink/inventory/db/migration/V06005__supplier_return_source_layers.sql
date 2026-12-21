-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE inventory_fifo_layer ADD COLUMN source_receipt_id BIGINT;
ALTER TABLE inventory_fifo_layer ADD COLUMN source_receipt_line_number INTEGER;
ALTER TABLE inventory_fifo_layer ADD CONSTRAINT uq_inventory_fifo_layer_entity_id UNIQUE (entity_id, id);
ALTER TABLE inventory_fifo_layer ADD CONSTRAINT ck_inventory_fifo_layer_receipt_source CHECK
    ((source_receipt_id IS NULL AND source_receipt_line_number IS NULL)
    OR (source_receipt_id IS NOT NULL AND source_receipt_line_number IS NOT NULL));
ALTER TABLE inventory_fifo_layer ADD CONSTRAINT fk_inventory_fifo_layer_receipt_line FOREIGN KEY
    (entity_id, source_receipt_id, source_receipt_line_number)
    REFERENCES inventory_receipt_line(entity_id, receipt_id, line_number);
CREATE INDEX ix_inventory_fifo_layer_receipt_source ON inventory_fifo_layer
    (entity_id, source_receipt_id, source_receipt_line_number, id);

CREATE TABLE inventory_supplier_return (
    entity_id BIGINT NOT NULL,
    supplier_return_id BIGINT NOT NULL CHECK (supplier_return_id > 0),
    inventory_receipt_id BIGINT NOT NULL,
    receipt_line_number INTEGER NOT NULL CHECK (receipt_line_number >= 1),
    movement_id BIGINT NOT NULL,
    quantity DECIMAL(19, 6) NOT NULL CHECK (quantity > 0),
    returned_on DATE NOT NULL,
    reason VARCHAR(240) NOT NULL CHECK (TRIM(reason) <> ''),
    created_by VARCHAR(40) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_id, supplier_return_id),
    CONSTRAINT uq_inventory_supplier_return_movement UNIQUE (entity_id, movement_id),
    CONSTRAINT uq_inventory_supplier_return_identity_movement UNIQUE
        (entity_id, supplier_return_id, movement_id),
    CONSTRAINT fk_inventory_supplier_return_receipt_line FOREIGN KEY
        (entity_id, inventory_receipt_id, receipt_line_number)
        REFERENCES inventory_receipt_line(entity_id, receipt_id, line_number),
    CONSTRAINT fk_inventory_supplier_return_movement FOREIGN KEY (entity_id, movement_id)
        REFERENCES inventory_movement(entity_id, id)
);

CREATE TABLE inventory_supplier_return_allocation (
    entity_id BIGINT NOT NULL,
    supplier_return_id BIGINT NOT NULL,
    movement_id BIGINT NOT NULL,
    movement_line_number INTEGER NOT NULL CHECK (movement_line_number >= 1),
    source_layer_id BIGINT NOT NULL,
    quantity DECIMAL(19, 6) NOT NULL CHECK (quantity > 0),
    unit_cost DECIMAL(19, 6) NOT NULL CHECK (unit_cost >= 0),
    extended_cost DECIMAL(19, 2) NOT NULL CHECK (extended_cost >= 0),
    PRIMARY KEY (entity_id, supplier_return_id, source_layer_id),
    CONSTRAINT uq_inventory_supplier_return_allocation_line UNIQUE
        (entity_id, movement_id, movement_line_number),
    CONSTRAINT fk_inventory_supplier_return_allocation_header FOREIGN KEY
        (entity_id, supplier_return_id, movement_id)
        REFERENCES inventory_supplier_return(entity_id, supplier_return_id, movement_id),
    CONSTRAINT fk_inventory_supplier_return_allocation_movement_line FOREIGN KEY
        (entity_id, movement_id, movement_line_number)
        REFERENCES inventory_movement_line(entity_id, movement_id, line_number),
    CONSTRAINT fk_inventory_supplier_return_allocation_layer FOREIGN KEY (entity_id, source_layer_id)
        REFERENCES inventory_fifo_layer(entity_id, id)
);