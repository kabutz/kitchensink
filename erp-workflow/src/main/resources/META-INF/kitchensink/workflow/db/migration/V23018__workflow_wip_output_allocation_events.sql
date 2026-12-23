-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE workflow_wip_source_event
    ADD CONSTRAINT uq_workflow_wip_source_event_provenance
    UNIQUE (entity_id, id, issue_movement_id, issue_line_number);

CREATE TABLE workflow_wip_event_id_generator (
    generator_id INTEGER NOT NULL PRIMARY KEY CHECK (generator_id = 1),
    next_event_id BIGINT NOT NULL CHECK (next_event_id > 0)
);

INSERT INTO workflow_wip_event_id_generator (generator_id, next_event_id)
SELECT 1, COALESCE(MAX(id), 0) + 1 FROM workflow_wip_source_event;

CREATE TABLE workflow_wip_output_allocation_event (
    entity_id BIGINT NOT NULL,
    id BIGINT NOT NULL,
    source_workflow_event_id BIGINT NOT NULL,
    report_request_key VARCHAR(80) NOT NULL,
    report_request_fingerprint CHAR(64) NOT NULL,
    output_line_number INTEGER NOT NULL,
    disposition VARCHAR(12) NOT NULL,
    production_run_id BIGINT NOT NULL,
    production_run_line_number INTEGER NOT NULL,
    issue_movement_id BIGINT NOT NULL,
    issue_line_number INTEGER NOT NULL,
    base_quantity DECIMAL(19, 6) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_workflow_wip_output_allocation_event PRIMARY KEY (entity_id, id),
    CONSTRAINT uq_workflow_wip_output_allocation_global_id UNIQUE (id),
    CONSTRAINT uq_workflow_wip_output_allocation_request UNIQUE (
        entity_id, report_request_key, output_line_number, production_run_id, production_run_line_number),
    CONSTRAINT fk_workflow_wip_output_allocation_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT fk_workflow_wip_output_allocation_source FOREIGN KEY (
        entity_id, source_workflow_event_id, issue_movement_id, issue_line_number)
        REFERENCES workflow_wip_source_event(entity_id, id, issue_movement_id, issue_line_number),
    CONSTRAINT ck_workflow_wip_output_allocation_ids CHECK (
        entity_id > 0 AND id > 0 AND source_workflow_event_id > 0 AND output_line_number > 0
        AND production_run_id > 0 AND production_run_line_number > 0
        AND issue_movement_id > 0 AND issue_line_number > 0),
    CONSTRAINT ck_workflow_wip_output_allocation_refs CHECK (
        LENGTH(TRIM(report_request_key)) BETWEEN 1 AND 80
        AND LENGTH(TRIM(created_by)) BETWEEN 1 AND 80),
    CONSTRAINT ck_workflow_wip_output_allocation_disposition CHECK (
        disposition IN ('GOOD', 'SCRAP', 'REWORK')),
    CONSTRAINT ck_workflow_wip_output_allocation_quantity CHECK (base_quantity > 0),
    CONSTRAINT ck_workflow_wip_output_allocation_fingerprints CHECK (
        LENGTH(report_request_fingerprint) = 64 AND report_request_fingerprint = LOWER(report_request_fingerprint)
        AND LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash))
);

CREATE INDEX ix_workflow_wip_output_allocation_source
    ON workflow_wip_output_allocation_event (entity_id, issue_movement_id, issue_line_number);