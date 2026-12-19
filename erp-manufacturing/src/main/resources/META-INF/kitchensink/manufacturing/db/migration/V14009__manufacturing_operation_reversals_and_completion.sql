-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE manufacturing_operation_confirmation ADD reversal_request_key VARCHAR(80);
ALTER TABLE manufacturing_operation_confirmation ADD reversal_fingerprint CHAR(64);
ALTER TABLE manufacturing_operation_confirmation ADD reversed_at VARCHAR(40);
ALTER TABLE manufacturing_operation_confirmation ADD reversed_by VARCHAR(80);
ALTER TABLE manufacturing_operation_confirmation ADD reversal_reason VARCHAR(200);
ALTER TABLE manufacturing_operation_confirmation ADD CONSTRAINT uq_mfg_operation_confirmation_reversal_request
    UNIQUE (entity_id, reversal_request_key);
ALTER TABLE manufacturing_operation_confirmation ADD CONSTRAINT ck_mfg_operation_confirmation_reversal CHECK
    ((reversal_request_key IS NULL AND reversal_fingerprint IS NULL AND reversed_at IS NULL
        AND reversed_by IS NULL AND reversal_reason IS NULL AND active_marker = 1)
    OR (reversal_request_key IS NOT NULL AND reversal_fingerprint IS NOT NULL AND reversed_at IS NOT NULL
        AND reversed_by IS NOT NULL AND reversal_reason IS NOT NULL AND active_marker IS NULL
        AND CHAR_LENGTH(reversal_request_key) BETWEEN 1 AND 80
        AND CHAR_LENGTH(reversal_reason) BETWEEN 1 AND 200 AND TRIM(reversal_reason) <> ''));

ALTER TABLE manufacturing_work_order DROP CONSTRAINT ck_mfg_work_order_state;
ALTER TABLE manufacturing_work_order ADD CONSTRAINT ck_mfg_work_order_state
    CHECK (state IN ('DRAFT', 'RELEASED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'));

ALTER TABLE manufacturing_work_order_event DROP CONSTRAINT ck_mfg_work_order_event_state;
ALTER TABLE manufacturing_work_order_event ADD CONSTRAINT ck_mfg_work_order_event_state CHECK
    ((event_number = 1 AND from_state IS NULL AND to_state = 'DRAFT' AND reason IS NULL)
    OR (event_number = 2 AND from_state = 'DRAFT' AND to_state IN ('CANCELLED', 'RELEASED')
        AND reason IS NOT NULL AND TRIM(reason) <> '')
    OR (event_number = 3 AND from_state = 'RELEASED' AND to_state = 'IN_PROGRESS'
        AND reason IS NOT NULL AND TRIM(reason) <> '')
    OR (event_number = 4 AND from_state = 'IN_PROGRESS' AND to_state = 'COMPLETED' AND reason IS NULL));