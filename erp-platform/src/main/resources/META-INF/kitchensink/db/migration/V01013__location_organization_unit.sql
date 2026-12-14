-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE platform_location ADD COLUMN unit_id BIGINT;
ALTER TABLE platform_location ADD CONSTRAINT location_entity_unit
    FOREIGN KEY (entity_id, unit_id) REFERENCES organization_unit (entity_id, id);
