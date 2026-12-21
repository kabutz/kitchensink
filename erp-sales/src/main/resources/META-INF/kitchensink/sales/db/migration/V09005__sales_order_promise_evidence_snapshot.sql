-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE TABLE sales_order_promise_evidence_watermark (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    sequence_value BIGINT NOT NULL CHECK (sequence_value >= 0)
);
INSERT INTO sales_order_promise_evidence_watermark (id, sequence_value) VALUES (1, 0);

ALTER TABLE sales_order
    ADD COLUMN promise_evidence_watermark BIGINT NOT NULL DEFAULT 0 CHECK (promise_evidence_watermark >= 0);
ALTER TABLE sales_order_commitment_event
    ADD COLUMN promise_evidence_watermark BIGINT NOT NULL DEFAULT 0 CHECK (promise_evidence_watermark >= 0);

CREATE INDEX sales_order_promise_evidence_snapshot_ix
    ON sales_order(entity_id, promise_evidence_watermark, created_at, id);
CREATE INDEX sales_commitment_evidence_snapshot_ix
    ON sales_order_commitment_event(entity_id, order_id, promise_evidence_watermark,
        customer_accepted_at, recorded_at, id);

CREATE TABLE sales_order_promise_evidence_snapshot (
    token VARCHAR(36) PRIMARY KEY,
    entity_id BIGINT NOT NULL REFERENCES legal_entity(id),
    actor_id VARCHAR(40) NOT NULL,
    actor_role VARCHAR(16) NOT NULL CHECK (actor_role IN ('ADMIN', 'VIEWER')),
    as_of TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    promise_evidence_watermark BIGINT NOT NULL CHECK (promise_evidence_watermark >= 0),
    issued_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    CHECK (expires_at > issued_at)
);
CREATE INDEX sales_order_promise_evidence_snapshot_expiry_ix
    ON sales_order_promise_evidence_snapshot(expires_at);