-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE workflow_checkout_refund (
    entity_id BIGINT NOT NULL,
    refund_reference VARCHAR(40) NOT NULL,
    checkout_id BIGINT NOT NULL,
    sales_order_id BIGINT NOT NULL,
    sales_order_reference VARCHAR(30) NOT NULL,
    shipment_id BIGINT NOT NULL,
    shipment_reference VARCHAR(40) NOT NULL,
    invoice_id BIGINT NOT NULL,
    invoice_reference VARCHAR(40) NOT NULL,
    payment_id BIGINT NOT NULL,
    payment_reference VARCHAR(40) NOT NULL,
    allocation_reference VARCHAR(40) NOT NULL,
    sales_return_id BIGINT NOT NULL,
    sales_return_reference VARCHAR(40) NOT NULL,
    sales_return_source_key VARCHAR(60) NOT NULL,
    fulfillment_return_id BIGINT NOT NULL,
    fulfillment_return_reference VARCHAR(40) NOT NULL,
    credit_note_id BIGINT NOT NULL,
    credit_note_reference VARCHAR(40) NOT NULL,
    refund_id BIGINT NOT NULL,
    credit_journal_id BIGINT NOT NULL,
    refund_journal_id BIGINT NOT NULL,
    return_cogs_journal_id BIGINT,
    destination_bin_id BIGINT NOT NULL,
    refund_date DATE NOT NULL,
    currency CHAR(3) NOT NULL,
    refund_amount DECIMAL(19, 2) NOT NULL,
    inventory_value_restored DECIMAL(19, 2) NOT NULL,
    source_actor_id VARCHAR(80) NOT NULL,
    processed_by_actor_id VARCHAR(80) NOT NULL,
    source_snapshot_version INTEGER NOT NULL,
    request_hash CHAR(64) NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_workflow_checkout_refund PRIMARY KEY (entity_id, refund_reference),
    CONSTRAINT uq_workflow_checkout_refund_sales_return UNIQUE (entity_id, sales_return_id),
    CONSTRAINT uq_workflow_checkout_refund_fulfillment_return UNIQUE (entity_id, fulfillment_return_id),
    CONSTRAINT uq_workflow_checkout_refund_credit UNIQUE (entity_id, credit_note_id),
    CONSTRAINT uq_workflow_checkout_refund_receipt UNIQUE (entity_id, refund_id),
    CONSTRAINT uq_workflow_checkout_refund_cogs UNIQUE (entity_id, return_cogs_journal_id),
    CONSTRAINT fk_workflow_checkout_refund_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT fk_workflow_checkout_refund_settlement FOREIGN KEY (entity_id, checkout_id)
        REFERENCES workflow_checkout_settlement(entity_id, checkout_id),
    CONSTRAINT fk_workflow_checkout_refund_return FOREIGN KEY (entity_id, fulfillment_return_id)
        REFERENCES workflow_customer_return_posting(entity_id, fulfillment_return_id),
    CONSTRAINT ck_workflow_checkout_refund_ids CHECK (
        entity_id > 0 AND checkout_id > 0 AND sales_order_id > 0 AND shipment_id > 0
        AND invoice_id > 0 AND payment_id > 0 AND sales_return_id > 0 AND fulfillment_return_id > 0
        AND credit_note_id > 0 AND refund_id > 0 AND credit_journal_id > 0 AND refund_journal_id > 0
        AND destination_bin_id > 0 AND source_snapshot_version > 0
        AND (return_cogs_journal_id IS NULL OR return_cogs_journal_id > 0)),
    CONSTRAINT ck_workflow_checkout_refund_refs CHECK (
        LENGTH(TRIM(refund_reference)) BETWEEN 1 AND 40 AND refund_reference = UPPER(TRIM(refund_reference))
        AND LENGTH(TRIM(sales_order_reference)) BETWEEN 1 AND 30
        AND sales_order_reference = UPPER(TRIM(sales_order_reference))
        AND LENGTH(TRIM(shipment_reference)) BETWEEN 1 AND 40
        AND shipment_reference = UPPER(TRIM(shipment_reference))
        AND LENGTH(TRIM(invoice_reference)) BETWEEN 1 AND 40
        AND invoice_reference = UPPER(TRIM(invoice_reference))
        AND LENGTH(TRIM(payment_reference)) BETWEEN 1 AND 40
        AND payment_reference = UPPER(TRIM(payment_reference))
        AND LENGTH(TRIM(allocation_reference)) BETWEEN 1 AND 40
        AND allocation_reference = UPPER(TRIM(allocation_reference))
        AND LENGTH(TRIM(sales_return_reference)) BETWEEN 1 AND 40
        AND sales_return_reference = UPPER(TRIM(sales_return_reference))
        AND LENGTH(TRIM(sales_return_source_key)) BETWEEN 1 AND 60
        AND sales_return_source_key = UPPER(TRIM(sales_return_source_key))
        AND LENGTH(TRIM(fulfillment_return_reference)) BETWEEN 1 AND 40
        AND fulfillment_return_reference = UPPER(TRIM(fulfillment_return_reference))
        AND LENGTH(TRIM(credit_note_reference)) BETWEEN 1 AND 40
        AND credit_note_reference = UPPER(TRIM(credit_note_reference))),
    CONSTRAINT ck_workflow_checkout_refund_amounts CHECK (
        refund_amount > 0 AND inventory_value_restored >= 0
        AND ((inventory_value_restored = 0 AND return_cogs_journal_id IS NULL)
             OR (inventory_value_restored > 0 AND return_cogs_journal_id IS NOT NULL))),
    CONSTRAINT ck_workflow_checkout_refund_currency CHECK (
        LENGTH(currency) = 3 AND currency = UPPER(currency)),
    CONSTRAINT ck_workflow_checkout_refund_actor CHECK (
        LENGTH(TRIM(source_actor_id)) BETWEEN 1 AND 80
        AND LENGTH(TRIM(processed_by_actor_id)) BETWEEN 1 AND 80),
    CONSTRAINT ck_workflow_checkout_refund_hash CHECK (
        LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash))
);