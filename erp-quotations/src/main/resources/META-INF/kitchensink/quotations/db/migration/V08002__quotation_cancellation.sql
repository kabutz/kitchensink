-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE quotation_cancellation (
    entity_id BIGINT NOT NULL,
    quote_id BIGINT NOT NULL,
    revision_number INTEGER NOT NULL,
    cancelled_on DATE NOT NULL,
    reason VARCHAR(240) NOT NULL,
    cancelled_by VARCHAR(40) NOT NULL,
    cancelled_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT quotation_cancellation_pk PRIMARY KEY (entity_id, quote_id),
    CONSTRAINT quotation_cancellation_reason_ck CHECK (TRIM(reason) <> ''),
    CONSTRAINT quotation_cancellation_revision_fk FOREIGN KEY (entity_id, quote_id, revision_number)
        REFERENCES quotation_revision(entity_id, quote_id, revision_number)
);