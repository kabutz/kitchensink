-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE workflow_production_completion (
    entity_id BIGINT NOT NULL,
    request_key VARCHAR(20) NOT NULL,
    work_order_id BIGINT NOT NULL,
    request_hash CHAR(64) NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    production_run_count INTEGER NOT NULL,
    output_report_count INTEGER NOT NULL,
    return_count INTEGER NOT NULL,
    source_material_cost DECIMAL(19, 2) NOT NULL,
    production_material_cost DECIMAL(19, 2) NOT NULL,
    return_material_cost DECIMAL(19, 2) NOT NULL,
    residual_material_cost DECIMAL(19, 2) NOT NULL,
    good_output_cost DECIMAL(19, 2) NOT NULL,
    scrap_output_cost DECIMAL(19, 2) NOT NULL,
    pending_rework_cost DECIMAL(19, 2) NOT NULL,
    residual_operation_cost DECIMAL(19, 2) NOT NULL,
    final_wip_cost DECIMAL(19, 2) NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    CONSTRAINT pk_workflow_production_completion PRIMARY KEY (entity_id, request_key),
    CONSTRAINT uq_workflow_production_completion_work_order UNIQUE (entity_id, work_order_id),
    CONSTRAINT fk_workflow_production_completion_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_production_completion_identity CHECK (
        entity_id > 0 AND work_order_id > 0 AND production_run_count > 0
        AND output_report_count > 0 AND return_count >= 0),
    CONSTRAINT ck_workflow_production_completion_key CHECK (
        request_key = UPPER(TRIM(request_key)) AND LENGTH(request_key) BETWEEN 1 AND 20
        AND REGEXP_LIKE(request_key, '^[A-Z0-9][A-Z0-9_-]{0,19}$')),
    CONSTRAINT ck_workflow_production_completion_hash CHECK (
        LENGTH(request_hash) = 64 AND request_hash = LOWER(request_hash)),
    CONSTRAINT ck_workflow_production_completion_cost CHECK (
        source_material_cost >= 0 AND production_material_cost >= 0 AND return_material_cost >= 0
        AND residual_material_cost >= 0 AND good_output_cost >= 0 AND scrap_output_cost >= 0
        AND pending_rework_cost >= 0 AND residual_operation_cost >= 0 AND final_wip_cost >= 0
        AND source_material_cost = production_material_cost + return_material_cost + residual_material_cost
        AND final_wip_cost = residual_material_cost + pending_rework_cost + residual_operation_cost),
    CONSTRAINT ck_workflow_production_completion_actor CHECK (
        LENGTH(TRIM(created_by)) BETWEEN 1 AND 80)
);