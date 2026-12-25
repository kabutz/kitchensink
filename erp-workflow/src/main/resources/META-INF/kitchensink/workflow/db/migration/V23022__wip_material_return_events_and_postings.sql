-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE workflow_wip_material_return_event (
    entity_id BIGINT NOT NULL,
    id BIGINT NOT NULL,
    event_kind VARCHAR(32) NOT NULL,
    source_workflow_event_id BIGINT NOT NULL,
    issue_movement_id BIGINT NOT NULL,
    issue_line_number INTEGER NOT NULL,
    return_reference VARCHAR(20) NOT NULL,
    base_quantity DECIMAL(19, 6) NOT NULL,
    destination_bin_id BIGINT NOT NULL,
    return_date DATE NOT NULL,
    restockable BOOLEAN NOT NULL,
    reason VARCHAR(240) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_workflow_wip_material_return_event PRIMARY KEY (entity_id, id),
    CONSTRAINT uq_workflow_wip_material_return_event_id UNIQUE (id),
    CONSTRAINT uq_workflow_wip_material_return_reference UNIQUE (entity_id, return_reference),
    CONSTRAINT ck_workflow_wip_material_return_kind CHECK (event_kind = 'WIP_MATERIAL_RETURN'),
    CONSTRAINT fk_workflow_wip_material_return_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT fk_workflow_wip_material_return_source FOREIGN KEY (
        entity_id, source_workflow_event_id, issue_movement_id, issue_line_number)
        REFERENCES workflow_wip_source_event(entity_id, id, issue_movement_id, issue_line_number),
    CONSTRAINT ck_workflow_wip_material_return_ids CHECK (
        entity_id > 0 AND id > 0 AND source_workflow_event_id > 0 AND issue_movement_id > 0
        AND issue_line_number > 0 AND destination_bin_id > 0 AND base_quantity > 0),
    CONSTRAINT ck_workflow_wip_material_return_reference CHECK (
        LENGTH(return_reference) BETWEEN 1 AND 20 AND return_reference = UPPER(return_reference)
        AND return_reference = TRIM(return_reference)),
    CONSTRAINT ck_workflow_wip_material_return_text CHECK (
        LENGTH(TRIM(reason)) BETWEEN 1 AND 240 AND LENGTH(TRIM(created_by)) BETWEEN 1 AND 80),
    CONSTRAINT ck_workflow_wip_material_return_hash CHECK (
        LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash))
);

CREATE INDEX ix_workflow_wip_material_return_source
    ON workflow_wip_material_return_event (entity_id, issue_movement_id, issue_line_number);

CREATE TABLE workflow_wip_material_return_posting (
    entity_id BIGINT NOT NULL,
    workflow_event_id BIGINT NOT NULL,
    work_order_id BIGINT NOT NULL,
    source_movement_id BIGINT NOT NULL,
    source_type VARCHAR(24) NOT NULL,
    source_reference VARCHAR(100) NOT NULL,
    business_date DATE NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    restockable BOOLEAN NOT NULL,
    payload_hash CHAR(64) NOT NULL,
    journal_id BIGINT,
    no_journal BOOLEAN NOT NULL,
    wip_account_id BIGINT NOT NULL,
    inventory_account_id BIGINT,
    offset_account_id BIGINT NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_workflow_wip_material_return_posting PRIMARY KEY (entity_id, workflow_event_id),
    CONSTRAINT uq_workflow_wip_material_return_posting_source UNIQUE (entity_id, source_type, source_reference),
    CONSTRAINT uq_workflow_wip_material_return_posting_journal UNIQUE (entity_id, journal_id),
    CONSTRAINT fk_workflow_wip_material_return_posting_event FOREIGN KEY (entity_id, workflow_event_id)
        REFERENCES workflow_wip_material_return_event(entity_id, id),
    CONSTRAINT fk_workflow_wip_material_return_posting_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_wip_material_return_posting_ids CHECK (
        entity_id > 0 AND workflow_event_id > 0 AND work_order_id > 0 AND source_movement_id > 0
        AND wip_account_id > 0 AND offset_account_id > 0
        AND (inventory_account_id IS NULL OR inventory_account_id > 0)),
    CONSTRAINT ck_workflow_wip_material_return_posting_source CHECK (
        source_type = 'MFG-WIP-MAT-RETURN' AND source_reference = CONCAT('RETURN-MOVEMENT:', source_movement_id)),
    CONSTRAINT ck_workflow_wip_material_return_posting_amount CHECK (
        amount >= 0 AND ((no_journal = TRUE AND amount = 0 AND journal_id IS NULL)
            OR (no_journal = FALSE AND amount > 0 AND journal_id IS NOT NULL))),
    CONSTRAINT ck_workflow_wip_material_return_posting_hash CHECK (
        LENGTH(payload_hash) = 64 AND payload_hash = LOWER(payload_hash)),
    CONSTRAINT ck_workflow_wip_material_return_posting_inventory CHECK (
        (restockable = TRUE AND inventory_account_id IS NOT NULL AND offset_account_id = inventory_account_id)
        OR (restockable = FALSE AND inventory_account_id IS NULL AND offset_account_id > 0)),
    CONSTRAINT ck_workflow_wip_material_return_posting_actor CHECK (LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);