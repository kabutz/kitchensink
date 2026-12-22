-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE workflow_customer_return_posting (
    entity_id BIGINT NOT NULL,
    fulfillment_return_id BIGINT NOT NULL,
    fulfillment_return_reference VARCHAR(40) NOT NULL,
    sales_return_id BIGINT NOT NULL,
    sales_return_reference VARCHAR(40) NOT NULL,
    sales_order_id BIGINT NOT NULL,
    sales_order_reference VARCHAR(40) NOT NULL,
    destination_bin_id BIGINT NOT NULL,
    disposition_date DATE NOT NULL,
    restocked_quantity DECIMAL(19, 6) NOT NULL,
    scrapped_quantity DECIMAL(19, 6) NOT NULL,
    inventory_value_restored DECIMAL(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    return_cogs_journal_id BIGINT,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    CONSTRAINT pk_workflow_customer_return_posting PRIMARY KEY (entity_id, fulfillment_return_id),
    CONSTRAINT uq_workflow_customer_return_cogs_journal UNIQUE (entity_id, return_cogs_journal_id),
    CONSTRAINT fk_workflow_customer_return_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_customer_return_identity CHECK (
        entity_id > 0 AND fulfillment_return_id > 0 AND sales_return_id > 0 AND sales_order_id > 0
        AND destination_bin_id > 0 AND (return_cogs_journal_id IS NULL OR return_cogs_journal_id > 0)
        AND ((inventory_value_restored = 0 AND return_cogs_journal_id IS NULL)
             OR (inventory_value_restored > 0 AND return_cogs_journal_id IS NOT NULL))),
    CONSTRAINT ck_workflow_customer_return_amounts CHECK (
        restocked_quantity >= 0 AND scrapped_quantity >= 0 AND inventory_value_restored >= 0),
    CONSTRAINT ck_workflow_customer_return_actor CHECK (LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);

CREATE TABLE workflow_customer_return_posting_line (
    entity_id BIGINT NOT NULL,
    fulfillment_return_id BIGINT NOT NULL,
    sequence_number INTEGER NOT NULL,
    shipment_id BIGINT NOT NULL,
    sales_line_number INTEGER NOT NULL,
    return_movement_id BIGINT NOT NULL,
    return_movement_line_number INTEGER NOT NULL,
    source_issue_movement_id BIGINT NOT NULL,
    source_issue_movement_line_number INTEGER NOT NULL,
    sku_id BIGINT NOT NULL,
    sku_code VARCHAR(40) NOT NULL,
    unit_code VARCHAR(20) NOT NULL,
    batch_code VARCHAR(60),
    serial_code VARCHAR(60),
    quantity DECIMAL(19, 6) NOT NULL,
    stock_quantity_change DECIMAL(19, 6) NOT NULL,
    stock_value_change DECIMAL(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    movement_date DATE NOT NULL,
    bin_id BIGINT NOT NULL,
    effect_type VARCHAR(24) NOT NULL,
    source_posting_status VARCHAR(16) NOT NULL,
    source_cogs_journal_id BIGINT,
    source_cogs_amount DECIMAL(19, 2) NOT NULL,
    CONSTRAINT pk_workflow_customer_return_posting_line PRIMARY KEY (
        entity_id, fulfillment_return_id, sequence_number),
    CONSTRAINT uq_workflow_customer_return_movement_line UNIQUE (
        entity_id, fulfillment_return_id, return_movement_id, return_movement_line_number),
    CONSTRAINT fk_workflow_customer_return_posting_line FOREIGN KEY (entity_id, fulfillment_return_id)
        REFERENCES workflow_customer_return_posting(entity_id, fulfillment_return_id),
    CONSTRAINT ck_workflow_customer_return_line_identity CHECK (
        entity_id > 0 AND fulfillment_return_id > 0 AND sequence_number > 0 AND shipment_id > 0
        AND sales_line_number > 0 AND return_movement_id > 0 AND return_movement_line_number > 0
        AND source_issue_movement_id > 0 AND source_issue_movement_line_number > 0 AND sku_id > 0 AND bin_id > 0),
    CONSTRAINT ck_workflow_customer_return_line_amounts CHECK (
        quantity > 0 AND stock_quantity_change >= 0 AND stock_quantity_change <= quantity
        AND stock_value_change >= 0 AND source_cogs_amount >= 0),
    CONSTRAINT ck_workflow_customer_return_line_type CHECK (
        (effect_type = 'RETURN_RESTOCK' AND stock_quantity_change = quantity)
        OR (effect_type = 'RETURN_SCRAP' AND stock_quantity_change = 0 AND stock_value_change = 0)),
    CONSTRAINT ck_workflow_customer_return_source_posting CHECK (
        (source_posting_status = 'NO_VALUE' AND source_cogs_journal_id IS NULL
             AND source_cogs_amount = 0 AND stock_value_change = 0)
        OR (source_posting_status = 'POSTED' AND source_cogs_journal_id IS NOT NULL
             AND source_cogs_journal_id > 0 AND source_cogs_amount > 0)),
    CONSTRAINT ck_workflow_customer_return_line_codes CHECK (
        LENGTH(TRIM(sku_code)) BETWEEN 1 AND 40 AND LENGTH(TRIM(unit_code)) BETWEEN 1 AND 20
        AND (batch_code IS NULL OR LENGTH(TRIM(batch_code)) BETWEEN 1 AND 60))
);
