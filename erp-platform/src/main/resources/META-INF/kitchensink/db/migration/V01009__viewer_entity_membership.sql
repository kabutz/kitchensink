-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE viewer_entity_membership (
    entity_id BIGINT PRIMARY KEY REFERENCES legal_entity(id)
);

INSERT INTO viewer_entity_membership (entity_id) SELECT id FROM legal_entity;
