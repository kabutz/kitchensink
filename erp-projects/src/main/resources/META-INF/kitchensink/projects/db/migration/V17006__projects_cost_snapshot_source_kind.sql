-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Adds an explicit source-kind discriminator so same-entity Workforce sources with equal numeric IDs
-- (for example a time entry and an expense claim) are distinct. Applied V17003 stays immutable.
-- Legacy rows are backfilled deterministically from cost_type, and only for legacy rows:
-- TIME -> TIME_ENTRY, EXPENSE -> EXPENSE_CLAIM, CORRECTION -> CORRECTION.
ALTER TABLE projects_cost_snapshot ADD COLUMN source_kind VARCHAR(16);

UPDATE projects_cost_snapshot SET source_kind = CASE cost_type
    WHEN 'TIME' THEN 'TIME_ENTRY'
    WHEN 'EXPENSE' THEN 'EXPENSE_CLAIM'
    ELSE 'CORRECTION' END;

ALTER TABLE projects_cost_snapshot ALTER COLUMN source_kind SET NOT NULL;

ALTER TABLE projects_cost_snapshot ADD CONSTRAINT ck_projects_cost_snapshot_source_kind CHECK (
    (cost_type = 'TIME' AND source_kind = 'TIME_ENTRY')
    OR (cost_type = 'EXPENSE' AND source_kind = 'EXPENSE_CLAIM')
    OR (cost_type = 'CORRECTION' AND source_kind = 'CORRECTION')
);

ALTER TABLE projects_cost_snapshot DROP CONSTRAINT uq_projects_cost_snapshot_source;
ALTER TABLE projects_cost_snapshot ADD CONSTRAINT uq_projects_cost_snapshot_source UNIQUE
    (entity_id, source_module, source_kind, source_document_id, source_line_id);
