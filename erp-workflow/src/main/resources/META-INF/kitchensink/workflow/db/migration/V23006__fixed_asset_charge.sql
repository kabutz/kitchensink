-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Workflow-owned evidence of approved depreciation and impairment charges posted once (#33, decision #29).
-- Assets and Accounting rows are referenced by their public IDs only; no cross-module foreign keys.
CREATE SEQUENCE workflow_fa_charge_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE workflow_fa_charge (
    id BIGINT NOT NULL PRIMARY KEY,
    entity_id BIGINT NOT NULL,
    asset_id BIGINT NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    preview_id BIGINT NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    currency CHAR(3) NOT NULL,
    posting_date DATE NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_reference VARCHAR(80) NOT NULL,
    journal_id BIGINT NOT NULL,
    journal_reference VARCHAR(20) NOT NULL,
    asset_evidence_id BIGINT NOT NULL,
    recorded_by VARCHAR(80) NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_workflow_fa_charge_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT uq_workflow_fa_charge_preview UNIQUE (entity_id, event_type, preview_id),
    CONSTRAINT uq_workflow_fa_charge_source UNIQUE (entity_id, source_type, source_reference),
    CONSTRAINT uq_workflow_fa_charge_journal UNIQUE (entity_id, journal_id),
    CONSTRAINT uq_workflow_fa_charge_reference UNIQUE (entity_id, journal_reference),
    CONSTRAINT uq_workflow_fa_charge_evidence UNIQUE (entity_id, asset_evidence_id),
    CONSTRAINT ck_workflow_fa_charge_event CHECK (
        (event_type = 'DEPRECIATION' AND source_type = 'FA-DEPRECIATION')
        OR (event_type = 'IMPAIRMENT' AND source_type = 'FA-IMPAIRMENT')
    ),
    CONSTRAINT ck_workflow_fa_charge_values CHECK (
        id > 0 AND asset_id > 0 AND preview_id > 0 AND amount > 0
        AND journal_id > 0 AND asset_evidence_id > 0
    )
);
