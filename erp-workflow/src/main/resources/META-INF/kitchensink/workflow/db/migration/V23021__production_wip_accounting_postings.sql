-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE workflow_wip_accounting_posting (
    entity_id BIGINT NOT NULL,
    source_type VARCHAR(24) NOT NULL,
    source_reference VARCHAR(100) NOT NULL,
    work_order_id BIGINT NOT NULL CHECK (work_order_id > 0),
    wip_account_id BIGINT NOT NULL CHECK (wip_account_id > 0),
    inventory_account_id BIGINT CHECK (inventory_account_id IS NULL OR inventory_account_id > 0),
    production_run_id BIGINT,
    confirmation_id BIGINT,
    source_allocation_id BIGINT,
    output_report_id BIGINT,
    source_movement_id BIGINT,
    business_date DATE NOT NULL,
    amount DECIMAL(19, 2) NOT NULL CHECK (amount >= 0),
    payload_hash CHAR(64) NOT NULL CHECK (LENGTH(payload_hash) = 64),
    journal_id BIGINT,
    no_journal BOOLEAN NOT NULL,
    created_by VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (entity_id, source_type, source_reference),
    UNIQUE (entity_id, journal_id),
    FOREIGN KEY (entity_id) REFERENCES legal_entity(id),
    CHECK (source_type IN ('MFG-WIP-MATERIAL', 'MFG-WIP-LABOR', 'MFG-WIP-OVERHEAD', 'MFG-WIP-OUTPUT')),
    CHECK ((no_journal = TRUE AND amount = 0 AND journal_id IS NULL)
        OR (no_journal = FALSE AND amount > 0 AND journal_id IS NOT NULL)),
    CHECK ((source_type = 'MFG-WIP-MATERIAL' AND production_run_id > 0 AND source_movement_id > 0
                AND confirmation_id IS NULL AND source_allocation_id IS NULL AND output_report_id IS NULL)
        OR (source_type IN ('MFG-WIP-LABOR', 'MFG-WIP-OVERHEAD') AND confirmation_id > 0
                AND source_allocation_id > 0 AND output_report_id > 0 AND production_run_id IS NULL
                AND source_movement_id IS NULL)
        OR (source_type = 'MFG-WIP-OUTPUT' AND output_report_id > 0 AND production_run_id IS NULL
                AND confirmation_id IS NULL AND source_allocation_id IS NULL AND source_movement_id IS NULL))
);