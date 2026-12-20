-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE inventory_wip_disposition_state (
    entity_id BIGINT NOT NULL,
    issue_movement_id BIGINT NOT NULL,
    issue_line_number INTEGER NOT NULL CHECK (issue_line_number >= 1),
    source_classification VARCHAR(24) NOT NULL CHECK
        (source_classification IN ('LINKED', 'VERIFIED_UNLINKED', 'UNKNOWN')),
    work_order_id BIGINT,
    production_run_id BIGINT,
    material_line_number INTEGER,
    workflow_event_id BIGINT,
    cumulative_quantity DECIMAL(19, 6) NOT NULL DEFAULT 0 CHECK (cumulative_quantity >= 0),
    cumulative_source_cost DECIMAL(19, 2) NOT NULL DEFAULT 0 CHECK (cumulative_source_cost >= 0),
    created_by VARCHAR(40) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(40) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_id, issue_movement_id, issue_line_number),
    CONSTRAINT ck_inventory_wip_source_identity CHECK (
        (source_classification = 'LINKED' AND work_order_id IS NOT NULL AND work_order_id > 0
            AND production_run_id IS NOT NULL AND production_run_id > 0
            AND material_line_number IS NOT NULL AND material_line_number > 0
            AND workflow_event_id IS NOT NULL AND workflow_event_id > 0)
        OR (source_classification IN ('VERIFIED_UNLINKED', 'UNKNOWN') AND work_order_id IS NULL
            AND production_run_id IS NULL AND material_line_number IS NULL AND workflow_event_id IS NULL)
    ),
    CONSTRAINT fk_inventory_wip_source_issue_line FOREIGN KEY
        (entity_id, issue_movement_id, issue_line_number)
        REFERENCES inventory_movement_line(entity_id, movement_id, line_number)
);