-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE inventory_return ADD COLUMN wip_linked BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX ix_inventory_return_source_kind ON inventory_return
    (entity_id, issue_movement_id, issue_line_number, wip_linked);

CREATE TABLE inventory_wip_disposition_event (
    entity_id BIGINT NOT NULL,
    issue_movement_id BIGINT NOT NULL,
    issue_line_number INTEGER NOT NULL CHECK (issue_line_number >= 1),
    sequence_number INTEGER NOT NULL CHECK (sequence_number >= 1),
    workflow_event_id BIGINT NOT NULL CHECK (workflow_event_id >= 1),
    kind VARCHAR(10) NOT NULL CHECK (kind IN ('PRODUCTION', 'RETURN')),
    request_hash VARCHAR(128) NOT NULL CHECK (TRIM(request_hash) <> ''),
    quantity DECIMAL(19, 6) NOT NULL CHECK (quantity > 0),
    allocated_source_cost DECIMAL(19, 2) NOT NULL CHECK (allocated_source_cost >= 0),
    cumulative_quantity DECIMAL(19, 6) NOT NULL CHECK (cumulative_quantity >= quantity),
    cumulative_source_cost DECIMAL(19, 2) NOT NULL CHECK (cumulative_source_cost >= allocated_source_cost),
    outcome VARCHAR(12) NOT NULL CHECK (outcome IN ('ALLOCATED', 'RESTOCKED', 'SCRAPPED')),
    movement_id BIGINT,
    actor_id VARCHAR(40) NOT NULL,
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_id, issue_movement_id, issue_line_number, sequence_number),
    CONSTRAINT uq_inventory_wip_disposition_event_identity UNIQUE
        (entity_id, workflow_event_id, issue_movement_id, issue_line_number),
    CONSTRAINT fk_inventory_wip_disposition_event_state FOREIGN KEY
        (entity_id, issue_movement_id, issue_line_number)
        REFERENCES inventory_wip_disposition_state(entity_id, issue_movement_id, issue_line_number),
    CONSTRAINT fk_inventory_wip_disposition_event_movement FOREIGN KEY (entity_id, movement_id)
        REFERENCES inventory_movement(entity_id, id),
    CONSTRAINT ck_inventory_wip_disposition_event_outcome CHECK (
        (kind = 'PRODUCTION' AND outcome = 'ALLOCATED' AND movement_id IS NULL)
        OR (kind = 'RETURN' AND outcome IN ('RESTOCKED', 'SCRAPPED') AND movement_id IS NOT NULL)
    )
);