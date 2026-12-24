-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE workflow_output_report_link (
    entity_id BIGINT NOT NULL,
    request_key VARCHAR(80) NOT NULL,
    work_order_id BIGINT NOT NULL,
    report_request_fingerprint CHAR(64) NOT NULL,
    output_report_id BIGINT NOT NULL,
    destination_bin_id BIGINT NOT NULL,
    receipt_date DATE NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_workflow_output_report_link PRIMARY KEY (entity_id, request_key),
    CONSTRAINT uq_workflow_output_report_link_report UNIQUE (entity_id, output_report_id),
    CONSTRAINT fk_workflow_output_report_link_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_output_report_link_ids CHECK (
        entity_id > 0 AND work_order_id > 0 AND output_report_id > 0 AND destination_bin_id > 0),
    CONSTRAINT ck_workflow_output_report_link_key CHECK (LENGTH(TRIM(request_key)) BETWEEN 1 AND 80),
    CONSTRAINT ck_workflow_output_report_link_fingerprint CHECK (
        LENGTH(report_request_fingerprint) = 64 AND report_request_fingerprint = LOWER(report_request_fingerprint)),
    CONSTRAINT ck_workflow_output_report_link_actor CHECK (LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);

CREATE INDEX ix_workflow_output_report_link_work_order
    ON workflow_output_report_link (entity_id, work_order_id, output_report_id);