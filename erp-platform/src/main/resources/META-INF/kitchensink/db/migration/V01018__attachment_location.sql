-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE platform_location ADD CONSTRAINT platform_location_entity_id UNIQUE (entity_id, id);
ALTER TABLE local_attachment ADD COLUMN location_id BIGINT;
ALTER TABLE local_attachment ADD CONSTRAINT attachment_entity_location
    FOREIGN KEY (entity_id, location_id) REFERENCES platform_location (entity_id, id);
CREATE INDEX local_attachment_location_idx ON local_attachment(entity_id, location_id, id);
