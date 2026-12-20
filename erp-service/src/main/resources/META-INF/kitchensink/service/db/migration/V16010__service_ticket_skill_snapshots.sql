-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE service_skill_mapping_revision (
    entity_id BIGINT NOT NULL,
    revision BIGINT NOT NULL,
    PRIMARY KEY (entity_id, revision),
    CONSTRAINT ck_service_skill_mapping_revision_positive CHECK (revision > 0)
);

CREATE TABLE service_skill_mapping_request (
    entity_id BIGINT NOT NULL,
    idempotency_key VARCHAR(80) NOT NULL,
    revision BIGINT NOT NULL,
    PRIMARY KEY (entity_id, idempotency_key),
    CONSTRAINT fk_service_skill_mapping_request_revision FOREIGN KEY (entity_id, revision)
        REFERENCES service_skill_mapping_revision (entity_id, revision)
);

CREATE TABLE service_skill_mapping_entry (
    entity_id BIGINT NOT NULL,
    revision BIGINT NOT NULL,
    issue_code VARCHAR(40) NOT NULL,
    PRIMARY KEY (entity_id, revision, issue_code),
    CONSTRAINT fk_service_skill_mapping_entry_revision FOREIGN KEY (entity_id, revision)
        REFERENCES service_skill_mapping_revision (entity_id, revision)
);

CREATE TABLE service_skill_mapping_requirement (
    entity_id BIGINT NOT NULL,
    revision BIGINT NOT NULL,
    issue_code VARCHAR(40) NOT NULL,
    requirement_number SMALLINT NOT NULL,
    skill_reference VARCHAR(40) NOT NULL,
    minimum_illustrative_level VARCHAR(16) NOT NULL,
    PRIMARY KEY (entity_id, revision, issue_code, requirement_number),
    CONSTRAINT uq_service_skill_mapping_requirement UNIQUE
        (entity_id, revision, issue_code, skill_reference),
    CONSTRAINT fk_service_skill_mapping_requirement_entry FOREIGN KEY (entity_id, revision, issue_code)
        REFERENCES service_skill_mapping_entry (entity_id, revision, issue_code),
    CONSTRAINT ck_service_skill_mapping_requirement_number CHECK (requirement_number BETWEEN 1 AND 20),
    CONSTRAINT ck_service_skill_mapping_level CHECK
        (minimum_illustrative_level IN ('BASIC', 'INTERMEDIATE', 'ADVANCED'))
);

CREATE TABLE service_ticket_skill_snapshot (
    entity_id BIGINT NOT NULL,
    ticket_id BIGINT NOT NULL,
    mapping_status VARCHAR(16) NOT NULL,
    mapping_revision BIGINT,
    PRIMARY KEY (entity_id, ticket_id),
    CONSTRAINT fk_service_ticket_skill_snapshot_ticket FOREIGN KEY (entity_id, ticket_id)
        REFERENCES service_ticket (entity_id, id),
    CONSTRAINT fk_service_ticket_skill_snapshot_revision FOREIGN KEY (entity_id, mapping_revision)
        REFERENCES service_skill_mapping_revision (entity_id, revision),
    CONSTRAINT ck_service_ticket_skill_snapshot_status CHECK
        ((mapping_status = 'RESOLVED' AND mapping_revision IS NOT NULL)
        OR (mapping_status = 'UNRESOLVED' AND mapping_revision IS NULL))
);

CREATE TABLE service_ticket_skill_snapshot_requirement (
    entity_id BIGINT NOT NULL,
    ticket_id BIGINT NOT NULL,
    requirement_number SMALLINT NOT NULL,
    skill_reference VARCHAR(40) NOT NULL,
    minimum_illustrative_level VARCHAR(16) NOT NULL,
    PRIMARY KEY (entity_id, ticket_id, requirement_number),
    CONSTRAINT uq_service_ticket_skill_snapshot_requirement UNIQUE
        (entity_id, ticket_id, skill_reference),
    CONSTRAINT fk_service_ticket_skill_snapshot_requirement FOREIGN KEY (entity_id, ticket_id)
        REFERENCES service_ticket_skill_snapshot (entity_id, ticket_id),
    CONSTRAINT ck_service_ticket_skill_snapshot_requirement_number CHECK (requirement_number BETWEEN 1 AND 20),
    CONSTRAINT ck_service_ticket_skill_snapshot_level CHECK
        (minimum_illustrative_level IN ('BASIC', 'INTERMEDIATE', 'ADVANCED'))
);

INSERT INTO service_ticket_skill_snapshot (entity_id, ticket_id, mapping_status, mapping_revision)
SELECT entity_id, id, 'UNRESOLVED', NULL FROM service_ticket;

CREATE INDEX ix_service_skill_mapping_active ON service_skill_mapping_revision (entity_id, revision);