-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Workflow-owned AP expense-line capacity and per-asset capitalization evidence (#32, decision #29).
-- Payables, Accounting and Assets rows are referenced by their public IDs only; no cross-module foreign keys.
CREATE TABLE workflow_fa_line_capacity (
    entity_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    line_number INT NOT NULL,
    allocated_amount DECIMAL(19, 2) NOT NULL,
    CONSTRAINT pk_workflow_fa_line_capacity PRIMARY KEY (entity_id, invoice_id, line_number),
    CONSTRAINT fk_workflow_fa_line_capacity_entity FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CONSTRAINT ck_workflow_fa_line_capacity_values CHECK (
        invoice_id > 0 AND line_number > 0 AND allocated_amount >= 0
    )
);

CREATE SEQUENCE workflow_fa_capitalization_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE workflow_fa_capitalization (
    id BIGINT NOT NULL PRIMARY KEY,
    entity_id BIGINT NOT NULL,
    asset_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    line_number INT NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    currency CHAR(3) NOT NULL,
    posting_date DATE NOT NULL,
    reason VARCHAR(240),
    source_type VARCHAR(30) NOT NULL,
    source_reference VARCHAR(80) NOT NULL,
    ap_journal_id BIGINT NOT NULL,
    ap_posted_by_workflow BOOLEAN NOT NULL,
    reclass_journal_id BIGINT NOT NULL,
    reclass_journal_reference VARCHAR(20) NOT NULL,
    asset_evidence_id BIGINT NOT NULL,
    recorded_by VARCHAR(80) NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_workflow_fa_capitalization_allocation UNIQUE (entity_id, invoice_id, line_number, asset_id),
    CONSTRAINT uq_workflow_fa_capitalization_asset UNIQUE (entity_id, asset_id),
    CONSTRAINT uq_workflow_fa_capitalization_source UNIQUE (entity_id, source_type, source_reference),
    CONSTRAINT uq_workflow_fa_capitalization_journal UNIQUE (entity_id, reclass_journal_id),
    CONSTRAINT uq_workflow_fa_capitalization_reference UNIQUE (entity_id, reclass_journal_reference),
    CONSTRAINT uq_workflow_fa_capitalization_evidence UNIQUE (entity_id, asset_evidence_id),
    CONSTRAINT fk_workflow_fa_capitalization_line FOREIGN KEY (entity_id, invoice_id, line_number)
        REFERENCES workflow_fa_line_capacity(entity_id, invoice_id, line_number),
    CONSTRAINT ck_workflow_fa_capitalization_source CHECK (source_type = 'FA-CAPITALIZATION'),
    CONSTRAINT ck_workflow_fa_capitalization_values CHECK (
        id > 0 AND asset_id > 0 AND invoice_id > 0 AND line_number > 0 AND amount > 0
        AND ap_journal_id > 0 AND reclass_journal_id > 0 AND asset_evidence_id > 0
    )
);
