-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE quality_record
    ADD CONSTRAINT quality_record_supplier_id_required_ck
    CHECK (record_type <> 'SUPPLIER_COMPLAINT' OR supplier_id IS NOT NULL);
ALTER TABLE quality_record
    ADD CONSTRAINT quality_record_status_by_type_ck
    CHECK (
        (record_type = 'NONCONFORMANCE' AND status IN ('OPEN', 'UNDER_REVIEW', 'ACTION_REQUIRED', 'RESOLVED', 'CLOSED'))
        OR (record_type = 'CAPA' AND status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'VERIFIED', 'CLOSED'))
        OR (record_type = 'SUPPLIER_COMPLAINT' AND status IN (
            'OPEN', 'AWAITING_SUPPLIER', 'SUPPLIER_RESPONDED', 'RESOLVED', 'CLOSED'
        ))
    );
ALTER TABLE quality_record
    ADD CONSTRAINT quality_record_entity_type_id_uq UNIQUE (entity_id, record_type, id);

ALTER TABLE quality_record_history
    ADD CONSTRAINT quality_history_status_by_type_ck
    CHECK (
        (record_type = 'NONCONFORMANCE'
            AND (from_status IS NULL OR from_status IN ('OPEN', 'UNDER_REVIEW', 'ACTION_REQUIRED', 'RESOLVED', 'CLOSED'))
            AND to_status IN ('OPEN', 'UNDER_REVIEW', 'ACTION_REQUIRED', 'RESOLVED', 'CLOSED'))
        OR (record_type = 'CAPA'
            AND (from_status IS NULL OR from_status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'VERIFIED', 'CLOSED'))
            AND to_status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'VERIFIED', 'CLOSED'))
        OR (record_type = 'SUPPLIER_COMPLAINT'
            AND (from_status IS NULL OR from_status IN (
                'OPEN', 'AWAITING_SUPPLIER', 'SUPPLIER_RESPONDED', 'RESOLVED', 'CLOSED'
            ))
            AND to_status IN ('OPEN', 'AWAITING_SUPPLIER', 'SUPPLIER_RESPONDED', 'RESOLVED', 'CLOSED'))
    );
ALTER TABLE quality_record_history
    ADD CONSTRAINT quality_history_entity_type_record_fk
    FOREIGN KEY (entity_id, record_type, record_id)
    REFERENCES quality_record(entity_id, record_type, id);